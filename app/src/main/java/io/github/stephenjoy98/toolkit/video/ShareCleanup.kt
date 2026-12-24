package io.github.stephenjoy98.toolkit.video

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** How long shared parts stay with "Share all and delete" (Settings › Video splitter › After sharing). */
enum class DeleteAfter(val minutes: Long, val label: String, val words: String) {
    FIVE_MINUTES(5, "5 min", "5 minutes"),
    HOUR(60, "1 hour", "1 hour"),
    DAY(24 * 60, "1 day", "1 day"),
    WEEK(7 * 24 * 60, "1 week", "1 week"),
}

/** Parts waiting to be deleted: [id] names its WorkManager job, [at] is when (epoch ms). */
data class PendingDelete(val id: Long, val uris: List<Uri>, val at: Long)

/**
 * "Share all and delete": share parts, then delete them a while later so they don't fill the phone.
 *
 * Flow, in order:
 * 1. [shareAndDelete] remembers the parts as the current *offer* and opens Android's share sheet with an IntentSender.
 * 2. Android calls that IntentSender ([ChosenReceiver]) only when an app is picked, so backing out of the sheet
 *    deletes nothing. (There's no way to know whether the other app finished; that's why the shortest wait is 5 min.)
 * 3. [schedule] stores a [PendingDelete] in the "video" prefs and enqueues [DeleteSharedWorker] with that delay.
 * 4. The worker deletes each part and forgets the entry. [keep] cancels it.
 *
 * Deleting needs no permission: on Android 10+ the parts are MediaStore rows Toolkit created (it owns them); on 8–9
 * Toolkit holds WRITE_EXTERNAL_STORAGE; in a picked folder it holds the folder's permission. After a reinstall Android
 * no longer counts Toolkit as the owner; those deletes fail quietly and the parts stay (logged as "ShareCleanup").
 */
object ShareCleanup {
    private const val TAG = "ShareCleanup"
    private const val KEY_PENDING = "pending_deletes"
    private const val KEY_OFFER = "share_offer"
    private lateinit var prefs: SharedPreferences

    private val _pending = MutableStateFlow<List<PendingDelete>>(emptyList())
    /** Every share waiting to be deleted, for the Done screen's rows and card. */
    val pending: StateFlow<List<PendingDelete>> = _pending.asStateFlow()

    /** The share just scheduled, for the Done screen's snackbar; the screen sets it back to null once shown. */
    val justScheduled = MutableStateFlow<PendingDelete?>(null)

    /** Call once from the Application, after [VideoSettings.init] (same prefs file). */
    fun init(context: Context) {
        prefs = context.getSharedPreferences("video", Context.MODE_PRIVATE)
        _pending.value = read()
    }

    /** Step 1: opens the share sheet for [uris]; picking an app schedules their deletion (see the class comment). */
    fun shareAndDelete(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        prefs.edit().putString(KEY_OFFER, JSONArray(uris.map(Uri::toString)).toString()).apply()
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }.setType("video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        // Mutable: Android adds EXTRA_CHOSEN_COMPONENT to it. Explicit, so nothing else can receive it.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val chosen = PendingIntent.getBroadcast(context, 7101, Intent(context, ChosenReceiver::class.java), flags)
        runCatching {
            context.startActivity(Intent.createChooser(send, null, chosen.intentSender).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Step 3, from [ChosenReceiver]: the current offer will be deleted after the delay set in [VideoSettings.deleteAfter]. */
    fun scheduleOffer(context: Context, delayMs: Long = VideoSettings.deleteAfter.value.minutes * 60_000) {
        val offer = prefs.getString(KEY_OFFER, null) ?: return
        prefs.edit().remove(KEY_OFFER).apply()
        val uris = runCatching { JSONArray(offer).let { a -> List(a.length()) { Uri.parse(a.getString(it)) } } }.getOrNull() ?: return
        schedule(context, uris, delayMs)
    }

    /** Schedules [uris] for deletion in [delayMs]. A part already waiting is moved to this newer share. */
    fun schedule(context: Context, uris: List<Uri>, delayMs: Long) {
        val entry = PendingDelete(System.currentTimeMillis(), uris, System.currentTimeMillis() + delayMs)
        val others = _pending.value.map { p -> p.copy(uris = p.uris - uris.toSet()) }
        others.filter { it.uris.isEmpty() }.forEach { WorkManager.getInstance(context).cancelUniqueWork(workName(it.id)) }
        save(others.filter { it.uris.isNotEmpty() } + entry)
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(entry.id), ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DeleteSharedWorker>().setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("id" to entry.id)).addTag(TAG).build(),
        )
        VideoSettings.markDeleteTried()
        justScheduled.value = entry
        Log.i(TAG, "scheduled ${uris.size} parts in ${delayMs / 1000} s (id ${entry.id})")
    }

    /** "Keep them": cancels the deletion of every waiting share that holds any of [uris]. */
    fun keep(context: Context, uris: Collection<Uri>) {
        val (hit, rest) = _pending.value.partition { p -> p.uris.any { it in uris } }
        hit.forEach { WorkManager.getInstance(context).cancelUniqueWork(workName(it.id)) }
        save(rest)
        Log.i(TAG, "kept ${hit.sumOf { it.uris.size }} parts")
    }

    /** Step 4, from [DeleteSharedWorker]: deletes the parts of share [id]; returns how many went. */
    fun deleteNow(context: Context, id: Long): Int {
        val entry = _pending.value.firstOrNull { it.id == id } ?: read().firstOrNull { it.id == id } ?: return 0
        val gone = entry.uris.count { delete(context.contentResolver, it) }
        save(read().filter { it.id != id })
        Log.i(TAG, "deleted $gone of ${entry.uris.size} parts (id $id)")
        return gone
    }

    /** Deletes one part by the kind of URI [Output] gave it. */
    private fun delete(resolver: ContentResolver, uri: Uri): Boolean = runCatching {
        when {
            uri.scheme == ContentResolver.SCHEME_FILE -> File(uri.path!!).delete()
            uri.authority == MEDIA_AUTHORITY -> resolver.delete(uri, null, null) > 0
            else -> DocumentsContract.deleteDocument(resolver, uri)
        }
    }.onFailure { Log.w(TAG, "couldn't delete $uri: $it") }.getOrDefault(false)

    private fun workName(id: Long) = "delete-shared-$id"

    private fun read(): List<PendingDelete> = runCatching {
        val a = JSONArray(prefs.getString(KEY_PENDING, "[]"))
        List(a.length()) { i ->
            val o = a.getJSONObject(i); val u = o.getJSONArray("u")
            PendingDelete(o.getLong("id"), List(u.length()) { Uri.parse(u.getString(it)) }, o.getLong("at"))
        }
    }.getOrDefault(emptyList())

    private fun save(list: List<PendingDelete>) {
        _pending.value = list
        prefs.edit().putString(KEY_PENDING, JSONArray(list.map { p ->
            JSONObject().put("id", p.id).put("at", p.at).put("u", JSONArray(p.uris.map(Uri::toString)))
        }).toString()).apply()
    }

    private const val MEDIA_AUTHORITY = "media"
}

/**
 * Android calls this through the share sheet's IntentSender when an app is picked (with EXTRA_CHOSEN_COMPONENT).
 * Not exported; the smoke test sends it with `adb root` to act out a pick, and in debug builds only it may pass
 * `delay_ms` so a real delete happens within the test.
 */
class ChosenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val testDelay = if (io.github.stephenjoy98.toolkit.BuildConfig.DEBUG) intent.getLongExtra("delay_ms", -1) else -1
        if (testDelay > 0) ShareCleanup.scheduleOffer(context, testDelay) else ShareCleanup.scheduleOffer(context)
    }
}

/** Deletes one share's parts when its delay is up (unique work "delete-shared-<id>"). */
class DeleteSharedWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        ShareCleanup.deleteNow(applicationContext, inputData.getLong("id", -1))
        return Result.success()
    }
}
