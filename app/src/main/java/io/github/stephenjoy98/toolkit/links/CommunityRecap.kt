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
import io.github.stephenjoy98.toolkit.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import java.util.concurrent.TimeUnit

/** The community recap for one period, as the server publishes it (see server/src/index.ts). */
data class CommunityData(
    val period: String,
    /** Monthly reports in the period (one phone in three months counts three times; reports can't be linked). */
    val people: Int,
    val links: Long,
    val trackers: Long,
    val sites: List<Named>,
    val params: List<Named>,
    /** Links per monthly report at every 5th percentile (21 numbers), for "more than N% of people". */
    val linksPercentiles: List<Int>,
    val minPeople: Int,
) {
    data class Named(val name: String, val count: Long, val people: Int)

    /** Trackers per kind across everyone, most first. Only names the server published are included. */
    val kinds: List<Pair<TrackerKind, Long>>
        get() = params.groupBy { TrackerKinds.kindOf(it.name) }.map { (k, v) -> k to v.sumOf { it.count } }.sortedByDescending { it.second }

    /** Share of monthly reports with fewer links than [monthlyLinks] (0-100), or null without data. */
    fun percentBelow(monthlyLinks: Int): Int? {
        if (linksPercentiles.isEmpty() || monthlyLinks <= 0) return null
        val index = linksPercentiles.indexOfLast { it < monthlyLinks }
        return if (index < 0) 0 else index * 5
    }
}

/**
 * The opt-in community recap. When the user agrees ([LinkSettings.community]), [CommunityUploadWorker] sends each
 * finished month's counts once: links and trackers in total, links per site, and trackers removed per name. Never
 * links, paths, what was copied, or anything about the phone. Each month's report has a new random id
 * ([reportId]), so the server can't join months up.
 *
 * The server address is the `communityUrl` Gradle property (gradle.properties), baked into BuildConfig. When it's
 * empty (forks, local builds) nothing is sent and the community screen says the recap isn't set up.
 */
object CommunityRecap {
    private const val TAG = "CommunityRecap"
    val baseUrl: String get() = BuildConfig.COMMUNITY_URL.trimEnd('/')
    val available: Boolean get() = baseUrl.isNotEmpty()

    /**
     * What would be sent for [month], built from the phone's own counts. Used for the real report and for the
     * preview in the "Add your counts?" sheet, so the preview always shows exactly what goes out.
     */
    fun buildReport(month: YearMonth): JSONObject? {
        val recap = LinkStore.recap(LinkStore.dayOf(month.atDay(1)), LinkStore.dayOf(month.atEndOfMonth()))
        if (recap.links == 0) return null
        val sites = JSONObject()
        recap.sites.take(300).forEach { (site, n) -> if (site.isNotEmpty()) sites.put(site, n) }
        val params = JSONObject()
        recap.params.take(300).forEach { (name, n) -> params.put(name.lowercase(), n) }
        return JSONObject()
            .put("v", 1)
            .put("month", month.toString())
            .put("id", reportId(month))
            .put("links", recap.links)
            .put("trackers", recap.params.take(300).sumOf { it.second })
            .put("sites", sites)
            .put("params", params)
    }

    /** A random id for [month], kept until that month is sent so a retry replaces the report instead of adding one. */
    private fun reportId(month: YearMonth): String {
        val prefs = LinkSettings.prefsForCommunity()
        val key = "report_id_$month"
        return prefs.getString(key, null) ?: UUID.randomUUID().toString().also { prefs.edit().putString(key, it).apply() }
    }

    /** Sends last month's report if the user opted in and it hasn't gone yet. Returns true when there's nothing left to do. */
    suspend fun sendDue(): Boolean = withContext(Dispatchers.IO) {
        if (!available || !LinkSettings.community.value) return@withContext true
        val month = YearMonth.from(LocalDate.now()).minusMonths(1)
        if (LinkSettings.communitySentMonth == month.toString()) return@withContext true
        val report = buildReport(month)
        if (report == null) {
            LinkSettings.communitySentMonth = month.toString() // nothing cleaned that month: nothing to send
            return@withContext true
        }
        try {
            val conn = (URL("$baseUrl/v1/reports").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(report.toString().toByteArray()) }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) {
                LinkSettings.communitySentMonth = month.toString()
                LinkSettings.prefsForCommunity().edit().remove("report_id_$month").apply()
                true
            } else {
                // 400 means the server refused the report; retrying won't help, so don't loop on it.
                Log.w(TAG, "Report refused: HTTP $code")
                if (code in 400..499) LinkSettings.communitySentMonth = month.toString()
                code in 400..499
            }
        } catch (e: Exception) {
            Log.w(TAG, "Report not sent", e)
            false
        }
    }

    /** Fetches the public recap for a period: "2026", "2026-Q4" or "2026-11". */
    suspend fun fetch(period: String): Result<CommunityData> = withContext(Dispatchers.IO) {
        runCatching {
            check(available) { "The community recap isn't set up in this build" }
            val conn = (URL("$baseUrl/v1/recap?period=$period").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(text)
            fun named(a: JSONArray, countKey: String) = (0 until a.length()).map {
                val e = a.getJSONObject(it)
                CommunityData.Named(e.getString("name"), e.getLong(countKey), e.getInt("people"))
            }
            val pct = o.optJSONArray("linksPercentiles") ?: JSONArray()
            CommunityData(
                period = o.getString("period"),
                people = o.getInt("people"),
                links = o.getLong("links"),
                trackers = o.getLong("trackers"),
                sites = named(o.getJSONArray("sites"), "links"),
                params = named(o.getJSONArray("params"), "n"),
                linksPercentiles = (0 until pct.length()).map { pct.getInt(it) },
                minPeople = o.optInt("minPeople", 20),
            )
        }
    }
}

/** Daily check (unique work "community-report") that sends last month's report once; see [CommunityRecap.sendDue]. */
class CommunityUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (CommunityRecap.sendDue()) Result.success() else Result.retry()

    companion object {
        private const val NAME = "community-report"

        /** Call at startup and whenever the community switch changes. */
        fun schedule(context: Context) {
            val wm = WorkManager.getInstance(context)
            if (!LinkSettings.community.value || !CommunityRecap.available) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<CommunityUploadWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
