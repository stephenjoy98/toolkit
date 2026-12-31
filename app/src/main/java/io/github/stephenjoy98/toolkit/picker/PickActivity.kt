package io.github.stephenjoy98.toolkit.picker

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.crop.CropShape
import io.github.stephenjoy98.common.crop.CropWords
import io.github.stephenjoy98.common.crop.PictureCropSheet
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.Haptics
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.ui.AppSheet
import io.github.stephenjoy98.toolkit.BuildConfig
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.ui.ToolkitTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Toolkit as a picture picker for other apps (Settings › Picture picker, owner-approved mockup 2026-12-31).
 *
 * Another app asks for a picture (ACTION_GET_CONTENT or ACTION_PICK, image/\*) and the person picks Toolkit. This shows a sheet
 * asking where the picture is: the camera app, Google Photos (if installed) or Android's photo picker. Then app-common's crop
 * sheet fits it in a frame, and the cropped JPEG goes back as a content:// URI with a read grant. Back at any point answers
 * RESULT_CANCELED. The handed-over file is deleted an hour later ([PickedCleanupWorker]). One picture each time, even when the app asked for several (EXTRA_ALLOW_MULTIPLE): it gets one.
 *
 * Exported, so the asking app's extras are untrusted ([PickedPicture.askedShape], [PickedPicture.askedSide] clamp them), and a
 * picture is only ever read from a picker Toolkit itself opened. Disabled as a component while the switch is off ([PickerSettings]).
 *
 * Apps that open Android's own photo picker (PickVisualMedia, ACTION_PICK_IMAGES) never come here: Android doesn't offer other
 * apps there.
 */
class PickActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PickedPicture.cleanUp(this)
        setResult(RESULT_CANCELED)
        val caller = callerName()
        val asked = PickedPicture.askedShape(intent)
        val side = PickedPicture.askedSide(intent)
        // Debug builds only: the smoke test hands over a picture it copied into Toolkit's files, as the emulator has no photos.
        val debugPicture = if (BuildConfig.DEBUG) intent.getStringExtra(DEBUG_PICTURE)?.let { name ->
            File(filesDir, name).takeIf { it.canonicalPath.startsWith(filesDir.canonicalPath + File.separator) && it.isFile }?.let(Uri::fromFile)
        } else null
        setContent {
            ToolkitTheme {
                PickFlow(caller, asked, side, debugPicture, onCancel = { finish() }) { uri ->
                    setResult(RESULT_OK, Intent().apply {
                        setDataAndType(uri, "image/jpeg")
                        clipData = ClipData.newUri(contentResolver, "Picture", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    })
                    finish()
                }
            }
        }
    }

    /** The asking app's name, for "Picture for Notes"; null if Android doesn't say who asked. */
    private fun callerName(): String? {
        val pkg = callingActivity?.packageName ?: referrer?.takeIf { it.scheme == "android-app" }?.host
        if (pkg == null || pkg == packageName) return null
        return runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
    }

    companion object {
        const val DEBUG_PICTURE = "debug_picture"
        const val GOOGLE_PHOTOS = "com.google.android.apps.photos"
    }
}

/** Where a picture came from, for the line under it in the crop sheet. */
private enum class Source(val label: String) { CAMERA("your camera"), PHOTOS("Google Photos"), GALLERY("your gallery"), TEST("the smoke test") }

/** The frames the person can choose from in the crop sheet, when the asking app didn't name one. "More" from the mockup was left out. */
internal val FRAMES = listOf("Square" to CropShape.Square, "Circle" to CropShape.Circle, "4:3" to CropShape.Rectangle(4f, 3f),
    "3:4" to CropShape.Rectangle(3f, 4f), "16:9" to CropShape.Rectangle(16f, 9f))

@Composable
private fun PickFlow(caller: String?, asked: CropShape?, side: Int, debugPicture: Uri?, onCancel: () -> Unit, onPicked: (Uri) -> Unit) {
    val context = LocalContext.current
    var chosen by rememberSaveable { mutableStateOf(debugPicture?.toString()) }
    var source by rememberSaveable { mutableStateOf(if (debugPicture != null) Source.TEST else Source.GALLERY) }
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<Uri?>(null) }
    // The chosen frame as an index into FRAMES, so it survives the activity being recreated.
    var frame by rememberSaveable { mutableStateOf(0) }
    val shape = asked ?: FRAMES[frame].second

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { source = Source.GALLERY; chosen = it.toString() } }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.data?.let { source = Source.PHOTOS; chosen = it.toString() }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile?.let(::File)
        if (ok && f != null && f.length() > 0) { source = Source.CAMERA; chosen = Uri.fromFile(f).toString() }
    }

    LaunchedEffect(chosen) {
        val uri = chosen?.let(Uri::parse) ?: return@LaunchedEffect
        picture = withContext(Dispatchers.IO) { PickedPicture.decode(context, uri) }
        if (picture == null) { Haptics.play(context, Haptic.REJECT); chosen = null }
        // The camera's own file isn't needed once it's read; the cropped result is a file of its own.
        if (source == Source.CAMERA) cameraFile?.let { File(it).delete() }
    }

    val shown = picture
    if (shown == null) {
        val pm = context.packageManager
        val hasCamera = remember { Intent(MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(pm) != null }
        val photosIntent = remember {
            Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE).setPackage(PickActivity.GOOGLE_PHOTOS)
        }
        val hasPhotos = remember { photosIntent.resolveActivity(pm) != null }
        SourcesSheet(
            caller, hasCamera, hasPhotos, onDismiss = onCancel,
            onCamera = {
                val (f, uri) = PickedPicture.cameraTarget(context)
                cameraFile = f.path
                camera.launch(uri)
            },
            onPhotos = { photos.launch(photosIntent) },
            onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
    } else {
        PictureCropSheet(
            shown,
            onDismiss = { picture = null; chosen = null },
            onUse = { result = PickedPicture.save(context, it) },
            onDone = { result?.let(onPicked) },
            shape = shape,
            longSide = side,
            words = CropWords(
                title = if (caller != null) "Picture for $caller" else "Use this picture?",
                cancel = "Another one",
                use = if (caller != null) "Send to $caller" else "Send it",
            ),
            source = source.label,
            // Always covered by the picture: a white margin beside it would be odd in another app's picture.
            mayShrink = false,
            // A frame the asking app named is fixed; otherwise the person chooses.
            shapes = if (asked == null) FRAMES else emptyList(),
            onShape = { s -> FRAMES.indexOfFirst { it.second == s }.takeIf { it >= 0 }?.let { frame = it } },
        )
    }
}

/** "Where is it?": the camera app, Google Photos and Android's photo picker, as tiles. Each row buzzes by itself (SettingRow). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourcesSheet(
    caller: String?, hasCamera: Boolean, hasPhotos: Boolean, onDismiss: () -> Unit,
    onCamera: () -> Unit, onPhotos: () -> Unit, onGallery: () -> Unit,
) {
    AppSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(if (caller != null) "Picture for $caller" else "Choose a picture", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
            Text("Where is it?", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp))
            SettingsGroup(null) {
                if (hasCamera) tile { SettingRow(R.drawable.ic_photo_camera, "Take a photo", "With your camera app", onClick = { onCamera() }) }
                if (hasPhotos) tile { SettingRow(R.drawable.ic_image_search, "Find on Google Photos", "Your library, albums and search", onClick = { onPhotos() }) }
                tile { SettingRow(R.drawable.ic_photo_library, "Choose from gallery", "Android’s photo picker", onClick = { onGallery() }) }
            }
            Text(
                "Then fit it in a frame. " + (if (caller != null) "$caller gets" else "The app gets") + " only the result.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 24.dp, end = 24.dp),
            )
        }
    }
}
