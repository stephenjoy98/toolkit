package io.github.stephenjoy98.toolkit.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The Video splitter's arithmetic: cuts, parts, times typed and shown, and part names. */
class SplitPlanTest {
    @Test fun equalPartsLeaveAShortLastOne() {
        // 3:10 in 30 s parts: six of 0:30 and one of 0:10 (the mockup's example).
        val cuts = SplitPlan.equalCuts(190_000, 30_000, mergeShortLast = false)
        assertEquals(listOf(30_000L, 60_000L, 90_000L, 120_000L, 150_000L, 180_000L), cuts)
        val parts = SplitPlan.parts(cuts, 190_000)
        assertEquals(7, parts.size)
        assertEquals("7 parts: six of 0:30, last one 0:10", SplitPlan.summary(parts))
    }

    @Test fun shortLastPartCanJoinTheOneBefore() {
        val cuts = SplitPlan.equalCuts(190_000, 30_000, mergeShortLast = true)
        assertEquals(5, cuts.size)
        assertEquals(40_000L, SplitPlan.parts(cuts, 190_000).last().durationMs)
        // A last part of at least half a chunk stays on its own.
        assertEquals(6, SplitPlan.equalCuts(195_000, 30_000, mergeShortLast = true).size)
    }

    @Test fun exactMultiplesMakeNoEmptyPart() {
        assertEquals(listOf(30_000L, 60_000L), SplitPlan.equalCuts(90_000, 30_000, false))
        assertEquals("3 parts of 0:30", SplitPlan.summary(SplitPlan.parts(listOf(30_000L, 60_000L), 90_000)))
        assertEquals(emptyList<Long>(), SplitPlan.equalCuts(20_000, 30_000, false))
        // A video a few milliseconds longer than 0:20 still reads as equal parts.
        assertEquals("2 parts of 0:10", SplitPlan.summary(SplitPlan.parts(SplitPlan.equalCuts(20_010, 10_000, false), 20_010)))
    }

    @Test fun markersAreSortedAndTooCloseOnesDropped() {
        assertEquals(listOf(42_000L, 95_000L), SplitPlan.clean(listOf(95_000L, 42_000L, 42_050L, 50L, 189_950L), 190_000))
        val parts = SplitPlan.parts(listOf(42_000L, 95_000L, 151_000L), 190_000)
        assertEquals(listOf(42_000L, 53_000L, 56_000L, 39_000L), parts.map { it.durationMs })
        assertEquals(listOf(1, 2, 3, 4), parts.map { it.number })
    }

    @Test fun timesAreShownAndRead() {
        assertEquals("1:35", SplitPlan.clock(95_000))
        assertEquals("1:02:03", SplitPlan.clock(3_723_000))
        assertEquals("1:35.00", SplitPlan.precise(95_000))
        assertEquals("0:07.25", SplitPlan.precise(7_250))
        assertEquals(95_000L, SplitPlan.parse("1:35"))
        assertEquals(95_000L, SplitPlan.parse("95"))
        assertEquals(95_500L, SplitPlan.parse("95,5"))
        assertEquals(95_250L, SplitPlan.parse("1:35.25"))
        assertEquals(3_723_000L, SplitPlan.parse("1:02:03"))
        assertNull(SplitPlan.parse("1:75"))
        assertNull(SplitPlan.parse("abc"))
        assertNull(SplitPlan.parse(""))
    }

    @Test fun partNamesPadAndGrow() {
        assertEquals("Hike to the lake-01.mp4", PartNames.name("Hike to the lake", 1, 4, Numbering.TWO, Separator.DASH))
        assertEquals("Hike to the lake-1.mp4", PartNames.name("Hike to the lake", 1, 4, Numbering.PLAIN, Separator.DASH))
        assertEquals("Hike to the lake_001.mp4", PartNames.name("Hike to the lake", 1, 4, Numbering.THREE, Separator.UNDERSCORE))
        assertEquals("Clip 12.mp4", PartNames.name("Clip", 12, 12, Numbering.TWO, Separator.SPACE))
        // More than 99 parts: -01 becomes -001 so the files still sort in order.
        assertEquals("Clip-001.mp4", PartNames.name("Clip", 1, 120, Numbering.TWO, Separator.DASH))
    }

    @Test fun namesAreSafeAndNeverReplaceAFile() {
        assertEquals("Trip_ day 1", PartNames.base("Trip: day 1.mp4"))
        assertEquals("Video", PartNames.base(".mp4"))
        assertEquals("a-01 (3).mp4", PartNames.unique("a-01.mp4", setOf("a-01.mp4", "a-01 (2).mp4")))
        assertEquals("a-02.mp4", PartNames.unique("a-02.mp4", setOf("a-01.mp4")))
    }
}
