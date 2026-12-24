package io.github.stephenjoy98.toolkit.ui.video

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.ui.SettingsPage
import io.github.stephenjoy98.toolkit.ui.WideAlertDialog
import io.github.stephenjoy98.toolkit.video.*

/**
 * Settings › Video splitter, also behind the gear on its page (mockup screen 8): where parts go, and how they're made
 * and named, and how long "Share all and delete" keeps shared parts. Every row maps to a key in [VideoSettings].
 */
@Composable
fun VideoSettingsScreen(onBack: () -> Unit) = SettingsPage("Video splitter", onBack) {
    val folder by VideoSettings.folder.collectAsStateWithLifecycle()
    val tree by VideoSettings.customFolder.collectAsStateWithLifecycle()
    val perVideo by VideoSettings.folderPerVideo.collectAsStateWithLifecycle()
    val exact by VideoSettings.exactCuts.collectAsStateWithLifecycle()
    val numbering by VideoSettings.numbering.collectAsStateWithLifecycle()
    val separator by VideoSettings.separator.collectAsStateWithLifecycle()
    val deleteAfter by VideoSettings.deleteAfter.collectAsStateWithLifecycle()
    val deleteTried by VideoSettings.deleteTried.collectAsStateWithLifecycle()
    var folderDialog by remember { mutableStateOf(false) }
    var namesDialog by remember { mutableStateOf(false) }
    val base = Output.baseLabel(folder, tree)

    SettingsGroup("Where parts go") {
        tile { SettingRow(R.drawable.ic_folder, "Save parts to", base, onClick = { folderDialog = true }, chevron = true) }
        tile {
            SettingRow(R.drawable.ic_create_new_folder, "A folder for each video", "$base › Hike to the lake",
                checked = perVideo, onChecked = VideoSettings::setFolderPerVideo)
        }
    }
    Spacer(Modifier.height(14.dp))
    SettingsGroup("Splitting") {
        tile {
            SettingRow(R.drawable.ic_content_cut, "Exact cuts",
                if (exact) "Each part starts on your mark. Slower" else "Off: parts start at the keyframe before your mark. Fast, no quality loss",
                checked = exact, onChecked = VideoSettings::setExactCuts)
        }
        tile {
            SettingRow(R.drawable.ic_label, "Part names", "${numbering.label} · " + PartNames.name("Hike to the lake", 1, 4, numbering, separator),
                onClick = { namesDialog = true }, chevron = true)
        }
    }

    Spacer(Modifier.height(14.dp))
    // "Share all and delete" on the Done screen: how long shared parts stay. NEW until it's first used.
    SettingsGroup("After sharing") {
        tile(highlight = !deleteTried) {
            Column {
                SettingRow(R.drawable.ic_auto_delete, "Delete shared parts after", "With \"Share all and delete\" on the Done screen", new = !deleteTried)
                ConnectedButtonGroup(DeleteAfter.entries.map { it.label }, deleteAfter.ordinal, { VideoSettings.setDeleteAfter(DeleteAfter.entries[it]) },
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), height = 44.dp)
            }
        }
    }
    Text(
        "Parts you keep are never deleted. Deleting needs no extra permission, because Toolkit made the files.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    )

    if (folderDialog) SaveFolderDialog { folderDialog = false }
    if (namesDialog) PartNamesDialog { namesDialog = false }
}

/**
 * "Save parts to" (mockup screen 9): Movies › VideoSplits, Movies, or another folder through Android's folder picker.
 * Picking a folder takes a persistable read/write permission on it, so Toolkit can keep saving there after a restart.
 */
@Composable
fun SaveFolderDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current by VideoSettings.folder.collectAsStateWithLifecycle()
    val tree by VideoSettings.customFolder.collectAsStateWithLifecycle()
    var choice by remember { mutableStateOf(current) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { picked: Uri? ->
        if (picked != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            VideoSettings.setFolder(SaveFolder.CUSTOM, picked)
            onDismiss()
        }
    }
    WideAlertDialog(
        onDismiss = onDismiss,
        title = "Save parts to",
        text = {
            Column {
                Text("Pick where new parts are saved. Parts you already saved stay where they are.", modifier = Modifier.padding(bottom = 12.dp))
                val options = listOf(
                    SaveFolder.VIDEO_SPLITS to "Recommended · no permission needed",
                    SaveFolder.MOVIES to "Straight into your Movies folder",
                    SaveFolder.CUSTOM to (if (tree != null) "Now: ${Output.treeLabel(tree!!)} · tap Done to pick again" else "Opens Android's folder picker"),
                )
                options.forEach { (f, sub) -> RadioRow(if (f == SaveFolder.CUSTOM) "Another folder…" else f.label, sub, choice == f) { choice = f } }
            }
        },
        confirm = {
            TextButton(onClick = tapped {
                if (choice == SaveFolder.CUSTOM) picker.launch(tree)
                else { VideoSettings.setFolder(choice); onDismiss() }
            }) { Text("Done") }
        },
        dismiss = { TextButton(onClick = tapped(onClick = onDismiss)) { Text("Cancel") } },
    )
}

/** "Part names" (mockup screen 10, with the user's changes): numbering -1 / -01 / -001, the separator, a preview. */
@Composable
private fun PartNamesDialog(onDismiss: () -> Unit) {
    var numbering by remember { mutableStateOf(VideoSettings.numbering.value) }
    var separator by remember { mutableStateOf(VideoSettings.separator.value) }
    WideAlertDialog(
        onDismiss = onDismiss,
        title = "Part names",
        text = {
            Column {
                Text("Numbering", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Numbering.entries.forEach { n ->
                    val sample = { k: Int -> PartNames.name("Hike to the lake", k, 12, n, separator) }
                    RadioRow(n.label, "${sample(1)} … ${sample(12).substringAfterLast(separator.text)}", numbering == n) { numbering = n }
                }
                Text("More than 99 parts? -01 grows to -001 by itself.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                Text("Between the name and the number", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
                ConnectedButtonGroup(Separator.entries.map { it.label }, separator.ordinal, { separator = Separator.entries[it] }, height = 44.dp)
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("Preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(PartNames.name("Hike to the lake", 1, 4, numbering, separator), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
        confirm = {
            TextButton(onClick = tapped(Haptic.CONFIRM) { VideoSettings.setNumbering(numbering); VideoSettings.setSeparator(separator); onDismiss() }) { Text("Done") }
        },
        dismiss = { TextButton(onClick = tapped(onClick = onDismiss)) { Text("Cancel") } },
    )
}

@Composable
private fun RadioRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, onClick = tapped(Haptic.SELECT, onClick), role = Role.RadioButton).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
