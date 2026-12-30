package io.github.stephenjoy98.toolkit.ui.links

import io.github.stephenjoy98.common.localization.Dates
import io.github.stephenjoy98.common.ui.fieldColor
import io.github.stephenjoy98.common.ui.AppTextField
import io.github.stephenjoy98.toolkit.ui.SettingsPage
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.ui.MaterialIcon
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.links.CommunityRecap
import io.github.stephenjoy98.toolkit.links.CommunityUploadWorker
import io.github.stephenjoy98.toolkit.links.KeepLinks
import io.github.stephenjoy98.toolkit.links.LinkSettings
import io.github.stephenjoy98.toolkit.links.LinkStore
import io.github.stephenjoy98.toolkit.links.RulesStore
import io.github.stephenjoy98.toolkit.links.RulesUpdateWorker
import io.github.stephenjoy98.toolkit.ui.ChoiceDialog
import io.github.stephenjoy98.common.ui.EmptyState
import io.github.stephenjoy98.toolkit.ui.Page
import io.github.stephenjoy98.common.ui.PageScaffold
import androidx.compose.foundation.layout.height
import io.github.stephenjoy98.common.ui.WideAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import io.github.stephenjoy98.common.settings.*

/**
 * Settings › Link cleaner, also behind the gear on the Link cleaner's page: its settings in five short pages (user,
 * 2026-12-23). Every switch in them maps to one key in [LinkSettings]; those in [LinkRemovedScreen] and
 * [LinkChangeScreen] end up in [io.github.stephenjoy98.toolkit.links.CleanOptions].
 */
@Composable
fun LinkSettingsScreen(onBack: () -> Unit, open: (Page) -> Unit) = SettingsPage("Link cleaner", onBack) {
    SettingsGroup(null) {
        // Marked new until "Remove every parameter", which is in there, has been turned on once.
        section(R.drawable.ic_shield, "What gets removed", "Trackers, affiliate tags, redirects", new = !LinkSettings.removeAllTried) { open(Page.LinkRemoved) }
        section(R.drawable.ic_link, "Change links", "FxBluesky, short YouTube, Amazon tag") { open(Page.LinkChange) }
        section(R.drawable.ic_rule, "Rules", "ClearURLs list, your own rules") { open(Page.LinkRules) }
    }
    Spacer(Modifier.height(14.dp))
    SettingsGroup(null) {
        section(R.drawable.ic_history, "History and recap", if (CommunityRecap.available) "What's kept, community recap, clear" else "What's kept, clear") { open(Page.LinkKept) }
        section(R.drawable.ic_content_paste, "When a link is cleaned", "Pop-up, clean when Toolkit opens") { open(Page.LinkAfter) }
    }
}

/** Link cleaner › What gets removed. */
@Composable
fun LinkRemovedScreen(onBack: () -> Unit) {
    val o by LinkSettings.options.collectAsStateWithLifecycle()
    val expand by LinkSettings.expandShort.collectAsStateWithLifecycle()
    SettingsPage("What gets removed", onBack) {
        SettingsGroup(null) {
            tile { SettingRow(R.drawable.ic_shield, "Trackers", "utm_…, fbclid, gclid, igsh, si, nbt…",
                checked = o.trackers, onChecked = { LinkSettings.setSwitch("trackers", it) }) }
            // Highlighted with a NEW badge until it has been turned on once (approved mockup, 2026-12-13).
            val newRemoveAll = !LinkSettings.removeAllTried
            tile(highlight = newRemoveAll) {
                SettingRow(R.drawable.ic_cleaning_services, "Remove every parameter",
                    "Like linkcleaner.app: catches trackers no list knows yet. Keeps only what a page needs (YouTube v=, " +
                        "search q=, product variants). If a site breaks, keep its parameters from the result.",
                    checked = o.removeAll, onChecked = { LinkSettings.setSwitch("remove_all", it) }, new = newRemoveAll)
            }
            tile { SettingRow(R.drawable.ic_block, "Affiliate and referral tags", "Amazon tag=, ref=, eBay campid…",
                checked = o.affiliate, onChecked = { LinkSettings.setSwitch("affiliate", it) }) }
            tile { SettingRow(R.drawable.ic_link_off, "Unwrap redirect links", "google.com/url, l.facebook.com…",
                checked = o.unwrapRedirects, onChecked = { LinkSettings.setSwitch("unwrap", it) }) }
            tile { SettingRow(R.drawable.ic_travel_explore, "Expand short links", "bit.ly, tinyurl… asks the short-link site, so it needs the internet",
                checked = expand, onChecked = LinkSettings::setExpandShort) }
        }
    }
}

/** Link cleaner › Change links. */
@Composable
fun LinkChangeScreen(onBack: () -> Unit) {
    val o by LinkSettings.options.collectAsStateWithLifecycle()
    var editTag by remember { mutableStateOf(false) }
    SettingsPage("Change links", onBack) {
        SettingsGroup(null) {
            tile { SettingRow(R.drawable.ic_alternate_email, "Bluesky → FxBluesky", "Rich previews in Discord, Slack, Telegram",
                checked = o.fxBluesky, onChecked = { LinkSettings.setSwitch("fx_bluesky", it) }) }
            tile { SettingRow(R.drawable.ic_tag, "X / Twitter → FxTwitter", "Rich previews via FxEmbed",
                checked = o.fxTwitter, onChecked = { LinkSettings.setSwitch("fx_twitter", it) }) }
            tile { SettingRow(R.drawable.ic_smart_display, "Shorten YouTube links", "youtube.com/watch?v=… → youtu.be/…",
                checked = o.shortenYouTube, onChecked = { LinkSettings.setSwitch("short_youtube", it) }) }
            tile { SettingRow(R.drawable.ic_smart_display, "YouTube Shorts → normal video", "Opens without the vertical player",
                checked = o.shortsToVideo, onChecked = { LinkSettings.setSwitch("shorts_video", it) }) }
            tile { SettingRow(R.drawable.ic_music_note, "YouTube Music → YouTube", "music.youtube.com → youtube.com",
                checked = o.musicToYouTube, onChecked = { LinkSettings.setSwitch("music_youtube", it) }) }
            tile { SettingRow(R.drawable.ic_translate, "Decode letters", "…/Wikip%C3%A9dia → …/Wikipédia",
                checked = o.decodeLetters, onChecked = { LinkSettings.setSwitch("decode", it) }) }
            tile { SettingRow(R.drawable.ic_shopping_cart, "Your Amazon tracking ID", o.amazonTag ?: "Not set · added to cleaned Amazon links",
                onClick = { editTag = true }) }
        }
    }

    if (editTag) {
        var text by remember { mutableStateOf(o.amazonTag.orEmpty()) }
        WideAlertDialog(
            onDismiss = { editTag = false },
            title = "Your Amazon tracking ID",
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Added as tag= to every cleaned Amazon link, replacing anyone else's. Leave empty to add nothing.")
                    AppTextField(text, { text = it.trim() }, hint = "yourtag-20", modifier = Modifier.fillMaxWidth())
                }
            },
            confirm = { TextButton(onClick = tapped { LinkSettings.setAmazonTag(text.ifEmpty { null }); editTag = false }) { Text("Save") } },
            dismiss = { TextButton(onClick = tapped { editTag = false }) { Text("Cancel") } },
        )
    }
}

/** Link cleaner › Rules. */
@Composable
fun LinkRulesScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateRules by LinkSettings.updateRules.collectAsStateWithLifecycle()
    var rulesInfo by remember { mutableStateOf(0) } // bumped after an update to re-read the site count
    val sites by produceState(0, rulesInfo) { value = withContext(Dispatchers.Default) { RulesStore.siteCount(context) } }
    SettingsPage("Rules", onBack) {
        SettingsGroup(null) {
            tile {
                SettingRow(
                    R.drawable.ic_rule, "ClearURLs rules · $sites sites",
                    (LinkSettings.rulesUpdatedAt.takeIf { it > 0 }?.let { "Updated " + Dates.show(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()) }
                        ?: "The copy that came with the app") + " · tap to update now",
                    onClick = {
                        Toast.makeText(context, "Updating rules…", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            val error = RulesStore.update(context)
                            rulesInfo++
                            Haptics.play(if (error == null) Haptic.CONFIRM else Haptic.REJECT)
                            Toast.makeText(context, error?.let { "Couldn't update: $it" } ?: "Rules updated", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
            tile { SettingRow(R.drawable.ic_update, "Update rules every week", "Downloads the list from GitHub on Wi-Fi",
                checked = updateRules, onChecked = { LinkSettings.setUpdateRules(it); RulesUpdateWorker.schedule(context) }) }
            tile { SettingRow(R.drawable.ic_tune, "Your own rules", "Extra parameters to remove, sites to leave alone or keep parameters on",
                chevron = true, onClick = { open(Page.LinkOwnRules) }) }
        }
    }
}

/** Link cleaner › History and recap: what is kept, and clearing it. */
@Composable
fun LinkKeptScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keep by LinkSettings.keep.collectAsStateWithLifecycle()
    val countStats by LinkSettings.countStats.collectAsStateWithLifecycle()
    val community by LinkSettings.community.collectAsStateWithLifecycle()
    var pickKeep by remember { mutableStateOf(false) }
    var askCommunity by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    SettingsPage("History and recap", onBack) {
        SettingsGroup(null) {
            tile { SettingRow(R.drawable.ic_history, "Keep links", keep.label + " · the links themselves, on this phone", onClick = { pickKeep = true }) }
            tile { SettingRow(R.drawable.ic_insights, "Count what gets cleaned", "Sites and trackers, for your recap",
                checked = countStats, onChecked = LinkSettings::setCountStats) }
            // Hidden in builds without a community recap server (gradle property communityUrl is empty).
            if (CommunityRecap.available) {
                tile {
                    SettingRow(
                        R.drawable.ic_groups, "Add to the community recap", "Anonymous counts only · tap to see what's sent",
                        checked = community,
                        onChecked = { on -> if (on) askCommunity = true else { LinkSettings.setCommunity(false); CommunityUploadWorker.schedule(context) } },
                    )
                }
            }
            tile { SettingRow(R.drawable.ic_delete, "Clear history and counts", "Deletes every saved link and your recap", feel = Haptic.WARNING, onClick = { confirmClear = true }) }
        }
    }

    if (pickKeep) {
        ChoiceDialog(
            "Keep links", KeepLinks.entries.toList(), keep, { it.label },
            onPick = { k ->
                LinkSettings.setKeep(k)
                scope.launch(Dispatchers.IO) { LinkStore.prune(k) }
                pickKeep = false
            },
        ) { pickKeep = false }
    }
    if (askCommunity) {
        CommunityOptInSheet(onDismiss = { askCommunity = false })
    }
    if (confirmClear) {
        WideAlertDialog(
            onDismiss = { confirmClear = false },
            title = "Clear history and counts?",
            text = { Text("Every saved link and all recap counts on this phone are deleted. This can't be undone.") },
            confirm = {
                TextButton(onClick = tapped(Haptic.REJECT) { scope.launch(Dispatchers.IO) { LinkStore.clearAll() }; confirmClear = false }) { Text("Clear") }
            },
            dismiss = { TextButton(onClick = tapped { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

/** Link cleaner › When a link is cleaned. */
@Composable
fun LinkAfterScreen(onBack: () -> Unit) {
    val toast by LinkSettings.toast.collectAsStateWithLifecycle()
    val cleanOnOpen by LinkSettings.cleanOnOpen.collectAsStateWithLifecycle()
    SettingsPage("When a link is cleaned", onBack) {
        SettingsGroup(null) {
            tile { SettingRow(R.drawable.ic_notifications, "Say \"Link cleaned\"", "A short pop-up with how many were removed",
                checked = toast, onChecked = LinkSettings::setToast) }
            tile { SettingRow(R.drawable.ic_content_paste, "Clean when Toolkit opens", "Also cleans the clipboard when you open the app",
                checked = cleanOnOpen, onChecked = LinkSettings::setCleanOnOpen) }
        }
    }
}

/** Every saved link, newest first, with delete. */
@Composable
fun LinkHistoryScreen(onBack: () -> Unit) {
    val changes by LinkStore.changes.collectAsStateWithLifecycle()
    val keep by LinkSettings.keep.collectAsStateWithLifecycle()
    val entries by produceState(emptyList<io.github.stephenjoy98.toolkit.links.HistoryEntry>(), changes) {
        value = withContext(Dispatchers.IO) { LinkStore.recent(5_000) }
    }
    val scope = rememberCoroutineScope()
    PageScaffold("History", onBack) { padding ->
        if (entries.isEmpty()) {
            EmptyState(
                R.drawable.ic_history, "No links yet",
                if (keep == KeepLinks.NONE) "History is off (Keep links: Don't keep links)." else "Links you clean show up here. Tap one to copy it.",
                Modifier.padding(padding),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                item {
                    Text("${entries.size} links · keeping: ${keep.label.lowercase()} · tap to copy",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp))
                }
                items(entries, key = { it.id }) { e -> HistoryRow(e) { scope.launch(Dispatchers.IO) { LinkStore.deleteEntry(e.id) } } }
            }
        }
    }
}

/** "Your own rules": extra parameter names to remove, and sites to leave exactly as they are. */
@Composable
fun OwnRulesScreen(onBack: () -> Unit) {
    val o by LinkSettings.options.collectAsStateWithLifecycle()
    PageScaffold("Your own rules", onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ChipEditor(
                title = "Also remove these parameters",
                hint = "e.g. session or ref_src",
                body = "Exact names, on every site. Useful for a tracker the ClearURLs list doesn't know yet.",
                values = o.extraParams,
                normalise = { it.trim().lowercase().removePrefix("?").removePrefix("&").substringBefore('=') },
                onChange = LinkSettings::setExtraParams,
            )
            ChipEditor(
                title = "Leave these sites alone",
                hint = "e.g. example.com",
                body = "Links to these sites are never changed (some sites need their parameters to work).",
                values = o.skipSites,
                normalise = { io.github.stephenjoy98.toolkit.links.Sites.siteOf(it.trim().lowercase().substringAfter("://").substringBefore('/')) },
                onChange = LinkSettings::setSkipSites,
            )
            ChipEditor(
                title = "Keep every parameter on these sites",
                hint = "e.g. example.com",
                body = "Only matters with \"Remove every parameter\" on: these sites keep their parameters, but known " +
                    "trackers are still removed.",
                values = o.keepParamsSites,
                normalise = { io.github.stephenjoy98.toolkit.links.Sites.siteOf(it.trim().lowercase().substringAfter("://").substringBefore('/')) },
                onChange = LinkSettings::setKeepParamsSites,
            )
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChipEditor(title: String, hint: String, body: String, values: Set<String>, normalise: (String) -> String, onChange: (Set<String>) -> Unit) {
    var text by remember { mutableStateOf("") }
    RecapCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                AppTextField(text, { text = it }, hint = hint, container = fieldColor(onCard = true), modifier = Modifier.weight(1f))
                TextButton(onClick = tapped {
                    val v = normalise(text)
                    if (v.isNotEmpty()) onChange(values + v)
                    text = ""
                }) { Text("Add") }
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                values.sorted().forEach { v ->
                    InputChip(selected = false, onClick = tapped(Haptic.SELECT) { onChange(values - v) }, label = { Text(v) },
                        trailingIcon = { io.github.stephenjoy98.common.ui.MaterialIcon(R.drawable.ic_close, "Remove $v") })
                }
            }
            if (values.isEmpty()) Text("None yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
