package io.github.stephenjoy98.toolkit.links

/**
 * Toolkit's own tracker list, applied to every site on top of the ClearURLs rules whenever "Trackers" is on.
 *
 * Why it exists: ClearURLs removes only parameter names it knows, and its global list is short (utm_, fbclid, gclid
 * and a few dozen more). Ads, especially from Meta, arrive with names it doesn't know (Northbeam's `nbt` and `nb_…`,
 * `wm_source`, `campaign_id`, `ad_id`…), so those stayed in links (user report, 2026-12-13). The names here were
 * gathered from ad networks', email tools' and analytics tools' documentation and from real links.
 *
 * How to add a name: put a regular expression for the whole parameter name in [PATTERNS] (matched case-insensitively,
 * as `^(?:pattern)$`), add a test to `LinkCleanerTest`, and if it belongs to a kind other than "Other", add it to
 * [TrackerKinds] too. Only add names that are trackers on every site: a name some site needs to show the right page
 * (`id`, `page`, `variant`, `q`) must never go here.
 */
object ToolkitRules {
    val PATTERNS: List<String> = listOf(
        // Campaign tags beyond ClearURLs' utm_: Matomo/Piwik, Adobe, generic "wm_", "campaign_".
        "utm_[a-z0-9_]+", "pk_[a-z_]+", "piwik_[a-z_]+", "matomo_[a-z_]+", "mtm_[a-z_]+", "wm_[a-z_]+",
        "campaign_(?:id|name|source|medium)", "cmp_[a-z_]+", "cm_mmc", "cm_ven", "cm_cat", "cm_ite", "cm_pla",
        // Ad networks: click IDs and Meta/TikTok/Snap ad parameters.
        "ad_id", "adset_id", "adset_name", "ad_name", "adgroup_?id", "creative_?id", "placement_id",
        "gbraid", "wbraid", "gad_source", "gad_campaignid", "gclsrc", "ttclid", "li_fat_id", "epik", "scclid",
        "sccid", "rdt_cid", "irclickid", "obclid", "cjevent", "_ttp", "aaxitk", "mibextid",
        // Northbeam (attribution for Meta, Google and TikTok ads).
        "nbt", "nb_[a-z0-9_]+",
        // Email tools: HubSpot, Mailchimp, Marketo, Klaviyo, Salesforce, Braze, Iterable, Sendinblue.
        "_hsmi", "hsa_[a-z_]+", "_kx", "klaviyo_?id", "et_rid", "et_cid", "elq[a-z_]*", "sfmc_[a-z_]+",
        "trk_[a-z_]+", "bsft_[a-z_]+", "_bta_[a-z_]+", "ss_(?:source|campaign_id|campaign_name|email_id)", "mc_[a-z]+",
        // Analytics hand-offs: Branch, Adobe, Yandex, Snowplow, Segment, Hotjar.
        "_branch_match_id", "_branch_referrer", "s_kwcid", "ef_id", "ysclid", "_sp", "ajs_[a-z_]+", "hj_[a-z_]+",
        "trkid", "trackingid", "web_id", "__vfz", "sclient", "cmp",
        // Google Docs/Drive "shared via" marker.
        "usp",
        // Share and referral codes apps add to links.
        "igshid", "igsh", "share_(?:id|source|medium|app_id|link_id)", "sender_device", "is_from_webapp",
    )

    /** [PATTERNS], compiled. */
    val regexes: List<Regex> = PATTERNS.map { Regex("^(?:$it)$", RegexOption.IGNORE_CASE) }

    /** Whether [name] is on Toolkit's own list. */
    fun matches(name: String): Boolean = regexes.any { it.matches(name) }
}
