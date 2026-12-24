package io.github.stephenjoy98.toolkit.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the screen needs to know about a picked video. [width]/[height] are as shown, after rotation. */
data class VideoInfo(val uri: Uri, val displayName: String, val durationMs: Long, val width: Int, val height: Int, val size: Long) {
    /** "3:10 · 1080p · 212 MB", the line under a recent video. */
    val meta: String get() = listOfNotNull(SplitPlan.clock(durationMs), quality(width, height), size.takeIf { it > 0 }?.let(::sizeLabel)).joinToString(" · ")

    fun toRecent() = RecentVideo(uri, displayName, durationMs, width, height, size)

    companion object {
        /** Reads name, size, length and picture size; null if the file can't be opened or isn't a video. */
        suspend fun load(context: Context, uri: Uri): VideoInfo? = withContext(Dispatchers.IO) {
            runCatching {
                var name = uri.lastPathSegment ?: "Video"
                var size = 0L
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.let { name = it }
                        if (!c.isNull(1)) size = c.getLong(1)
                    }
                }
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(context, uri)
                    if (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != "yes") return@runCatching null
                    val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return@runCatching null
                    val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    val turned = rot == 90 || rot == 270
                    VideoInfo(uri, name, duration, if (turned) h else w, if (turned) w else h, size)
                } finally {
                    r.release()
                }
            }.getOrNull()
        }

        /**
         * [count] small frames spread evenly through the video, for the timeline's filmstrip, each [height] px tall.
         * Frames come from the nearest keyframe (OPTION_CLOSEST_SYNC), which is far quicker than an exact frame and
         * looks the same at this size.
         */
        suspend fun frames(context: Context, uri: Uri, durationMs: Long, count: Int, height: Int): List<Bitmap?> =
            framesAt(context, uri, (0 until count).map { i -> (durationMs * (i + 0.5) / count).toLong() }, height)

        /**
         * Small frames at [timesMs], each [height] px tall: the timeline's filmstrip and the saved parts' thumbnails.
         * Frames come from the nearest keyframe (OPTION_CLOSEST_SYNC), far quicker than an exact frame and the same at
         * this size.
         */
        suspend fun framesAt(context: Context, uri: Uri, timesMs: List<Long>, height: Int): List<Bitmap?> = withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                timesMs.map { ms ->
                    val us = ms * 1000
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, height * 2, height)
                        } else {
                            r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { b ->
                                Bitmap.createScaledBitmap(b, (b.width * height / b.height.coerceAtLeast(1)).coerceAtLeast(1), height, true)
                            }
                        }
                    }.getOrNull()
                }
            } catch (_: Throwable) {
                List(timesMs.size) { null }
            } finally {
                r.release()
            }
        }

        /** One frame for a recent video's thumbnail. */
        suspend fun thumbnail(context: Context, uri: Uri, height: Int): Bitmap? = frames(context, uri, 2000, 1, height).firstOrNull()

        /** "1080p", "4K" … from the shorter side, as phones label video. */
        fun quality(w: Int, h: Int): String? {
            val short = minOf(w, h)
            return when {
                short <= 0 -> null
                short >= 2100 -> "4K"
                short >= 1400 -> "1440p"
                else -> "${short}p"
            }
        }

        fun sizeLabel(bytes: Long): String = when {
            bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
            bytes >= 1_000_000 -> "${(bytes / 1e6).toLong()} MB"
            else -> "${(bytes / 1e3).toLong().coerceAtLeast(1)} KB"
        }
    }
}
