package io.github.stephenjoy98.toolkit.ui.picker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.picker.PickerSettings
import io.github.stephenjoy98.toolkit.ui.SettingsPage

/** The Settings row's line: whether other apps can use the picker now. */
fun pickerSummary(on: Boolean) = if (on) "On · other apps can use it" else "Off · other apps can’t use it"

/**
 * Settings › Picture picker (owner-approved mockup 2026-12-31): a drawing of what it offers, so people know before they turn it on
 * (owner: "add a mockup in the settings menu so others know what it offers"), the one switch, and what it does in words.
 * Toolkit has no picker tool of its own: it only serves other apps ([io.github.stephenjoy98.toolkit.picker.PickActivity]).
 */
@Composable
fun PickerSettingsScreen(onBack: () -> Unit) = SettingsPage("Picture picker", onBack) {
    val on by PickerSettings.enabled.collectAsStateWithLifecycle()
    val tried by PickerSettings.tried.collectAsStateWithLifecycle()
    PickerPreview(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp))
    SettingsGroup(null) {
        tile(highlight = !tried) {
            SettingRow(
                R.drawable.ic_add_photo_alternate, "Let other apps use it",
                if (on) "On · offered when an app asks for one" else "Off · other apps can’t use it",
                checked = on, onChecked = { PickerSettings.setEnabled(it) }, new = !tried,
            )
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaterialIcon(R.drawable.ic_info, null, Modifier.size(22.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text("What it offers", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "When an app asks you for a picture, choose Toolkit:\n" +
                    "• take a photo with your camera app,\n• find one on Google Images, or\n• choose one from your gallery.\n" +
                    "Fit it in a frame, and the app gets only the result, without its location or camera details. Toolkit deletes its own copy after an hour.\n\n" +
                    "Only when you search Google Images, Google gets what you search for, as in a browser.\n\n" +
                    "Apps that open Android’s own photo picker don’t offer it.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The drawing at the top: the three places a picture can come from, an arrow, and a picture fitted in a frame with the crop
 * sheet's lines (thirds, and the middle in green once centred). Made-up landscape: no photo is bundled.
 */
@Composable
private fun PickerPreview(modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = "Camera, Google Images or gallery, then a picture fitted in a frame" }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((icon, label) in listOf(R.drawable.ic_photo_camera to "Camera", R.drawable.ic_image_search to "Google Images", R.drawable.ic_photo_library to "Gallery")) {
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(10.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                MaterialIcon(icon, null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(8.dp))
                                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                }
            }
            MaterialIcon(R.drawable.ic_chevron_right, null, Modifier.padding(horizontal = 6.dp).size(24.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(0.85f), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))) { landscape() }
                Text("Fitted, sent back", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Sky, sun, hills and a lake, with the crop sheet's guide lines on top. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.landscape() {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF4A56E), Color(0xFFB08FA8))))
    drawCircle(Color(0xFFFFECB4), radius = w * .09f, center = Offset(w * .68f, h * .3f))
    drawPath(Path().apply { moveTo(0f, h * .62f); lineTo(w * .28f, h * .4f); lineTo(w * .5f, h * .6f); lineTo(w * .72f, h * .44f); lineTo(w, h * .62f); lineTo(w, h); lineTo(0f, h); close() }, Color(0xFF46486E))
    drawPath(Path().apply { moveTo(0f, h * .74f); lineTo(w * .36f, h * .58f); lineTo(w * .64f, h * .76f); lineTo(w, h * .62f); lineTo(w, h); lineTo(0f, h); close() }, Color(0xFF263C46))
    drawRect(Color(0xFF3C6E8C), topLeft = Offset(0f, h * .82f))
    val grey = Color(0xFF8E8E8E); val thin = 1.dp.toPx()
    for (i in 1..2) {
        drawLine(grey, Offset(w * i / 3, 0f), Offset(w * i / 3, h), thin)
        drawLine(grey, Offset(0f, h * i / 3), Offset(w, h * i / 3), thin)
    }
    val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
    drawLine(Color(0xFF2FBF4F), Offset(w / 2, 0f), Offset(w / 2, h), 1.5.dp.toPx(), pathEffect = dash)
    drawLine(grey, Offset(0f, h / 2), Offset(w, h / 2), 1.5.dp.toPx(), pathEffect = dash)
}
