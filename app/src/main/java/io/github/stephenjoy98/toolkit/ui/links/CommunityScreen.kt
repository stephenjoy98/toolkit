package io.github.stephenjoy98.toolkit.ui.links

import io.github.stephenjoy98.common.ui.AppSheet
import io.github.stephenjoy98.common.haptics.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.links.CommunityData
import io.github.stephenjoy98.toolkit.links.CommunityRecap
import io.github.stephenjoy98.toolkit.links.CommunityUploadWorker
import io.github.stephenjoy98.toolkit.links.LinkSettings
import io.github.stephenjoy98.toolkit.links.LinkStore
import io.github.stephenjoy98.toolkit.links.TrackerKind
import io.github.stephenjoy98.common.ui.EmptyState
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.PageScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

private val COMMUNITY_SPANS = listOf(RecapSpan.MONTH, RecapSpan.QUARTER, RecapSpan.YEAR)

/**
 * The community recap (mockups 15 and 19), from the server in server/. Totals, most cleaned sites, kinds of trackers
 * with everyone's share next to yours, and where you stand. The first visit asks whether to add your counts.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CommunityScreen(onBack: () -> Unit) {
    var span by rememberSaveable { mutableStateOf(RecapSpan.YEAR) }
    var anchorEpochDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    val anchor = LocalDate.ofEpochDay(anchorEpochDay)
    val period = span.serverPeriod(anchor)!!
    var ask by remember { mutableStateOf(CommunityRecap.available && !LinkSettings.communityAsked) }
    var retry by remember { mutableStateOf(0) }

    val result by produceState<Result<CommunityData>?>(null, period, retry) { value = null; value = CommunityRecap.fetch(period) }
    val mine by produceState<io.github.stephenjoy98.toolkit.links.Recap?>(null, period) {
        val r = span.range(anchor)
        value = withContext(Dispatchers.IO) { LinkStore.recap(LinkStore.dayOf(r.start), LinkStore.dayOf(r.endInclusive)) }
    }

    PageScaffold("Community recap", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SpanPicker(COMMUNITY_SPANS, span, { span = it })
            PeriodStepper(span.title(anchor), canBack = true, canForward = span.range(anchor).endInclusive < LocalDate.now()) {
                anchorEpochDay = span.shift(anchor, it).toEpochDay()
            }
            val data = result?.getOrNull()
            when {
                !CommunityRecap.available -> EmptyState(R.drawable.ic_groups, "Not set up", "This build of Toolkit has no community recap server.")
                result == null -> Text("Loading…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                data == null -> EmptyState(R.drawable.ic_groups, "Couldn't load the recap", result?.exceptionOrNull()?.message ?: "") {
                    OutlinedButton(onClick = tapped { retry++ }) { Text("Try again") }
                }
                data.people == 0 -> EmptyState(R.drawable.ic_groups, "No reports yet", "Counts arrive once a month from people who chose to add theirs.")
                else -> CommunityBody(data, mine, span)
            }
            Text(
                "Sites and trackers are shown only once ${result?.getOrNull()?.minPeople ?: 20}+ monthly reports include them. " +
                    "Built from anonymous counts; one person counts once per month.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            )
        }
    }
    if (ask) CommunityOptInSheet(onDismiss = { ask = false })
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CommunityBody(data: CommunityData, mine: io.github.stephenjoy98.toolkit.links.Recap?, span: RecapSpan) {
    RecapCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            Text(bigNumber(data.links), style = MaterialTheme.typography.displaySmall)
            Text("links cleaned in ${bigNumber(data.people.toLong())} monthly reports", style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${bigNumber(data.trackers)} trackers removed", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val monthly = mine?.let { it.links / span.months } ?: 0
    data.percentBelow(monthly)?.let { pct ->
        RecapCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaterialIcon(R.drawable.ic_emoji_events, null, tint = ChartColors.at(3))
                Text("In a typical month you clean more links than $pct% of people", style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 14.dp))
            }
        }
    }

    Text("Most cleaned sites", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val siteTotal = data.links.coerceAtLeast(1)
    val top = data.sites.firstOrNull()?.count ?: 1
    data.sites.take(10).forEachIndexed { i, s ->
        Column {
            Row {
                Text("${i + 1}  ${s.name}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(percent(s.count, siteTotal), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FractionBar(s.count.toFloat() / top, ChartColors.at(i), Modifier.padding(top = 6.dp, start = 22.dp))
        }
    }

    if (data.params.isNotEmpty()) {
        Text("Kinds of trackers", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val everyone = data.kinds
        val everyoneTotal = everyone.sumOf { it.second }.coerceAtLeast(1)
        KindBar(everyone)
        val myKinds = mine?.kinds?.toMap().orEmpty()
        val myTotal = myKinds.values.sum().coerceAtLeast(1)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp, 7.dp).clip(RoundedCornerShape(3.dp)).background(ChartColors.at(0)))
            Text(" Everyone (top bar)   ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.size(14.dp, 7.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.onSurface))
            Text(" You (bottom bar)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val maxShare = everyone.maxOf { it.second }.toFloat() / everyoneTotal
        everyone.forEach { (kind, n) ->
            val share = n.toFloat() / everyoneTotal
            val myShare = (myKinds[kind] ?: 0).toFloat() / myTotal
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(ChartColors.of(kind)))
                    Text(kind.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    Text(percent(n, everyoneTotal), style = MaterialTheme.typography.bodyLarge)
                }
                FractionBar(share / maxShare, ChartColors.of(kind), Modifier.padding(start = 24.dp, top = 6.dp), 7.dp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 24.dp, top = 4.dp)) {
                    FractionBar(myShare / maxShare, MaterialTheme.colorScheme.onSurface, Modifier.weight(1f), 7.dp)
                    Text("you ${(myShare * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        // One plain sentence about the biggest difference between you and everyone.
        val diff = everyone.map { (k, n) -> k to ((myKinds[k] ?: 0).toFloat() / myTotal - n.toFloat() / everyoneTotal) }.maxByOrNull { kotlin.math.abs(it.second) }
        if (diff != null && kotlin.math.abs(diff.second) >= 0.03f && myKinds.isNotEmpty()) {
            RecapCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MaterialIcon(R.drawable.ic_insights, null, tint = ChartColors.at(3))
                    Text(
                        "You get ${if (diff.second > 0) "more" else "fewer"} ${diff.first.label.lowercase()} than most people" +
                            (KIND_HINT[diff.first]?.takeIf { diff.second > 0 }?.let { ": $it." } ?: "."),
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 14.dp),
                    )
                }
            }
        }

        Text("Most removed trackers", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            data.params.take(12).forEach { SuggestionChip(onClick = tapped {}, label = { Text(it.name) }) }
        }
    }
}

private val KIND_HINT = mapOf(
    TrackerKind.CAMPAIGN to "lots of newsletter and social links",
    TrackerKind.SHARE to "lots of links shared from apps",
    TrackerKind.ADS to "lots of links from ads and social posts",
    TrackerKind.AFFILIATE to "lots of shopping links",
    TrackerKind.EMAIL to "lots of links from marketing emails",
)

/**
 * "Add your counts?" (mockup 16). Shows exactly what would be sent, built by [CommunityRecap.buildReport] from this
 * month so far (or last month), so the preview can never differ from the real report.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityOptInSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val preview by produceState<JSONObject?>(null) {
        value = withContext(Dispatchers.IO) {
            val now = YearMonth.now()
            CommunityRecap.buildReport(now) ?: CommunityRecap.buildReport(now.minusMonths(1))
        }
    }
    fun answer(yes: Boolean) {
        LinkSettings.setCommunity(yes)
        CommunityUploadWorker.schedule(context)
        onDismiss()
    }
    AppSheet(onDismissRequest = { LinkSettings.setCommunity(LinkSettings.community.value); onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Add your counts?", style = MaterialTheme.typography.headlineSmall)
            Text("Once a month Toolkit sends only this:", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RecapCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val p = preview
                    if (p == null) {
                        Text("Links per site (e.g. amazon.ca · 12) and trackers removed per name (e.g. utm_source · 30), plus the totals.",
                            style = MaterialTheme.typography.bodyMedium)
                    } else {
                        val sites = p.getJSONObject("sites")
                        val names = sites.keys().asSequence().toList()
                        names.take(3).forEach { PreviewRow(it, sites.getInt(it).let { n -> if (n == 1) "1 link" else "$n links" }) }
                        if (names.size > 3) PreviewRow("+ ${names.size - 3} more sites", "")
                        val params = p.getJSONObject("params")
                        val pn = params.keys().asSequence().toList()
                        PreviewRow("Trackers", pn.take(3).joinToString(", ") { "$it ${params.getInt(it)}" } + if (pn.size > 3) ", …" else "")
                        PreviewRow("Total", "${p.getInt("links")} links · ${p.getInt("trackers")} trackers", bold = true)
                    }
                }
            }
            listOf(
                "Never the links, pages or what you copied.",
                "No account, no phone ID, no location.",
                "Each month's counts go with a new random number, so months can't be joined up.",
            ).forEach { line ->
                Row(verticalAlignment = Alignment.Top) {
                    MaterialIcon(R.drawable.ic_check, null, Modifier.size(18.dp), Color(0xFF81C784))
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp))
                }
            }
            Text("You can turn it off any time in Link cleaner settings.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = tapped { answer(false) }, modifier = Modifier.weight(1f)) { Text("No thanks") }
                Button(onClick = tapped { answer(true) }, modifier = Modifier.weight(1f)) { Text("Add my counts") }
            }
        }
    }
}

@Composable
private fun PreviewRow(left: String, right: String, bold: Boolean = false) {
    Row {
        Text(left, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(right, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
    }
}
