package io.github.stephenjoy98.toolkit.video

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow

/** What the saved-parts lists do with a part: share it, play it, or open the folder they're in. */
object VideoActions {
    /** Shares one part or several through Android's share sheet. */
    fun share(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }.setType("video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The ClipData carries the read permission to whichever app is picked.
        intent.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        runCatching { context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Plays a part in the phone's video player. */
    fun play(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure { toast(context, "No app here plays videos") }
    }

    /**
     * Opens the folder in a file manager. Android has no standard "show this folder" intent; the external storage
     * provider's document URI for a folder, viewed as a directory, opens it in Files (Files by Google and most phones'
     * own). If nothing takes it, a toast says where the parts are.
     */
    fun openFolder(context: Context, folder: SaveFolder, tree: Uri?, subfolder: String?, label: String) {
        val uri: Uri? = when (folder) {
            SaveFolder.CUSTOM -> tree?.let { t ->
                runCatching { DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t)) }.getOrNull()
            }
            else -> {
                val path = listOfNotNull("Movies", if (folder == SaveFolder.VIDEO_SPLITS) Output.FOLDER_NAME else null, subfolder).joinToString("/")
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$path")
            }
        }
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        if (uri == null || runCatching { context.startActivity(intent) }.isFailure) toast(context, "The parts are in $label")
    }

    private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}

/**
 * A video shared to Toolkit ("Split video" in the Share menu), waiting for the Video splitter to pick it up. MainActivity
 * puts it here and opens the page; the page takes it and clears it.
 */
object VideoInbox {
    val pending = MutableStateFlow<Uri?>(null)
}
