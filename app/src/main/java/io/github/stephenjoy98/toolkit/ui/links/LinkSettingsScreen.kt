package io.github.stephenjoy98.toolkit.ui.links

import io.github.stephenjoy98.toolkit.ui.MaterialIcon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.OutlinedTextField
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
import io.github.stephenjoy98.toolkit.ui.EmptyState
import io.github.stephenjoy98.toolkit.ui.Page
import io.github.stephenjoy98.toolkit.ui.PageScaffold
import io.github.stephenjoy98.toolkit.ui.SectionHeader
import io.github.stephenjoy98.toolkit.ui.SettingRow
import io.github.stephenjoy98.toolkit.ui.WideAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Link cleaner settings (mockups 11-13). Every switch here maps to one key in [LinkSettings]; the switches under
 * "What gets removed" and "Change links" end up in [io.github.stephenjoy98.toolkit.links.CleanOptions].
 */
@Composable
fun LinkSettingsScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val o by LinkSettings.options.collectAsStateWithLifecycle()
    val expand by LinkSettings.expandShort.collectAsStateWithLifecycle()
    val updateRules by LinkSettings.updateRules.collectAsStateWithLifecycle()
    val keep by LinkSettings.keep.collectAsStateWithLifecycle()
    val countStats by LinkSettings.countStats.collectAsStateWithLifecycle()
    val community by LinkSettings.community.collectAsStateWithLifecycle()
    val toast by LinkSettings.toast.collectAsStateWithLifecycle()
    val cleanOnOpen by LinkSettings.cleanOnOpen.collectAsStateWithLifecycle()
    var pickKeep by remember { mutableStateOf(false) }
    var editTag by remember { mutableStateOf(false) }
    var askCommunity by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var rulesInfo by remember { mutableStateOf(0) } // bumped after an update to re-read the site count
    val sites by produceState(0, rulesInfo) { value = withContext(Dispatchers.Default) { RulesStore.siteCount(context) } }

    PageScaffold("Link cleaner settings", onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            SectionHeader("What gets removed")
            SettingRow(R.drawable.ic_shield, "Trackers", "utm_…, fbclid, gclid, igsh, si, nbt…",
                checked = o.trackers, onChecked = { LinkSettings.setSwitch("trackers", it) })
            RemoveAllRow(o.removeAll) { LinkSettings.setSwitch("remove_all", it) }
            SettingRow(R.drawable.ic_block, "Affiliate and referral tags", "Amazon tag=, ref=, eBay campid…",
                checked = o.affiliate, onChecked = { LinkSettings.setSwitch("affiliate", it) })
            SettingRow(R.drawable.ic_link_off, "Unwrap redirect links", "google.com/url, l.facebook.com…",
                checked = o.unwrapRedirects, onChecked = { LinkSettings.setSwitch("unwrap", it) })
            SettingRow(R.drawable.ic_travel_explore, "Expand short links", "bit.ly, tinyurl… asks the short-link site, so it needs the internet",
                checked = expand, onChecked = LinkSettings::setExpandShort)

            SectionHeader("Change links")
            SettingRow(R.drawable.ic_alternate_email, "Bluesky → FxBluesky", "Rich previews in Discord, Slack, Telegram",
                checked = o.fxBluesky, onChecked = { LinkSettings.setSwitch("fx_bluesky", it) })
            SettingRow(R.drawable.ic_tag, "X / Twitter → FxTwitter", "Rich previews via FxEmbed",
                checked = o.fxTwitter, onChecked = { LinkSettings.setSwitch("fx_twitter", it) })
            SettingRow(R.drawable.ic_smart_display, "Shorten YouTube links", "youtube.com/watch?v=… → youtu.be/…",
                checked = o.shortenYouTube, onChecked = { LinkSettings.setSwitch("short_youtube", it) })
            SettingRow(R.drawable.ic_smart_display, "YouTube Shorts → normal video", "Opens without the vertical player",
                checked = o.shortsToVideo, onChecked = { LinkSettings.setSwitch("shorts_video", it) })
            SettingRow(R.drawable.ic_music_note, "YouTube Music → YouTube", "music.youtube.com → youtube.com",
                checked = o.musicToYouTube, onChecked = { LinkSettings.setSwitch("music_youtube", it) })
            SettingRow(R.drawable.ic_translate, "Decode letters", "…/Wikip%C3%A9dia → …/Wikipédia",
                checked = o.decodeLetters, onChecked = { LinkSettings.setSwitch("decode", it) })
            SettingRow(R.drawable.ic_shopping_cart, "Your Amazon tracking ID", o.amazonTag ?: "Not set · added to cleaned Amazon links",
                onClick = { editTag = true })

            SectionHeader("Rules")
            SettingRow(
                R.drawable.ic_rule, "ClearURLs rules · $sites sites",
                (LinkSettings.rulesUpdatedAt.takeIf { it > 0 }?.let { "Updated " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
                    ?: "The copy that came with the app") + " · tap to update now",
                onClick = {
                    Toast.makeText(context, "Updating rules…", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        val error = RulesStore.update(context)
                        rulesInfo++
                        Toast.makeText(context, error?.let { "Couldn't update: $it" } ?: "Rules updated", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            SettingRow(R.drawable.ic_update, "Update rules every week", "Downloads the list from GitHub on Wi-Fi",
                checked = updateRules, onChecked = { LinkSettings.setUpdateRules(it); RulesUpdateWorker.schedule(context) })
            SettingRow(R.drawable.ic_tune, "Your own rules", "Extra parameters to remove, sites to leave alone or keep parameters on",
                onClick = { open(Page.LinkOwnRules) })

            SectionHeader("History and recap")
            SettingRow(R.drawable.ic_history, "Keep links", keep.label + " · the links themselves, on this phone", onClick = { pickKeep = true })
            SettingRow(R.drawable.ic_insights, "Count what gets cleaned", "Sites and trackers, for your recap",
                checked = countStats, onChecked = LinkSettings::setCountStats)
            // Hidden in builds without a community recap server (gradle property communityUrl is empty).
            if (CommunityRecap.available) {
                SettingRow(
                    R.drawable.ic_groups, "Add to the community recap", "Anonymous counts only · tap to see what's sent",
                    checked = community,
                    onChecked = { on -> if (on) askCommunity = true else { LinkSettings.setCommunity(false); CommunityUploadWorker.schedule(context) } },
                )
            }
            SettingRow(R.drawable.ic_delete, "Clear history and counts", "Deletes every saved link and your recap", onClick = { confirmClear = true })

            SectionHeader("When a link is cleaned")
            SettingRow(R.drawable.ic_notifications, "Say \"Link cleaned\"", "A short pop-up with how many were removed",
                checked = toast, onChecked = LinkSettings::setToast)
            SettingRow(R.drawable.ic_content_paste, "Clean when Toolkit opens", "Also cleans the clipboard when you open the app",
                checked = cleanOnOpen, onChecked = LinkSettings::setCleanOnOpen)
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
    if (editTag) {
        var text by remember { mutableStateOf(o.amazonTag.orEmpty()) }
        WideAlertDialog(
            onDismiss = { editTag = false },
            title = "Your Amazon tracking ID",
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Added as tag= to every cleaned Amazon link, replacing anyone else's. Leave empty to add nothing.")
                    OutlinedTextField(text, { text = it.trim() }, singleLine = true, placeholder = { Text("yourtag-20") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirm = { TextButton(onClick = { LinkSettings.setAmazonTag(text.ifEmpty { null }); editTag = false }) { Text("Save") } },
            dismiss = { TextButton(onClick = { editTag = false }) { Text("Cancel") } },
        )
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
                TextButton(onClick = { scope.launch(Dispatchers.IO) { LinkStore.clearAll() }; confirmClear = false }) { Text("Clear") }
            },
            dismiss = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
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

/**
 * "Remove every parameter" (mockup 8, approved 2026-12-13): off by default, but drawn as a highlighted card with a
 * NEW badge so it stands out from the plain rows (the user's request).
 */
@Composable
private fun RemoveAllRow(checked: Boolean, onChecked: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = { onChecked(!checked) },
        shape = RoundedCornerShape(20.dp),
        color = scheme.secondaryContainer,
        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            MaterialIcon(R.drawable.ic_cleaning_services, null, tint = scheme.onSecondaryContainer)
            Column(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Remove every parameter", style = MaterialTheme.typography.bodyLarge, color = scheme.onSecondaryContainer)
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(8.dp), color = Color.Transparent, border = BorderStroke(1.dp, NEW_GREEN)) {
                        Text("NEW", style = MaterialTheme.typography.labelSmall, color = NEW_GREEN,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                    }
                }
                Text(
                    "Like linkcleaner.app: catches trackers no list knows yet. Keeps only what a page needs (YouTube v=, " +
                        "search q=, product variants). If a site breaks, keep its parameters from the result.",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSecondaryContainer.copy(alpha = 0.8f),
                )
            }
            // The whole card toggles; the switch only shows the state.
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

private val NEW_GREEN = Color(0xFF81C784)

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
                OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text(hint) }, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    val v = normalise(text)
                    if (v.isNotEmpty()) onChange(values + v)
                    text = ""
                }) { Text("Add") }
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                values.sorted().forEach { v ->
                    InputChip(selected = false, onClick = { onChange(values - v) }, label = { Text(v) },
                        trailingIcon = { io.github.stephenjoy98.toolkit.ui.MaterialIcon(R.drawable.ic_close, "Remove $v") })
                }
            }
            if (values.isEmpty()) Text("None yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
