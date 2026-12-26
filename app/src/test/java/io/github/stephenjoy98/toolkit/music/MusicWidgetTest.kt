package io.github.stephenjoy98.toolkit.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The music widget's pure parts: which layout a size gets, and the colours taken from album art. */
class MusicWidgetTest {
    @Test fun sizesFollowTheMockup() {
        // Phone widths from Android's sizing guide (73n − 16 dp) and heights for one and two rows.
        assertEquals(WidgetSize.ROW_S, WidgetSize.pick(130f, 60f))   // 2×1
        assertEquals(WidgetSize.ROW_M, WidgetSize.pick(203f, 60f))   // 3×1
        assertEquals(WidgetSize.ROW_L, WidgetSize.pick(276f, 60f))   // 4×1
        assertEquals(WidgetSize.ROW_XL, WidgetSize.pick(349f, 60f))  // 5×1
        assertEquals(WidgetSize.TALL_M, WidgetSize.pick(203f, 160f)) // 3×2
        assertEquals(WidgetSize.TALL_L, WidgetSize.pick(276f, 160f)) // 4×2
        assertEquals(WidgetSize.TALL_XL, WidgetSize.pick(349f, 160f))// 5×2
        assertEquals(WidgetSize.ROW_S, WidgetSize.pick(130f, 160f))  // 2×2: too narrow for two rows' layout
    }

    @Test fun hslMatchesKnownColours() {
        assertEquals(0xFFFF0000.toInt(), WidgetColours.hsl(0f, 1f, 0.5f))
        assertEquals(0xFF00FF00.toInt(), WidgetColours.hsl(120f, 1f, 0.5f))
        assertEquals(0xFF0000FF.toInt(), WidgetColours.hsl(240f, 1f, 0.5f))
        assertEquals(0xFF808080.toInt(), WidgetColours.hsl(77f, 0f, 0.5f))
    }

    @Test fun mainHueFindsTheColourNotTheGreyBackground() {
        val orange = 0xFFE8742C.toInt(); val grey = 0xFF505050.toInt()
        val pixels = IntArray(100) { if (it < 30) orange else grey }
        val hue = WidgetColours.mainHue(pixels)
        assertNotNull(hue)
        assertTrue("hue $hue", hue!! in 15f..30f)
    }

    @Test fun greyArtFallsBackToTheTheme() {
        assertNull(WidgetColours.mainHue(IntArray(50) { 0xFF777777.toInt() }))
        assertNull(WidgetColours.fromArt(IntArray(50) { 0xFF202020.toInt() }, dark = true))
    }

    @Test fun darkAndLightKeepTextReadable() {
        for (h in listOf(0f, 60f, 140f, 220f, 300f)) {
            val d = WidgetColours.fromHue(h, dark = true); val l = WidgetColours.fromHue(h, dark = false)
            assertTrue(lum(d.on) - lum(d.bg) > 0.6); assertTrue(lum(l.bg) - lum(l.on) > 0.6)
            assertTrue(lum(d.pill) - lum(d.onPill) > 0.4); assertTrue(lum(l.onPill) - lum(l.pill) > 0.4)
        }
    }

    private fun lum(c: Int): Double = (0.2126 * (c shr 16 and 0xFF) + 0.7152 * (c shr 8 and 0xFF) + 0.0722 * (c and 0xFF)) / 255
}
