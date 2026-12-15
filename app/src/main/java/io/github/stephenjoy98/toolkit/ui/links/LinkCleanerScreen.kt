package io.github.stephenjoy98.toolkit.ui.links

import io.github.stephenjoy98.common.haptics.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.links.ClipboardCleaner
import io.github.stephenjoy98.toolkit.links.CopyWatcherService
import io.github.stephenjoy98.toolkit.links.HistoryEntry
import io.github.stephenjoy98.toolkit.links.LinkSettings
import io.github.stephenjoy98.toolkit.links.LinkStore
import io.github.stephenjoy98.toolkit.links.RulesStore
import io.github.stephenjoy98.toolkit.links.UrlParts
import io.github.stephenjoy98.toolkit.ui.MaterialIcon
import io.github.stephenjoy98.toolkit.ui.Page
import io.github.stephenjoy98.toolkit.ui.PageScaffold
import io.github.stephenjoy98.toolkit.ui.TipIconButton
import io.github.stephenjoy98.toolkit.ui.WideAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Red for removed parts of a link: readable on both themes, not Material-themed (like map/chart colours). */
private val REMOVED = Color(0xFFF28B82)

/**
 * The Link cleaner page (mockup 7): the "Clean as you copy" switch, the last link cleaned with what was removed,
 * a field to test any link, recent links, and the way into the recap.
 */
@Composable
fun LinkCleanerScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val paused by LinkSettings.watchPaused.collectAsStateWithLifecycle()
    val changes by LinkStore.changes.collectAsStateWithLifecycle()
    // Whether the accessibility service is on can only change in Android's settings, so check on every return.
    var serviceOn by remember { mutableStateOf(CopyWatcherService.isEnabled(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { serviceOn = CopyWatcherService.isEnabled(context) }
    var setup by remember { mutableStateOf(false) }

    val recent by produceState(emptyList<HistoryEntry>(), changes) { value = withContext(Dispatchers.IO) { LinkStore.recent(6) } }
    val total by produceState(0, changes) { value = withContext(Dispatchers.IO) { LinkStore.totalLinks() } }

    PageScaffold(
        "Link cleaner", onBack,
        actions = {
            TipIconButton(R.drawable.ic_insights, "Your recap", { open(Page.Recap) })
            TipIconButton(R.drawable.ic_settings, "Link cleaner settings", { open(Page.LinkSettings) })
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val on = serviceOn && !paused
            // The whole row toggles, like a Material switch list item; the Switch itself just mirrors it.
            val toggle: (Boolean) -> Unit = { want ->
                when {
                    !want -> LinkSettings.setWatchPaused(true)
                    serviceOn -> LinkSettings.setWatchPaused(false)
                    else -> setup = true
                }
            }
            RecapCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(
                    Modifier.toggleable(value = on, role = Role.Switch, onValueChange = switched(toggle)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) { MaterialIcon(R.drawable.ic_cleaning_services, null) }
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text("Clean as you copy", style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                on -> "On · ${bigNumber(total.toLong())} ${if (total == 1) "link" else "links"} cleaned"
                                serviceOn -> "Paused"
                                else -> "Off"
                            },
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = on, onCheckedChange = null)
                }
            }

            recent.firstOrNull()?.let { LastCopied(it) }

            TestField()

            if (recent.isNotEmpty()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = tapped { open(Page.LinkHistory) }) { Text("See all") }
                    }
                    recent.forEach { HistoryRow(it) }
                }
            }

            RecapCard(Modifier.clickable(onClick = tapped { open(Page.Recap) })) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MaterialIcon(R.drawable.ic_insights, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text("Your recap", style = MaterialTheme.typography.bodyLarge)
                        Text("Sites and trackers by week, month, quarter or year", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MaterialIcon(R.drawable.ic_chevron_right, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Text(
                "Also: the \"Clean link\" Quick Settings tile (edit your tiles to add it), \"Clean link\" in the menu when you " +
                    "select text, and in the Share menu.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }

    if (setup) {
        WideAlertDialog(
            onDismiss = { setup = false },
            title = "Turn on clean as you copy",
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Android only lets the app on screen read the clipboard. Toolkit's accessibility service notices when " +
                            "you copy a link and cleans it in the background, without leaving the app you're in, so the link you " +
                            "paste has no trackers.",
                    )
                    Text("It reads nothing else on screen, and links never leave your phone.")
                    Text("Next: Settings › Accessibility › Toolkit, then switch it on.", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Not keen? Use the Quick Settings tile or \"Clean link\" in the copy menu instead.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirm = {
                TextButton(onClick = tapped {
                    setup = false
                    LinkSettings.setWatchPaused(false)
                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                }) { Text("Open settings") }
            },
            dismiss = { TextButton(onClick = tapped { setup = false }) { Text("Not now") } },
        )
    }
}

/** "Last copied": the original with removed parts struck through in red, the cleaned link, and actions. */
@Composable
private fun LastCopied(entry: HistoryEntry) {
    val context = LocalContext.current
    val options by LinkSettings.options.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    Column {
        Text("Last cleaned", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp))
        RecapCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    listOfNotNull(appLabel(context, entry.source)?.let { "From $it" }, relativeTime(entry.time)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(markRemoved(entry), style = MaterialTheme.typography.bodyMedium)
                MaterialIcon(R.drawable.ic_arrow_downward, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                Text(entry.cleaned, style = MaterialTheme.typography.bodyMedium)
                AssistChip(
                    onClick = tapped {},
                    label = { Text(removedLabel(entry)) },
                    leadingIcon = { MaterialIcon(R.drawable.ic_shield, null, Modifier.size(18.dp), Color(0xFF81C784)) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = tapped(Haptic.CONFIRM) {
                        ClipboardCleaner.write(context, entry.original)
                        Toast.makeText(context, "Original link copied", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.weight(1f)) {
                        MaterialIcon(R.drawable.ic_content_copy, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Copy original", maxLines = 1)
                    }
                    OutlinedButton(onClick = tapped {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(entry.cleaned))) }
                    }, modifier = Modifier.weight(1f)) {
                        MaterialIcon(R.drawable.ic_open_in_new, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Open cleaned", maxLines = 1)
                    }
                }
                // The way out of "Remove every parameter" when it broke a link: keep that site's parameters from now
                // on and put the link back on the clipboard cleaned the gentler way.
                if (options.removeAll && entry.site.isNotEmpty() && entry.site !in options.keepParamsSites) {
                    TextButton(onClick = tapped {
                        LinkSettings.setKeepParamsSites(options.keepParamsSites + entry.site)
                        scope.launch {
                            val fixed = withContext(Dispatchers.Default) {
                                RulesStore.cleaner(context).cleanText(entry.original, LinkSettings.options.value).cleaned
                            }
                            ClipboardCleaner.write(context, fixed)
                            Toast.makeText(context, "Parameters kept on ${entry.site} · link copied", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        MaterialIcon(R.drawable.ic_rule, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Link broken? Keep parameters on ${entry.site}")
                    }
                }
            }
        }
    }
}

/** A field to try the cleaner on any link. Results are shown, not saved or counted. */
@Composable
private fun TestField() {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    val options by LinkSettings.options.collectAsStateWithLifecycle()
    val result by produceState<io.github.stephenjoy98.toolkit.links.TextCleanResult?>(null, text, options) {
        value = if (text.isBlank()) null else withContext(Dispatchers.Default) { RulesStore.cleaner(context).cleanText(text, options) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text("Paste or type a link to test") },
            leadingIcon = { MaterialIcon(R.drawable.ic_link, null) },
            trailingIcon = {
                if (text.isEmpty()) {
                    TipIconButton(R.drawable.ic_content_paste, "Paste", {
                        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                        text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    })
                } else {
                    TipIconButton(R.drawable.ic_close, "Clear", { text = "" })
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        result?.let { r ->
            RecapCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when {
                        r.links.isEmpty() -> Text("No link found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        !r.changed -> Text("Already clean", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> {
                            Text(r.cleaned, style = MaterialTheme.typography.bodyMedium)
                            val names = r.links.flatMap { it.removed }.map { it.name } + r.links.flatMap { it.unwrapped }.map { "redirect via $it" } +
                                r.links.flatMap { it.changes }
                            Text("Removed: " + names.joinToString(", ").ifEmpty { "nothing" }, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = tapped(Haptic.CONFIRM) {
                                ClipboardCleaner.write(context, r.cleaned)
                                Toast.makeText(context, "Cleaned link copied", Toast.LENGTH_SHORT).show()
                            }) { Text("Copy cleaned link") }
                        }
                    }
                }
            }
        }
    }
}

/** A history row: letter avatar for the site, cleaned link, what was removed, and the count. Tap copies it. */
@Composable
fun HistoryRow(entry: HistoryEntry, onDelete: (() -> Unit)? = null) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = tapped(Haptic.CONFIRM) {
            ClipboardCleaner.write(context, entry.cleaned)
            Toast.makeText(context, "Cleaned link copied", Toast.LENGTH_SHORT).show()
        }).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Text(entry.site.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(entry.cleaned.substringAfter("://"), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(removedLabel(entry), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val n = entry.removed.size
        if (n > 0) {
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text("−$n", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        if (onDelete != null) TipIconButton(R.drawable.ic_delete, "Delete from history", onDelete)
    }
}

private fun removedLabel(entry: HistoryEntry): String {
    val parts = mutableListOf<String>()
    if (entry.unwrapped.isNotEmpty()) parts += "Unwrapped from " + entry.unwrapped.joinToString(", ")
    if (entry.removed.isNotEmpty()) parts += "${entry.removed.size} removed: " + entry.removed.distinct().joinToString(", ")
    return parts.joinToString(" · ").ifEmpty { "Changed" }
}

/** The original link with removed parameters struck through in red; an unwrapped redirect is struck through whole. */
private fun markRemoved(entry: HistoryEntry): AnnotatedString = buildAnnotatedString {
    val struck = SpanStyle(color = REMOVED, textDecoration = TextDecoration.LineThrough)
    val parts = UrlParts.parse(entry.original)
    if (entry.unwrapped.isNotEmpty() || parts == null) {
        withStyle(struck) { append(entry.original) }
        return@buildAnnotatedString
    }
    val removed = entry.removed.map { it.lowercase() }.toSet()
    append("${parts.scheme}://${parts.authority}${parts.path}")
    fun section(sep: Char, params: List<UrlParts.Param>) {
        params.forEachIndexed { i, p ->
            val text = (if (i == 0) sep.toString() else "&") + p.toString()
            if (p.key.lowercase() in removed) withStyle(struck) { append(text) } else append(text)
        }
    }
    section('?', parts.query)
    parts.fragmentParams?.let { section('#', it) }
    parts.fragmentText?.let { append("#$it") }
}

private fun relativeTime(time: Long): String {
    val mins = (System.currentTimeMillis() - time) / 60_000
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "$mins min ago"
        mins < 24 * 60 -> "${mins / 60} h ago"
        else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(time))
    }
}

/** The app's name for a package ("com.android.chrome" -> "Chrome"), or null if unknown. */
private fun appLabel(context: android.content.Context, pkg: String?): String? = pkg?.let {
    runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(it, 0)).toString() }.getOrNull()
}
