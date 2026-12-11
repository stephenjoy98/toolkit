/*
 * Shared by every app built by @stephenjoy98 (copy this file and AppCatalog.kt, change the package line and the
 * R import). Shown at the bottom of the About page: "My apps" (installed, tap to open, long-press for details)
 * and "More apps by @stephenjoy98" (not installed, tap for details, GitHub releases and Install).
 */
package io.github.stephenjoy98.toolkit.apps

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.toolkit.R
import kotlinx.coroutines.launch

/** "My apps" and "More apps by @stephenjoy98", leaving out this app itself. Shows nothing until the list loads. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val all by AppCatalog.apps.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { AppCatalog.refresh(context) }
    // Re-check what's installed whenever the page comes back (after installing or removing an app).
    var resumed by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumed++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val others = all.orEmpty().filter { it.packageName != context.packageName }
    val installed = remember(others, resumed) { others.filter { AppCatalog.installedVersion(context, it) != null } }
    val notInstalled = others - installed.toSet()
    var details by remember { mutableStateOf<CatalogApp?>(null) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (installed.isNotEmpty()) {
            AppsCard("My apps", "Installed · tap to open, hold for details") {
                installed.forEach { app ->
                    AppTile(app, onClick = { if (!AppCatalog.open(context, app)) details = app }, onLongClick = { details = app })
                }
            }
        }
        if (notInstalled.isNotEmpty()) {
            AppsCard("More apps by @stephenjoy98", "Not installed · tap for details") {
                notInstalled.forEach { app -> AppTile(app, onClick = { details = app }, onLongClick = { details = app }) }
            }
        }
    }
    details?.let { app ->
        val version = remember(app, resumed) { AppCatalog.installedVersion(context, app) }
        AppDetailsSheet(app, version) { details = null }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppsCard(title: String, subtitle: String, tiles: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { tiles() }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(app: CatalogApp, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app, 56.dp)
        Text(
            app.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun AppIcon(app: CatalogApp, size: Dp) {
    val context = LocalContext.current
    val icon by produceState<Bitmap?>(null, app.iconUrl) { value = AppCatalog.icon(context, app) }
    val shape = RoundedCornerShape(size * 0.28f)
    val bmp = icon
    if (bmp != null) {
        Image(bmp.asImageBitmap(), app.name, Modifier.size(size).clip(shape))
    } else {
        Box(Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
    }
}

/** What the app does, its GitHub releases, and Install (or Open / Update when it's installed). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppDetailsSheet(app: CatalogApp, installedVersion: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installs by AppCatalog.install.collectAsStateWithLifecycle()
    val state = installs[app.id] ?: AppCatalog.Install.Idle
    val latest by produceState<AppCatalog.Latest?>(null, app.id) { value = AppCatalog.latest(app) }
    val newer = installedVersion != null && latest?.version?.let { AppCatalog.isNewer(it, installedVersion) } == true
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app, 64.dp)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(app.name, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        (if (installedVersion != null) "Installed · $installedVersion" else "Not installed") +
                            (latest?.version?.let { " · latest $it" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(app.description.ifEmpty { app.summary }, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 16.dp))
            when (state) {
                is AppCatalog.Install.Downloading -> LinearProgressIndicator(
                    progress = { state.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
                is AppCatalog.Install.Waiting -> Text(
                    "Confirm the install on Android's screen", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp),
                )
                is AppCatalog.Install.Failed -> Text(
                    state.message, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 16.dp),
                )
                AppCatalog.Install.Idle -> Unit
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.releasesUrl))) } },
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_open_in_new), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("GitHub releases")
                }
                val busy = state is AppCatalog.Install.Downloading
                Button(
                    onClick = {
                        if (installedVersion != null && !newer) AppCatalog.open(context, app)
                        else scope.launch { AppCatalog.installLatest(context, app) }
                    },
                    enabled = !busy && (installedVersion != null || latest?.apkUrl != null),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    val opening = installedVersion != null && !newer
                    Icon(painterResource(if (opening) R.drawable.ic_open_in_new else R.drawable.ic_download), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (opening) "Open" else if (newer) "Update" else "Install")
                }
            }
        }
    }
}
