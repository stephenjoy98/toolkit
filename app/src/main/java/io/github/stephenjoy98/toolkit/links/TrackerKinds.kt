package io.github.stephenjoy98.toolkit.links

/**
 * The kinds of trackers shown in the recaps ("Kinds of trackers"). Each removed parameter is put in one kind by
 * its name alone ([TrackerKinds.kindOf]), so the same name always lands in the same kind, on every phone and in the
 * community recap. Add new names to the lists in [TrackerKinds]; anything not listed is [OTHER].
 *
 * [key] is stored nowhere (kinds are worked out when the recap is drawn), but it is what the community server and
 * the app agree on if kinds are ever sent; don't rename existing keys.
 */
enum class TrackerKind(val key: String, val label: String, val examples: String, val explanation: String) {
    CAMPAIGN(
        "campaign", "Campaign tags", "utm_source, utm_medium…",
        "Added by newsletters, ads and social posts so the site knows which campaign sent you. Most are named utm_ " +
            "after Urchin, the analytics tool that started them.",
    ),
    SHARE(
        "share", "Share IDs", "si, igsh, share_id…",
        "Added when you tap Share in an app. They tie the link to your account, so the site can see who shared it " +
            "and who opened it.",
    ),
    ADS(
        "ads", "Ad click IDs", "gclid, fbclid, msclkid…",
        "Added when you click an ad or a post, so the ad network can connect your visit to the ad and to you.",
    ),
    AFFILIATE(
        "affiliate", "Affiliate tags", "tag, ref_, campid…",
        "Say who earns a commission if you buy something after opening the link.",
    ),
    EMAIL(
        "email", "Email tracking", "mc_eid, _hsenc, mkt_tok…",
        "Added by email marketing tools so the sender knows exactly which subscriber opened which link.",
    ),
    ANALYTICS(
        "analytics", "Analytics", "_ga, _gl, spm…",
        "Carry analytics IDs from one site to the next so your visits can be joined up across sites.",
    ),
    OTHER(
        "other", "Other", "site-specific",
        "Trackers a single site uses for itself, such as search session IDs and recommendation codes.",
    ),
}

object TrackerKinds {
    // Names are compared in lower case. Prefixes end with "_" or are clear enough on their own.
    private val CAMPAIGN_PREFIXES = listOf("utm_", "mtm_", "pk_", "itm_", "hmb_", "otm_", "vn_", "stm_", "matomo_", "piwik_", "wm_", "cmp_", "cm_")
    private val CAMPAIGN = setOf("cmpid", "campaign", "camp", "echobox", "cid", "ncid", "ocid", "cmp", "icid", "intcmp")

    private val SHARE = setOf(
        "si", "igsh", "igshid", "share_id", "shareid", "share", "sharer", "feature", "pp", "mibextid", "s", "t",
        "ref_src", "ref_url", "src", "rdid", "sender_device", "is_from_webapp", "share_app_id", "share_link_id",
        "_r", "context", "sh", "social_share", "share_source", "sharesource", "share_medium",
    )

    private val ADS = setOf(
        "gclid", "gclsrc", "gbraid", "wbraid", "dclid", "fbclid", "msclkid", "yclid", "twclid", "ttclid", "li_fat_id",
        "rb_clickid", "srsltid", "gad_source", "gad_campaignid", "epik", "irclickid", "obclid", "scclid", "aaxitk",
        "hsa_cr_id", "adid", "ad_id", "_ttp", "wickedid", "zanpid", "cjevent", "dicbo",
        "adset_id", "adset_name", "ad_name", "adgroupid", "adgroup_id", "creativeid", "creative_id", "placement_id",
        "campaign_id", "campaign_name", "sccid", "rdt_cid", "nbt",
    )
    private val ADS_PREFIXES = listOf("hsa_", "fb_action_", "fb_", "action_", "nb_")

    private val AFFILIATE = setOf(
        "tag", "ascsubtag", "ref", "ref_", "referrer", "referral", "referral_code", "campid", "linkcode", "creativeasin",
        "creative", "affiliate", "affid", "aff_id", "aff", "clickref", "partner", "partnerid", "subid", "sub_id",
        "linkid", "mkcid", "mkrid", "mkevt", "toolid", "customid", "afftrack", "clickid",
    )
    private val AFFILIATE_PREFIXES = listOf("aff_", "afsrc")

    private val EMAIL = setOf(
        "mc_eid", "mc_cid", "mc_tc", "_hsenc", "_hsmi", "__hssc", "__hstc", "__hsfp", "hsctatracking", "mkt_tok",
        "ml_subscriber", "ml_subscriber_hash", "vero_conv", "vero_id", "oly_anon_id", "oly_enc_id", "os_ehash",
        "sc_cid", "sc_campaign", "et_rid", "et_cid", "ecid", "elqtrackid", "elqtrack", "elq", "elqcampaignid",
        "bm_mid", "s_kwcid", "trk_msg", "trk_contact", "trk_sid", "e_id", "lid", "mbid", "rmid", "rrid",
    )

    private val ANALYTICS = setOf(
        "_ga", "_gl", "spm", "_openstat", "s_cid", "wt_mc", "wtmc", "wt_zmc", "wtrid", "scm", "tracking_source",
        "ceneo_spo", "__twitter_impression", "gs_l", "_branch_match_id", "_branch_referrer", "ga_source",
        "ga_medium", "ga_campaign", "ga_content", "ga_term", "trackingid", "tracking", "track", "trk", "trkid",
        "pf_rd_r", "pf_rd_p", "pd_rd_r", "pd_rd_w", "pd_rd_wg", "pd_rd_i",
    )
    private val ANALYTICS_PREFIXES = listOf("ga_", "trk_", "_branch_", "pf_rd_", "pd_rd_")

    /** The kind of tracker a parameter name belongs to. [fromReferralList] is true for ClearURLs' affiliate list. */
    fun kindOf(name: String, fromReferralList: Boolean = false): TrackerKind {
        val n = name.lowercase().removePrefix("?").removePrefix("%3f")
        return when {
            n in EMAIL -> TrackerKind.EMAIL
            n in ADS || ADS_PREFIXES.any(n::startsWith) -> TrackerKind.ADS
            fromReferralList || n in AFFILIATE || AFFILIATE_PREFIXES.any(n::startsWith) -> TrackerKind.AFFILIATE
            n in CAMPAIGN || CAMPAIGN_PREFIXES.any(n::startsWith) -> TrackerKind.CAMPAIGN
            n in SHARE -> TrackerKind.SHARE
            n in ANALYTICS || ANALYTICS_PREFIXES.any(n::startsWith) -> TrackerKind.ANALYTICS
            else -> TrackerKind.OTHER
        }
    }
}

/** Short, human names for where a link points, used for counting ("Top sites"). */
object Sites {
    /** Second-level labels used under country domains: amazon.co.uk, bbc.com.au, gov.on.ca... */
    private val SECOND_LEVEL = setOf("co", "com", "org", "net", "gov", "ac", "edu", "ne", "or", "go", "gob", "nic", "mil")

    /**
     * The site a link belongs to: `https://www.amazon.co.uk/dp/1` -> `amazon.co.uk`, `m.youtube.com` ->
     * `youtube.com`. This is a short approximation of the Public Suffix List (it keeps three labels when the
     * second-to-last is a common second-level label under a two-letter country code); good enough for counting, and
     * it never needs downloading.
     */
    fun siteOf(host: String): String {
        val labels = host.lowercase().trimEnd('.').split('.').filter { it.isNotEmpty() }
        if (labels.size <= 2 || labels.all { it.all(Char::isDigit) }) return labels.joinToString(".")
        val last = labels.last()
        val keep = if (last.length == 2 && labels[labels.size - 2] in SECOND_LEVEL) 3 else 2
        return labels.takeLast(keep).joinToString(".")
    }
}

/** Finds links inside copied text, so "Look at this: https://x.com/a?s=20 !" is cleaned too. */
object TextLinks {
    private val LINK = Regex("""https?://[^\s<>"'`{}|\\^]+""", RegexOption.IGNORE_CASE)

    /** Ranges of every `http(s)://` link in [text], without trailing punctuation that belongs to the sentence. */
    fun find(text: String): List<IntRange> = LINK.findAll(text).map { m ->
        var end = m.range.last
        while (end > m.range.first) {
            val c = text[end]
            val trim = when (c) {
                '.', ',', ';', ':', '!', '?', '\'', '"', '*' -> true
                // A closing bracket belongs to the link only if the link also has the opening one (Wikipedia links).
                ')' -> text.substring(m.range.first, end).count { it == '(' } <= text.substring(m.range.first, end).count { it == ')' }
                ']' -> !text.substring(m.range.first, end).contains('[')
                else -> false
            }
            if (!trim) break
            end--
        }
        m.range.first..end
    }.toList()
}
