package io.github.stephenjoy98.toolkit.video

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One split, as the screen hands it to [SplitWorker]: the video, its parts, and the settings at the moment Split was
 * pressed (so changing settings mid-way doesn't change the job). Saved as JSON in filesDir rather than WorkManager's
 * input Data, which is capped at 10 KB: an hour of video in 10-second parts is 360 parts.
 */
data class SplitJob(
    val uri: Uri,
    /** The original's name without extension ("Hike to the lake"): the start of every part's name. */
    val videoName: String,
    val parts: List<SplitPlan.Part>,
    val exact: Boolean,
    val folder: SaveFolder,
    val tree: Uri?,
    val folderPerVideo: Boolean,
    val numbering: Numbering,
    val separator: Separator,
) {
    val totalMs: Long get() = parts.sumOf { it.durationMs }

    fun output(context: Context) = Output(context, folder, tree, if (folderPerVideo) PartNames.safe(videoName) else null)

    fun nameOf(part: SplitPlan.Part) = PartNames.name(videoName, part.number, parts.size, numbering, separator)

    fun toJson(): String = JSONObject()
        .put("uri", uri.toString()).put("name", videoName).put("exact", exact).put("folder", folder.name)
        .put("tree", tree?.toString()).put("perVideo", folderPerVideo).put("numbering", numbering.name).put("separator", separator.name)
        .put("parts", JSONArray().apply { parts.forEach { put(JSONArray().put(it.number).put(it.startMs).put(it.endMs)) } })
        .toString()

    companion object {
        fun fromJson(s: String): SplitJob {
            val o = JSONObject(s)
            val a = o.getJSONArray("parts")
            return SplitJob(
                Uri.parse(o.getString("uri")), o.getString("name"),
                (0 until a.length()).map { a.getJSONArray(it).let { p -> SplitPlan.Part(p.getInt(0), p.getLong(1), p.getLong(2)) } },
                o.getBoolean("exact"), SaveFolder.valueOf(o.getString("folder")),
                o.optString("tree").takeIf { it.isNotEmpty() && it != "null" }?.let(Uri::parse),
                o.getBoolean("perVideo"), Numbering.valueOf(o.getString("numbering")), Separator.valueOf(o.getString("separator")),
            )
        }
    }
}

/** A saved part with the range of the original it came from, for the Saving and Done lists. */
data class SplitResult(val part: SplitPlan.Part, val saved: SavedPart)

/** What the Video splitter's background job is doing, for its screen and its notification. */
sealed interface SplitState {
    data object Idle : SplitState

    /**
     * Saving [job]. [current] is the 0-based part being made, [fraction] the whole job's progress (0..1, by video time
     * so long parts count for more), [etaMs] a guess at the time left (null until there's enough to guess from).
     */
    data class Running(val job: SplitJob, val folder: String, val current: Int, val fraction: Float, val saved: List<SplitResult>, val etaMs: Long?) : SplitState

    data class Done(val job: SplitJob, val folder: String, val saved: List<SplitResult>, val tookMs: Long) : SplitState

    /** Stopped by Stop ([stopped]) or by an error ([message]); [saved] are the parts that made it. */
    data class Ended(val job: SplitJob, val folder: String, val saved: List<SplitResult>, val stopped: Boolean, val message: String?) : SplitState
}

/**
 * Splits a video in the background, so it keeps going when you leave the app: a foreground WorkManager job (unique
 * name [WORK]) with a progress notification. Each part is cut into a temporary file in cacheDir by [Cutter], then
 * copied to its folder by [Output], and the temporary file deleted, so at most one part's worth of extra space is used.
 *
 * Progress goes to [state], which the screen collects; it lives in memory only, so after Android kills the process the
 * screen starts afresh (the parts already saved stay saved).
 */
class SplitWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val job = runCatching { SplitJob.fromJson(jobFile(ctx).readText()) }.getOrElse { return Result.failure() }
        val output = job.output(ctx)
        val folder = output.label
        val saved = mutableListOf<SplitResult>()
        val started = SystemClock.elapsedRealtime()
        val total = job.totalMs.coerceAtLeast(1)
        var doneMs = 0L
        val tmpDir = File(ctx.cacheDir, "split").apply { deleteRecursively(); mkdirs() }

        fun publish(current: Int, partFraction: Float) {
            val part = job.parts.getOrNull(current)
            val fraction = ((doneMs + (part?.durationMs ?: 0) * partFraction) / total).toFloat().coerceIn(0f, 1f)
            val elapsed = SystemClock.elapsedRealtime() - started
            val eta = if (fraction > 0.03f && elapsed > 1500) (elapsed / fraction * (1 - fraction)).toLong() else null
            _state.value = SplitState.Running(job, folder, current, fraction, saved.toList(), eta)
        }

        _state.value = SplitState.Running(job, folder, 0, 0f, emptyList(), null)
        runCatching { setForeground(foregroundInfo(ctx, 0, job.parts.size, 0f)) }
        var lastNotified = 0L
        try {
            for ((i, part) in job.parts.withIndex()) {
                val tmp = File(tmpDir, "part.mp4").apply { delete() }
                val onProgress: (Float) -> Unit = { f ->
                    publish(i, f)
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastNotified > NOTIFY_EVERY_MS) {
                        lastNotified = now
                        notify(ctx, foregroundInfo(ctx, i, job.parts.size, (state.value as? SplitState.Running)?.fraction ?: 0f))
                    }
                }
                publish(i, 0f)
                if (job.exact) Cutter.exact(ctx, job.uri, part.startMs, part.endMs, tmp, onProgress)
                else Cutter.fast(ctx, job.uri, part.startMs, part.endMs, tmp, onProgress)
                val result = output.save(tmp, job.nameOf(part))
                tmp.delete()
                saved += SplitResult(part, result)
                doneMs += part.durationMs
                publish(i + 1, 0f)
            }
            _state.value = SplitState.Done(job, folder, saved.toList(), SystemClock.elapsedRealtime() - started)
            VideoSettings.markTried()
            finished(ctx, "${saved.size} parts saved", folder)
            return Result.success()
        } catch (e: CancellationException) {
            _state.value = SplitState.Ended(job, folder, saved.toList(), stopped = true, message = null)
            throw e
        } catch (e: Throwable) {
            val message = e.cause?.message?.let { "${e.message}: $it" } ?: e.message ?: e.javaClass.simpleName
            _state.value = SplitState.Ended(job, folder, saved.toList(), stopped = false, message = message)
            finished(ctx, "Splitting stopped", message)
            return Result.failure()
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(applicationContext, 0, 1, 0f)

    companion object {
        const val WORK = "video-split"
        const val CHANNEL_ID = "video"
        private const val NOTIFICATION_ID = 41
        private const val DONE_ID = 42
        private const val NOTIFY_EVERY_MS = 1000L

        private val _state = MutableStateFlow<SplitState>(SplitState.Idle)
        val state: StateFlow<SplitState> = _state.asStateFlow()

        private fun jobFile(context: Context) = File(context.filesDir, "split_job.json")

        /** Saves [job] and starts splitting it (replacing a split already going, which the screen doesn't allow). */
        fun start(context: Context, job: SplitJob) {
            jobFile(context).writeText(job.toJson())
            _state.value = SplitState.Running(job, job.output(context).label, 0, 0f, emptyList(), null)
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<SplitWorker>().build(),
            )
        }

        /** Stop: cancels the job; the parts saved so far stay. */
        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
        }

        /** Back to the first screen after Done or a stop ("Split another video"). */
        fun reset() {
            if (_state.value !is SplitState.Running) _state.value = SplitState.Idle
        }

        private fun foregroundInfo(context: Context, current: Int, total: Int, fraction: Float): ForegroundInfo {
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_content_cut)
                .setContentTitle("Saving part ${(current + 1).coerceAtMost(total)} of $total")
                .setContentText("%.2f%%".format(fraction * 100))
                .setProgress(1000, (fraction * 1000).toInt(), false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setContentIntent(MainActivity.openIntent(context, MainActivity.OPEN_VIDEO))
                .build()
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ForegroundInfo(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else ForegroundInfo(NOTIFICATION_ID, n)
        }

        private fun notify(context: Context, info: ForegroundInfo) {
            runCatching { context.getSystemService(NotificationManager::class.java).notify(info.notificationId, info.notification) }
        }

        private fun finished(context: Context, title: String, text: String) {
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_content_cut)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(MainActivity.openIntent(context, MainActivity.OPEN_VIDEO))
                .build()
            runCatching { context.getSystemService(NotificationManager::class.java).notify(DONE_ID, n) }
        }
    }
}
