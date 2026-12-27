package io.github.stephenjoy98.toolkit.steps

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws the step counter's round part as one bitmap (design approved 2026-12-27, after the owner's Google Fit and
 * Google Health screenshots; layout ideas only): a disc with one ring per metric (up to two), rounded ring ends, no
 * marker on the ring. With one metric its name curves along the top and the goal along the bottom; with two, both
 * numbers sit in the middle in their colours.
 *
 * Past the goal the ring keeps going as a second lap in a lighter shade of the same colour, with a soft shadow at its
 * tip so the overlap reads, and the bottom line says how far over ("+2,160 · 127%").
 *
 * Widgets can't draw arcs or curved text with their own views, hence a bitmap; the tiles beside it are real views.
 */
object StepArt {
    /** Bitmap side in pixels: sharp on a 2×2 widget on a high-density phone, small enough for a widget update. */
    const val SIZE = 480

    /** The colours one widget is drawn with (ARGB), for the dark or light theme. */
    data class Palette(val disc: Int, val inner: Int, val track: Int, val on: Int, val variant: Int, val card: Int, val dark: Boolean) {
        /** The ring colour for [c] on this theme: as chosen on dark, a little deeper on light so it stands out on white. */
        fun ring(c: Int): Int = if (dark) c else blend(c, Color.BLACK, 0.18f)
        /** A tile's background: a deep shade of [c] on dark, a pale one on light (M3 tonal containers). */
        fun container(c: Int): Int = if (dark) blend(c, Color.BLACK, 0.68f) else blend(c, Color.WHITE, 0.78f)
        /** Text and icons on [container]. */
        fun onContainer(c: Int): Int = if (dark) blend(c, Color.WHITE, 0.55f) else blend(c, Color.BLACK, 0.6f)
        /** The round dot behind a tile's icon. */
        fun dot(c: Int): Int = if (dark) blend(c, Color.BLACK, 0.8f) else blend(c, Color.WHITE, 0.55f)
        /** A tile's main number. */
        val value: Int get() = on

        companion object {
            val DARK = Palette(0xFF1E1F22.toInt(), 0xFF16171A.toInt(), 0xFF34363A.toInt(), 0xFFECECF0.toInt(), 0xFFA0A2A8.toInt(), 0xFF1A1B1E.toInt(), true)
            val LIGHT = Palette(0xFFFFFFFF.toInt(), 0xFFF2F2F5.toInt(), 0xFFE0E0E5.toInt(), 0xFF1C1C1E.toInt(), 0xFF6B6B70.toInt(), 0xFFF7F7FA.toInt(), false)
        }
    }

    /** One metric as drawn: its value (null = nothing recorded), goal and colour. */
    data class Item(val metric: StepMetric, val value: Double?, val goal: Double, val colour: Int) {
        val fraction: Float get() = if (value == null || goal <= 0) 0f else (value / goal).toFloat()
        val number: String get() = value?.let { metric.format(it) } ?: "–"
        /** "of 8,000", "goal reached", "+2,160 · 127%", or "No data yet". */
        fun line(): String {
            val v = value ?: return "No data yet"
            val goalText = metric.format(goal) + if (metric == StepMetric.STEPS) "" else " " + metric.unit()
            return when {
                v < goal -> "of $goalText"
                v < goal * 1.01 -> "goal reached"
                else -> "+${metric.format(v - goal)} · ${(v / goal * 100).roundToInt()}%"
            }
        }
        /** The percentage chip on a tile: "82%", or "127% ✓" at or past the goal. */
        fun chip(): String = if (value == null) "–" else "${(fraction * 100).roundToInt()}%" + if (fraction >= 1f) " ✓" else ""
    }

    /** The round part for [items] (the first two are drawn), with [setUp] text when Health Connect isn't allowed yet. */
    fun round(items: List<Item>, p: Palette, setUp: String? = null): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val r = SIZE / 2f; val cx = r; val cy = r
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = p.disc; c.drawCircle(cx, cy, r, paint)
        val shown = items.take(2)
        if (shown.size <= 1) {
            val it = shown.firstOrNull()
            val col = it?.colour?.let(p::ring) ?: p.variant
            ring(c, cx, cy, r * 0.806f, r * 0.176f, it?.fraction ?: 0f, col, p)
            paint.color = p.inner; c.drawCircle(cx, cy, r * 0.647f, paint)
            val label = text(r * 0.15f, p.variant, Typeface.DEFAULT_BOLD)
            curved(c, cx, cy, r * 0.46f, (it?.metric?.short ?: "Steps"), label, top = true)
            val number = text(r * 0.36f, if (it != null && it.fraction >= 1f) col else p.on, Typeface.create("sans-serif-medium", Typeface.BOLD))
            fitWidth(number, it?.number ?: "–", r * 1.1f)
            c.drawText(it?.number ?: "–", cx, cy - (number.ascent() + number.descent()) / 2, number)
            curved(c, cx, cy, r * 0.46f, setUp ?: it?.line() ?: "", text(r * 0.13f, col, Typeface.DEFAULT_BOLD), top = false)
        } else {
            val (a, b) = shown
            val ca = p.ring(a.colour); val cb = p.ring(b.colour)
            ring(c, cx, cy, r * 0.83f, r * 0.153f, a.fraction, ca, p)
            ring(c, cx, cy, r * 0.63f, r * 0.153f, b.fraction, cb, p)
            paint.color = p.inner; c.drawCircle(cx, cy, r * 0.53f, paint)
            // Small curved labels say what each number is (mockup approved 2026-12-27): the top one with its unit
            // ("Distance · km"), the bottom one the name alone; steps never get "steps" twice.
            curved(c, cx, cy, r * 0.42f, ringLabel(a.metric, withUnit = true), text(r * 0.08f, p.variant, Typeface.DEFAULT_BOLD), top = true)
            val big = text(r * 0.29f, ca, Typeface.create("sans-serif-medium", Typeface.BOLD))
            fitWidth(big, a.number, r * 0.86f)
            c.drawText(a.number, cx, cy - r * 0.05f, big)
            val small = text(r * 0.15f, cb, Typeface.DEFAULT_BOLD)
            val second = when {
                setUp != null -> setUp
                b.value == null -> "No data"
                b.metric == StepMetric.STEPS || b.metric == StepMetric.FLOORS -> b.number
                else -> "${b.number} ${b.metric.unit()}"
            }
            fitWidth(small, second, r * 0.82f)
            c.drawText(second, cx, cy + r * 0.2f, small)
            if (setUp == null) curved(c, cx, cy, r * 0.42f, ringLabel(b.metric, withUnit = false), text(r * 0.095f, p.variant, Typeface.DEFAULT_BOLD), top = false)
        }
        return out
    }

    /**
     * A ring label: "Steps", "Distance · km", "Calories · kcal", "Floors", "Active · min". The unit is left out where
     * it would only repeat the name (steps, floors).
     */
    private fun ringLabel(m: StepMetric, withUnit: Boolean): String {
        val name = if (m == StepMetric.CALORIES) "Calories" else m.short
        return if (!withUnit || m.unit().equals(name, ignoreCase = true)) name else "$name · ${m.unit()}"
    }

    /** One ring: under the goal a track and the done part; past it the full ring plus a lighter second lap. */
    private fun ring(c: Canvas, cx: Float, cy: Float, radius: Float, stroke: Float, fraction: Float, colour: Int, p: Palette) {
        val box = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
        if (fraction <= 1f) {
            line.color = p.track; c.drawCircle(cx, cy, radius, line)
            if (fraction > 0f) { line.color = colour; c.drawArc(box, -90f, 360f * fraction.coerceAtLeast(0.005f), false, line) }
            return
        }
        line.color = colour; c.drawCircle(cx, cy, radius, line)
        val extra = (fraction - 1f).coerceAtMost(1f)
        val end = Math.toRadians((-90 + 360 * extra).toDouble())
        // A soft shadow just past the lap's tip, so the lighter lap reads as lying on top of the first.
        val tx = cx + radius * cos(end).toFloat(); val ty = cy + radius * sin(end).toFloat()
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; alpha = if (p.dark) 140 else 70 }
        c.drawCircle(tx + stroke * 0.12f, ty + stroke * 0.12f, stroke * 0.62f, shadow)
        line.color = blend(colour, Color.WHITE, 0.45f)
        c.drawArc(box, -90f, 360f * extra, false, line)
    }

    private fun text(size: Float, colour: Int, face: Typeface) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; color = colour; typeface = face; textAlign = Paint.Align.CENTER
    }

    /** Shrinks [paint]'s text size until [s] fits [max] pixels. */
    private fun fitWidth(paint: Paint, s: String, max: Float) { while (paint.measureText(s) > max && paint.textSize > 8f) paint.textSize *= 0.94f }

    /**
     * Text along an arc of [radius] around the centre: across the top reading left to right with letters pointing out,
     * or across the bottom with letters pointing in, so both read upright.
     */
    private fun curved(c: Canvas, cx: Float, cy: Float, radius: Float, s: String, paint: Paint, top: Boolean) {
        if (s.isEmpty()) return
        val h = paint.textSize * 0.35f
        val rr = if (top) radius - h else radius + h
        val box = RectF(cx - rr, cy - rr, cx + rr, cy + rr)
        val path = Path().apply { if (top) addArc(box, 180f, 180f) else addArc(box, 180f, -180f) }
        fitWidth(paint, s, (Math.PI * rr * 0.62).toFloat())
        c.drawTextOnPath(s, path, 0f, 0f, paint)
    }

    /** [a] moved towards [b] by [t] (0..1), per channel. */
    fun blend(a: Int, b: Int, t: Float): Int = Color.argb(
        255,
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).roundToInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).roundToInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).roundToInt(),
    )

    /** "Steps 6,912 of 8,000; Distance 4.9 km of 6 km": what TalkBack reads for the widget. */
    fun describe(items: List<Item>): String = items.joinToString("; ") { "${it.metric.label} ${it.number} ${it.metric.unit()}, ${it.line()}".replace("  ", " ") }

}
