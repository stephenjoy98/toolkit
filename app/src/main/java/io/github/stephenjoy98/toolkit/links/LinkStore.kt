package io.github.stephenjoy98.toolkit.links

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One cleaned link in "Recent" / history. */
data class HistoryEntry(
    val id: Long,
    val time: Long,
    val original: String,
    val cleaned: String,
    val site: String,
    /** The app the link was copied in, when known (package name), e.g. "com.android.chrome". */
    val source: String?,
    val removed: List<String>,
    val unwrapped: List<String>,
)

/** Counts over a period, for the recap screens. Everything is summed from the `counts` table. */
data class Recap(
    val links: Int,
    val trackers: Int,
    /** Links cleaned per day (yyyyMMdd -> count). */
    val perDay: Map<Int, Int>,
    /** Links per site, most first. */
    val sites: List<Pair<String, Int>>,
    /** Every (site, tracker name, kind, count) row in the period, for kinds and "where they came from". */
    val trackerRows: List<TrackerRow>,
) {
    data class TrackerRow(val site: String, val param: String, val kind: TrackerKind, val n: Int)

    /** Trackers per name, most first. */
    val params: List<Pair<String, Int>>
        get() = trackerRows.groupBy { it.param }.map { (p, rows) -> p to rows.sumOf { it.n } }.sortedByDescending { it.second }

    /** Trackers per kind, most first (kinds with none left out). */
    val kinds: List<Pair<TrackerKind, Int>>
        get() = trackerRows.groupBy { it.kind }.map { (k, rows) -> k to rows.sumOf { it.n } }.sortedByDescending { it.second }

    companion object { val EMPTY = Recap(0, 0, emptyMap(), emptyList(), emptyList()) }
}

/**
 * Link history and recap counts in SQLite (`links.db`), kept on the phone only.
 *
 * Two tables, deliberately separate so that deleting history never shrinks the recap:
 * - `links`: the links themselves (original and cleaned), trimmed to the user's "Keep links" choice by [prune].
 * - `counts`: one row per (day, site, tracker name) with a count. `param = ''` rows count links instead of
 *   trackers. No links are stored here, only site names and tracker names, which is also exactly what the
 *   community recap may send (see [CommunityRecap]).
 */
object LinkStore {
    private lateinit var db: SQLiteDatabase

    /** Bumped after every write so screens can reload (collect it and re-query). */
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()

    private val DAY = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun init(context: Context) {
        db = object : SQLiteOpenHelper(context, "links.db", null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE links (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, original TEXT NOT NULL, " +
                        "cleaned TEXT NOT NULL, site TEXT NOT NULL, source TEXT, removed TEXT NOT NULL, unwrapped TEXT NOT NULL)",
                )
                db.execSQL("CREATE INDEX links_time ON links(time)")
                db.execSQL(
                    "CREATE TABLE counts (day INTEGER NOT NULL, site TEXT NOT NULL, param TEXT NOT NULL, kind TEXT NOT NULL, " +
                        "n INTEGER NOT NULL, PRIMARY KEY (day, site, param))",
                )
            }

            // Version 1 is the first schema. When changing it, bump the version and migrate here; never drop data.
            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }.writableDatabase
    }

    /** yyyyMMdd for a time in the phone's time zone. */
    fun dayOf(time: Long): Int =
        java.time.Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().format(DAY).toInt()

    fun dayOf(date: LocalDate): Int = date.format(DAY).toInt()

    /** Saves one cleaned link: history (unless "Don't keep links") and counts (unless counting is off). */
    @Synchronized
    fun record(result: CleanResult, source: String?, time: Long = System.currentTimeMillis()) {
        if (!result.changed) return
        db.beginTransaction()
        try {
            if (LinkSettings.keep.value != KeepLinks.NONE) {
                db.insert("links", null, ContentValues().apply {
                    put("time", time)
                    put("original", result.original)
                    put("cleaned", result.cleaned)
                    put("site", result.site)
                    put("source", source)
                    put("removed", result.removed.joinToString(",") { it.name })
                    put("unwrapped", result.unwrapped.joinToString(","))
                })
            }
            if (LinkSettings.countStats.value) {
                val day = dayOf(time)
                bump(day, result.site, "", "", 1)
                result.removed.groupBy { it.name.lowercase() }.forEach { (name, list) ->
                    bump(day, result.site, name, list.first().kind.key, list.size)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        prune(LinkSettings.keep.value)
        _changes.value++
    }

    /**
     * Adds [n] to a counts row, creating it if needed. (UPSERT would be neater, but `ON CONFLICT DO UPDATE` needs
     * SQLite 3.24, which only Android 11+ has; the app supports Android 8.)
     */
    private fun bump(day: Int, site: String, param: String, kind: String, n: Int) {
        val updated = db.compileStatement("UPDATE counts SET n = n + ? WHERE day = ? AND site = ? AND param = ?").use { s ->
            s.bindLong(1, n.toLong()); s.bindLong(2, day.toLong()); s.bindString(3, site); s.bindString(4, param)
            s.executeUpdateDelete()
        }
        if (updated == 0) {
            db.insert("counts", null, ContentValues().apply {
                put("day", day); put("site", site); put("param", param); put("kind", kind); put("n", n)
            })
        }
    }

    /** Deletes history beyond what [keep] allows. Counts are untouched. */
    @Synchronized
    fun prune(keep: KeepLinks) {
        keep.maxCount?.let { max ->
            db.execSQL("DELETE FROM links WHERE id NOT IN (SELECT id FROM links ORDER BY time DESC LIMIT $max)")
        }
        keep.maxDays?.let { days ->
            db.delete("links", "time < ?", arrayOf((System.currentTimeMillis() - days * 86_400_000L).toString()))
        }
        _changes.value++
    }

    fun recent(limit: Int = 200): List<HistoryEntry> =
        db.rawQuery("SELECT id, time, original, cleaned, site, source, removed, unwrapped FROM links ORDER BY time DESC LIMIT $limit", null).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    HistoryEntry(
                        id = c.getLong(0), time = c.getLong(1), original = c.getString(2), cleaned = c.getString(3),
                        site = c.getString(4), source = c.getString(5),
                        removed = c.getString(6).split(',').filter { it.isNotEmpty() },
                        unwrapped = c.getString(7).split(',').filter { it.isNotEmpty() },
                    ),
                )
            }
        }

    /** All links ever counted (shown as "On · 128 links cleaned"). */
    fun totalLinks(): Int = db.rawQuery("SELECT COALESCE(SUM(n), 0) FROM counts WHERE param = ''", null).use { c ->
        c.moveToFirst(); c.getInt(0)
    }

    /** Sums the counts for days in [fromDay, toDay] (both yyyyMMdd, inclusive). */
    fun recap(fromDay: Int, toDay: Int): Recap {
        val args = arrayOf(fromDay.toString(), toDay.toString())
        val perDay = db.rawQuery("SELECT day, SUM(n) FROM counts WHERE param = '' AND day BETWEEN ? AND ? GROUP BY day", args).use { c ->
            buildMap { while (c.moveToNext()) put(c.getInt(0), c.getInt(1)) }
        }
        val sites = db.rawQuery(
            "SELECT site, SUM(n) AS t FROM counts WHERE param = '' AND day BETWEEN ? AND ? GROUP BY site ORDER BY t DESC", args,
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) } }
        val rows = db.rawQuery(
            "SELECT site, param, kind, SUM(n) FROM counts WHERE param != '' AND day BETWEEN ? AND ? GROUP BY site, param", args,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val kind = TrackerKind.entries.firstOrNull { it.key == c.getString(2) } ?: TrackerKinds.kindOf(c.getString(1))
                    add(Recap.TrackerRow(c.getString(0), c.getString(1), kind, c.getInt(3)))
                }
            }
        }
        return Recap(perDay.values.sum(), rows.sumOf { it.n }, perDay, sites, rows)
    }

    /** The first day anything was counted, so the recap's "back" arrow knows where to stop. */
    fun firstDay(): Int? = db.rawQuery("SELECT MIN(day) FROM counts", null).use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getInt(0) else null
    }

    fun deleteEntry(id: Long) { db.delete("links", "id = ?", arrayOf(id.toString())); _changes.value++ }

    /** "Clear history and counts". */
    @Synchronized
    fun clearAll() {
        db.delete("links", null, null)
        db.delete("counts", null, null)
        _changes.value++
    }
}
