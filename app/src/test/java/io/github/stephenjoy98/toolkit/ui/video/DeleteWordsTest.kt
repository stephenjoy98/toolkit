package io.github.stephenjoy98.toolkit.ui.video

import org.junit.Assert.assertEquals
import org.junit.Test

/** "Deletes in …" on the Done screen: rounded the way people say it, never "0 min". */
class DeleteWordsTest {
    @Test fun minutes() {
        assertEquals("5 min", inWords(5 * 60_000L - 300))
        assertEquals("1 min", inWords(10_000))
        assertEquals("1 min", inWords(-5_000))
        assertEquals("59 min", inWords(59 * 60_000L - 1))
    }

    @Test fun hoursAndDays() {
        assertEquals("1 h", inWords(60 * 60_000L))
        assertEquals("23 h", inWords(23 * 3_600_000L))
        assertEquals("1 day", inWords(24 * 3_600_000L - 1_000))
        assertEquals("7 days", inWords(7 * 24 * 3_600_000L - 1_000))
    }
}
