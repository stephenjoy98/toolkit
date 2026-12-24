package io.github.stephenjoy98.toolkit.video

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Cuts one part out of a video into an MP4 file. Two ways, chosen by the "Exact cuts" setting:
 *
 * - [exact]: Media3 Transformer with its trim optimisation. Only the few frames between the cut and the next keyframe
 *   are re-encoded; the rest is copied as it is, so the part starts on the very frame that was marked. Where the phone
 *   or the file can't do that, Transformer re-encodes the whole part, which is slower but still exact.
 * - [fast]: MediaExtractor + MediaMuxer, copying the compressed frames untouched. A video can only start on a keyframe
 *   (a whole picture; the frames after it only store changes), so the part starts on the keyframe at or before the
 *   mark, usually under 2 seconds early. Fast and lossless; neighbouring parts overlap by that bit instead of losing it.
 *
 * Both report progress for the part as 0..1 through `progress`, and both stop when their coroutine is cancelled.
 */
object Cutter {
    /** Copies [startMs]..[endMs] of [uri] into [out] without re-encoding (see the class comment). */
    suspend fun fast(context: Context, uri: Uri, startMs: Long, endMs: Long, out: File, progress: (Float) -> Unit) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, uri, null)
            val startUs = startMs * 1000
            val endUs = endMs * 1000

            // Which tracks MP4 can hold: video and audio. Others (subtitles, timed metadata) are left out.
            val tracks = (0 until extractor.trackCount).map { it to extractor.getTrackFormat(it) }
                .filter { (_, f) -> f.mime().startsWith("video/") || f.mime().startsWith("audio/") }
            if (tracks.isEmpty()) error("This file has no video or sound Toolkit can copy")
            val video = tracks.firstOrNull { it.second.mime().startsWith("video/") }?.first

            // Find the keyframe at or before the start: seek with only the video track selected and read where it landed.
            var offsetUs = startUs
            if (video != null) {
                extractor.selectTrack(video)
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                if (extractor.sampleTime >= 0) offsetUs = extractor.sampleTime
                extractor.unselectTrack(video)
            }

            val mux = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            rotation(context, uri)?.let(mux::setOrientationHint)
            val map = HashMap<Int, Int>()
            var bufferSize = 1 shl 20
            for ((index, format) in tracks) {
                // A track MP4 can't hold (e.g. some surround-sound codecs on older phones) is skipped, not fatal,
                // unless it's the video.
                val muxIndex = runCatching { mux.addTrack(format) }.getOrElse { if (index == video) throw it else null } ?: continue
                map[index] = muxIndex
                extractor.selectTrack(index)
                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) bufferSize = maxOf(bufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
            }
            extractor.seekTo(offsetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            mux.start()

            val buffer = ByteBuffer.allocateDirect(bufferSize)
            val info = MediaCodec.BufferInfo()
            var written = 0
            var n = 0
            val span = (endUs - offsetUs).coerceAtLeast(1)
            while (true) {
                val track = extractor.sampleTrackIndex
                if (track < 0) break
                val t = extractor.sampleTime
                // A track is finished at the first sample past the end; once all are, sampleTrackIndex says -1.
                if (t >= endUs) { extractor.unselectTrack(track); continue }
                if (t >= offsetUs) {
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val key = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                    info.set(0, size, t - offsetUs, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    mux.writeSampleData(map.getValue(track), buffer, info)
                    written++
                }
                extractor.advance()
                if (++n % 64 == 0) {
                    currentCoroutineContext().ensureActive()
                    progress(((t - offsetUs).toFloat() / span).coerceIn(0f, 1f))
                }
            }
            if (written == 0) error("Nothing to copy between ${SplitPlan.clock(startMs)} and ${SplitPlan.clock(endMs)}")
            progress(1f)
        } finally {
            muxer?.let { m -> runCatching { m.stop() }; runCatching { m.release() } }
            extractor.release()
        }
    }

    /** Makes [startMs]..[endMs] of [uri] into [out] with Media3 Transformer, starting on the exact frame. */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun exact(context: Context, uri: Uri, startMs: Long, endMs: Long, out: File, progress: (Float) -> Unit) {
        // Transformer is driven from one thread with a Looper: it's built, started, polled and cancelled there.
        val thread = HandlerThread("video-splitter").apply { start() }
        val handler = Handler(thread.looper)
        try {
            suspendCancellableCoroutine { cont ->
                var transformer: Transformer? = null
                val holder = ProgressHolder()
                val poll = object : Runnable {
                    override fun run() {
                        val t = transformer ?: return
                        if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress(holder.progress / 100f)
                        handler.postDelayed(this, POLL_MS)
                    }
                }
                handler.post {
                    try {
                        val listener = object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                handler.removeCallbacks(poll)
                                progress(1f)
                                if (cont.isActive) cont.resume(Unit)
                            }

                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                handler.removeCallbacks(poll)
                                if (cont.isActive) cont.resumeWithException(exportException)
                            }
                        }
                        val t = Transformer.Builder(context)
                            .setLooper(thread.looper)
                            .experimentalSetTrimOptimizationEnabled(true)
                            .addListener(listener)
                            .build()
                        transformer = t
                        val item = MediaItem.Builder()
                            .setUri(uri)
                            .setClippingConfiguration(
                                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build(),
                            )
                            .build()
                        t.start(EditedMediaItem.Builder(item).build(), out.path)
                        handler.postDelayed(poll, POLL_MS)
                    } catch (e: Throwable) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }
                }
                cont.invokeOnCancellation { handler.post { handler.removeCallbacks(poll); transformer?.cancel() } }
            }
        } finally {
            thread.quitSafely()
        }
    }

    /** The video's rotation in degrees (phones record portrait video as landscape frames plus a rotation), or null. */
    private fun rotation(context: Context, uri: Uri): Int? = runCatching {
        MediaMetadataRetriever().run {
            try {
                setDataSource(context, uri)
                extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
            } finally {
                release()
            }
        }
    }.getOrNull()?.takeIf { it in setOf(90, 180, 270) }

    private fun MediaFormat.mime(): String = getString(MediaFormat.KEY_MIME).orEmpty()

    private const val POLL_MS = 150L
}
