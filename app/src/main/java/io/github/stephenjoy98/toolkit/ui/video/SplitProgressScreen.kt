package io.github.stephenjoy98.toolkit.ui.video

import io.github.stephenjoy98.common.localization.Dates
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.ProgressHaptics
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.ui.SwipeSnackbarHost
import io.github.stephenjoy98.common.ui.WavyCircularProgress
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.toolkit.video.*

/** Green for the "saved" tick on Done (the same green as the mockup; generated content colours aren't themed). */
private val DoneGreen = Color(0xFF81C784)

/**
 * Screens 6 and 7: saving the parts, then what was saved. While saving, the wavy ring shows the whole job to two
 * decimals and ticks at every 1% (light at first, firmer near the end, app-common's ProgressHaptics), and each part
 * that lands gives a firmer CONFIRM. Done plays DONE.
 *
 * Also shows a split that stopped (Stop, or an error) with the parts that made it.
 *
 * Afterwards "Share all and delete" ([ShareCleanup]) shares every part and deletes them after the time set in
 * Settings; while they wait, each row says when and a card offers "Keep them".
 */
@Composable
fun SplitProgress(state: SplitState, onAnother: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val job = when (state) {
        is SplitState.Running -> state.job
        is SplitState.Done -> state.job
        is SplitState.Ended -> state.job
        SplitState.Idle -> return
    }
    val saved = when (state) {
        is SplitState.Running -> state.saved
        is SplitState.Done -> state.saved
        is SplitState.Ended -> state.saved
        SplitState.Idle -> emptyList()
    }
    val folder = when (state) {
        is SplitState.Running -> state.folder
        is SplitState.Done -> state.folder
        is SplitState.Ended -> state.folder
        SplitState.Idle -> ""
    }
    val fraction = (state as? SplitState.Running)?.fraction

    // Share all and delete: which of these parts wait to be deleted, and when. The clock ticks so "in 4 min" moves.
    val pending by ShareCleanup.pending.collectAsStateWithLifecycle()
    val savedUris = saved.map { it.saved.uri }.toSet()
    val waiting = pending.filter { p -> p.uris.any { it in savedUris } }
    val waitingUris = waiting.flatMap { it.uris }.toSet()
    val deleteAt = waiting.maxOfOrNull { it.at }
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(15_000) } }
    val snackbar = remember { SnackbarHostState() }
    val just by ShareCleanup.justScheduled.collectAsStateWithLifecycle()
    LaunchedEffect(just) {
        val entry = just ?: return@LaunchedEffect
        if (entry.uris.none { it in savedUris }) return@LaunchedEffect
        ShareCleanup.justScheduled.value = null
        haptic(Haptic.CONFIRM)
        val n = entry.uris.size
        val result = snackbar.showSnackbar(
            "${if (n == 1) "1 part" else "$n parts"} will be deleted in ${inWords(entry.at - System.currentTimeMillis())}",
            actionLabel = "Keep", duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) { ShareCleanup.keep(context, entry.uris); haptic(Haptic.CONFIRM) }
    }

    // Haptics: 1% ticks while the ring fills, a firmer click per saved part, the milestone when all are done.
    ProgressHaptics(fraction, steps = 100)
    val savedCount = saved.size
    val lastCount = remember { intArrayOf(-1) }
    LaunchedEffect(savedCount, state is SplitState.Running) {
        if (lastCount[0] in 0 until savedCount && state is SplitState.Running) haptic(Haptic.CONFIRM)
        lastCount[0] = savedCount
    }
    val isDone = state is SplitState.Done
    LaunchedEffect(isDone) { if (isDone) haptic(Haptic.DONE) }
    val failed = state is SplitState.Ended && !state.stopped
    LaunchedEffect(failed) { if (failed) haptic(Haptic.REJECT) }

    // Thumbnails of each part, from the original at the part's middle.
    val thumbs by produceState(emptyList<Bitmap?>(), job) {
        value = VideoInfo.framesAt(context, job.uri, job.parts.map { (it.startMs + it.endMs) / 2 }, 96)
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 24.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    when (state) {
                        is SplitState.Running -> {
                            Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                                WavyCircularProgress(state.fraction, Modifier.fillMaxSize())
                                Text("%.2f%%".format(state.fraction * 100), style = MaterialTheme.typography.titleLarge)
                            }
                            Text("Saving part ${(state.current + 1).coerceAtMost(job.parts.size)} of ${job.parts.size}",
                                style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
                            Text(
                                listOfNotNull(state.etaMs?.let { "About ${eta(it)} left" }, "you can leave the app").joinToString(" · ").replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        is SplitState.Done -> {
                            Box(Modifier.size(72.dp).clip(CircleShape).background(DoneGreen), contentAlignment = Alignment.Center) {
                                MaterialIcon(R.drawable.ic_check, null, Modifier.size(40.dp), Color(0xFF102A12))
                            }
                            Text("${saved.size} parts saved", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
                            Text(
                                "$folder · ${VideoInfo.sizeLabel(saved.sumOf { it.saved.size })} · took ${eta(state.tookMs)}",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        is SplitState.Ended -> {
                            Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                                MaterialIcon(if (state.stopped) R.drawable.ic_stop else R.drawable.ic_error, null, Modifier.size(36.dp))
                            }
                            Text(
                                if (state.stopped) "Stopped · ${saved.size} of ${job.parts.size} parts saved" else "Couldn't finish · ${saved.size} of ${job.parts.size} parts saved",
                                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp),
                            )
                            state.message?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                        SplitState.Idle -> {}
                    }
                }
            }
            if (state is SplitState.Running) {
                Text("Saved to $folder", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp, start = 4.dp))
            } else Spacer(Modifier.height(24.dp))

            // Running: every part, saved or not; afterwards: the saved ones.
            val rows = if (state is SplitState.Running) job.parts else saved.map { it.part }
            rows.forEachIndexed { i, part ->
                val result = saved.firstOrNull { it.part.number == part.number }
                val busy = state is SplitState.Running && result == null && state.current == part.number - 1
                Surface(shape = groupShape(i, rows.size), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                    Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Thumb(thumbs.getOrNull(job.parts.indexOf(part)), Modifier.size(72.dp, 44.dp).alpha(if (result == null && !busy) 0.45f else 1f))
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(result?.saved?.name ?: job.nameOf(part), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (result == null && !busy) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            val dueAt = result?.saved?.uri?.takeIf { state !is SplitState.Running && it in waitingUris }
                                ?.let { u -> waiting.filter { u in it.uris }.maxOf { it.at } }
                            if (dueAt != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    MaterialIcon(R.drawable.ic_auto_delete, null, Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Deletes in ${inWords(dueAt - now)}", style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                                }
                            } else Text(
                                if (state is SplitState.Running) listOfNotNull(SplitPlan.clock(part.durationMs), result?.let { VideoInfo.sizeLabel(it.saved.size) }).joinToString(" · ")
                                else "${SplitPlan.clock(part.startMs)} – ${SplitPlan.clock(part.endMs)}" + (result?.let { " · " + VideoInfo.sizeLabel(it.saved.size) } ?: ""),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when {
                            result != null -> {
                                TipIconButton(R.drawable.ic_share, "Share ${result.saved.name}", { VideoActions.share(context, listOf(result.saved.uri)) })
                                TipIconButton(R.drawable.ic_play_circle, "Play ${result.saved.name}", { VideoActions.play(context, result.saved.uri) })
                            }
                            busy -> CircularProgressIndicator(Modifier.padding(end = 12.dp).size(22.dp), strokeWidth = 3.dp)
                            else -> Text("Waiting", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp).navigationBarsPadding()) {
            SwipeSnackbarHost(snackbar)
            if (state is SplitState.Running) {
                OutlinedButton(onClick = tapped(Haptic.WARNING) { SplitWorker.stop(context) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Stop", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                if (saved.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = tapped { VideoActions.share(context, saved.map { it.saved.uri }) }, modifier = Modifier.weight(1f).height(56.dp)) {
                            MaterialIcon(R.drawable.ic_share, null); Spacer(Modifier.width(10.dp)); Text("Share all", style = MaterialTheme.typography.titleMedium)
                        }
                        FilledTonalButton(
                            onClick = tapped { VideoActions.openFolder(context, job.folder, job.tree, if (job.folderPerVideo) PartNames.safe(job.videoName) else null, folder) },
                            modifier = Modifier.weight(1f).height(56.dp),
                        ) {
                            MaterialIcon(R.drawable.ic_folder_open, null); Spacer(Modifier.width(10.dp)); Text("Open folder", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    ShareAndDelete(deleteAt, now, onShare = { ShareCleanup.shareAndDelete(context, saved.map { it.saved.uri }) },
                        onKeep = { ShareCleanup.keep(context, waitingUris); haptic(Haptic.CONFIRM) })
                }
                Button(onClick = tapped(onClick = onAnother), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    MaterialIcon(R.drawable.ic_video_library, null); Spacer(Modifier.width(10.dp)); Text("Split another video", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/**
 * "Share all and delete" under Share all / Open folder: a tonal button that says how long parts stay, or, once they're
 * shared ([deleteAt] set), a card with when they go and "Keep them".
 */
@Composable
private fun ShareAndDelete(deleteAt: Long?, now: Long, onShare: () -> Unit, onKeep: () -> Unit) {
    val context = LocalContext.current
    val after by VideoSettings.deleteAfter.collectAsStateWithLifecycle()
    if (deleteAt == null) {
        FilledTonalButton(
            onClick = tapped(onClick = onShare),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            MaterialIcon(R.drawable.ic_auto_delete, null); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Share all and delete", style = MaterialTheme.typography.titleMedium)
                Text("Parts are deleted ${after.words} after sharing", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
            }
        }
    } else {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                MaterialIcon(R.drawable.ic_auto_delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Shared · deleting in ${inWords(deleteAt - now)}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(whenLabel(context, deleteAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = tapped(onClick = onKeep)) { Text("Keep them", style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** "5 min", "3 h", "1 day", "7 days": how long until a part is deleted, rounded the way people say it. */
internal fun inWords(ms: Long): String {
    val minutes = ((ms.coerceAtLeast(0) + 59_999) / 60_000).coerceAtLeast(1)
    if (minutes < 60) return "$minutes min"
    val hours = Math.round(minutes / 60.0)
    if (hours < 24) return "$hours h"
    val days = Math.round(hours / 24.0)
    return if (days == 1L) "1 day" else "$days days"
}

/** "Today at 9:41 AM", "Tomorrow at 9:41 AM" or "Mon, 2026-12-30 at 9:41 AM" (date in the chosen format), in the phone's 12/24-hour style. */
private fun whenLabel(context: android.content.Context, at: Long): String {
    val time = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(at))
    val day = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val today = java.time.LocalDate.now()
    val dayText = when (day) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> day.format(java.time.format.DateTimeFormatter.ofPattern("EEE")) + ", " + Dates.show(day)
    }
    return "$dayText at $time"
}

/** "20 s", "3 min", "1 h 5 min": a rough duration for time left and time taken. */
private fun eta(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(1)
    return when {
        s < 60 -> "$s s"
        s < 3600 -> "${(s + 30) / 60} min"
        else -> "${s / 3600} h ${s / 60 % 60} min"
    }
}
