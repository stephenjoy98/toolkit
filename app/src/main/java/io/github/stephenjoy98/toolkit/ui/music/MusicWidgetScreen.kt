package io.github.stephenjoy98.toolkit.ui.music

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.FrameLayout
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.music.*
import io.github.stephenjoy98.toolkit.ui.MaterialIcon
import io.github.stephenjoy98.toolkit.ui.SettingsPage
import kotlinx.coroutines.delay

/**
 * The Music widget tool (mockup "music_widget_mock", screen 3, approved 2026-12-26): asks for notification access once,
 * shows the widget live at 4×1 and 4×2 (the real RemoteViews, so what you see is what the home screen gets), offers
 * "Add to home screen", and holds the widget's settings.
 */
@Composable
fun MusicWidgetScreen(onBack: () -> Unit) = SettingsPage("YouTube Music widget", onBack) {
    val context = LocalContext.current
    val now by MusicSession.nowPlaying.collectAsStateWithLifecycle()
    val connected by MusicSession.connected.collectAsStateWithLifecycle()
    val player by MusicSettings.player.collectAsStateWithLifecycle()
    val artColours by MusicSettings.artColours.collectAsStateWithLifecycle()
    val likes by MusicSettings.likes.collectAsStateWithLifecycle()
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    val dynamic by Prefs.dynamicColor.collectAsStateWithLifecycle()

    // Access can change in Android's settings while we're away, so check again on every return.
    var access by remember { mutableStateOf(MusicSession.hasAccess(context)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) access = MusicSession.hasAccess(context) }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // The preview's bar moves every 5 s (its time is a Chronometer, so it counts every second by itself). Not every
    // second like the widget: a page that changes that often never goes idle for accessibility services.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(now?.playing) { while (now?.playing == true) { delay(PREVIEW_TICK_MS); tick++ } }

    if (!access) {
        Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(20.dp)) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(56.dp)) {
                    Box(contentAlignment = androidx.compose.ui.Alignment.Center) { MaterialIcon(R.drawable.ic_notifications_active, null) }
                }
                Text("Let Toolkit see what's playing", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
                Text(
                    "Android shows music controls only to apps with notification access. Toolkit uses it to read the song, " +
                        "picture and position from ${MusicWidget.playerName(context)}, and to send play, pause and skip. It reads no " +
                        "other notifications and nothing leaves the phone.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        Button(
            onClick = tapped {
                // Android 11+ can open Toolkit's own switch directly; older Android opens the list of apps.
                val intent = if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, MusicListener::class.java).flattenToString())
                else Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                runCatching { context.startActivity(intent) }.onFailure { context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
        ) {
            MaterialIcon(R.drawable.ic_open_in_new, null); Spacer(Modifier.width(10.dp)); Text("Allow notification access", style = MaterialTheme.typography.titleMedium)
        }
    }

    // Live preview: the widget's own RemoteViews at two sizes.
    Text("Preview", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 28.dp, top = 8.dp, bottom = 8.dp))
    key(now, connected, access, artColours, likes, theme, dynamic, player, tick) {
        val frame = remember { MusicWidget.Companion.Frame.now(context) }
        WidgetPreview(MusicWidget.render(context, WidgetSize.ROW_L, frame), 96, "Widget preview, 4 by 1")
        Spacer(Modifier.height(12.dp))
        WidgetPreview(MusicWidget.render(context, WidgetSize.TALL_L, frame), 210, "Widget preview, 4 by 2")
    }
    val manager = remember { AppWidgetManager.getInstance(context) }
    if (Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported) {
        FilledTonalButton(
            onClick = tapped(Haptic.CONFIRM) { manager.requestPinAppWidget(ComponentName(context, MusicWidget::class.java), null, null) },
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
        ) { MaterialIcon(R.drawable.ic_add_to_home_screen, null); Spacer(Modifier.width(10.dp)); Text("Add to home screen") }
    }
    Text("Or hold an empty spot on your home screen, tap Widgets and find Toolkit. Drag its edges to resize: it changes layout from 2×1 to 5×2.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 28.dp))
    Spacer(Modifier.height(20.dp))

    SettingsGroup("Widget") {
        tile {
            Column {
                SettingRow(R.drawable.ic_music_note, "Player", if (player.isEmpty()) "Whichever app is playing" else MusicWidget.playerName(context))
                ConnectedButtonGroup(listOf("YouTube Music", "Any app"), if (player.isEmpty()) 1 else 0,
                    { MusicSettings.setPlayer(context, if (it == 0) MusicSettings.YOUTUBE_MUSIC else "") },
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), height = 44.dp)
            }
        }
        tile {
            SettingRow(R.drawable.ic_palette, "Colours from the album art",
                if (artColours) "While a song plays. Nothing playing: Toolkit's theme" else "Off: always Toolkit's theme",
                checked = artColours, onChecked = { MusicSettings.setArtColours(context, it) })
        }
        tile {
            SettingRow(R.drawable.ic_thumb_up, "Like and repeat", "On 4×2 and bigger, if the player offers them",
                checked = likes, onChecked = { MusicSettings.setLikes(context, it) })
        }
    }
    Text(
        "The widget follows Toolkit's Theme and \"Colours from wallpaper\" when nothing is playing. Its progress bar moves every second while the screen is on.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp),
    )
}

/** How often the page's preview redraws its bar while a song plays. */
private const val PREVIEW_TICK_MS = 5_000L

/** The width (dp) a [WidgetPreview] really gets: the screen minus its margins and [extraMarginDp], so the widget draws the layout that fits. */
@Composable
fun previewWidthDp(extraMarginDp: Int = 0): Float = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 32 - extraMarginDp).toFloat()

/** Shows [views] the way a launcher would, inside a 16 dp margin, [heightDp] tall. Also used by the Widgets pages. */

@Composable
fun WidgetPreview(views: android.widget.RemoteViews, heightDp: Int, label: String) {
    AndroidView(
        factory = { ctx -> FrameLayout(ctx).apply { contentDescription = label } },
        // Same layout as last time: update the views in place (no new views, so no flicker or focus jumps).
        update = { frame ->
            val shown = frame.getChildAt(0)
            if (shown != null && shown.getTag(R.id.m_root) == views.layoutId) views.reapply(frame.context, shown)
            else { frame.removeAllViews(); frame.addView(views.apply(frame.context, frame).also { it.setTag(R.id.m_root, views.layoutId) }) }
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(heightDp.dp).clip(RoundedCornerShape(28.dp)),
    )
}
