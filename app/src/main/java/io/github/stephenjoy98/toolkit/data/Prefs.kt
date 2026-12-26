package io.github.stephenjoy98.toolkit.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Which releases the updater offers: every build, stable ones, or stable ones with new features only. */
enum class UpdateFrequency { BETA, STABLE, STABLE_FEATURES }

/** How the home screen shows tools. */
enum class HomeLayout { GRID, LIST }

/**
 * App-wide settings as StateFlows, saved in SharedPreferences ("toolkit"). Call [init] once from the Application.
 * Each tool keeps its own settings in its own object (for example `links/LinkSettings`), so this file only holds
 * what the whole app shares: look, home screen and updates.
 *
 * Pattern for a new setting: a private MutableStateFlow + public StateFlow, read it in [init], and a setter that
 * updates both the flow and SharedPreferences. Screens collect the flow with `collectAsStateWithLifecycle()`.
 */
object Prefs {
    private lateinit var prefs: SharedPreferences

    private val _theme = MutableStateFlow(ThemeMode.SYSTEM)
    val theme: StateFlow<ThemeMode> = _theme
    private val _dynamicColor = MutableStateFlow(true)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor
    private val _expressive = MutableStateFlow(true)
    val expressive: StateFlow<Boolean> = _expressive

    // Home screen: grid or list, grouped by kind or one A-to-Z list.
    private val _homeLayout = MutableStateFlow(HomeLayout.GRID)
    val homeLayout: StateFlow<HomeLayout> = _homeLayout
    private val _homeGrouped = MutableStateFlow(true)
    val homeGrouped: StateFlow<Boolean> = _homeGrouped

    // Updates (see update/Updater): off by default, as in heat-map; the sheet offers each new version instead.
    private val _autoUpdate = MutableStateFlow(false)
    val autoUpdate: StateFlow<Boolean> = _autoUpdate
    private val _updateWifiOnly = MutableStateFlow(true)
    val updateWifiOnly: StateFlow<Boolean> = _updateWifiOnly
    private val _updateFrequency = MutableStateFlow(UpdateFrequency.STABLE)
    val updateFrequency: StateFlow<UpdateFrequency> = _updateFrequency

    fun init(context: Context) {
        prefs = context.getSharedPreferences("toolkit", Context.MODE_PRIVATE)
        _theme.value = enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM)
        _dynamicColor.value = prefs.getBoolean("dynamic_color", true)
        _expressive.value = prefs.getBoolean("expressive", true)
        _homeLayout.value = enumOr(prefs.getString("home_layout", null), HomeLayout.GRID)
        _homeGrouped.value = prefs.getBoolean("home_grouped", true)
        _autoUpdate.value = prefs.getBoolean("auto_update", false)
        _updateWifiOnly.value = prefs.getBoolean("update_wifi_only", true)
        // Stable unless the person picked another channel (betas were the default before 1.0.0).
        _updateFrequency.value = enumOr(prefs.getString("update_frequency", null), UpdateFrequency.STABLE)
    }

    inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    fun setTheme(v: ThemeMode) { _theme.value = v; prefs.edit().putString("theme", v.name).apply() }
    fun setDynamicColor(v: Boolean) { _dynamicColor.value = v; prefs.edit().putBoolean("dynamic_color", v).apply() }
    fun setExpressive(v: Boolean) { _expressive.value = v; prefs.edit().putBoolean("expressive", v).apply() }
    fun setHomeLayout(v: HomeLayout) { _homeLayout.value = v; prefs.edit().putString("home_layout", v.name).apply() }
    fun setHomeGrouped(v: Boolean) { _homeGrouped.value = v; prefs.edit().putBoolean("home_grouped", v).apply() }
    fun setAutoUpdate(v: Boolean) { _autoUpdate.value = v; prefs.edit().putBoolean("auto_update", v).apply() }
    fun setUpdateWifiOnly(v: Boolean) { _updateWifiOnly.value = v; prefs.edit().putBoolean("update_wifi_only", v).apply() }
    fun setUpdateFrequency(v: UpdateFrequency) { _updateFrequency.value = v; prefs.edit().putString("update_frequency", v.name).apply() }

    /** The release (label + build) last announced in a notification, so each is announced once. */
    var lastUpdateNotified: String?
        get() = prefs.getString("update_notified", null)
        set(v) { prefs.edit().putString("update_notified", v).apply() }

    /** "What's new": the version the user last saw. */
    var lastSeenVersion: String?
        get() = prefs.getString("last_seen_version", null)
        set(v) { prefs.edit().putString("last_seen_version", v).apply() }
}
