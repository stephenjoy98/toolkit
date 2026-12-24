package io.github.stephenjoy98.toolkit.video

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

/** A part written to its folder: where it is and what it ended up being called. */
data class SavedPart(val uri: Uri, val name: String, val size: Long)

/**
 * Where the parts of one split go, and how a finished part (a temporary file in cacheDir) gets there. Three kinds of
 * place, because Android has three rules for writing shared files:
 *
 * - Movies (or Movies/VideoSplits) on Android 10+: MediaStore with RELATIVE_PATH, no permission at all. The file is
 *   inserted with IS_PENDING so the gallery doesn't show half a video. MediaStore only lets an app see its own files
 *   there, so name clashes with other apps' files are left to MediaStore, which adds " (1)" by itself; the name it
 *   chose is read back.
 * - The same folders on Android 8 and 9: plain files, which needs WRITE_EXTERNAL_STORAGE (asked by the screen before a
 *   split; declared with maxSdkVersion 28), then a media scan so galleries see them.
 * - A folder picked with Android's folder picker: the Storage Access Framework, with the permission Toolkit took when
 *   it was picked ([android.content.ContentResolver.takePersistableUriPermission]).
 *
 * [subfolder] is the video's own folder when "A folder for each video" is on.
 */
class Output(private val context: Context, private val folder: SaveFolder, private val tree: Uri?, private val subfolder: String?) {
    private val resolver = context.contentResolver

    /** The folder as people read it: "Movies › VideoSplits › Hike to the lake". */
    val label: String get() = listOfNotNull(baseLabel(folder, tree), subfolder).joinToString(" › ")

    private val relativePath: String
        get() = listOfNotNull(Environment.DIRECTORY_MOVIES, if (folder == SaveFolder.VIDEO_SPLITS) FOLDER_NAME else null, subfolder)
            .joinToString("/") + "/"

    /** Copies [file] into the folder as [wanted] (renamed with " (2)" if that name is taken) and returns the result. */
    suspend fun save(file: File, wanted: String): SavedPart = when {
        folder == SaveFolder.CUSTOM -> saveToTree(file, wanted)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> saveToMediaStore(file, wanted)
        else -> saveToFiles(file, wanted)
    }

    private fun saveToMediaStore(file: File, wanted: String): SavedPart {
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val name = PartNames.unique(wanted, ownNames())
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: error("Android didn't let Toolkit create $name")
        try {
            resolver.openOutputStream(uri, "w")!!.use { out -> file.inputStream().use { it.copyTo(out, 1 shl 20) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        val finalName = resolver.query(uri, arrayOf(MediaStore.Video.Media.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: name
        return SavedPart(uri, finalName, file.length())
    }

    /** Names of the files Toolkit itself saved in this folder (all MediaStore shows an app without a read permission). */
    private fun ownNames(): Set<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptySet()
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return resolver.query(
            collection, arrayOf(MediaStore.Video.Media.DISPLAY_NAME), "${MediaStore.Video.Media.RELATIVE_PATH} = ?", arrayOf(relativePath), null,
        )?.use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } } ?: emptySet()
    }

    @Suppress("DEPRECATION") // getExternalStoragePublicDirectory: the way to reach Movies on Android 8 and 9.
    private suspend fun saveToFiles(file: File, wanted: String): SavedPart {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), relativePath.removePrefix(Environment.DIRECTORY_MOVIES + "/"))
        if (!dir.isDirectory && !dir.mkdirs()) error("Couldn't make the folder ${dir.path}")
        val name = PartNames.unique(wanted, dir.list()?.toSet() ?: emptySet())
        val target = File(dir, name)
        file.copyTo(target, overwrite = false)
        val uri = suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf("video/mp4")) { _, uri -> cont.resume(uri) }
        } ?: Uri.fromFile(target)
        return SavedPart(uri, name, target.length())
    }

    private fun saveToTree(file: File, wanted: String): SavedPart {
        val root = tree ?: error("No folder picked")
        var parent = DocumentsContract.buildDocumentUriUsingTree(root, DocumentsContract.getTreeDocumentId(root))
        if (subfolder != null) parent = childDir(root, parent, subfolder)
        val name = PartNames.unique(wanted, children(root, parent).keys)
        val uri = DocumentsContract.createDocument(resolver, parent, "video/mp4", name) ?: error("The folder refused a new file")
        try {
            resolver.openOutputStream(uri, "w")!!.use { out -> file.inputStream().use { it.copyTo(out, 1 shl 20) } }
        } catch (e: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            throw e
        }
        val finalName = resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: name
        return SavedPart(uri, finalName, file.length())
    }

    /** The children of a folder in a tree: name → (document id, MIME type). */
    private fun children(root: Uri, parent: Uri): Map<String, Pair<String, String>> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(root, DocumentsContract.getDocumentId(parent))
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE)
        return resolver.query(uri, cols, null, null, null)?.use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1) to c.getString(2)) }
        } ?: emptyMap()
    }

    /** The folder [name] inside [parent], made if it isn't there. */
    private fun childDir(root: Uri, parent: Uri, name: String): Uri {
        children(root, parent)[name]?.let { (id, mime) ->
            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) return DocumentsContract.buildDocumentUriUsingTree(root, id)
        }
        return DocumentsContract.createDocument(resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?: error("Couldn't make the folder $name")
    }

    companion object {
        /** The folder inside Movies that parts go to by default. */
        const val FOLDER_NAME = "VideoSplits"

        /** How a folder choice reads in settings: "Movies › VideoSplits", or the picked folder's path. */
        fun baseLabel(folder: SaveFolder, tree: Uri?): String = when (folder) {
            SaveFolder.CUSTOM -> tree?.let(::treeLabel) ?: "No folder picked"
            else -> folder.label
        }

        /**
         * "primary:Movies/Clips" → "Movies › Clips". The external storage provider names documents this way; other
         * providers (a cloud drive) get their last path part, which is the best a tree URI says about itself.
         */
        fun treeLabel(tree: Uri): String {
            val id = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return tree.lastPathSegment.orEmpty()
            val path = id.substringAfter(':', id)
            val volume = id.substringBefore(':', "")
            val parts = path.split('/').filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> if (volume == "primary") "Phone storage" else volume.ifEmpty { "Folder" }
                else -> parts.joinToString(" › ")
            }
        }
    }
}
