package io.github.stephenjoy98.toolkit.steps

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.graphics.Bitmap
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.music.WidgetColours
import io.github.stephenjoy98.toolkit.ui.MainActivity
import java.util.concurrent.TimeUnit

/**
 * The step counter home-screen widget (1.3.0, mockups approved 2026-12-27): today's numbers from Health Connect for
 * one to three metrics the person picks ([StepSettings.shown]), each in its own colour.
 *
 * Three layouts, picked per size ([kindFor]): round (squarish sizes, the ring bitmap from [StepArt]), wide (4×2 and
 * wider: the ring plus a tile per metric) and row (one row tall: tiles side by side, as many as fit). On Android 12+
 * the launcher gets one RemoteViews per size and switches as the widget is resized; older Android gets the layout for
 * the size in the widget's options. Every size shares one ring bitmap, so an update carries it once.
 * Tapping it opens the app the steps come from (`HealthData.openSourceIntent`), or the Step counter page until set up.
 *
 * Numbers come from [HealthData]'s stored reading; [StepRefreshWorker] reads again every 15 minutes while a widget is
 * placed, and Toolkit reads whenever it's opened.
 */
class StepWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        StepRefreshWorker.schedule(context)
        updateAll(context)
    }

    override fun onEnabled(context: Context) { StepRefreshWorker.schedule(context) }
    override fun onDisabled(context: Context) { StepRefreshWorker.cancel(context) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        if (Build.VERSION.SDK_INT < 31) update(context, manager, id)
    }

    /** Which layout a size gets. */
    enum class Kind { ROUND, WIDE, ROW }

    companion object {
        /** Sizes handed to the launcher on Android 12+ (dp); it uses the biggest that fits the widget's cells. */
        private val SIZES = listOf(110f to 40f, 180f to 40f, 250f to 40f, 320f to 40f, 110f to 110f, 180f to 110f, 250f to 110f,
            320f to 110f, 110f to 180f, 180f to 180f, 250f to 180f, 320f to 180f)

        /** Squarish → round; at least ~2 rows and wide → ring plus tiles; one row → tiles. */
        fun kindFor(widthDp: Float, heightDp: Float): Kind = when {
            widthDp < heightDp * 1.6f -> Kind.ROUND
            heightDp >= 100f -> Kind.WIDE
            else -> Kind.ROW
        }

        /** True when any step counter widget is on a home screen. */
        fun placed(context: Context): Boolean = runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, StepWidget::class.java)).isNotEmpty()
        }.getOrDefault(false)

        /** Redraws every step counter widget. Cheap when there are none. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, StepWidget::class.java)) }.getOrNull() ?: return
            ids.forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val frame = Frame.now(context)
            val views = if (Build.VERSION.SDK_INT >= 31) {
                RemoteViews(SIZES.associate { (w, h) -> SizeF(w, h) to render(context, w, h, frame) })
            } else {
                val o = manager.getAppWidgetOptions(id)
                render(context, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).toFloat(), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).toFloat(), frame)
            }
            runCatching { manager.updateAppWidget(id, views) }
        }

        /**
         * Everything one redraw needs, shared by every size. [sample] fills in example numbers (the setup page's
         * preview before Health Connect is allowed); otherwise metrics without a reading show "No data yet", and
         * [setUp] replaces the bottom line when reading isn't allowed.
         */
        class Frame(val items: List<StepArt.Item>, val palette: StepArt.Palette, val ring: Bitmap, val setUp: Boolean) {
            companion object {
                fun now(context: Context, sample: Boolean = false): Frame {
                    val palette = if (WidgetColours.isDark(context)) StepArt.Palette.DARK else StepArt.Palette.LIGHT
                    val today = HealthData.today.value?.current()
                    val allowed = HealthData.allShownAllowed()
                    val items = StepSettings.shown.value.map { m ->
                        val goal = StepSettings.goal(m)
                        val value = if (sample) goal * SAMPLE[m.ordinal] else if (HealthData.permission(m) in HealthData.granted.value) today?.values?.get(m) else null
                        StepArt.Item(m, value, goal, StepSettings.colour(m))
                    }
                    val setUp = !sample && !allowed
                    return Frame(items, palette, StepArt.round(items, palette, if (setUp) "Tap to set up" else null), setUp)
                }

                /** Example progress per metric for previews: a mix of under, at and over the goal. */
                private val SAMPLE = doubleArrayOf(0.86, 0.82, 1.27, 0.7, 1.0)
            }
        }

        /** Fills the layout for a widget [w]×[h] dp from [frame]. Also used by the setup page's previews. */
        fun render(context: Context, w: Float, h: Float, frame: Frame = Frame.now(context)): RemoteViews {
            val kind = kindFor(w, h)
            val p = frame.palette
            val v = RemoteViews(context.packageName, when (kind) {
                Kind.ROUND -> R.layout.widget_steps_round; Kind.WIDE -> R.layout.widget_steps_wide; Kind.ROW -> R.layout.widget_steps_row
            })
            // Tap: the app the steps come from (or Health Connect); Toolkit's Step counter page until reading is allowed.
            v.setOnClickPendingIntent(R.id.s_root, if (frame.setUp) MainActivity.openIntent(context, MainActivity.OPEN_STEPS)
                else PendingIntent.getActivity(context, 7301, HealthData.openSourceIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            v.setContentDescription(R.id.s_root, "Step counter: " + StepArt.describe(frame.items))
            if (kind != Kind.ROW) v.setImageViewBitmap(R.id.s_ring, frame.ring)
            if (kind == Kind.ROUND) return v
            v.setInt(R.id.s_bg, "setColorFilter", p.card)
            // As many tiles as fit: one row gets one per ~130 dp (so "12,345" fits beside the icon); the percentage chip
            // needs ~200 dp of tile.
            val tilesWidth = if (kind == Kind.WIDE) w - h else w
            val count = if (kind == Kind.WIDE) frame.items.size else minOf(frame.items.size, maxOf(1, (w / 130f).toInt()))
            val chip = if (kind == Kind.WIDE) tilesWidth >= 200f else tilesWidth / count >= 200f
            TILES.forEachIndexed { i, t ->
                val item = frame.items.getOrNull(i)?.takeIf { i < count }
                v.setViewVisibility(t.root, if (item != null) View.VISIBLE else View.GONE)
                if (item == null) return@forEachIndexed
                val c = item.colour
                v.setInt(t.bg, "setColorFilter", p.container(c))
                v.setInt(t.dot, "setColorFilter", p.dot(c))
                v.setImageViewResource(t.icon, item.metric.icon)
                v.setInt(t.icon, "setColorFilter", p.onContainer(c))
                v.setTextViewText(t.label, item.metric.short); v.setTextColor(t.label, p.onContainer(c))
                v.setTextViewText(t.value, item.number); v.setTextColor(t.value, p.value)
                v.setTextViewText(t.unit, if (item.value == null) (if (frame.setUp) "tap to set up" else "no data yet") else item.metric.unit())
                v.setTextColor(t.unit, p.onContainer(c))
                v.setViewVisibility(t.badge, if (tilesWidth / count >= 110f) View.VISIBLE else View.GONE)
                v.setViewVisibility(t.chip, if (chip && item.value != null) View.VISIBLE else View.GONE)
                val met = item.fraction >= 1f
                v.setInt(t.chipBg, "setColorFilter", if (met) p.ring(c) else p.dot(c))
                v.setTextViewText(t.chipText, item.chip())
                v.setTextColor(t.chipText, if (met) p.container(c) else p.onContainer(c))
            }
            return v
        }

        private class TileIds(val root: Int, val bg: Int, val badge: Int, val dot: Int, val icon: Int, val label: Int, val value: Int,
            val unit: Int, val chip: Int, val chipBg: Int, val chipText: Int)

        private val TILES = listOf(
            TileIds(R.id.t1, R.id.t1_bg, R.id.t1_badge, R.id.t1_dot, R.id.t1_ic, R.id.t1_label, R.id.t1_val, R.id.t1_unit, R.id.t1_chip, R.id.t1_chip_bg, R.id.t1_chip_text),
            TileIds(R.id.t2, R.id.t2_bg, R.id.t2_badge, R.id.t2_dot, R.id.t2_ic, R.id.t2_label, R.id.t2_val, R.id.t2_unit, R.id.t2_chip, R.id.t2_chip_bg, R.id.t2_chip_text),
            TileIds(R.id.t3, R.id.t3_bg, R.id.t3_badge, R.id.t3_dot, R.id.t3_ic, R.id.t3_label, R.id.t3_val, R.id.t3_unit, R.id.t3_chip, R.id.t3_chip_bg, R.id.t3_chip_text),
        )
    }
}

/**
 * Reads Health Connect again and redraws the step counter widgets, every 15 minutes (WorkManager's shortest period)
 * while one is placed. A read refused in the background (no "Access data in the background") keeps the last numbers.
 */
class StepRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        HealthData.refresh(applicationContext)
        StepWidget.updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val NAME = "steps_refresh"
        fun schedule(context: Context) = WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            NAME, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<StepRefreshWorker>(15, TimeUnit.MINUTES).build())
        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}
