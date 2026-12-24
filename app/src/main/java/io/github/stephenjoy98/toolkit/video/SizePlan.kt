package io.github.stephenjoy98.toolkit.video

import android.content.Context
import android.media.MediaExtractor
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "By size": where to cut so that every part stays under a size, measured from the video itself.
 *
 * A video's bitrate changes from scene to scene, so cutting by its average rate would make some parts too big. Instead
 * [read] adds up how many bytes each moment of the file takes (every track's samples, from MediaExtractor's table) in
 * [BUCKET_MS] steps, and [cuts] walks that until the next step would pass the limit.
 *
 * Fast cuts start at a keyframe, so they land on keyframes here too: then a fast part holds exactly the bytes counted.
 * Exact cuts re-encode the frames up to the first keyframe of each part, which can come out a little bigger, so they
 * aim [EXACT_MARGIN] of the limit. Sizes are decimal (1 MB = 1,000,000 bytes, as Toolkit shows them), which also keeps
 * parts under limits that count in MiB.
 */
object SizePlan {
    /** The step of the byte map: fine enough for cuts, small enough for a two-hour video (72,000 steps). */
    const val BUCKET_MS = 100L
    /** Share of the limit fast cuts aim for: the file's own boxes (the MP4 index) take a little room. */
    const val FAST_MARGIN = 0.97
    /** Share of the limit exact cuts aim for (see the class comment). */
    const val EXACT_MARGIN = 0.92

    /**
     * How many bytes each [BUCKET_MS] of a video takes ([bytes], scaled so they add up to the file's size) and where
     * its keyframes are ([keyframesMs], sorted; empty if unknown). [measured] is false when the phone (Android 8 and
     * 8.1, without MediaExtractor.getSampleSize) could only spread the size evenly.
     */
    class ByteMap(val durationMs: Long, val bytes: LongArray, val keyframesMs: LongArray, val measured: Boolean) {
        val total: Long get() = bytes.sum()
        /** Bytes between [fromMs] and [toMs], by whole steps. */
        fun between(fromMs: Long, toMs: Long): Long {
            val a = (fromMs / BUCKET_MS).toInt().coerceIn(0, bytes.size); val b = (toMs / BUCKET_MS).toInt().coerceIn(0, bytes.size)
            var s = 0L; for (i in a until b) s += bytes[i]; return s
        }
    }

    /**
     * The cuts that keep every part under [limitBytes] (times in ms, for [SplitPlan.parts]). [exact] picks the margin
     * and whether cuts snap to keyframes. A step that alone passes the limit still becomes a part of its own: a part
     * can't be shorter than [SplitPlan.MIN_PART_MS].
     */
    fun cuts(map: ByteMap, limitBytes: Long, exact: Boolean): List<Long> {
        if (limitBytes <= 0 || map.bytes.isEmpty() || map.total <= limitBytes * (if (exact) EXACT_MARGIN else FAST_MARGIN)) return emptyList()
        val target = (limitBytes * (if (exact) EXACT_MARGIN else FAST_MARGIN)).toLong()
        val cuts = mutableListOf<Long>()
        var start = 0L
        var sum = 0L
        var i = 0
        while (i < map.bytes.size) {
            val step = map.bytes[i]
            if (sum + step > target && sum > 0) {
                var cut = i * BUCKET_MS
                if (!exact && map.keyframesMs.isNotEmpty()) {
                    // The last keyframe after the part's start and at or before the cut; none → cut here anyway.
                    val k = map.keyframesMs.lastOrNull { it in (start + SplitPlan.MIN_PART_MS)..cut }
                    if (k != null) cut = k
                }
                if (cut >= map.durationMs - SplitPlan.MIN_PART_MS) break
                cuts += cut
                start = cut
                sum = map.between(cut, (i + 1) * BUCKET_MS)
                i++
                continue
            }
            sum += step
            i++
        }
        return SplitPlan.clean(cuts, map.durationMs)
    }

    /** "9 parts, each under 25 MB (about 0:21)", or what to say when the video is already small enough. */
    fun summary(parts: List<SplitPlan.Part>, map: ByteMap, limitBytes: Long): String {
        val limit = VideoInfo.sizeLabel(limitBytes)
        if (parts.size < 2) return "The whole video is ${VideoInfo.sizeLabel(map.total)}: already under $limit"
        val avg = parts.sumOf { it.durationMs } / parts.size
        return "${parts.size} parts, each under $limit (about ${SplitPlan.clock(avg)})"
    }

    /** Reads the byte map of [uri] ([fileSize] from VideoInfo scales it to the real file); null if it can't be read. */
    suspend fun read(context: Context, uri: Uri, durationMs: Long, fileSize: Long): ByteMap? = withContext(Dispatchers.IO) {
        val steps = ((durationMs + BUCKET_MS - 1) / BUCKET_MS).toInt().coerceAtLeast(1)
        val bytes = LongArray(steps)
        val keys = mutableListOf<Long>()
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            var video = -1
            for (t in 0 until extractor.trackCount) {
                extractor.selectTrack(t)
                if (video < 0 && extractor.getTrackFormat(t).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("video/") == true) video = t
            }
            extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            // The file's real size: a file:// link (or a provider that doesn't say) gives VideoInfo none.
            val size = fileSize.takeIf { it > 0 }
                ?: runCatching { context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } }.getOrNull()?.takeIf { it > 0 } ?: 0L
            var measured = Build.VERSION.SDK_INT >= 28
            var samples = 0
            if (measured) {
                // getSampleSize reads the index only; where it gives nothing, the sample is read to learn its size.
                var buffer: java.nio.ByteBuffer? = null
                while (true) {
                    val time = extractor.sampleTime.takeIf { it >= 0 } ?: break
                    val ms = time / 1000
                    var n = extractor.sampleSize
                    if (n <= 0) {
                        val b = buffer ?: java.nio.ByteBuffer.allocate(8 shl 20).also { buffer = it }
                        b.clear(); n = extractor.readSampleData(b, 0).toLong()
                    }
                    bytes[(ms / BUCKET_MS).toInt().coerceIn(0, steps - 1)] += n.coerceAtLeast(0)
                    if (extractor.sampleTrackIndex == video && extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) keys += ms
                    samples++
                    if (!extractor.advance()) break
                }
                // Nothing measured: spread the size evenly rather than claim the video is empty.
                if (bytes.sum() <= 0) { measured = false; java.util.Arrays.fill(bytes, 1L) }
            } else {
                // No getSampleSize before Android 9: spread the size evenly; keyframes still come from the flags.
                java.util.Arrays.fill(bytes, 1L)
                if (video >= 0) {
                    for (t in 0 until extractor.trackCount) if (t != video) extractor.unselectTrack(t)
                    while (true) {
                        val time = extractor.sampleTime.takeIf { it >= 0 } ?: break
                        if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) keys += time / 1000
                        if (!extractor.advance()) break
                    }
                }
            }
            // Scale to the file's size: the container's own boxes count too.
            val sum = bytes.sum().coerceAtLeast(1)
            android.util.Log.i("SizePlan", "read $samples samples, $sum bytes, ${keys.size} keyframes, file $size bytes, measured $measured")
            if (size > 0) { val f = size.toDouble() / sum; for (i in bytes.indices) bytes[i] = Math.round(bytes[i] * f) }
            ByteMap(durationMs, bytes, keys.distinct().sorted().toLongArray(), measured)
        } catch (e: Exception) {
            android.util.Log.w("SizePlan", "couldn't read $uri: $e")
            null
        } finally {
            extractor.release()
        }
    }
}
