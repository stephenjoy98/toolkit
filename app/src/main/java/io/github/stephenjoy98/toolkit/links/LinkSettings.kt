package io.github.stephenjoy98.toolkit.links

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How long the links themselves are kept in history ("Keep links"). Recap counts are kept regardless. */
enum class KeepLinks(val label: String, val maxCount: Int? = null, val maxDays: Int? = null) {
    ALL("Everything"),
    LAST_50("Last 50 links", maxCount = 50),
    LAST_100("Last 100 links", maxCount = 100),
    WEEK("Past week", maxDays = 7),
    DAYS_14("Past 14 days", maxDays = 14),
    DAYS_30("Past 30 days", maxDays = 30),
    DAYS_90("Past 90 days", maxDays = 90),
    NONE("Don't keep links", maxCount = 0),
}

/**
 * Link cleaner settings (SharedPreferences "links"). [options] is rebuilt from the individual switches whenever one
 * changes, so the cleaner always reads one consistent [CleanOptions].
 *
 * "Clean as you copy" needs Toolkit's accessibility service ([CopyWatcherService]), which only the user can switch
 * on in Android's settings. [watchPaused] lets them stop it from inside Toolkit without going back there.
 */
object LinkSettings {
    private lateinit var prefs: SharedPreferences

    private val _options = MutableStateFlow(CleanOptions())
    val options: StateFlow<CleanOptions> = _options.asStateFlow()

    private val _watchPaused = MutableStateFlow(false)
    val watchPaused: StateFlow<Boolean> = _watchPaused.asStateFlow()
    private val _expandShort = MutableStateFlow(false)
    val expandShort: StateFlow<Boolean> = _expandShort.asStateFlow()
    private val _keep = MutableStateFlow(KeepLinks.LAST_100)
    val keep: StateFlow<KeepLinks> = _keep.asStateFlow()
    private val _countStats = MutableStateFlow(true)
    val countStats: StateFlow<Boolean> = _countStats.asStateFlow()
    private val _community = MutableStateFlow(false)
    val community: StateFlow<Boolean> = _community.asStateFlow()
    private val _toast = MutableStateFlow(true)
    val toast: StateFlow<Boolean> = _toast.asStateFlow()
    private val _cleanOnOpen = MutableStateFlow(true)
    val cleanOnOpen: StateFlow<Boolean> = _cleanOnOpen.asStateFlow()
    private val _updateRules = MutableStateFlow(true)
    val updateRules: StateFlow<Boolean> = _updateRules.asStateFlow()

    /** Keys of the boolean switches under "What gets removed" and "Change links", with their defaults. */
    private val SWITCHES = mapOf(
        "trackers" to true, "affiliate" to true, "unwrap" to true,
        "fx_bluesky" to false, "fx_twitter" to false, "short_youtube" to false, "shorts_video" to false,
        "music_youtube" to false, "decode" to false, "remove_all" to false,
    )

    fun init(context: Context) {
        prefs = context.getSharedPreferences("links", Context.MODE_PRIVATE)
        _watchPaused.value = prefs.getBoolean("watch_paused", false)
        _expandShort.value = prefs.getBoolean("expand_short", false)
        _keep.value = KeepLinks.entries.firstOrNull { it.name == prefs.getString("keep", null) } ?: KeepLinks.LAST_100
        _countStats.value = prefs.getBoolean("count_stats", true)
        _community.value = prefs.getBoolean("community", false)
        _toast.value = prefs.getBoolean("toast", true)
        _cleanOnOpen.value = prefs.getBoolean("clean_on_open", true)
        _updateRules.value = prefs.getBoolean("update_rules", true)
        rebuild()
    }

    private fun on(key: String) = prefs.getBoolean(key, SWITCHES.getValue(key))

    private fun rebuild() {
        _options.value = CleanOptions(
            trackers = on("trackers"),
            affiliate = on("affiliate"),
            unwrapRedirects = on("unwrap"),
            fxBluesky = on("fx_bluesky"),
            fxTwitter = on("fx_twitter"),
            shortenYouTube = on("short_youtube"),
            shortsToVideo = on("shorts_video"),
            musicToYouTube = on("music_youtube"),
            decodeLetters = on("decode"),
            amazonTag = prefs.getString("amazon_tag", null)?.trim()?.ifEmpty { null },
            extraParams = prefs.getStringSet("extra_params", emptySet())!!.map { it.lowercase() }.toSet(),
            skipSites = prefs.getStringSet("skip_sites", emptySet())!!.toSet(),
            removeAll = on("remove_all"),
            keepParamsSites = prefs.getStringSet("keep_params_sites", emptySet())!!.toSet(),
        )
    }

    /** Sets one of the switches named in [SWITCHES] (e.g. `"fx_twitter"`). */
    fun setSwitch(key: String, value: Boolean) {
        require(key in SWITCHES) { "Unknown link cleaner switch $key" }
        prefs.edit().putBoolean(key, value).apply()
        if (key == "remove_all" && value) prefs.edit().putBoolean("remove_all_tried", true).apply()
        rebuild()
    }

    /**
     * Whether "Remove every parameter" has ever been turned on. Until then its settings tile is highlighted with a
     * NEW badge; once someone has tried it, it becomes an ordinary row.
     */
    val removeAllTried: Boolean get() = prefs.getBoolean("remove_all_tried", false) || options.value.removeAll

    fun setAmazonTag(tag: String?) { prefs.edit().putString("amazon_tag", tag?.trim()).apply(); rebuild() }
    fun setExtraParams(names: Set<String>) { prefs.edit().putStringSet("extra_params", names).apply(); rebuild() }
    fun setSkipSites(sites: Set<String>) { prefs.edit().putStringSet("skip_sites", sites).apply(); rebuild() }
    /** Sites where "Remove every parameter" is off (see [CleanOptions.keepParamsSites]). */
    fun setKeepParamsSites(sites: Set<String>) { prefs.edit().putStringSet("keep_params_sites", sites).apply(); rebuild() }

    fun setWatchPaused(v: Boolean) { _watchPaused.value = v; prefs.edit().putBoolean("watch_paused", v).apply() }
    fun setExpandShort(v: Boolean) { _expandShort.value = v; prefs.edit().putBoolean("expand_short", v).apply() }
    fun setKeep(v: KeepLinks) { _keep.value = v; prefs.edit().putString("keep", v.name).apply() }
    fun setCountStats(v: Boolean) { _countStats.value = v; prefs.edit().putBoolean("count_stats", v).apply() }
    fun setCommunity(v: Boolean) { _community.value = v; prefs.edit().putBoolean("community", v).putBoolean("community_asked", true).apply() }
    fun setToast(v: Boolean) { _toast.value = v; prefs.edit().putBoolean("toast", v).apply() }
    fun setCleanOnOpen(v: Boolean) { _cleanOnOpen.value = v; prefs.edit().putBoolean("clean_on_open", v).apply() }
    fun setUpdateRules(v: Boolean) { _updateRules.value = v; prefs.edit().putBoolean("update_rules", v).apply() }

    /** True once the user has answered the "Add your counts?" sheet either way, so it isn't shown again. */
    val communityAsked: Boolean get() = prefs.getBoolean("community_asked", false)

    /** When the downloaded rule list was last saved (0 = only the copy bundled with the app). */
    var rulesUpdatedAt: Long
        get() = prefs.getLong("rules_updated_at", 0L)
        set(v) { prefs.edit().putLong("rules_updated_at", v).apply() }

    /** The same SharedPreferences, for [CommunityRecap]'s per-month report ids. */
    internal fun prefsForCommunity(): SharedPreferences = prefs

    /** The last month (yyyy-MM) whose counts were sent to the community recap, so each month goes once. */
    var communitySentMonth: String?
        get() = prefs.getString("community_sent", null)
        set(v) { prefs.edit().putString("community_sent", v).apply() }
}
