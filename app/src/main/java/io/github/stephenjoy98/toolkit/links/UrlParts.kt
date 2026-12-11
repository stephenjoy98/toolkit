package io.github.stephenjoy98.toolkit.links

/**
 * A link split into its parts without decoding or re-encoding anything, so the parts we keep come back out exactly
 * as they went in. `java.net.URI` is not used because it rejects many links that work fine in a browser (spaces,
 * `|`, unencoded non-Latin letters, `[` in query keys...).
 *
 *     https://www.example.com:8080/a/b?x=1&y=2#top
 *     \___/   \__________________/\__/ \_____/ \_/
 *     scheme        authority     path  query  fragment
 *
 * The query and the fragment are kept as lists of [Param]s so single parameters can be removed or added.
 * A fragment that doesn't look like `key=value&...` (for example `#section-2`) is kept as plain text in
 * [fragmentText] and never touched.
 */
data class UrlParts(
    val scheme: String,
    val authority: String,
    val path: String,
    val query: List<Param>,
    val fragmentParams: List<Param>?,
    val fragmentText: String?,
) {
    /** One `key=value` pair, exactly as written in the link (still percent-encoded). [value] is null for a bare `key`. */
    data class Param(val rawKey: String, val rawValue: String?) {
        /** The key decoded for matching against rules, e.g. `utm%5Fsource` -> `utm_source`. */
        val key: String get() = Percent.decode(rawKey)
        val value: String? get() = rawValue?.let(Percent::decode)
        override fun toString() = if (rawValue == null) rawKey else "$rawKey=$rawValue"
    }

    /** The host in lower case, without user info or port: `user@WWW.Example.com:80` -> `www.example.com`. */
    val host: String
        get() = authority.substringAfterLast('@').let { hp ->
            if (hp.startsWith("[")) hp.substringBefore(']') + "]" else hp.substringBefore(':')
        }.lowercase()

    fun withHost(newHost: String): UrlParts {
        val user = authority.substringBeforeLast('@', "").let { if (it.isEmpty()) "" else "$it@" }
        val port = authority.substringAfterLast('@').let { hp -> if (hp.startsWith("[")) "" else hp.substringAfter(':', "") }
        return copy(authority = user + newHost + (if (port.isEmpty()) "" else ":$port"))
    }

    /** Puts the link back together. A query or fragment emptied by cleaning is dropped with its `?` or `#`. */
    override fun toString(): String = buildString {
        append(scheme).append("://").append(authority).append(path)
        if (query.isNotEmpty()) append('?').append(query.joinToString("&"))
        when {
            fragmentParams != null && fragmentParams.isNotEmpty() -> append('#').append(fragmentParams.joinToString("&"))
            fragmentText != null -> append('#').append(fragmentText)
        }
    }

    companion object {
        private val SCHEME = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://")

        /** Splits [url], or returns null when it isn't an absolute `scheme://` link. */
        fun parse(url: String): UrlParts? {
            val scheme = SCHEME.find(url)?.groupValues?.get(1) ?: return null
            val rest = url.substring(scheme.length + 3)
            val hashAt = rest.indexOf('#')
            val beforeHash = if (hashAt >= 0) rest.substring(0, hashAt) else rest
            val fragment = if (hashAt >= 0) rest.substring(hashAt + 1) else null
            val qAt = beforeHash.indexOf('?')
            val beforeQuery = if (qAt >= 0) beforeHash.substring(0, qAt) else beforeHash
            val queryText = if (qAt >= 0) beforeHash.substring(qAt + 1) else null
            val slashAt = beforeQuery.indexOf('/')
            val authority = if (slashAt >= 0) beforeQuery.substring(0, slashAt) else beforeQuery
            val path = if (slashAt >= 0) beforeQuery.substring(slashAt) else ""
            if (authority.isEmpty()) return null
            val fragmentLooksLikeParams = fragment != null && fragment.contains('=') && !fragment.contains('/')
            return UrlParts(
                scheme = scheme,
                authority = authority,
                path = path,
                query = queryText?.let(::splitParams) ?: emptyList(),
                fragmentParams = if (fragmentLooksLikeParams) splitParams(fragment!!) else null,
                fragmentText = if (fragmentLooksLikeParams) null else fragment,
            )
        }

        /** `a=1&b&&c=3` -> [a=1, b, c=3] (empty pieces between `&&` are dropped). */
        fun splitParams(text: String): List<Param> = text.split('&').filter { it.isNotEmpty() }.map { piece ->
            val eq = piece.indexOf('=')
            if (eq < 0) Param(piece, null) else Param(piece.substring(0, eq), piece.substring(eq + 1))
        }
    }
}

/** Percent-encoding helpers that never throw on bad input (a stray `%` is left as it is). */
object Percent {
    /** Decodes `%XX` sequences as UTF-8. `+` is left alone: in paths it is a literal plus, not a space. */
    fun decode(text: String): String {
        if ('%' !in text) return text
        val bytes = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '%' && i + 2 < text.length && isHex(text[i + 1]) && isHex(text[i + 2])) {
                bytes.write(text.substring(i + 1, i + 3).toInt(16)); i += 3
            } else {
                bytes.write(c.toString().toByteArray(Charsets.UTF_8)); i++
            }
        }
        return bytes.toString("UTF-8")
    }

    /**
     * Turns encoded non-Latin letters back into letters, for "Decode letters": `Wikip%C3%A9dia` -> `Wikipédia`.
     * Only complete UTF-8 sequences of bytes 0x80 and above are decoded; ASCII escapes such as `%2F` (/), `%3F` (?),
     * `%26` (&), `%23` (#), `%25` (%) and `%20` (space) stay encoded, because decoding them would change what the
     * link points to.
     */
    fun decodeLetters(text: String): String {
        if ('%' !in text) return text
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val run = java.io.ByteArrayOutputStream()
            var j = i
            // Collect a run of %XX escapes whose bytes are all >= 0x80.
            while (j + 2 < text.length && text[j] == '%' && isHex(text[j + 1]) && isHex(text[j + 2])) {
                val b = text.substring(j + 1, j + 3).toInt(16)
                if (b < 0x80) break
                run.write(b); j += 3
            }
            if (j > i) {
                val decoded = runCatching {
                    Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(run.toByteArray())).toString()
                }.getOrNull()
                out.append(decoded ?: text.substring(i, j))
                i = j
            } else {
                out.append(text[i]); i++
            }
        }
        return out.toString()
    }

    private fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
}
