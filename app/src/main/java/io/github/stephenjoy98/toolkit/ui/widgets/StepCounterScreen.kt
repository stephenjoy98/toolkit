package io.github.stephenjoy98.toolkit.ui.widgets

import io.github.stephenjoy98.common.ui.AppSheet
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.ui.AppTextField
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.settings.rememberResumeTick
import io.github.stephenjoy98.common.settings.tileSubtitleColor
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.steps.HealthData
import io.github.stephenjoy98.toolkit.steps.StepMetric
import io.github.stephenjoy98.toolkit.steps.StepSettings
import io.github.stephenjoy98.toolkit.steps.StepWidget
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.toolkit.ui.SettingsPage
import io.github.stephenjoy98.toolkit.ui.music.WidgetPreview
import io.github.stephenjoy98.toolkit.ui.music.previewWidthDp
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * The step counter's setup page (mockups `steps_mix_mock.png` + `steps_mix_mock2.png`, approved 2026-12-27): asks
 * Health Connect for the shown metrics, previews the widget at 2×2, 4×2 and 4×1 (real RemoteViews; example numbers
 * until reading is allowed), "Add to home screen", and the list of metrics: tap to show or hide (up to three, numbered
 * in order), tap a colour dot for that metric's colour and daily goal.
 *
 * Drag to reorder (drawn in the first mockup) isn't built: the order is the order you turn them on, which the numbers
 * show. Every visit reads Health Connect again and redraws placed widgets.
 */
@Composable
fun StepCounterScreen(onBack: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    SettingsPage("Step counter", onBack, snackbar) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val haptic = rememberHaptic()
        val shown by StepSettings.shown.collectAsStateWithLifecycle()
        val colours by StepSettings.colours.collectAsStateWithLifecycle()
        val goals by StepSettings.goals.collectAsStateWithLifecycle()
        val today by HealthData.today.collectAsStateWithLifecycle()
        val granted by HealthData.granted.collectAsStateWithLifecycle()
        val theme by Prefs.theme.collectAsStateWithLifecycle()
        val resumes = rememberResumeTick()
        val availability = remember(resumes) { HealthData.availability(context) }
        var wanted by remember { mutableStateOf<Set<String>>(emptySet()) }
        var backgroundOffered by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf<StepMetric?>(null) }

        LaunchedEffect(Unit) { StepSettings.markTried() }
        // Back from Health Connect or Android's settings: see what's allowed now and read again.
        LaunchedEffect(resumes, shown) {
            if (availability != HealthData.Availability.AVAILABLE) return@LaunchedEffect
            wanted = HealthData.wanted(context, shown)
            backgroundOffered = HealthData.backgroundOffered(context)
            HealthData.refresh(context)
            StepWidget.updateAll(context)
        }
        val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract(HealthData.PROVIDER)) { got ->
            haptic(if (shown.all { HealthData.permission(it) in got }) Haptic.CONFIRM else Haptic.REJECT)
            scope.launch { HealthData.refresh(context); StepWidget.updateAll(context) }
        }
        val allowed = availability == HealthData.Availability.AVAILABLE && shown.all { HealthData.permission(it) in granted }

        when {
            availability == HealthData.Availability.UNSUPPORTED -> InfoCard(
                "Health Connect isn't on this phone",
                "The step counter reads from Android's Health Connect, which needs Android 9 or newer with the Health Connect app. " +
                    "The previews show example numbers.",
            )
            availability == HealthData.Availability.NEEDS_INSTALL -> {
                InfoCard("Get Health Connect first", "Your phone, watch and fitness apps put their steps there; Toolkit reads them from it.")
                BigButton(R.drawable.ic_open_in_new, "Get Health Connect") {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${HealthData.PROVIDER}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${HealthData.PROVIDER}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            !allowed -> {
                InfoCard(
                    "Let Toolkit read your activity",
                    "Steps, distance and the rest come from Health Connect, where your phone, watch and fitness apps put them. " +
                        "Toolkit only reads what the widget shows; it never writes there and nothing leaves the phone.",
                )
                BigButton(R.drawable.ic_health_and_safety, "Allow in Health Connect") {
                    scope.launch { ask.launch(HealthData.wanted(context, shown)) }
                }
            }
        }

        // Previews: the widget's own RemoteViews at three sizes.
        Text("Preview" + if (!allowed) " · example numbers" else "", style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 28.dp, top = 8.dp, bottom = 8.dp))
        key(shown, colours, goals, today, granted, theme) {
            val frame = remember { StepWidget.Companion.Frame.now(context, sample = !allowed) }
            val width = previewWidthDp()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SquarePreview(StepWidget.render(context, 170f, 170f, frame), Modifier.size(150.dp))
                Column(Modifier.weight(1f).height(150.dp), verticalArrangement = Arrangement.Center) {
                    Text("2×2", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (shown.size == 1) "One ring with its name along the top" else "A ring each for the first two, outer is first",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            WidgetPreview(StepWidget.render(context, width, 180f, frame), 170, "Step counter widget preview, 4 by 2")
            Spacer(Modifier.height(12.dp))
            WidgetPreview(StepWidget.render(context, width, 76f, frame), 84, "Step counter widget preview, 4 by 1")
        }
        val manager = remember { AppWidgetManager.getInstance(context) }
        if (Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported) {
            FilledTonalButton(
                onClick = tapped(Haptic.CONFIRM) { manager.requestPinAppWidget(ComponentName(context, StepWidget::class.java), null, null) },
                modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
            ) { MaterialIcon(R.drawable.ic_add_to_home_screen, null); Spacer(Modifier.width(10.dp)); Text("Add to home screen") }
        }

        SettingsGroup("Shown on the widget · ${shown.size} of ${StepSettings.MAX_SHOWN}") {
            StepMetric.entries.forEach { m ->
                tile(highlight = false) {
                    MetricRow(m, order = shown.indexOf(m).takeIf { it >= 0 }?.plus(1), colour = colours[m] ?: m.defaultColour,
                        goal = goals[m] ?: m.defaultGoal,
                        onToggle = {
                            if (StepSettings.toggle(context, m)) haptic(if (m in StepSettings.shown.value) Haptic.ON else Haptic.OFF)
                            else {
                                haptic(Haptic.REJECT)
                                scope.launch { snackbar.showSnackbar(if (m in shown) "The widget needs at least one" else "Up to ${StepSettings.MAX_SHOWN} at a time: hide one first") }
                            }
                        },
                        onColour = { editing = m })
                }
            }
        }
        Text(
            "Tap to show or hide; the numbers are the order (the round widget's outer ring is 1). Tap a colour to change it and the daily goal.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp),
        )
        val background = HealthData.BACKGROUND in granted
        Text(
            when {
                !allowed -> "Past a goal the ring keeps going as a lighter second lap."
                background -> "The widget reads Health Connect every 15 minutes and whenever you open Toolkit. Past a goal the ring keeps going as a lighter second lap."
                backgroundOffered -> "The widget updates when you open Toolkit or tap it. Allow \"Access data in the background\" in Health Connect for updates every 15 minutes."
                else -> "The widget updates when you open Toolkit or tap it: this phone's Health Connect doesn't let apps read in the background."
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 28.dp),
        )
        if (allowed && backgroundOffered && !background) {
            TextButton(onClick = tapped { scope.launch { ask.launch(wanted) } }, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("Allow background updates")
            }
        }

        editing?.let { m -> MetricSheet(m, onDismiss = { editing = null }) }
    }
}

/** One metric: order number (or an empty circle), its icon in its colour, name and goal, and its colour dot. */
@Composable
private fun MetricRow(m: StepMetric, order: Int?, colour: Int, goal: Double, onToggle: () -> Unit, onColour: () -> Unit) {
    val c = Color(colour)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape)
                .then(if (order != null) Modifier.background(MaterialTheme.colorScheme.onSurface) else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)),
            contentAlignment = Alignment.Center,
        ) { if (order != null) Text("$order", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.surface, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(14.dp))
        MaterialIcon(m.icon, null, Modifier.size(26.dp), tint = if (order != null) c else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(m.label, style = MaterialTheme.typography.titleMedium)
            Text("Goal ${m.format(goal)} ${m.unit()}", style = MaterialTheme.typography.bodyMedium, color = tileSubtitleColor())
        }
        IconButton(onClick = tapped(onClick = onColour)) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(c))
        }
    }
}

/** A metric's colour and daily goal, in a sheet: 12 colours, a goal box, Reset and Done. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetricSheet(m: StepMetric, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    var colour by remember { mutableIntStateOf(StepSettings.colour(m)) }
    val start = m.goalToInput(StepSettings.goal(m))
    var goalText by remember { mutableStateOf(if (start % 1.0 == 0.0) start.toLong().toString() else String.format(Locale.getDefault(), "%.1f", start)) }
    fun save() {
        StepSettings.setColour(context, m, colour.takeIf { it != m.defaultColour })
        goalText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { typed ->
            val g = m.goalFromInput(typed)
            StepSettings.setGoal(context, m, g.takeIf { kotlin.math.abs(it - m.defaultGoal) > 1e-6 })
        }
        haptic(Haptic.CONFIRM)
        onDismiss()
    }
    AppSheet(onDismissRequest = { save() }) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaterialIcon(m.icon, null, Modifier.size(28.dp), tint = Color(colour))
                Spacer(Modifier.width(12.dp))
                Text(m.label, style = MaterialTheme.typography.headlineSmall)
            }
            AppTextField(
                value = goalText, onValueChange = { goalText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(7) },
                label = "Daily goal", suffix = m.unit(),
                keyboardOptions = KeyboardOptions(keyboardType = if (m == StepMetric.DISTANCE) KeyboardType.Decimal else KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            )
            Text("Colour", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 20.dp, bottom = 12.dp))
            StepMetric.PALETTE.chunked(6).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { option ->
                        val picked = option == colour
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(Color(option))
                                .then(if (picked) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable(onClick = tapped(Haptic.SELECT) { colour = option }),
                            contentAlignment = Alignment.Center,
                        ) { if (picked) MaterialIcon(R.drawable.ic_check, "Picked", Modifier.size(24.dp), tint = Color(0xFF1C1C1E)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = tapped {
                    colour = m.defaultColour
                    val d = m.goalToInput(m.defaultGoal)
                    goalText = if (d % 1.0 == 0.0) d.toLong().toString() else String.format(Locale.getDefault(), "%.1f", d)
                }) { Text("Reset to default") }
                Spacer(Modifier.weight(1f))
                Button(onClick = { save() }) { Text("Done") }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(20.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(56.dp)) {
                Box(contentAlignment = Alignment.Center) { MaterialIcon(R.drawable.ic_directions_walk, null) }
            }
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun BigButton(icon: Int, label: String, onClick: () -> Unit) {
    Button(onClick = tapped(onClick = onClick), modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp)) {
        MaterialIcon(icon, null); Spacer(Modifier.width(10.dp)); Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

/** A square RemoteViews preview (the round widget). */
@Composable
private fun SquarePreview(views: RemoteViews, modifier: Modifier) {
    AndroidView(
        factory = { ctx -> FrameLayout(ctx).apply { contentDescription = "Step counter widget preview, 2 by 2" } },
        update = { frame -> frame.removeAllViews(); frame.addView(views.apply(frame.context, frame)) },
        modifier = modifier,
    )
}
