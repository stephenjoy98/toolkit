package io.github.stephenjoy98.toolkit.ui

import io.github.stephenjoy98.toolkit.ui.picker.pickerSummary
import io.github.stephenjoy98.common.localization.LocalizationTiles
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.common.ui.WideAlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.ColumnScope
import io.github.stephenjoy98.common.ui.LocalDockInset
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

/** Settings: a short list of sections, each with a page of its own. app-common's [SettingsTree] decides their order. */
@Composable
fun SettingsScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resumes = io.github.stephenjoy98.common.settings.rememberResumeTick()
    val permissionsSummary = androidx.compose.runtime.remember(resumes) { ToolkitPermissions.summary(context) }
    val pickerOn by io.github.stephenjoy98.toolkit.picker.PickerSettings.enabled.collectAsStateWithLifecycle()
    val pickerTried by io.github.stephenjoy98.toolkit.picker.PickerSettings.tried.collectAsStateWithLifecycle()
    PageScaffold("Settings", onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SettingsTree(
                "Toolkit", BuildConfig.VERSION_NAME, updateStatus(), updateWaiting(),
                onLook = { open(Page.Look) }, onLocalization = { open(Page.Localization) }, onUpdates = { open(Page.Updates) }, onAbout = { open(Page.About) },
            ) {
                // Every tool with settings gets a row here, and its own page of sections (or of tiles, if there are few).
                group {
                    section(R.drawable.ic_cleaning_services, "Link cleaner", "What gets removed, history and recap") { open(Page.LinkSettings) }
                    section(R.drawable.ic_content_cut, "Video splitter", "Where parts go, exact cuts, part names") { open(Page.VideoSettings) }
                    // Not a tool on Home: Toolkit only serves other apps that ask for a picture (owner, 2026-12-31).
                    section(R.drawable.ic_crop_square, "Picture picker", pickerSummary(pickerOn), new = !pickerTried) { open(Page.Picker) }
                }
                // What Toolkit may do: app-common's Permissions page, filled by ToolkitPermissions. Read again on return.
                group { section(R.drawable.ic_lock, "Permissions", permissionsSummary) { open(Page.Permissions) } }
            }
            Spacer(Modifier.height(24.dp + LocalDockInset.current))
        }
    }
}

/** A page inside Settings: a title, a back arrow and tiles that scroll. */
@Composable
fun SettingsPage(title: String, onBack: () -> Unit, snackbar: SnackbarHostState? = null, content: @Composable ColumnScope.() -> Unit) =
    PageScaffold(title, onBack, snackbar) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp), content = content)
    }

/** Localization: app-common's page (the date format, and whether the owner's other apps share it), the same in every app. */
@Composable
fun LocalizationScreen(onBack: () -> Unit) = SettingsPage("Localization", onBack) {
    LocalizationTiles("Toolkit")
}

/** Look and feel: app-common's tiles, the same in every app. */
@Composable
fun LookScreen(onBack: () -> Unit) = SettingsPage("Look and feel", onBack) {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    val wallpaper by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val expressive by Prefs.expressive.collectAsStateWithLifecycle()
    SettingsGroup(null) {
        lookTiles(
            ThemeOption.valueOf(theme.name), { Prefs.setTheme(ThemeMode.valueOf(it.name)) },
            wallpaper, Prefs::setDynamicColor, expressive, Prefs::setExpressive,
        )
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
