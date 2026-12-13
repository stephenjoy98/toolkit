package io.github.stephenjoy98.toolkit.links

/**
 * What the user turned on in Link cleaner settings. Defaults match a fresh install: remove trackers, affiliate tags
 * and redirects; leave everything under "Change links" off.
 */
data class CleanOptions(
    /** Remove ClearURLs' tracker parameters (`rules` and `rawRules`). */
    val trackers: Boolean = true,
    /** Remove ClearURLs' `referralMarketing` parameters (Amazon `tag=`, ...). */
    val affiliate: Boolean = true,
    /** Follow ClearURLs `redirections`: `google.com/url?q=X` becomes X. */
    val unwrapRedirects: Boolean = true,
    /** bsky.app -> fxbsky.app (FxBluesky, rich previews in chat apps). */
    val fxBluesky: Boolean = false,
    /** x.com / twitter.com -> fxtwitter.com (FxEmbed, rich previews in chat apps). */
    val fxTwitter: Boolean = false,
    /** youtube.com/watch?v=ID -> youtu.be/ID. */
    val shortenYouTube: Boolean = false,
    /** youtube.com/shorts/ID -> youtube.com/watch?v=ID. */
    val shortsToVideo: Boolean = false,
    /** music.youtube.com -> www.youtube.com. */
    val musicToYouTube: Boolean = false,
    /** `%C3%A9` -> `é` (only non-Latin letters, see [Percent.decodeLetters]). */
    val decodeLetters: Boolean = false,
    /** If set, added as `tag=` to cleaned Amazon links (the user's own affiliate ID). */
    val amazonTag: String? = null,
    /** The user's own rules: extra parameter names to remove (exact names, case-insensitive). */
    val extraParams: Set<String> = emptySet(),
    /** The user's own rules: sites (as [Sites.siteOf] names them) to leave exactly as they are. */
    val skipSites: Set<String> = emptySet(),
    /**
     * "Remove every parameter": take out every query parameter except those [KeepParams] says a page needs, like
     * linkcleaner.app. Catches trackers no list knows yet, but can break a site that needs an unlisted name. Off by
     * default.
     */
    val removeAll: Boolean = false,
    /** Sites where [removeAll] doesn't apply (the result card's "Link broken? Keep parameters on …"). */
    val keepParamsSites: Set<String> = emptySet(),
)

/** One parameter taken out of a link, with its kind for the recap. */
data class RemovedParam(val name: String, val kind: TrackerKind)

/** What happened to one link. [cleaned] equals [original] when nothing needed doing. */
data class CleanResult(
    val original: String,
    val cleaned: String,
    val removed: List<RemovedParam>,
    /** Hosts of redirect links that were unwrapped, outermost first (`google.com`, ...). */
    val unwrapped: List<String>,
    /** Readable notes for "Change links" options that applied, e.g. "Shortened YouTube link". */
    val changes: List<String>,
    /** The site the cleaned link points to ([Sites.siteOf]), for counting. */
    val site: String,
) {
    val changed: Boolean get() = cleaned != original
}

/** The result of cleaning every link in a piece of copied text. */
data class TextCleanResult(val original: String, val cleaned: String, val links: List<CleanResult>) {
    val changed: Boolean get() = cleaned != original
    val removedCount: Int get() = links.sumOf { it.removed.size }
}

/**
 * Cleans links. Pure Kotlin with no Android calls, so it can be tested on any JVM (see `app/src/test`).
 *
 * Order of work for one link (mirrors the ClearURLs add-on, then adds Toolkit's extras):
 * 1. If the link's site is in [CleanOptions.skipSites], stop.
 * 2. Redirects: if a provider's `redirections` pattern matches, replace the link with the decoded destination and
 *    start again from 1 with the new link (at most [MAX_REDIRECTS] times).
 * 3. `rawRules`: cut matching text out of the whole link.
 * 4. Query and `#key=value` fragment parameters whose name matches a provider's `rules`, Toolkit's own list
 *    ([ToolkitRules]), the user's [CleanOptions.extraParams], or (when [CleanOptions.affiliate] is on) a provider's
 *    `referralMarketing` are removed.
 *    With [CleanOptions.removeAll], every other query parameter goes too, unless [KeepParams] keeps it or the site
 *    is in [CleanOptions.keepParamsSites]. `#fragment` parameters are left to the lists (web apps keep state there).
 * 5. "Change links" options ([LinkTransforms]) in a fixed order, then the Amazon tag.
 */
class LinkCleaner(private val rules: ClearUrlsRules) {

    fun clean(url: String, options: CleanOptions = CleanOptions()): CleanResult {
        val removed = mutableListOf<RemovedParam>()
        val unwrapped = mutableListOf<String>()
        var current = url.trim()

        // Steps 1-2: unwrap redirects, re-checking the new link each time.
        repeat(MAX_REDIRECTS) {
            if (skipped(current, options)) return result(url, current, removed, unwrapped, emptyList())
            if (!options.unwrapRedirects) return@repeat
            val target = redirectTarget(current) ?: return@repeat
            unwrapped += UrlParts.parse(current)?.host?.let(Sites::siteOf) ?: "?"
            current = target
        }
        if (skipped(current, options)) return result(url, current, removed, unwrapped, emptyList())

        val providers = rules.providers.filter { it.appliesTo(current) }

        // Step 3: raw rules work on the text of the link.
        if (options.trackers) {
            for (p in providers) for (raw in p.rawRules) {
                val next = raw.replace(current, "")
                if (next != current && UrlParts.parse(next) != null) current = next
            }
        }

        // Step 4: parameters.
        var parts = UrlParts.parse(current) ?: return result(url, current, removed, unwrapped, emptyList())
        fun reason(name: String): RemovedParam? {
            if (options.trackers) {
                if (name.lowercase() in options.extraParams) return RemovedParam(name, TrackerKinds.kindOf(name))
                if (providers.any { p -> p.rules.any { it.matches(name) } }) return RemovedParam(name, TrackerKinds.kindOf(name))
                if (ToolkitRules.matches(name)) return RemovedParam(name, TrackerKinds.kindOf(name))
            }
            if (options.affiliate && providers.any { p -> p.referralMarketing.any { it.matches(name) } }) {
                return RemovedParam(name, TrackerKinds.kindOf(name, fromReferralList = true))
            }
            return null
        }
        val site = Sites.siteOf(parts.host)
        val strict = options.removeAll && site !in options.keepParamsSites
        fun filter(params: List<UrlParts.Param>, inQuery: Boolean): List<UrlParts.Param> = params.filter { param ->
            val why = reason(param.key)
                ?: if (inQuery && strict && param.key.isNotEmpty() && !KeepParams.keeps(site, param.key)) {
                    RemovedParam(param.key, TrackerKinds.kindOf(param.key))
                } else null
            if (why != null) removed += why
            why == null
        }
        parts = parts.copy(query = filter(parts.query, true), fragmentParams = parts.fragmentParams?.let { filter(it, false) })

        // Step 5: the user's "Change links" options (and, in strict mode, shorter product links).
        val changes = mutableListOf<String>()
        if (strict) parts = ProductPaths.shorten(parts, changes)
        parts = LinkTransforms.apply(parts, options, changes)
        current = parts.toString()
        if (options.decodeLetters) {
            val decoded = Percent.decodeLetters(current)
            if (decoded != current) { current = decoded; changes += "Decoded letters" }
        }
        return result(url, current, removed, unwrapped, changes)
    }

    /** Cleans every link inside [text], leaving the words around them alone. */
    fun cleanText(text: String, options: CleanOptions = CleanOptions()): TextCleanResult {
        val ranges = TextLinks.find(text)
        if (ranges.isEmpty()) return TextCleanResult(text, text, emptyList())
        val results = mutableListOf<CleanResult>()
        val out = StringBuilder()
        var at = 0
        for (r in ranges) {
            out.append(text, at, r.first)
            val res = clean(text.substring(r), options)
            results += res
            out.append(res.cleaned)
            at = r.last + 1
        }
        out.append(text, at, text.length)
        return TextCleanResult(text, out.toString(), results)
    }

    /** The destination of a redirect link, or null when [url] isn't one ClearURLs knows. */
    private fun redirectTarget(url: String): String? {
        for (p in rules.providers) {
            if (!p.appliesTo(url)) continue
            for (r in p.redirections) {
                val raw = r.find(url)?.groups?.get(1)?.value ?: continue
                val target = Percent.decode(raw)
                if (UrlParts.parse(target) != null) return target
            }
        }
        return null
    }

    private fun skipped(url: String, options: CleanOptions): Boolean {
        if (options.skipSites.isEmpty()) return false
        val host = UrlParts.parse(url)?.host ?: return false
        return Sites.siteOf(host) in options.skipSites
    }

    private fun result(original: String, cleaned: String, removed: List<RemovedParam>, unwrapped: List<String>, changes: List<String>) =
        CleanResult(
            original = original,
            cleaned = cleaned,
            removed = removed,
            unwrapped = unwrapped,
            changes = changes,
            site = UrlParts.parse(cleaned)?.host?.let(Sites::siteOf) ?: "",
        )

    companion object {
        /** Redirect links can be nested (an ad link inside a Google link); give up after this many. */
        const val MAX_REDIRECTS = 5
    }
}

/**
 * The "Change links" options. Each one is a small, separate rewrite of [UrlParts] so they're easy to add to:
 * write a function here, add its switch to [CleanOptions], call it from [apply], and add a row in
 * `ui/links/LinkSettingsScreen.kt`.
 */
/**
 * "Remove every parameter" also trims product links to their ID, the way link-cleaner-js (linkcleaner.app's engine,
 * MIT licence) does: the words in the path are only there for search engines, and the shop finds the product by its
 * ID. `amazon.ca/Anker-Charger/dp/B0CHX1W1XY/ref=sr_1_3` becomes `amazon.ca/dp/B0CHX1W1XY`.
 */
object ProductPaths {
    private val AMAZON = Regex("""(?:/dp/|/gp/product/|/product/|/d/)([A-Za-z0-9]{10})(?:[/?]|$)""")
    private val BEST_BUY = Regex("""/(\d+)\.p(?:$|[/?])""")
    private val WALMART = Regex("""/ip/(?:[^/]+/)?(\d+)(?:$|[/?])""")

    fun shorten(p: UrlParts, changes: MutableList<String>): UrlParts {
        val site = Sites.siteOf(p.host)
        val path = when {
            site.startsWith("amazon.") -> AMAZON.find(p.path)?.let { "/dp/" + it.groupValues[1] }
            site == "bestbuy.com" || site == "bestbuy.ca" -> BEST_BUY.find(p.path)?.let { "/site/" + it.groupValues[1] + ".p" }
            site == "walmart.com" || site == "walmart.ca" -> WALMART.find(p.path)?.let { "/ip/" + it.groupValues[1] }
            else -> null
        }
        if (path == null || path == p.path) return p
        changes += "Shortened product link"
        return p.copy(path = path)
    }
}

object LinkTransforms {
    private val TWITTER_HOSTS = setOf("x.com", "twitter.com", "www.x.com", "www.twitter.com", "mobile.twitter.com", "mobile.x.com")
    private val YOUTUBE_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com")

    fun apply(start: UrlParts, o: CleanOptions, changes: MutableList<String>): UrlParts {
        var p = start
        if (o.fxBluesky && p.host in setOf("bsky.app", "www.bsky.app")) {
            p = p.withHost("fxbsky.app"); changes += "Bluesky link → FxBluesky"
        }
        if (o.fxTwitter && p.host in TWITTER_HOSTS) {
            p = p.withHost("fxtwitter.com"); changes += "X link → FxTwitter"
        }
        if (o.musicToYouTube && p.host == "music.youtube.com") {
            p = p.withHost("www.youtube.com"); changes += "YouTube Music → YouTube"
        }
        if (o.shortsToVideo && p.host in YOUTUBE_HOSTS && p.path.startsWith("/shorts/")) {
            val id = p.path.removePrefix("/shorts/").substringBefore('/')
            if (id.isNotEmpty()) {
                p = p.copy(path = "/watch", query = listOf(UrlParts.Param("v", id)) + p.query)
                changes += "Shorts → normal video"
            }
        }
        if (o.shortenYouTube && p.host in YOUTUBE_HOSTS && p.path == "/watch") {
            val v = p.query.firstOrNull { it.key == "v" }?.rawValue
            if (!v.isNullOrEmpty()) {
                p = p.copy(scheme = "https", authority = "youtu.be", path = "/$v", query = p.query.filter { it.key != "v" })
                changes += "Shortened YouTube link"
            }
        }
        val tag = o.amazonTag?.trim().orEmpty()
        if (tag.isNotEmpty() && Sites.siteOf(p.host).let { it.startsWith("amazon.") }) {
            p = p.copy(query = p.query.filter { !it.key.equals("tag", ignoreCase = true) } + UrlParts.Param("tag", tag))
            changes += "Added your Amazon tag"
        }
        return p
    }
}
