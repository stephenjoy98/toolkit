package io.github.stephenjoy98.toolkit.ui

import io.github.stephenjoy98.common.haptics.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.toolkit.BuildConfig
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.data.ThemeMode
import io.github.stephenjoy98.common.settings.*
import io.github.stephenjoy98.common.theme.dynamicColorSupported

/**
 * App settings: look, the tools' own settings pages, updates and About. Each tool's detailed settings live on its
 * own page (e.g. Link cleaner settings) and get a row here under "Tools".
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    val dynamic by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val expressive by Prefs.expressive.collectAsStateWithLifecycle()

    PageScaffold("Settings", onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            SettingsGroup("Appearance") {
                tile {
                    Column {
                        SettingRow(R.drawable.ic_dark_mode, "Theme")
                        ThemeChoice(theme, Prefs::setTheme)
                    }
                }
                tile {
                    SettingRow(
                        R.drawable.ic_palette, "Colours from wallpaper",
                        if (dynamicColorSupported) "Match your phone's colours" else "Needs Android 12 or later",
                        checked = dynamic && dynamicColorSupported,
                        enabled = dynamicColorSupported,
                        onChecked = Prefs::setDynamicColor,
                    )
                }
                tile {
                    SettingRow(
                        R.drawable.ic_auto_awesome, "Material expressive", "Rounder shapes and springier motion",
                        checked = expressive, onChecked = Prefs::setExpressive,
                    )
                }
            }
            SettingsGroup("Feel") { vibrationTile() }
            SettingsGroup("Tools") {
                tile { SettingRow(R.drawable.ic_cleaning_services, "Link cleaner", "What gets removed, history and recap", onClick = { open(Page.LinkSettings) }) }
            }
            SettingsGroup("App") {
                tile { SettingRow(R.drawable.ic_system_update, "Updates", updateStatus(), dot = updateWaiting(), onClick = { open(Page.Updates) }) }
                tile { SettingRow(R.drawable.ic_info, "About Toolkit", "Version ${BuildConfig.VERSION_NAME}", onClick = { open(Page.About) }) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** A list of choices with radio buttons in a wide dialog; [onPick] is called with the tapped one. */
@Composable
fun <T> ChoiceDialog(title: String, options: List<T>, current: T, label: (T) -> String, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    WideAlertDialog(
        onDismiss = onDismiss,
        title = title,
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().selectable(option == current, onClick = tapped(Haptic.SELECT) { onPick(option) }, role = Role.RadioButton)
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == current, onClick = null)
                        Text(label(option), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirm = { TextButton(onClick = tapped(onClick = onDismiss)) { Text("Cancel") } },
    )
}

/**
 * Light · Dark · System segmented buttons, in the same order in every app (Gmail's and Android's order), indented
 * under the Theme row's title inside its tile.
 */
@Composable
fun ThemeChoice(theme: ThemeMode, onPick: (ThemeMode) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 16.dp)) {
        val modes = listOf(ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark", ThemeMode.SYSTEM to "System")
        modes.forEachIndexed { i, (mode, label) ->
            SegmentedButton(
                selected = theme == mode,
                onClick = tapped(Haptic.SELECT) { onPick(mode) },
                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
            ) { Text(label) }
        }
    }
}
