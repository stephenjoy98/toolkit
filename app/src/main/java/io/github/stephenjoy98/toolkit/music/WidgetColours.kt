package io.github.stephenjoy98.toolkit.music

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.data.ThemeMode
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The seven colours a music widget is drawn with (ARGB ints): the card, text, grey text, round buttons, the big pill,
 * the icon on the pill, and the empty part of the progress bar. Widgets can't use Compose's theme, so these are
 * worked out here and painted onto the RemoteViews as colour filters.
 */
data class WidgetColours(
    val bg: Int, val on: Int, val variant: Int, val button: Int, val pill: Int, val onPill: Int, val track: Int,
) {
    companion object {
        /** True when the widget should be dark: Toolkit's Theme setting, or the phone's when that is "System". */
        fun isDark(context: Context): Boolean = when (Prefs.theme.value) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }

        /**
         * Toolkit's own theme, used when nothing plays: the wallpaper colours when "Colours from wallpaper" is on
         * (Android 12+ keeps them in system_accent/neutral colour resources), else the neutral schemes from app-common.
         */
        fun theme(context: Context, dark: Boolean = isDark(context)): WidgetColours {
            if (Build.VERSION.SDK_INT >= 31 && Prefs.dynamicColor.value) {
                fun c(id: Int) = context.getColor(id)
                return if (dark) WidgetColours(
                    c(android.R.color.system_neutral1_900), c(android.R.color.system_neutral1_100), c(android.R.color.system_neutral2_200),
                    c(android.R.color.system_neutral2_800), c(android.R.color.system_accent1_200), c(android.R.color.system_accent1_800),
                    c(android.R.color.system_neutral2_700),
                ) else WidgetColours(
                    c(android.R.color.system_neutral1_50), c(android.R.color.system_neutral1_900), c(android.R.color.system_neutral2_700),
                    c(android.R.color.system_accent2_100), c(android.R.color.system_accent1_600), c(android.R.color.system_accent1_0),
                    c(android.R.color.system_neutral2_200),
                )
            }
            return if (dark) NEUTRAL_DARK else NEUTRAL_LIGHT
        }

        /** app-common's neutral dark scheme: surfaceContainer card, near-white accent. */
        val NEUTRAL_DARK = WidgetColours(0xFF1E1F20.toInt(), 0xFFE3E3E3.toInt(), 0xFFC4C7C5.toInt(), 0xFF333537.toInt(), 0xFFE3E3E3.toInt(), 0xFF1B1B1B.toInt(), 0xFF444746.toInt())
        /** app-common's neutral light scheme: white card, near-black accent. */
        val NEUTRAL_LIGHT = WidgetColours(0xFFFFFFFF.toInt(), 0xFF1C1C1E.toInt(), 0xFF6B6B70.toInt(), 0xFFEDEDEF.toInt(), 0xFF2B2B2D.toInt(), 0xFFFFFFFF.toInt(), 0xFFD0D0D4.toInt())

        /**
         * Colours from the album art, M3-style: the art's main hue (saturation-weighted average of its pixels, so a
         * grey background doesn't win) at fixed lightness steps for dark or light. Null when the art is nearly grey,
         * so the caller falls back to [theme].
         */
        fun fromArt(pixels: IntArray, dark: Boolean): WidgetColours? {
            val hue = mainHue(pixels) ?: return null
            return fromHue(hue, dark)
        }

        /** The steps used by [fromArt] for one hue (0–360). */
        fun fromHue(h: Float, dark: Boolean): WidgetColours = if (dark) WidgetColours(
            hsl(h, 0.28f, 0.13f), hsl(h, 0.45f, 0.90f), hsl(h, 0.20f, 0.78f), hsl(h, 0.22f, 0.21f),
            hsl(h, 0.85f, 0.79f), hsl(h, 0.70f, 0.18f), hsl(h, 0.12f, 0.30f),
        ) else WidgetColours(
            hsl(h, 0.70f, 0.96f), hsl(h, 0.30f, 0.10f), hsl(h, 0.15f, 0.32f), hsl(h, 0.45f, 0.89f),
            hsl(h, 0.50f, 0.38f), 0xFFFFFFFF.toInt(), hsl(h, 0.20f, 0.80f),
        )

        /** Saturation-weighted mean hue of [pixels], or null when they're too grey to say. */
        fun mainHue(pixels: IntArray): Float? {
            var x = 0.0; var y = 0.0; var weight = 0.0; var n = 0
            for (p in pixels) {
                val r = (p shr 16 and 0xFF) / 255f; val g = (p shr 8 and 0xFF) / 255f; val b = (p and 0xFF) / 255f
                val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val chroma = mx - mn
                n++
                if (chroma < 0.08f) continue
                val h = when (mx) {
                    r -> 60f * (((g - b) / chroma) % 6f)
                    g -> 60f * ((b - r) / chroma + 2f)
                    else -> 60f * ((r - g) / chroma + 4f)
                }
                val w = (chroma * mx).toDouble()
                x += cos(Math.toRadians(h.toDouble())) * w; y += sin(Math.toRadians(h.toDouble())) * w; weight += w
            }
            if (n == 0 || weight / n < 0.02 || sqrt(x * x + y * y) / weight < 0.25) return null
            return ((Math.toDegrees(atan2(y, x)) + 360) % 360).toFloat()
        }

        /** HSL (h 0–360, s and l 0–1) to an opaque ARGB int. */
        fun hsl(h: Float, s: Float, l: Float): Int {
            val c = (1 - abs(2 * l - 1)) * s
            val hp = (h % 360f) / 60f
            val x = c * (1 - abs(hp % 2 - 1))
            val (r1, g1, b1) = when (hp.toInt()) {
                0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
                3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
            }
            val m = l - c / 2
            fun ch(v: Float) = ((v + m) * 255).roundToInt().coerceIn(0, 255)
            return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
        }
    }
}
