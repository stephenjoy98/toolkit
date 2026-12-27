package io.github.stephenjoy98.toolkit.ui.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.NewBadge
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.music.MusicSession
import io.github.stephenjoy98.toolkit.music.MusicWidget
import io.github.stephenjoy98.toolkit.music.WidgetSize
import io.github.stephenjoy98.toolkit.steps.HealthData
import io.github.stephenjoy98.toolkit.steps.StepSettings
import io.github.stephenjoy98.toolkit.steps.StepWidget
import io.github.stephenjoy98.toolkit.ui.MaterialIcon
import io.github.stephenjoy98.toolkit.ui.Page
import io.github.stephenjoy98.toolkit.ui.SettingsPage
import io.github.stephenjoy98.toolkit.ui.music.WidgetPreview
import io.github.stephenjoy98.toolkit.ui.music.previewWidthDp

/**
 * The Widgets tool (owner, 2026-12-27: one "Widgets" tile in place of "Music widget"): a card per home-screen widget,
 * each with a live preview, opening that widget's page. To add a widget, add its card here and its [Page].
 */
@Composable
fun WidgetsScreen(onBack: () -> Unit, open: (Page) -> Unit) = SettingsPage("Widgets", onBack) {
    val context = LocalContext.current
    val now by MusicSession.nowPlaying.collectAsStateWithLifecycle()
    val shown by StepSettings.shown.collectAsStateWithLifecycle()
    val colours by StepSettings.colours.collectAsStateWithLifecycle()
    val goals by StepSettings.goals.collectAsStateWithLifecycle()
    val today by HealthData.today.collectAsStateWithLifecycle()
    val granted by HealthData.granted.collectAsStateWithLifecycle()
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    val stepsTried by StepSettings.tried.collectAsStateWithLifecycle()

    Text(
        "Hold an empty spot on your home screen, tap Widgets and find Toolkit, or set one up here.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
    WidgetCard("YouTube Music", "Player with art, progress, skip and repeat · 2×1 to 5×2", new = false, onClick = { open(Page.MusicWidget) }) {
        key(now, theme) { WidgetPreview(MusicWidget.render(context, WidgetSize.ROW_L, MusicWidget.Companion.Frame.now(context)), 96, "YouTube Music widget preview") }
    }
    Spacer(Modifier.height(12.dp))
    WidgetCard("Step counter", "Steps, distance, calories and more from Health Connect · 2×1 to 5×2", new = !stepsTried, onClick = { open(Page.StepCounter) }) {
        key(shown, colours, goals, today, granted, theme) {
            val frame = StepWidget.Companion.Frame.now(context, sample = !HealthData.allShownAllowed(shown))
            WidgetPreview(StepWidget.render(context, previewWidthDp(extraMarginDp = 32), 76f, frame), 96, "Step counter widget preview")
        }
    }
}

/** One widget: its preview on a card, then its name and a line about it. */
@Composable
private fun WidgetCard(title: String, subtitle: String, new: Boolean, onClick: () -> Unit, preview: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        // A new widget's card is a lighter grey than the others (owner, 2026-12-27: #3A3A3C on dark), not the
        // near-white primary container, whose light background made the grey description unreadable.
        color = if (!new) MaterialTheme.colorScheme.surfaceContainer
            else if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF3A3A3C) else MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(28.dp)).clickable(onClick = tapped(onClick = onClick)),
    ) {
        Column(Modifier.padding(vertical = 16.dp)) {
            preview()
            Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        if (new) { Spacer(Modifier.width(8.dp)); NewBadge() }
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                MaterialIcon(R.drawable.ic_chevron_right, null)
            }
        }
    }
}
