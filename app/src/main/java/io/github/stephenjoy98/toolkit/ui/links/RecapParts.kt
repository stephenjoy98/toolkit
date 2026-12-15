package io.github.stephenjoy98.toolkit.ui.links

import io.github.stephenjoy98.common.haptics.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.links.TrackerKind
import io.github.stephenjoy98.toolkit.ui.TipIconButton
import io.github.stephenjoy98.toolkit.ui.isDarkTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * A recap period (Week, Month, Quarter, Year) anchored on a date. [range] gives its first and last day, [shift]
 * moves to the previous or next one, and [serverPeriod] is how the community server names it.
 */
enum class RecapSpan(val label: String) {
    WEEK("Week"), MONTH("Month"), QUARTER("Quarter"), YEAR("Year");

    fun range(anchor: LocalDate): ClosedRange<LocalDate> = when (this) {
        WEEK -> anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it..it.plusDays(6) }
        MONTH -> anchor.withDayOfMonth(1).let { it..it.with(TemporalAdjusters.lastDayOfMonth()) }
        QUARTER -> anchor.withMonth((anchor.get(IsoFields.QUARTER_OF_YEAR) - 1) * 3 + 1).withDayOfMonth(1).let { it..it.plusMonths(3).minusDays(1) }
        YEAR -> anchor.withDayOfYear(1).let { it..it.with(TemporalAdjusters.lastDayOfYear()) }
    }

    fun shift(anchor: LocalDate, by: Long): LocalDate = when (this) {
        WEEK -> anchor.plusWeeks(by)
        MONTH -> anchor.plusMonths(by)
        QUARTER -> anchor.plusMonths(3 * by)
        YEAR -> anchor.plusYears(by)
    }

    /** "Week of 9 Dec", "December 2026", "Q4 2026", "2026". */
    fun title(anchor: LocalDate): String {
        val r = range(anchor)
        return when (this) {
            WEEK -> "Week of " + r.start.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
            MONTH -> r.start.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
            QUARTER -> "Q${anchor.get(IsoFields.QUARTER_OF_YEAR)} ${anchor.year}"
            YEAR -> anchor.year.toString()
        }
    }

    /** The previous period's name for comparisons: "vs last week", "vs November". */
    fun previousLabel(anchor: LocalDate): String = when (this) {
        WEEK -> "vs the week before"
        MONTH -> "vs " + shift(anchor, -1).format(DateTimeFormatter.ofPattern("MMMM", Locale.getDefault()))
        QUARTER -> "vs the quarter before"
        YEAR -> "vs ${anchor.year - 1}"
    }

    /** The community server's period name, or null for weeks (the server only keeps months). */
    fun serverPeriod(anchor: LocalDate): String? = when (this) {
        WEEK -> null
        MONTH -> "%d-%02d".format(anchor.year, anchor.monthValue)
        QUARTER -> "${anchor.year}-Q${anchor.get(IsoFields.QUARTER_OF_YEAR)}"
        YEAR -> anchor.year.toString()
    }

    /** How many months the period covers, to turn totals into "per month". */
    val months: Int get() = when (this) { WEEK -> 1; MONTH -> 1; QUARTER -> 3; YEAR -> 12 }
}

/**
 * Chart colours. Like heat-map's ChartColors they are bright and not Material-themed, so charts stay readable and
 * consistent whatever the theme. The light-theme set is deeper so it shows on white.
 */
object ChartColors {
    private val DARK = listOf(0xFF4FC3F7, 0xFFFF8A65, 0xFF81C784, 0xFFFFD54F, 0xFFBA68C8, 0xFF90A4AE, 0xFF8A8A8A)
    private val LIGHT = listOf(0xFF0288D1, 0xFFF4511E, 0xFF43A047, 0xFFF9A825, 0xFF8E24AA, 0xFF607D8B, 0xFF9E9E9E)

    @Composable
    fun at(i: Int): Color = Color((if (isDarkTheme()) DARK else LIGHT)[i.mod(DARK.size)])

    /** Each kind always gets the same colour (its position in [TrackerKind]). */
    @Composable
    fun of(kind: TrackerKind): Color = at(kind.ordinal)
}

/** Week / Month / Quarter / Year buttons. */
@Composable
fun SpanPicker(spans: List<RecapSpan>, selected: RecapSpan, onPick: (RecapSpan) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        spans.forEachIndexed { i, span ->
            SegmentedButton(selected = span == selected, onClick = tapped(Haptic.SELECT) { onPick(span) }, shape = SegmentedButtonDefaults.itemShape(i, spans.size)) {
                Text(span.label)
            }
        }
    }
}

/** "‹ December 2026 ›" with arrows that stop at [canBack] / [canForward]. */
@Composable
fun PeriodStepper(title: String, canBack: Boolean, canForward: Boolean, onStep: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        TipIconButton(R.drawable.ic_chevron_left, "Earlier", { onStep(-1) }, enabled = canBack)
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 8.dp))
        TipIconButton(R.drawable.ic_chevron_right, "Later", { onStep(1) }, enabled = canForward)
    }
}

/** A rounded card in surfaceContainer, padded 16 dp. */
@Composable
fun RecapCard(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(color).padding(16.dp)) { content() }
}

/** A big number with a label under it ("412 / links cleaned"). */
@Composable
fun StatCard(value: String, label: String, modifier: Modifier = Modifier) {
    RecapCard(modifier) {
        Column {
            Text(value, style = MaterialTheme.typography.headlineMedium)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Simple vertical bars, one per value, in [color]. Used for "Links per day". */
@Composable
fun BarChart(values: List<Int>, color: Color, modifier: Modifier = Modifier, height: Dp = 110.dp) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (values.isEmpty()) return@Canvas
        val slot = size.width / values.size
        val barW = (slot * 0.62f).coerceAtLeast(2f)
        values.forEachIndexed { i, v ->
            val h = if (v == 0) 3.dp.toPx() else (size.height * v / max).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                color = if (v == 0) empty else color,
                topLeft = Offset(i * slot + (slot - barW) / 2, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 3),
            )
        }
    }
}

/** A horizontal bar sized [fraction] of the width, for top sites and trackers. */
@Composable
fun FractionBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    Box(modifier.fillMaxWidth().height(height)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.01f, 1f)).height(height).clip(RoundedCornerShape(height / 2)).background(color))
    }
}

/** One bar split into coloured parts, one per kind, in proportion to [parts]. */
@Composable
fun KindBar(parts: List<Pair<TrackerKind, Long>>, modifier: Modifier = Modifier) {
    val total = parts.sumOf { it.second }.coerceAtLeast(1)
    val colors = parts.map { ChartColors.of(it.first) }
    Canvas(modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp))) {
        var x = 0f
        parts.forEachIndexed { i, (_, n) ->
            val w = size.width * n / total
            drawRect(colors[i], topLeft = Offset(x, 0f), size = Size((w - 2.dp.toPx()).coerceAtLeast(1f), size.height))
            x += w
        }
    }
}

/** A row for one kind: coloured dot, name, examples, share and count, tappable. */
@Composable
fun KindRow(kind: TrackerKind, count: Long, total: Long, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).let { if (onClick != null) it.clickable(onClick = tapped(onClick = onClick)) else it }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(ChartColors.of(kind)))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(kind.label, style = MaterialTheme.typography.bodyLarge)
            Text(kind.examples, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(percent(count, total), style = MaterialTheme.typography.bodyLarge)
            Text(count.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onClick != null) io.github.stephenjoy98.toolkit.ui.MaterialIcon(R.drawable.ic_chevron_right, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun percent(part: Long, total: Long): String = if (total <= 0) "0%" else "${(part * 100 + total / 2) / total}%"

/** 1 286 -> "1 286", 2 400 000 -> "2.4 million". */
fun bigNumber(n: Long): String = when {
    n >= 1_000_000 -> "%.1f million".format(n / 1_000_000.0).replace(".0 ", " ")
    else -> "%,d".format(n).replace(',', ' ')
}
