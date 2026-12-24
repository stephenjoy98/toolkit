package io.github.stephenjoy98.toolkit.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "By size": every part stays under the limit, busy scenes get shorter parts, fast cuts land on keyframes. */
class SizePlanTest {
    private fun map(vararg perSecond: Long, keyEveryMs: Long = 2000): SizePlan.ByteMap {
        val steps = perSecond.size * 10
        val bytes = LongArray(steps) { perSecond[it / 10] / 10 }
        val duration = perSecond.size * 1000L
        return SizePlan.ByteMap(duration, bytes, (0 until duration step keyEveryMs).toList().toLongArray(), true)
    }

    private fun sizes(m: SizePlan.ByteMap, cuts: List<Long>) =
        SplitPlan.parts(cuts, m.durationMs).map { m.between(it.startMs, it.endMs) }

    @Test fun everyPartUnderTheLimit() {
        val m = map(*LongArray(60) { 1_000_000 })   // 60 s at 1 MB/s
        for (exact in listOf(true, false)) {
            val cuts = SizePlan.cuts(m, 10_000_000, exact)
            assertTrue(sizes(m, cuts).all { it <= 10_000_000 })
            assertTrue(cuts.size >= 6)
        }
    }

    @Test fun busySceneGetsShorterParts() {
        val m = map(*(LongArray(20) { 500_000 } + LongArray(20) { 2_000_000 }))
        val cuts = SizePlan.cuts(m, 5_000_000, exact = true)
        val parts = SplitPlan.parts(cuts, m.durationMs)
        assertTrue(parts.first().durationMs > parts[parts.size - 2].durationMs)
        assertTrue(sizes(m, cuts).all { it <= 5_000_000 })
    }

    @Test fun fastCutsLandOnKeyframes() {
        val m = map(*LongArray(30) { 1_000_000 })
        val cuts = SizePlan.cuts(m, 7_000_000, exact = false)
        assertTrue(cuts.isNotEmpty())
        assertTrue(cuts.all { it % 2000 == 0L })
        assertTrue(sizes(m, cuts).all { it <= 7_000_000 })
    }

    @Test fun smallVideoIsNotCut() {
        val m = map(1_000_000, 1_000_000)
        assertEquals(emptyList<Long>(), SizePlan.cuts(m, 10_000_000, exact = true))
    }
}
