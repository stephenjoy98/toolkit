package io.github.stephenjoy98.toolkit.links

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Tests for the link cleaner, run with `./gradlew testDebugUnitTest`. They use the real bundled ClearURLs list, so
 * if an updated list changes behaviour these tests say so. Add a case here for every bug report about a link.
 */
class LinkCleanerTest {
    private val cleaner = LinkCleaner(ClearUrlsRules.parse(File("src/main/assets/links/clearurls.json").readText()))
    private fun clean(url: String, o: CleanOptions = CleanOptions()) = cleaner.clean(url, o)

    @Test fun removesUtmTags() {
        val r = clean("https://example.com/article?id=7&utm_source=newsletter&utm_medium=email")
        assertEquals("https://example.com/article?id=7", r.cleaned)
        assertEquals(listOf("utm_source", "utm_medium"), r.removed.map { it.name })
        assertTrue(r.removed.all { it.kind == TrackerKind.CAMPAIGN })
        assertEquals("example.com", r.site)
    }

    @Test fun amazonAffiliateAndTracking() {
        val r = clean("https://www.amazon.ca/dp/B0CHX1W1XY?tag=deals-20&ref_=as_li_ss_tl&psc=1&utm_source=newsletter")
        assertEquals("https://www.amazon.ca/dp/B0CHX1W1XY?psc=1", r.cleaned)
        assertTrue(r.removed.any { it.name == "tag" && it.kind == TrackerKind.AFFILIATE })
    }

    @Test fun keepsAffiliateWhenOptionOff() {
        val r = clean("https://www.amazon.ca/dp/B0?tag=deals-20", CleanOptions(affiliate = false))
        assertEquals("https://www.amazon.ca/dp/B0?tag=deals-20", r.cleaned)
    }

    @Test fun youtubeShareId() {
        assertEquals("https://youtu.be/dQw4w9WgXcQ?t=42", clean("https://youtu.be/dQw4w9WgXcQ?si=AbCdEf123&t=42").cleaned)
    }

    @Test fun instagramShareId() {
        val r = clean("https://www.instagram.com/p/C9x2LkS/?igsh=MWZ0cTk2")
        assertEquals("https://www.instagram.com/p/C9x2LkS/", r.cleaned)
        assertEquals(TrackerKind.SHARE, r.removed.single().kind)
    }

    @Test fun facebookClickId() {
        val r = clean("https://example.org/page?fbclid=IwAR0abc")
        assertEquals("https://example.org/page", r.cleaned)
        assertEquals(TrackerKind.ADS, r.removed.single().kind)
    }

    @Test fun unwrapsGoogleRedirect() {
        val r = clean("https://www.google.com/url?q=https%3A%2F%2Fexample.com%2Farticle%3Futm_source%3Dx&sa=D&usg=AOv")
        assertEquals("https://example.com/article", r.cleaned)
        assertEquals(listOf("google.com"), r.unwrapped)
    }

    @Test fun leavesCleanLinksAlone() {
        val url = "https://en.wikipedia.org/wiki/Kotlin_(programming_language)#History"
        val r = clean(url)
        assertFalse(r.changed)
        assertEquals(url, r.cleaned)
    }

    @Test fun cleansLinksInsideText() {
        val r = cleaner.cleanText("Look: https://example.com/a?utm_source=x. And (https://example.com/b?fbclid=1)!")
        assertEquals("Look: https://example.com/a. And (https://example.com/b)!", r.cleaned)
        assertEquals(2, r.removedCount)
    }

    @Test fun wikipediaParenthesesStayInLink() {
        val link = "https://en.wikipedia.org/wiki/Kotlin_(programming_language)"
        assertEquals(listOf(link.indices), TextLinks.find(link))
        assertEquals(listOf(1..link.length), TextLinks.find("($link)"))
    }

    @Test fun changeLinksOptions() {
        val all = CleanOptions(fxBluesky = true, fxTwitter = true, shortenYouTube = true, shortsToVideo = true, musicToYouTube = true)
        assertEquals("https://fxbsky.app/profile/a/post/1", clean("https://bsky.app/profile/a/post/1", all).cleaned)
        assertEquals("https://fxtwitter.com/user/status/1", clean("https://x.com/user/status/1?s=20&t=abc", all).cleaned)
        assertEquals("https://youtu.be/abc?t=5", clean("https://www.youtube.com/watch?v=abc&t=5&si=x", all).cleaned)
        assertEquals("https://youtu.be/xyz", clean("https://youtube.com/shorts/xyz?si=1", all).cleaned)
        assertEquals("https://www.youtube.com/watch?v=q", clean("https://music.youtube.com/watch?v=q", all.copy(shortenYouTube = false)).cleaned)
    }

    @Test fun decodeLetters() {
        val o = CleanOptions(decodeLetters = true)
        assertEquals("https://fr.wikipedia.org/wiki/Wikipédia", clean("https://fr.wikipedia.org/wiki/Wikip%C3%A9dia", o).cleaned)
        // ASCII escapes stay: decoding %2F would change the path.
        assertEquals("https://example.com/a%2Fb?q=a%26b", clean("https://example.com/a%2Fb?q=a%26b", o).cleaned)
    }

    @Test fun amazonTagAdded() {
        val r = clean("https://www.amazon.com/dp/B1?tag=someone-20", CleanOptions(amazonTag = "mine-20"))
        assertEquals("https://www.amazon.com/dp/B1?tag=mine-20", r.cleaned)
    }

    @Test fun ownRules() {
        val o = CleanOptions(extraParams = setOf("session"), skipSites = setOf("keep.me"))
        assertEquals("https://a.com/?x=1", clean("https://a.com/?x=1&session=9", o).cleaned)
        assertEquals("https://keep.me/?utm_source=x", clean("https://keep.me/?utm_source=x", o).cleaned)
    }

    @Test fun sites() {
        assertEquals("amazon.co.uk", Sites.siteOf("www.amazon.co.uk"))
        assertEquals("youtube.com", Sites.siteOf("m.youtube.com"))
        assertEquals("bbc.co.uk", Sites.siteOf("bbc.co.uk"))
        assertEquals("example.ca", Sites.siteOf("a.b.example.ca"))
    }

    @Test fun nothingSkippedInBundledRules() {
        val rules = ClearUrlsRules.parse(File("src/main/assets/links/clearurls.json").readText())
        assertTrue("providers: ${rules.providers.size}", rules.providers.size > 150)
        assertTrue("skipped patterns: ${rules.skippedPatterns}", rules.skippedPatterns < 5)
    }

    /** A real Instagram ad link (user report, 2026-12-13): Northbeam, wm_ and Meta ad IDs aren't in ClearURLs. */
    @Test fun instagramAdLink() {
        val url = "https://ca.vessi.com/collections/season-four?utm_source=ig&utm_medium=paid&utm_campaign=120249861018580326" +
            "&utm_id=120252842085440326&utm_content=120252842658960326&nbt=nb%3Afb%3Aig%3A120249861018580326" +
            "%3A120252842085440326%3A120252842658960326&nb_placement=Instagram_Feed&wm_source=facebook&wm_medium=ads" +
            "&wm_ad_id=120252842658960326&fbclid=PAb21jcAWKv6NleHRuA2FlbQEwAHBkb2YCYWRpZAGr_aem_cSe-vdVpMEaYYzBFE8jp8A" +
            "&campaign_id=120249861018580326&ad_id=120252842658960326&utm_term=120252842085440326&nb_expid_meta=188"
        val r = clean(url)
        assertEquals("https://ca.vessi.com/collections/season-four", r.cleaned)
        assertEquals(15, r.removed.size)
        assertEquals(TrackerKind.ADS, TrackerKinds.kindOf("nb_placement"))
        assertEquals(TrackerKind.CAMPAIGN, TrackerKinds.kindOf("wm_source"))
    }

    /** Parameters a page needs stay, even on a link full of trackers. */
    @Test fun pageParametersStay() {
        val r = clean("https://shop.example.com/products/boot?variant=4012&utm_source=ig&nbt=x&page=2")
        assertEquals("https://shop.example.com/products/boot?variant=4012&page=2", r.cleaned)
    }

    private val strict = CleanOptions(removeAll = true)

    /** "Remove every parameter" takes out names no list knows (Etsy's pro/frs, Booking's aid/label/sid)… */
    @Test fun removeAllCatchesUnknownTrackers() {
        assertEquals("https://www.etsy.com/ca/listing/123/socks", clean("https://www.etsy.com/ca/listing/123/socks?ref=hp&pro=1&frs=1&sts=1", strict).cleaned)
        assertEquals(
            "https://www.booking.com/hotel/ca/f.html?checkin=2026-12-20&checkout=2026-12-22&group_adults=2",
            clean("https://www.booking.com/hotel/ca/f.html?aid=304142&label=gen1&sid=abc&checkin=2026-12-20&checkout=2026-12-22&group_adults=2", strict).cleaned,
        )
    }

    /** …but keeps what pages need: video and time, meeting passwords, sheet tabs, search terms. */
    @Test fun removeAllKeepsWhatPagesNeed() {
        assertEquals("https://youtube.com/watch?v=dQw4w9WgXcQ&t=42", clean("https://youtube.com/watch?v=dQw4w9WgXcQ&si=AbC&t=42", strict).cleaned)
        assertEquals("https://us02web.zoom.us/j/8123?pwd=AbC", clean("https://us02web.zoom.us/j/8123?pwd=AbC", strict).cleaned)
        assertEquals("https://docs.google.com/spreadsheets/d/1A/edit?gid=5", clean("https://docs.google.com/spreadsheets/d/1A/edit?usp=sharing&gid=5", strict).cleaned)
        assertEquals("https://www.google.com/search?q=boots", clean("https://www.google.com/search?q=boots&sca_esv=a&ei=b&oq=bo", strict).cleaned)
    }

    /** Sites the user kept are cleaned the gentler way (known trackers only). */
    @Test fun removeAllSkipsKeptSites() {
        val o = strict.copy(keepParamsSites = setOf("etsy.com"))
        assertEquals("https://www.etsy.com/ca/listing/123/socks?pro=1", clean("https://www.etsy.com/ca/listing/123/socks?ref=hp&pro=1", o).cleaned)
        assertFalse(clean("https://www.etsy.com/x?pro=1").changed)
    }

    /** Strict mode trims product links to the ID, like linkcleaner.app. */
    @Test fun removeAllShortensProductLinks() {
        assertEquals("https://www.amazon.ca/dp/B0CHX1W1XY",
            clean("https://www.amazon.ca/Anker-Charger-Foldable/dp/B0CHX1W1XY/ref=sr_1_3?crid=2M1&keywords=anker&qid=1&th=1", strict).cleaned)
        assertEquals("https://www.bestbuy.com/site/6595698.p",
            clean("https://www.bestbuy.com/site/microsoft-xbox-series-x/6595698.p?skuId=6595698", strict).cleaned)
        assertEquals("https://www.walmart.com/ip/13376108763",
            clean("https://www.walmart.com/ip/Lenovo-LOQ-15-Gaming/13376108763?classType=REGULAR&athbdg=L1800", strict).cleaned)
        // The usual mode leaves paths alone.
        assertEquals("https://www.amazon.ca/Anker-Charger-Foldable/dp/B0CHX1W1XY",
            clean("https://www.amazon.ca/Anker-Charger-Foldable/dp/B0CHX1W1XY/ref=sr_1_3?th=1").cleaned)
    }
}
