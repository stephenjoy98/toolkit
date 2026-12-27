package io.github.stephenjoy98.toolkit.steps

import androidx.annotation.DrawableRes
import io.github.stephenjoy98.toolkit.R
import java.util.Locale

/**
 * One kind of number the step counter widget can show, read from Health Connect. Each has a default colour (owner,
 * 2026-12-27: steps blue, calories yellow, distance green), a default daily goal and a unit. Values are stored in one
 * base unit per metric (steps, metres, kilocalories, floors, minutes) and turned into text by [format].
 */
enum class StepMetric(
    val key: String,
    val label: String,
    /** Shorter name for the curved label and tiles, where width is tight. */
    val short: String,
    @DrawableRes val icon: Int,
    val defaultColour: Int,
    /** Default daily goal in the base unit. */
    val defaultGoal: Double,
) {
    STEPS("steps", "Steps", "Steps", R.drawable.ic_directions_walk, 0xFF78A5FF.toInt(), 8000.0),
    DISTANCE("distance", "Distance", "Distance", R.drawable.ic_route, 0xFF50D7BE.toInt(), 6000.0),
    CALORIES("calories", "Calories burned", "Cal burned", R.drawable.ic_local_fire_department, 0xFFFACC50.toInt(), 500.0),
    FLOORS("floors", "Floors climbed", "Floors", R.drawable.ic_stairs, 0xFFC396FF.toInt(), 10.0),
    ACTIVE("active", "Active minutes", "Active", R.drawable.ic_timer, 0xFFFF8C5A.toInt(), 30.0);

    /** The unit shown after the number: "steps", "km" or "mi", "kcal", "floors", "min". */
    fun unit(miles: Boolean = usesMiles()): String = when (this) {
        STEPS -> "steps"; DISTANCE -> if (miles) "mi" else "km"; CALORIES -> "kcal"; FLOORS -> "floors"; ACTIVE -> "min"
    }

    /** [value] (base unit) as the number people read: "6,912", "4.9", "412", "7", "38". */
    fun format(value: Double, miles: Boolean = usesMiles()): String = when (this) {
        DISTANCE -> {
            val v = if (miles) value / 1609.344 else value / 1000.0
            if (v < 10) String.format(Locale.getDefault(), "%.1f", v) else String.format(Locale.getDefault(), "%,.0f", v)
        }
        else -> String.format(Locale.getDefault(), "%,d", value.toLong())
    }

    /** What a person types for a goal, back into the base unit (km or miles to metres for distance). */
    fun goalFromInput(typed: Double, miles: Boolean = usesMiles()): Double = when (this) {
        DISTANCE -> typed * if (miles) 1609.344 else 1000.0
        else -> typed
    }

    /** The goal in the unit people type it in. */
    fun goalToInput(goal: Double, miles: Boolean = usesMiles()): Double = when (this) {
        DISTANCE -> goal / if (miles) 1609.344 else 1000.0
        else -> goal
    }

    companion object {
        fun of(key: String): StepMetric? = entries.firstOrNull { it.key == key }

        /** Miles in the US, Liberia and Myanmar (the phone's region), kilometres everywhere else. */
        fun usesMiles(): Boolean = Locale.getDefault().country in setOf("US", "LR", "MM")

        /** The colours offered in the colour sheet: the five defaults plus seven more, all readable on dark and light. */
        val PALETTE = listOf(
            0xFF78A5FF, 0xFF5AC8F0, 0xFF50D7BE, 0xFFAADC5A, 0xFFFACC50, 0xFFFFB43C,
            0xFFFF8C5A, 0xFFFF5A5A, 0xFFFF6E96, 0xFFC396FF, 0xFF9696FF, 0xFFC8C8CE,
        ).map { it.toInt() }
    }
}
