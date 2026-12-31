package io.github.stephenjoy98.toolkit.picker

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import io.github.stephenjoy98.common.crop.CropShape
import java.io.File
import kotlin.math.max

/**
 * Reading the chosen picture and handing the cropped one back, for [PickActivity].
 *
 * Everything that comes from the asking app (its extras) is untrusted: sizes are clamped and nothing is written anywhere it names.
 * The picture itself only ever comes from a source Toolkit opened (camera, Google Images, Android's photo picker).
 */
object PickedPicture {
    /** The largest side a chosen picture is read at (app-common's rememberPhotos/uprightPicture): a 200-megapixel photo would not fit in memory whole. */
    const val MAX_DECODE = 4096
    /** The result's longer side when the asking app doesn't say: plenty for a cover or a profile picture. */
    const val DEFAULT_SIDE = 1440
    /** Results are kept this long for the asking app to read, then deleted by [PickedCleanupWorker] (and when the picker opens). */
    internal const val KEEP_MS = 60 * 60 * 1000L
    private const val DIR = "picked"

    fun authority(context: Context) = context.packageName + ".picker"

    /** The folder for results, in the cache: Android may clear it, which is fine. */
    fun folder(context: Context) = File(context.cacheDir, DIR).apply { mkdirs() }

    /** Deletes what was handed over more than an hour ago: Toolkit keeps nobody's pictures longer than that. */
    fun cleanUp(context: Context) = deleteOld(folder(context))

    /** Deletes the files in [dir] last written more than [KEEP_MS] before [now], and nothing else. Returns how many went. */
    internal fun deleteOld(dir: File, now: Long = System.currentTimeMillis()): Int {
        val old = now - KEEP_MS
        return dir.listFiles()?.filter { it.isFile && it.lastModified() < old }?.count { it.delete() } ?: 0
    }

    /**
     * Writes the cropped picture as a JPEG and gives its content URI. Re-encoding leaves out everything the original carried
     * besides the pixels: location, camera, time.
     */
    fun save(context: Context, picture: Bitmap): Uri {
        val f = File(folder(context), "picture-${System.currentTimeMillis()}.jpg")
        f.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        PickedCleanupWorker.schedule(context)
        return FileProvider.getUriForFile(context, authority(context), f)
    }

    /**
     * The frame the asking app wants, from the `aspectX`/`aspectY` extras some apps send with their request; null when it
     * didn't say (the person chooses). Sizes outside 1..100 are ignored as nonsense.
     */
    fun askedShape(intent: Intent): CropShape? {
        val x = intent.getIntExtra("aspectX", 0); val y = intent.getIntExtra("aspectY", 0)
        if (x !in 1..100 || y !in 1..100) return null
        return if (x == y) CropShape.Square else CropShape.Rectangle(x.toFloat(), y.toFloat())
    }

    /** The result's longer side: the asking app's `outputX`/`outputY` if it sent them, kept between 64 and [MAX_DECODE]. */
    fun askedSide(intent: Intent): Int {
        val side = max(intent.getIntExtra("outputX", 0), intent.getIntExtra("outputY", 0))
        return if (side <= 0) DEFAULT_SIDE else side.coerceIn(64, MAX_DECODE)
    }
}
