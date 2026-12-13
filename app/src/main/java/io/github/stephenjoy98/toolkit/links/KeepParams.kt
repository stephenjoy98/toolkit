package io.github.stephenjoy98.toolkit.links

/**
 * Parameters that "Remove every parameter" ([CleanOptions.removeAll]) keeps, because pages need them to show the
 * right thing: which video, which search, which product variant, which page of results, which meeting.
 *
 * Strict mode works the other way round from the tracker lists: everything goes except what's named here. That
 * catches trackers nobody has listed yet (the way linkcleaner.app works), at the risk of breaking a site that needs
 * a name not listed. The user can then keep a site's parameters from the result card
 * ([CleanOptions.keepParamsSites]); if that happens for a well-known site, add its names to [SITES] here.
 *
 * Several site entries come from link-cleaner-js (the engine behind linkcleaner.app, MIT licence, by Corbin
 * Davenport): Xiaohongshu, Webtoons, Apple Weather alerts, Reddit media, Lenovo bundles, Facebook stories.
 *
 * Names are compared in lower case. [EVERYWHERE] applies to every site; [SITES] adds names for one site, keyed by
 * [Sites.siteOf] (`"youtube.com"`), with `"google."` matching every Google country domain.
 */
object KeepParams {
    /** Kept on every site: content IDs, search terms, paging, product options, and sign-in/meeting secrets. */
    val EVERYWHERE: Set<String> = setOf(
        // Which item.
        "id", "p", "pid", "page_id", "post", "article", "item", "product", "sku", "variant", "code", "slug", "v",
        // Search and lists.
        "q", "query", "search", "keyword", "keywords", "k", "term", "category", "cat", "filter", "sort", "order",
        "page", "pg", "start", "offset", "limit", "tab", "view", "mode", "type", "list", "index", "gid",
        // Product options.
        "size", "color", "colour", "style", "qty", "quantity",
        // Dates and trips (calendars, flights, hotels).
        "date", "year", "month", "day", "from", "to", "checkin", "checkout", "adults", "children",
        // Language.
        "lang", "locale", "hl",
        // Secrets a link needs to work: password resets, magic sign-in links, file shares, meetings.
        "token", "key", "auth", "signature", "sig", "expires", "state", "pwd", "password", "invite", "e", "dl",
    )

    /** Extra names one site needs. */
    val SITES: Map<String, Set<String>> = mapOf(
        "youtube.com" to setOf("t", "time_continue"),
        "youtu.be" to setOf("t"),
        "google." to setOf("tbm", "udm", "tbs", "cid", "api", "destination", "origin", "travelmode", "ll", "z"),
        "amazon." to setOf("i", "node", "rh", "keywords", "field-keywords"),
        "ebay." to setOf("_nkw", "_sacat", "_pgn", "hash"),
        "wikipedia.org" to setOf("title", "oldid", "diff", "curid", "action", "redirect"),
        "facebook.com" to setOf("story_fbid", "fbid", "set", "sk"),
        "linkedin.com" to setOf("currentjobid", "geoid"),
        "reddit.com" to setOf("context", "url"),
        "xiaohongshu.com" to setOf("xsec_token"),
        "webtoons.com" to setOf("title_no", "episode_no"),
        "lenovo.com" to setOf("bundleid"),
        "github.com" to setOf("ref", "plain", "w", "line"),
        "spotify.com" to setOf("highlight"),
        "zoom.us" to setOf("uname"),
        "apple.com" to setOf("i", "ls", "party", "ids"),
        "booking.com" to setOf("group_adults", "group_children", "no_rooms", "req_adults", "req_children", "dest_id", "ss"),
        "airbnb." to setOf("adults", "children", "infants", "check_in", "check_out", "guests"),
        "expedia." to setOf("chkin", "chkout", "rm1", "regionid", "destination", "startdate", "enddate"),
    )

    /** Whether strict mode keeps the parameter [name] on [site]. */
    fun keeps(site: String, name: String): Boolean {
        val n = name.lowercase()
        if (n in EVERYWHERE) return true
        return SITES.any { (key, names) ->
            val matches = if (key.endsWith(".")) site.startsWith(key) || site.contains(".$key") else site == key
            matches && n in names
        }
    }
}
