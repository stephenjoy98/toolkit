package io.github.stephenjoy98.toolkit.picker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The picker's clean-up deletes handed-over pictures once they're over an hour old, and never a newer one. */
class PickedPictureTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun deletesOnlyFilesOverAnHourOld() {
        val now = 1_800_000_000_000L
        val dir = tmp.newFolder("picked")
        fun file(name: String, ageMs: Long) = dir.resolve(name).apply { writeText("x"); setLastModified(now - ageMs) }
        val old = file("picture-old.jpg", PickedPicture.KEEP_MS + 60_000)
        val justOver = file("picture-just-over.jpg", PickedPicture.KEEP_MS + 1_000)
        val recent = file("picture-recent.jpg", 5 * 60_000)
        val almost = file("camera-almost.jpg", PickedPicture.KEEP_MS - 1_000)

        assertEquals(2, PickedPicture.deleteOld(dir, now))
        assertFalse(old.exists()); assertFalse(justOver.exists())
        assertTrue(recent.exists()); assertTrue(almost.exists())
    }

    @Test fun emptyOrMissingFolderIsFine() {
        assertEquals(0, PickedPicture.deleteOld(tmp.newFolder("empty")))
        assertEquals(0, PickedPicture.deleteOld(tmp.root.resolve("not-there")))
    }
}
