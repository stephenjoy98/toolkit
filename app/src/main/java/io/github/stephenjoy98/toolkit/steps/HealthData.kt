package io.github.stephenjoy98.toolkit.steps

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Today's numbers from Android's Health Connect, for the step counter widget. Read-only: Toolkit never writes there.
 *
 * Health Connect holds what the phone, a watch or a fitness app recorded; Toolkit asks it for today's totals
 * (midnight to now, in the phone's time zone) with one aggregate request, and only for the metrics that are shown and
 * allowed. The result is kept in SharedPreferences "steps" ([today]) so the widget can draw straight away and keep
 * the last numbers when a read fails.
 *
 * Android quirk: Health Connect answers an app in the background (a widget update, a worker) only if it has "Access
 * data in the background" ([BACKGROUND]), which exists on Android 14+ with a recent Health Connect. Without it the
 * widget updates whenever Toolkit is opened (or the widget tapped, which opens it).
 */
object HealthData {
    private const val TAG = "HealthData"
    /** Health Connect's own app, for phones (Android 13 and older) that need to install it from the Play Store. */
    const val PROVIDER = "com.google.android.apps.healthdata"
    const val BACKGROUND = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    enum class Availability { AVAILABLE, NEEDS_INSTALL, UNSUPPORTED }

    /** Today's numbers in base units, or null per metric for "nothing recorded". [day] says which day they're for. */
    data class Today(val day: LocalDate, val values: Map<StepMetric, Double?>, val readAt: Long) {
        /** These numbers, or none if they're from an earlier day (the widget shows 0 after midnight until the next read). */
        fun current(): Today? = takeIf { day == LocalDate.now() }
    }

    private val _today = MutableStateFlow<Today?>(null)
    val today: StateFlow<Today?> = _today
    /** The permissions last seen granted (empty until the first check). The Permissions page reads it without waiting. */
    private val _granted = MutableStateFlow<Set<String>>(emptySet())
    val granted: StateFlow<Set<String>> = _granted

    fun init(context: Context) {
        val p = context.getSharedPreferences("steps", Context.MODE_PRIVATE)
        _granted.value = p.getStringSet("granted", emptySet()) ?: emptySet()
        runCatching {
            val j = JSONObject(p.getString("today", null) ?: return)
            val v = j.getJSONObject("v")
            _today.value = Today(LocalDate.parse(j.getString("day")),
                StepMetric.entries.associateWith { m -> if (v.has(m.key) && !v.isNull(m.key)) v.getDouble(m.key) else null }, j.getLong("at"))
        }
    }

    fun availability(context: Context): Availability = when (HealthConnectClient.getSdkStatus(context, PROVIDER)) {
        HealthConnectClient.SDK_AVAILABLE -> Availability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Availability.NEEDS_INSTALL
        else -> Availability.UNSUPPORTED
    }

    /** A number out of any of the aggregate metrics (count, length, energy, floors, duration), to compare apps. */
    private fun amount(x: Any?): Double = when (x) {
        is Number -> x.toDouble()
        is androidx.health.connect.client.units.Length -> x.inMeters
        is androidx.health.connect.client.units.Energy -> x.inKilocalories
        is java.time.Duration -> x.seconds.toDouble()
        else -> 0.0
    }

    private fun launchable(context: Context, pkg: String) = context.packageManager.getLaunchIntentForPackage(pkg) != null

    /** Google Health, the Fitbit app renamed in 2026; it kept Fitbit's package name. */
    const val GOOGLE_HEALTH = "com.fitbit.FitbitMobile"
    /** Google Fit, which Google is replacing with Google Health. */
    const val GOOGLE_FIT = "com.google.android.apps.fitness"

    /**
     * Where tapping the step counter goes: the app today's numbers came from (the one that wrote the most), else
     * Google Health, else Health Connect itself (its own app on Android 13 and older, its settings screen on 14+).
     * Google Fit is being retired (owner, 2026-12-27), so steps from Fit open Google Health when it's installed.
     */
    fun openSourceIntent(context: Context): android.content.Intent {
        val pm = context.packageManager
        val source = context.getSharedPreferences("steps", Context.MODE_PRIVATE).getString("source", null)
        val pkg = if (source == null || source == GOOGLE_FIT) GOOGLE_HEALTH.takeIf { launchable(context, it) } ?: source else source
        pkg?.let { pm.getLaunchIntentForPackage(it) }?.let { return it }
        // The library's own constant for this isn't public in 1.1.0; these are the two actions it stands for.
        return android.content.Intent(if (android.os.Build.VERSION.SDK_INT >= 34) "android.health.connect.action.HEALTH_HOME_SETTINGS"
            else "androidx.health.ACTION_HEALTH_CONNECT_SETTINGS")
    }

    /** The read permission for [m]. */
    fun permission(m: StepMetric): String = when (m) {
        StepMetric.STEPS -> HealthPermission.getReadPermission(StepsRecord::class)
        StepMetric.DISTANCE -> HealthPermission.getReadPermission(DistanceRecord::class)
        StepMetric.CALORIES -> HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        StepMetric.FLOORS -> HealthPermission.getReadPermission(FloorsClimbedRecord::class)
        StepMetric.ACTIVE -> HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    }

    /** What to ask Health Connect for: the shown metrics, plus background reading where the phone offers it. */
    suspend fun wanted(context: Context, shown: List<StepMetric> = StepSettings.shown.value): Set<String> {
        val set = shown.map { permission(it) }.toMutableSet()
        if (backgroundOffered(context)) set += BACKGROUND
        return set
    }

    /** True when this phone's Health Connect has the "read in the background" permission at all. */
    suspend fun backgroundOffered(context: Context): Boolean = runCatching {
        HealthConnectClient.getOrCreate(context, PROVIDER).features
            .getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    /** Asks Health Connect what's granted now and remembers it. Empty when Health Connect isn't there. */
    suspend fun checkGranted(context: Context): Set<String> {
        if (availability(context) != Availability.AVAILABLE) return emptySet()
        val g = runCatching { HealthConnectClient.getOrCreate(context, PROVIDER).permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        _granted.value = g
        context.getSharedPreferences("steps", Context.MODE_PRIVATE).edit().putStringSet("granted", g).apply()
        return g
    }

    /** True when every shown metric can be read (from the last check). */
    fun allShownAllowed(shown: List<StepMetric> = StepSettings.shown.value): Boolean = shown.all { permission(it) in _granted.value }

    /**
     * Reads today's totals for the shown, allowed metrics and stores them. Returns false when nothing could be read
     * (no Health Connect, nothing allowed, or a background read refused); the last numbers stay then.
     */
    suspend fun refresh(context: Context): Boolean {
        val granted = checkGranted(context)
        val shown = StepSettings.shown.value.filter { permission(it) in granted }
        if (shown.isEmpty()) return false
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now(zone)
        val start = day.atStartOfDay(zone).toInstant()
        val end = Instant.now()
        val metrics = shown.map { m ->
            when (m) {
                StepMetric.STEPS -> StepsRecord.COUNT_TOTAL
                StepMetric.DISTANCE -> DistanceRecord.DISTANCE_TOTAL
                StepMetric.CALORIES -> ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL
                StepMetric.FLOORS -> FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL
                StepMetric.ACTIVE -> ExerciseSessionRecord.EXERCISE_DURATION_TOTAL
            }
        }.toSet()
        val result = runCatching {
            HealthConnectClient.getOrCreate(context, PROVIDER).aggregate(AggregateRequest(metrics, TimeRangeFilter.between(start, end)))
        }.onFailure { Log.w(TAG, "read failed (in the background without permission?): $it") }.getOrNull() ?: return false
        // Keep earlier numbers for metrics not read this time (hidden or not allowed), if they're today's.
        val old = _today.value?.current()?.values.orEmpty()
        val values = StepMetric.entries.associateWith { m ->
            if (m !in shown) old[m] else when (m) {
                StepMetric.STEPS -> result[StepsRecord.COUNT_TOTAL]?.toDouble()
                StepMetric.DISTANCE -> result[DistanceRecord.DISTANCE_TOTAL]?.inMeters
                StepMetric.CALORIES -> result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
                StepMetric.FLOORS -> result[FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL]
                StepMetric.ACTIVE -> result[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.toMinutes()?.toDouble()
            }
        }
        // Which app the numbers come from, for the widget's tap: of the apps that wrote today's data, the one that
        // gave the most of the first metric (one extra read per app when there are several).
        val apps = result.dataOrigins.map { it.packageName }.filter { it != context.packageName && launchable(context, it) }
        val source = if (apps.size <= 1) apps.firstOrNull() else {
            val first = metrics.first()
            apps.maxByOrNull { pkg ->
                runCatching {
                    val r = HealthConnectClient.getOrCreate(context, PROVIDER)
                        .aggregate(AggregateRequest(setOf(first), TimeRangeFilter.between(start, end), setOf(DataOrigin(pkg))))
                    amount(r[first])
                }.getOrDefault(0.0)
            }
        }
        context.getSharedPreferences("steps", Context.MODE_PRIVATE).edit().putString("source", source).apply()
        val t = Today(day, values, System.currentTimeMillis())
        _today.value = t
        val v = JSONObject().apply { values.forEach { (m, x) -> put(m.key, x ?: JSONObject.NULL) } }
        context.getSharedPreferences("steps", Context.MODE_PRIVATE).edit()
            .putString("today", JSONObject().put("day", day.toString()).put("v", v).put("at", t.readAt).toString()).apply()
        Log.i(TAG, "read ${shown.joinToString { it.key }}: ${values.filterKeys { it in shown }}")
        return true
    }
}
