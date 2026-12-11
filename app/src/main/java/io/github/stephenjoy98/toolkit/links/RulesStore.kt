package io.github.stephenjoy98.toolkit.links

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Holds the [LinkCleaner] built from the ClearURLs rules. The newest good copy wins: a download saved in
 * `filesDir/clearurls.json` if there is one, else the copy in `assets/links/clearurls.json` that ships with the app.
 *
 * Updating ([update], run weekly by [RulesUpdateWorker] when "Update rules every week" is on) downloads
 * [RULES_URL], parses it, and only replaces the saved copy if it parses and has a sensible number of providers, so
 * a broken download never breaks cleaning.
 */
object RulesStore {
    private const val TAG = "RulesStore"

    /** The ClearURLs project's own minified rule list on GitHub. */
    const val RULES_URL = "https://raw.githubusercontent.com/ClearURLs/Rules/master/data.min.json"
    private const val ASSET = "links/clearurls.json"
    private const val FILE = "clearurls.json"

    @Volatile private var cached: Pair<LinkCleaner, Int>? = null

    /** The cleaner, loading the rules the first time (call from a background thread the first time if you can). */
    fun cleaner(context: Context): LinkCleaner = load(context).first

    /** How many sites (ClearURLs providers) the current rules cover, for "ClearURLs rules · 206 sites". */
    fun siteCount(context: Context): Int = load(context).second

    @Synchronized
    private fun load(context: Context): Pair<LinkCleaner, Int> {
        cached?.let { return it }
        val saved = File(context.filesDir, FILE)
        val rules = runCatching { if (saved.exists()) ClearUrlsRules.parse(saved.readText()) else null }
            .onFailure { Log.w(TAG, "Saved rules unreadable, using the bundled copy", it) }
            .getOrNull()
            ?: ClearUrlsRules.parse(context.assets.open(ASSET).bufferedReader().use { it.readText() })
        return (LinkCleaner(rules) to rules.providers.size).also { cached = it }
    }

    /** Downloads the latest rules. Returns null on success, or a short reason it failed. */
    suspend fun update(context: Context): String? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(RULES_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", "Toolkit")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val rules = ClearUrlsRules.parse(text) // throws if it isn't a rule list
            File(context.filesDir, "$FILE.tmp").apply { writeText(text) }.renameTo(File(context.filesDir, FILE))
            synchronized(this@RulesStore) { cached = LinkCleaner(rules) to rules.providers.size }
            LinkSettings.rulesUpdatedAt = System.currentTimeMillis()
            null
        } catch (e: Exception) {
            Log.w(TAG, "Rules update failed", e)
            e.message ?: e.javaClass.simpleName
        }
    }
}

/** Weekly rules download (unique work "link-rules"); scheduled or cancelled from [schedule]. */
class RulesUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (RulesStore.update(applicationContext) == null) Result.success() else Result.retry()

    companion object {
        private const val NAME = "link-rules"

        /** Call at startup and whenever "Update rules every week" changes. */
        fun schedule(context: Context) {
            val wm = WorkManager.getInstance(context)
            if (!LinkSettings.updateRules.value) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<RulesUpdateWorker>(7, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/**
 * "Expand short links": asks a link shortener where its link goes, without opening the page. Only hosts in
 * [SHORTENERS] are asked (so ordinary links never cause a network request), and only when the user turned the
 * option on, because it tells the shortener that someone looked at the link.
 */
object ShortLinks {
    val SHORTENERS = setOf(
        "bit.ly", "bitly.com", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "buff.ly", "amzn.to", "amzn.eu", "a.co",
        "lnkd.in", "is.gd", "rebrand.ly", "cutt.ly", "shorturl.at", "tiny.cc", "t.ly", "bl.ink", "rb.gy", "fb.me",
        "spoti.fi", "apple.co", "vm.tiktok.com", "vt.tiktok.com", "pin.it", "dlvr.it", "trib.al", "wp.me", "s.id",
        "shorturl.com", "qr.ae", "aka.ms", "msft.it", "g.co", "forms.gle", "maps.app.goo.gl", "share.google",
    )

    fun isShort(url: String): Boolean = UrlParts.parse(url)?.host?.removePrefix("www.") in SHORTENERS

    /** Follows up to five redirects from a short link and returns where it ends, or null if that fails. */
    fun expand(url: String): String? {
        var current = url
        repeat(5) {
            if (!isShort(current)) return current.takeIf { it != url }
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "HEAD"
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Toolkit")
            }
            val next = try {
                if (conn.responseCode in 300..399) conn.getHeaderField("Location") else null
            } catch (e: Exception) {
                null
            } finally {
                conn.disconnect()
            }
            current = next?.let { URL(URL(current), it).toString() } ?: return current.takeIf { it != url }
        }
        return current.takeIf { it != url }
    }
}
