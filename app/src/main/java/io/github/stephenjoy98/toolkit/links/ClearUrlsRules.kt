package io.github.stephenjoy98.toolkit.links

import org.json.JSONObject

/**
 * The ClearURLs rule list (https://github.com/ClearURLs/Rules, LGPL-3.0), which says what to strip from links on
 * about 200 sites. A copy ships in `assets/links/clearurls.json`; [RulesStore] swaps in a newer download when the
 * user allows weekly updates.
 *
 * File format (`data.min.json`): `{"providers": {"<name>": Provider, ...}}` where each provider has
 *
 * | field              | meaning                                                                          |
 * |--------------------|----------------------------------------------------------------------------------|
 * | `urlPattern`       | regex; the provider applies to links it matches (`globalRules` matches all)       |
 * | `rules`            | regexes for parameter names to remove (whole-name match, case-insensitive)        |
 * | `referralMarketing`| like `rules`, but affiliate/referral tags; removed only when that option is on    |
 * | `rawRules`         | regexes removed from the whole link text, for trackers that aren't `key=value`    |
 * | `exceptions`       | regexes; a link matching one is left alone by this provider                       |
 * | `redirections`     | regexes whose first group is the real destination (`google.com/url?q=(...)`)      |
 * | `completeProvider` | "block the whole site" in the browser add-on; ignored here: we only edit links    |
 *
 * The patterns are written for JavaScript. Java's regex dialect accepts almost all of them; any that don't compile
 * are skipped (and counted in [skippedPatterns]) rather than failing the whole list.
 */
class ClearUrlsRules(val providers: List<Provider>, val skippedPatterns: Int) {

    class Provider(
        val name: String,
        val urlPattern: Regex,
        val rules: List<Regex>,
        val referralMarketing: List<Regex>,
        val rawRules: List<Regex>,
        val exceptions: List<Regex>,
        val redirections: List<Regex>,
    ) {
        fun appliesTo(url: String) = urlPattern.containsMatchIn(url) && exceptions.none { it.containsMatchIn(url) }
    }

    companion object {
        /** Parses the ClearURLs JSON. Throws if it isn't the expected shape, so a broken download is never used. */
        fun parse(json: String): ClearUrlsRules {
            val providersJson = JSONObject(json).getJSONObject("providers")
            var skipped = 0
            fun regex(pattern: String, wholeName: Boolean): Regex? = try {
                // ClearURLs builds parameter rules as new RegExp("^" + rule + "$", "i") and the rest with "i".
                Regex(if (wholeName) "^(?:$pattern)$" else pattern, RegexOption.IGNORE_CASE)
            } catch (e: Exception) {
                skipped++
                null
            }
            fun list(o: JSONObject, key: String, wholeName: Boolean = false): List<Regex> {
                val a = o.optJSONArray(key) ?: return emptyList()
                return (0 until a.length()).mapNotNull { regex(a.getString(it), wholeName) }
            }
            val providers = providersJson.keys().asSequence().mapNotNull { name ->
                val p = providersJson.getJSONObject(name)
                val pattern = regex(p.optString("urlPattern", ""), false) ?: return@mapNotNull null
                Provider(
                    name = name,
                    urlPattern = pattern,
                    rules = list(p, "rules", wholeName = true),
                    referralMarketing = list(p, "referralMarketing", wholeName = true),
                    rawRules = list(p, "rawRules"),
                    exceptions = list(p, "exceptions"),
                    redirections = list(p, "redirections"),
                )
            }.toList()
            require(providers.size >= 20) { "Only ${providers.size} providers: not a ClearURLs rule list" }
            return ClearUrlsRules(providers, skipped)
        }
    }
}
