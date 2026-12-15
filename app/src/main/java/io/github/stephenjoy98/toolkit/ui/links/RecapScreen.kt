package io.github.stephenjoy98.toolkit.ui.links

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.links.CommunityRecap
import io.github.stephenjoy98.toolkit.links.LinkSettings
import io.github.stephenjoy98.toolkit.links.LinkStore
import io.github.stephenjoy98.toolkit.links.Recap
import io.github.stephenjoy98.toolkit.links.TrackerKind
import io.github.stephenjoy98.toolkit.ui.EmptyState
import io.github.stephenjoy98.toolkit.ui.Page
import io.github.stephenjoy98.toolkit.ui.PageScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * "Your recap" (mockups 14 and 17): links cleaned and trackers removed in a week, month, quarter or year, links per
 * day, top sites, kinds of trackers (tap one for [RecapKindScreen]) and top trackers compared with the period
 * before. Everything comes from [LinkStore.recap], i.e. from counts kept on the phone.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RecapScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    var span by rememberSaveable { mutableStateOf(RecapSpan.MONTH) }
    var anchorEpochDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    val anchor = LocalDate.ofEpochDay(anchorEpochDay)
    val range = span.range(anchor)
    val counting by LinkSettings.countStats.collectAsStateWithLifecycle()
    val changes by LinkStore.changes.collectAsStateWithLifecycle()

    val data by produceState<Pair<Recap, Recap>?>(null, span, anchorEpochDay, changes) {
        value = withContext(Dispatchers.IO) {
            val prev = span.range(span.shift(anchor, -1))
            LinkStore.recap(LinkStore.dayOf(range.start), LinkStore.dayOf(range.endInclusive)) to
                LinkStore.recap(LinkStore.dayOf(prev.start), LinkStore.dayOf(prev.endInclusive))
        }
    }
    val firstDay by produceState<Int?>(null, changes) { value = withContext(Dispatchers.IO) { LinkStore.firstDay() } }

    PageScaffold("Your recap", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SpanPicker(RecapSpan.entries, span, { span = it })
            PeriodStepper(
                span.title(anchor),
                canBack = firstDay?.let { LinkStore.dayOf(range.start) > it } ?: false,
                canForward = range.endInclusive < LocalDate.now(),
            ) { anchorEpochDay = span.shift(anchor, it).toEpochDay() }

            val (recap, previous) = data ?: (Recap.EMPTY to Recap.EMPTY)
            if (!counting && recap.links == 0) {
                EmptyState(R.drawable.ic_insights, "Counting is off", "Turn on \"Count what gets cleaned\" in Link cleaner settings to see your recap.")
            } else if (data != null && recap.links == 0) {
                EmptyState(R.drawable.ic_insights, "Nothing cleaned yet", "Links you clean in this ${span.label.lowercase()} will show up here.")
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard(bigNumber(recap.links.toLong()), if (recap.links == 1) "link cleaned" else "links cleaned", Modifier.weight(1f))
                    StatCard(bigNumber(recap.trackers.toLong()), "trackers removed", Modifier.weight(1f))
                }

                RecapCard {
                    Column {
                        Text(if (span == RecapSpan.YEAR) "Links per month" else "Links per day", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
                        BarChart(perStep(recap, span, range), ChartColors.at(0))
                    }
                }

                Section("Top sites")
                val topSite = recap.sites.firstOrNull()?.second ?: 1
                recap.sites.take(8).forEachIndexed { i, (site, n) ->
                    Column {
                        Row { Text(site, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)); Text(n.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        FractionBar(n.toFloat() / topSite, ChartColors.at(i), Modifier.padding(top = 6.dp))
                    }
                }

                if (recap.trackers > 0) {
                    Section("Kinds of trackers")
                    val kinds = recap.kinds.map { it.first to it.second.toLong() }
                    KindBar(kinds)
                    Column {
                        kinds.forEach { (kind, n) ->
                            KindRow(kind, n, recap.trackers.toLong()) {
                                open(Page.RecapKind(kind.key, LinkStore.dayOf(range.start), LinkStore.dayOf(range.endInclusive)))
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.Bottom) {
                        Section("Top trackers", Modifier.weight(1f))
                        Text(span.previousLabel(anchor), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val before = previous.params.toMap()
                    recap.params.take(10).forEach { (name, n) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(n.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val delta = n - (before[name] ?: 0)
                            Text(
                                when { delta > 0 -> "+$delta"; delta < 0 -> "−${-delta}"; else -> "=" },
                                style = MaterialTheme.typography.bodySmall,
                                color = when { delta > 0 -> Color(0xFF81C784); delta < 0 -> Color(0xFFF28B82); else -> MaterialTheme.colorScheme.onSurfaceVariant },
                                textAlign = TextAlign.End,
                                modifier = Modifier.padding(start = 12.dp).size(width = 44.dp, height = 20.dp),
                            )
                        }
                    }
                }
            }

            // Only when this build has a community recap server (gradle property communityUrl).
            if (CommunityRecap.available) {
                TextButton(onClick = tapped { open(Page.Community) }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 24.dp)) {
                    Text("Community recap ›")
                }
            }
        }
    }
}

/** Links per day for weeks, months and quarters; per month for a year. */
private fun perStep(recap: Recap, span: RecapSpan, range: ClosedRange<LocalDate>): List<Int> =
    if (span == RecapSpan.YEAR) {
        (1..12).map { m -> recap.perDay.filterKeys { (it / 100) % 100 == m }.values.sum() }
    } else {
        generateSequence(range.start) { it.plusDays(1) }.takeWhile { it <= range.endInclusive }
            .map { recap.perDay[LinkStore.dayOf(it)] ?: 0 }.toList()
    }

@Composable
private fun Section(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(top = 4.dp))
}

/** One kind of tracker in detail (mockup 18): what it is, each tracker of that kind, and the sites they came from. */
@Composable
fun RecapKindScreen(page: Page.RecapKind, onBack: () -> Unit) {
    val kind = TrackerKind.entries.firstOrNull { it.key == page.kind } ?: TrackerKind.OTHER
    val recap by produceState<Recap?>(null, page) { value = withContext(Dispatchers.IO) { LinkStore.recap(page.fromDay, page.toDay) } }
    PageScaffold(kind.label, onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val r = recap ?: Recap.EMPTY
            val rows = r.trackerRows.filter { it.kind == kind }
            val total = rows.sumOf { it.n }
            RecapCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(ChartColors.of(kind)))
                        Text("$total removed · ${percent(total.toLong(), r.trackers.toLong())}", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 10.dp))
                    }
                    Text(kind.explanation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(periodText(page.fromDay, page.toDay), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Section("Trackers of this kind")
            val byName = rows.groupBy { it.param }.map { (p, l) -> p to l.sumOf { it.n } }.sortedByDescending { it.second }
            val top = byName.firstOrNull()?.second ?: 1
            byName.forEach { (name, n) ->
                Column {
                    Row { Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)); Text(n.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    FractionBar(n.toFloat() / top, ChartColors.of(kind), Modifier.padding(top = 6.dp))
                }
            }
            Section("Where they came from")
            rows.groupBy { it.site }.map { (s, l) -> s to l.sumOf { it.n } }.sortedByDescending { it.second }.take(15).forEach { (site, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        Text(site.take(1).uppercase(), style = MaterialTheme.typography.labelLarge)
                    }
                    Text(site, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    Text(n.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.size(24.dp))
        }
    }
}

private fun periodText(from: Int, to: Int): String {
    fun d(day: Int) = LocalDate.of(day / 10000, (day / 100) % 100, day % 100)
    val f = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
    return "${d(from).format(f)} – ${d(to).format(f)}"
}
