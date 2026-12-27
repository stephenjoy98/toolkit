package io.github.stephenjoy98.toolkit.steps

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The step counter widget's settings, in SharedPreferences "steps". Call [init] from the Application.
 *
 * - [shown]: the metrics on the widget, in order (1 to [MAX_SHOWN]); the round widget's outer ring is the first.
 * - [goals] and [colours]: per metric, falling back to [StepMetric.defaultGoal] and [StepMetric.defaultColour].
 * - [tried]: the Widgets tile stays NEW until the step counter page has been opened once.
 */
object StepSettings {
    const val MAX_SHOWN = 3

    private lateinit var prefs: SharedPreferences
    private val _shown = MutableStateFlow(listOf(StepMetric.STEPS, StepMetric.DISTANCE))
    val shown: StateFlow<List<StepMetric>> = _shown
    private val _goals = MutableStateFlow<Map<StepMetric, Double>>(emptyMap())
    val goals: StateFlow<Map<StepMetric, Double>> = _goals
    private val _colours = MutableStateFlow<Map<StepMetric, Int>>(emptyMap())
    val colours: StateFlow<Map<StepMetric, Int>> = _colours
    private val _tried = MutableStateFlow(false)
    val tried: StateFlow<Boolean> = _tried

    fun init(context: Context) {
        prefs = context.getSharedPreferences("steps", Context.MODE_PRIVATE)
        prefs.getString("shown", null)?.split(',')?.mapNotNull { StepMetric.of(it) }?.distinct()?.take(MAX_SHOWN)
            ?.takeIf { it.isNotEmpty() }?.let { _shown.value = it }
        _goals.value = StepMetric.entries.mapNotNull { m -> prefs.getString("goal_${m.key}", null)?.toDoubleOrNull()?.let { m to it } }.toMap()
        _colours.value = StepMetric.entries.mapNotNull { m -> if (prefs.contains("colour_${m.key}")) m to prefs.getInt("colour_${m.key}", m.defaultColour) else null }.toMap()
        _tried.value = prefs.getBoolean("tried", false)
    }

    fun goal(m: StepMetric): Double = _goals.value[m] ?: m.defaultGoal
    fun colour(m: StepMetric): Int = _colours.value[m] ?: m.defaultColour

    /**
     * Shows or hides [m]. A new one goes to the end; at least one stays and at most [MAX_SHOWN] are shown, so the
     * return value says whether anything changed (false = refused, the page says why).
     */
    fun toggle(context: Context, m: StepMetric): Boolean {
        val now = _shown.value
        val next = when {
            m in now -> if (now.size == 1) return false else now - m
            now.size >= MAX_SHOWN -> return false
            else -> now + m
        }
        _shown.value = next
        prefs.edit().putString("shown", next.joinToString(",") { it.key }).apply()
        changed(context)
        return true
    }

    fun setGoal(context: Context, m: StepMetric, goal: Double?) {
        _goals.value = if (goal == null) _goals.value - m else _goals.value + (m to goal)
        prefs.edit().apply { if (goal == null) remove("goal_${m.key}") else putString("goal_${m.key}", goal.toString()) }.apply()
        changed(context)
    }

    fun setColour(context: Context, m: StepMetric, colour: Int?) {
        _colours.value = if (colour == null) _colours.value - m else _colours.value + (m to colour)
        prefs.edit().apply { if (colour == null) remove("colour_${m.key}") else putInt("colour_${m.key}", colour) }.apply()
        changed(context)
    }

    fun markTried() { if (!_tried.value) { _tried.value = true; prefs.edit().putBoolean("tried", true).apply() } }

    private fun changed(context: Context) = StepWidget.updateAll(context)
}
