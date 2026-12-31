package io.github.stephenjoy98.toolkit.picker

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Settings › Picture picker (SharedPreferences "picker"): whether other apps may use Toolkit when they ask for a picture.
 *
 * Off by default (owner, 2026-12-31: "add a toggle in settings so other apps can use the service"). While it's off, [PickActivity]
 * is a disabled component, so Android doesn't list Toolkit at all when an app asks for a picture; turning it on enables it.
 * The preference is what counts: [init] puts the component back in step with it at every start.
 */
object PickerSettings {
    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    private val _tried = MutableStateFlow(false)
    /** True once the switch has been turned on: its tile and the Settings row stop showing NEW. */
    val tried: StateFlow<Boolean> = _tried.asStateFlow()

    fun init(context: Context) {
        app = context.applicationContext
        prefs = context.getSharedPreferences("picker", Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean("enabled", false)
        _tried.value = prefs.getBoolean("tried", false)
        applyComponent(_enabled.value)
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        if (on) _tried.value = true
        prefs.edit().putBoolean("enabled", on).apply { if (on) putBoolean("tried", true) }.apply()
        applyComponent(on)
    }

    /** Enables or disables [PickActivity]; DONT_KILL_APP, or Android would close Toolkit while the switch is being tapped. */
    private fun applyComponent(on: Boolean) {
        val pm = app.packageManager
        val name = ComponentName(app, PickActivity::class.java)
        val want = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (pm.getComponentEnabledSetting(name) != want) pm.setComponentEnabledSetting(name, want, PackageManager.DONT_KILL_APP)
    }
}
