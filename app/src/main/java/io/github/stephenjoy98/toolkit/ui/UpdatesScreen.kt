package io.github.stephenjoy98.toolkit.ui

import io.github.stephenjoy98.common.haptics.DownloadHaptics
import io.github.stephenjoy98.common.ui.AppSheet
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.common.changelog.UpdateNotes
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.haptics.*
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.stephenjoy98.toolkit.BuildConfig
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.data.UpdateFrequency
import io.github.stephenjoy98.toolkit.update.Updater
import kotlinx.coroutines.launch
import io.github.stephenjoy98.common.settings.*

/** The update sheet is offered once per app session (MainActivity resets this after a while away). */
internal object UpdatePrompt {
    var offeredThisSession = false
}

/** The release an update state is about, if any. */
internal val Updater.State.release: Updater.Release?
    get() = when (this) {
        is Updater.State.Available -> release
        is Updater.State.Downloading -> release
        is Updater.State.Ready -> release
        is Updater.State.Installing -> release
        is Updater.State.Failed -> release
        else -> null
    }

/** Whether a newer version is waiting (for the red dot on Settings › Updates). */
@Composable
fun updateWaiting(): Boolean {
    val state by Updater.state.collectAsStateWithLifecycle()
    return state is Updater.State.Available || state is Updater.State.Ready
}

/** One line on the update's state, for Settings and the Updates page. */
@Composable
fun updateStatus(): String {
    val state by Updater.state.collectAsStateWithLifecycle()
    val checked by Updater.lastChecked.collectAsStateWithLifecycle()
    return when (val s = state) {
        Updater.State.Idle -> "Not checked yet"
        Updater.State.Checking -> "Checking…"
        Updater.State.UpToDate -> "Up to date" +
            (if (checked > 0) " · checked ${DateUtils.getRelativeTimeSpanString(checked, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)}" else "")
        is Updater.State.Available -> "Version ${s.release.label} is available"
        is Updater.State.Downloading -> "Downloading ${s.release.label}… ${(s.fraction * 100).toInt()}%"
        is Updater.State.Ready -> "Version ${s.release.label} is downloaded and ready to install"
        is Updater.State.Installing -> "Installing ${s.release.label}… the app will close and update"
        is Updater.State.Failed -> s.message
    }
}

/**
 * Settings › Updates: this version, whether a newer one is out on GitHub and a button to get it (with its notes
 * and download progress), which releases to follow, automatic updates and the install permission.
 */
@Composable
fun UpdatesScreen(onBack: () -> Unit) {
    val haptic = rememberHaptic()
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsStateWithLifecycle()
    val auto by Prefs.autoUpdate.collectAsStateWithLifecycle()
    val wifiOnly by Prefs.updateWifiOnly.collectAsStateWithLifecycle()
    val frequency by Prefs.updateFrequency.collectAsStateWithLifecycle()
    val status = updateStatus()
    // Re-read the install permission whenever the page comes back (after the system settings screen).
    var resumes by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { resumes++ } }
    val canInstall = remember(resumes) { context.packageManager.canRequestPackageInstalls() }
    LaunchedEffect(Unit) { if (Updater.state.value == Updater.State.Idle) Updater.check(context) }
    val release = state.release

    PageScaffold("Updates", onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Toolkit ${BuildConfig.VERSION_NAME}" + (if (BuildConfig.CHANNEL == "beta") " · beta ${BuildConfig.BUILD_NUMBER}" else ""),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state is Updater.State.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DownloadHaptics((state as? Updater.State.Downloading)?.fraction, state is Updater.State.Ready || state is Updater.State.Installing, state is Updater.State.Failed)
                    (state as? Updater.State.Downloading)?.let {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { it.fraction }, modifier = Modifier.fillMaxWidth())
                    }
                    if (release != null && release.notes.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text("What's new in ${release.label}", style = MaterialTheme.typography.titleSmall)
                        UpdateNotes(release.notes, Modifier.padding(top = 8.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (val s = state) {
                            is Updater.State.Available, is Updater.State.Failed -> if (release != null) {
                                Button(onClick = tapped { scope.launch { Updater.downloadAndInstall(context, release, whenAway = false) } }) {
                                    Text(if (s is Updater.State.Failed) "Try again" else "Download and install")
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            is Updater.State.Ready -> {
                                Button(onClick = tapped { scope.launch { Updater.install(context, s.release, s.file) } }) { Text("Install now") }
                                Spacer(Modifier.width(8.dp))
                            }
                            // Android's confirmation can be missed; installing again brings it back.
                            is Updater.State.Installing -> {
                                OutlinedButton(onClick = tapped { scope.launch { Updater.install(context, s.release, s.file) } }) { Text("Install again") }
                                Spacer(Modifier.width(8.dp))
                            }
                            else -> Unit
                        }
                        val busy = state is Updater.State.Checking || state is Updater.State.Downloading
                        OutlinedButton(enabled = !busy, onClick = tapped { scope.launch { Updater.check(context, manual = true) } }) { Text("Check now") }
                    }
                    if (release != null && release.pageUrl.isNotEmpty()) {
                        TextButton(onClick = tapped { uri.openUri(release.pageUrl) }) { Text("Release page on GitHub") }
                    }
                }
            }

            SettingsGroup("Which updates") {
                listOf(
                    Triple(UpdateFrequency.STABLE, "Stable", "Tried-out releases, including small fixes. Recommended."),
                    Triple(UpdateFrequency.STABLE_FEATURES, "Stable, new features only", "Only releases with new features (1.0 → 1.1); fixes come with the next one."),
                    Triple(UpdateFrequency.BETA, "Beta", "Every build as soon as it's made. Expect more updates and the odd rough edge."),
                ).forEach { (f, title, text) ->
                    tile {
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(selected = frequency == f, role = Role.RadioButton) {
                                    haptic(Haptic.SELECT)
                                    Prefs.setUpdateFrequency(f)
                                    scope.launch { Updater.check(context) }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            RadioButton(selected = frequency == f, onClick = null)
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.bodyLarge)
                                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            SettingsGroup("Downloads") {
                tile {
                    SettingRow(
                        R.drawable.ic_system_update, "Update automatically",
                        "Checks when the app opens and every 6 hours, downloads new versions and installs them once you've left " +
                            "the app. The first update asks you to confirm.",
                        checked = auto, onChecked = Prefs::setAutoUpdate,
                    )
                }
                tile {
                    SettingRow(R.drawable.ic_wifi, "Download on Wi-Fi only", "Updates are about 13 MB. On mobile data you'll get a notification instead.",
                        checked = wifiOnly, onChecked = Prefs::setUpdateWifiOnly, enabled = auto)
                }
            }
            if (!canInstall) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Allow installing updates", style = MaterialTheme.typography.bodyLarge)
                        Text("Android asks once before Toolkit installs its own updates", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = tapped {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                        }
                    }) { Text("Allow") }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Offers a newer version with its notes in a sheet that slides up on the home screen ([onHome]) once per app
 * session. Nothing is downloaded until you tap "Update now"; Later slides it away until the app is next opened.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(onHome: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf(false) }
    val offered = when (val s = state) {
        is Updater.State.Available -> s.release
        is Updater.State.Ready -> s.release
        else -> null
    }
    LaunchedEffect(offered, onHome) {
        if (offered != null && onHome && !UpdatePrompt.offeredThisSession) {
            UpdatePrompt.offeredThisSession = true
            open = true
        }
    }
    if (!open) return
    val release = state.release
    if (release == null) {
        SideEffect { open = false }
        return
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { open = false; updating = false } }
    AppSheet(
        onDismissRequest = { open = false; updating = false },
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaterialIcon(R.drawable.ic_system_update, null, Modifier.size(28.dp), MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("A new version is available", style = MaterialTheme.typography.titleLarge)
                    Text("Toolkit ${release.label} · you have ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            // Every step of the download, then READY or REJECT; outside the `when`, so its end is felt too.
            DownloadHaptics((state as? Updater.State.Downloading)?.fraction, state is Updater.State.Ready || state is Updater.State.Installing, state is Updater.State.Failed)
            when (val s = state) {
                is Updater.State.Downloading -> {
                    Text("Downloading… ${(s.fraction * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { s.fraction }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                }
                is Updater.State.Installing -> {
                    Text("Installing… the app will close and open as the new version.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
                is Updater.State.Failed -> {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                }
                else -> Unit
            }
            Text("What's new", style = MaterialTheme.typography.titleSmall)
            UpdateNotes(release.notes, Modifier.padding(top = 8.dp), maxHeight = 320.dp)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = tapped(onClick = close), modifier = Modifier.weight(1f).height(48.dp)) { Text(if (updating) "Hide" else "Later") }
                val busy = state is Updater.State.Downloading || state is Updater.State.Installing
                Button(
                    enabled = !busy,
                    onClick = tapped {
                        updating = true
                        scope.launch {
                            val ready = state as? Updater.State.Ready
                            if (ready != null) Updater.install(context, ready.release, ready.file)
                            else Updater.downloadAndInstall(context, release, whenAway = false)
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text(
                        when (state) {
                            is Updater.State.Failed -> "Try again"
                            is Updater.State.Ready -> "Install now"
                            else -> "Update now"
                        },
                    )
                }
            }
        }
    }
}
