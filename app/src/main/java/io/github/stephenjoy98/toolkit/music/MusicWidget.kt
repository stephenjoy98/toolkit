package io.github.stephenjoy98.toolkit.music

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.Haptics
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.ui.MainActivity
import kotlin.math.PI
import kotlin.math.sin

/**
 * The size a music widget is drawn at. Picked from the widget's width and height in dp, never from a cell count,
 * because a 5×1 on one launcher is a different width from another's (mockup "music_widget_sizes", approved 2026-12-26).
 */
enum class WidgetSize(val tall: Boolean, val minWidthDp: Float, val minHeightDp: Float) {
    /** 2×1: art and play/pause. */
    ROW_S(false, 0f, 0f),
    /** 3×1: plus the song and artist. */
    ROW_M(false, 180f, 0f),
    /** 4×1: plus a thin progress bar and previous / next. */
    ROW_L(false, 250f, 0f),
    /** 5×1 and wider: plus the times beside the bar and the like buttons. */
    ROW_XL(false, 320f, 0f),
    /** 3×2: art beside the song, wavy bar, previous · play · next. */
    TALL_M(true, 180f, 130f),
    /** 4×2: bigger, plus the app's name and the like buttons. */
    TALL_L(true, 250f, 130f),
    /** 5×2 and wider: the same with more room between the buttons. */
    TALL_XL(true, 320f, 130f);

    companion object {
        /** The biggest size that fits [w] × [h] dp (what Android 12+ does with the size map, for older Android). */
        fun pick(w: Float, h: Float): WidgetSize = entries.filter { w >= it.minWidthDp && h >= it.minHeightDp }
            .maxByOrNull { it.minHeightDp * 1000 + it.minWidthDp } ?: ROW_S
    }
}

/**
 * The music widget (Toolkit 1.1.0): a YouTube Music style player for the home screen, in Toolkit's M3 Expressive look.
 *
 * How it's drawn: [render] fills one of two layouts (one row, or two rows and more) for a [WidgetSize], showing or
 * hiding parts. On Android 12+ it hands the launcher a RemoteViews per size and the launcher switches as the widget is
 * resized; older Android gets the layout for the size in the widget's options ([onAppWidgetOptionsChanged]).
 * Colours are baked in ([WidgetColours]): the album art's while something plays, Toolkit's own theme when nothing does.
 *
 * Buttons send broadcasts back here ([onReceive]), which call [MusicSession]. Without notification access the widget
 * says so and opens the Music widget page in Toolkit.
 */
class MusicWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = updateAll(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        if (Build.VERSION.SDK_INT < 31) update(context, manager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        // Each button its own feel, like the rest of the app (app-common's haptics); the launcher doesn't buzz for
        // widget taps itself. Play/pause follows what the tap is about to do.
        val feel = when (intent.action) {
            ACTION_PLAY -> if (MusicSession.nowPlaying.value?.playing == true) Haptic.OFF else Haptic.ON
            ACTION_NEXT, ACTION_PREV -> Haptic.SELECT
            ACTION_LIKE -> Haptic.CONFIRM
            ACTION_DISLIKE -> Haptic.OFF
            else -> null
        }
        feel?.let { Haptics.play(context, it) }
        when (intent.action) {
            ACTION_PLAY -> MusicSession.playPause(context)
            ACTION_NEXT -> MusicSession.next()
            ACTION_PREV -> MusicSession.previous()
            ACTION_LIKE -> MusicSession.custom(MusicSession.nowPlaying.value?.likeAction)
            ACTION_DISLIKE -> MusicSession.custom(MusicSession.nowPlaying.value?.dislikeAction)
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_PLAY = "io.github.stephenjoy98.toolkit.music.PLAY"
        const val ACTION_NEXT = "io.github.stephenjoy98.toolkit.music.NEXT"
        const val ACTION_PREV = "io.github.stephenjoy98.toolkit.music.PREV"
        const val ACTION_LIKE = "io.github.stephenjoy98.toolkit.music.LIKE"
        const val ACTION_DISLIKE = "io.github.stephenjoy98.toolkit.music.DISLIKE"

        /** Redraws every music widget on the home screen. Cheap when there are none. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, MusicWidget::class.java)) }.getOrNull() ?: return
            ids.forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val frame = Frame.now(context)
            val views = if (Build.VERSION.SDK_INT >= 31) {
                RemoteViews(WidgetSize.entries.associate { SizeF(it.minWidthDp.coerceAtLeast(110f), it.minHeightDp.coerceAtLeast(40f)) to render(context, it, frame) })
            } else {
                val o = manager.getAppWidgetOptions(id)
                render(context, WidgetSize.pick(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).toFloat(), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).toFloat()), frame)
            }
            runCatching { manager.updateAppWidget(id, views) }
        }

        /**
         * Everything one redraw needs, worked out once and shared by every size: the same Bitmap objects in every
         * RemoteViews are sent once (RemoteViews keeps one bitmap cache for a size map), which keeps the update well
         * under the 1 MB a widget update may carry.
         */
        class Frame(val now: NowPlaying?, val colours: WidgetColours, val art: Bitmap, val rowBar: Bitmap?, val wavyBar: Bitmap?, val access: Boolean) {
            companion object {
                fun now(context: Context): Frame {
                    val np = MusicSession.nowPlaying.value
                    val dark = WidgetColours.isDark(context)
                    val theme = WidgetColours.theme(context, dark)
                    // The art and its colours only change with the song; the bar redraws every second, so keep them.
                    val src = np?.art
                    val cached = artCache?.takeIf { it.first === src && it.third == dark }
                    val art = cached?.second?.first ?: src?.let { roundedArt(it) }
                    val artTone = cached?.second?.second ?: art?.let { WidgetColours.fromArt(samplePixels(it), dark) }
                    if (cached == null) artCache = Triple(src, art to artTone, dark)
                    val colours = if (np != null && art != null && MusicSettings.artColours.value) artTone ?: theme else theme
                    val frac = np?.let { if (it.durationMs > 0) it.positionNow().toFloat() / it.durationMs else 0f }
                    return Frame(
                        np, colours, art ?: placeholderArt(context, colours),
                        frac?.let { bar(it, colours, wavy = false) }, frac?.let { bar(it, colours, wavy = np.playing, tall = true) },
                        MusicSession.hasAccess(context),
                    )
                }
            }
        }

        /** Fills a layout for [size] from [frame]. Also used by the Music widget page's live preview. */
        fun render(context: Context, size: WidgetSize, frame: Frame = Frame.now(context)): RemoteViews {
            val v = RemoteViews(context.packageName, if (size.tall) R.layout.widget_music_tall else R.layout.widget_music_row)
            val c = frame.colours
            val np = frame.now
            v.setInt(R.id.m_bg, "setColorFilter", c.bg)
            v.setImageViewBitmap(R.id.m_art, frame.art)

            val title: String; val sub: String
            when {
                np != null -> { title = np.title.ifEmpty { np.appName }; sub = np.artist }
                !frame.access -> { title = "Music player"; sub = "Tap to set up in Toolkit" }
                else -> { title = "Nothing playing"; sub = "Tap to open ${playerName(context)}" }
            }
            v.setTextViewText(R.id.m_title, title); v.setTextColor(R.id.m_title, c.on)
            v.setTextViewText(R.id.m_artist, sub); v.setTextColor(R.id.m_artist, c.variant)
            if (size.tall) {
                v.setTextViewText(R.id.m_app, np?.appName ?: ""); v.setTextColor(R.id.m_app, c.variant)
                v.setViewVisibility(R.id.m_app, if (np != null && size != WidgetSize.TALL_M) View.VISIBLE else View.GONE)
                v.setTextViewTextSize(R.id.m_title, android.util.TypedValue.COMPLEX_UNIT_SP, if (size == WidgetSize.TALL_M) 16f else 19f)
            }
            val textShown = size != WidgetSize.ROW_S
            v.setViewVisibility(R.id.m_text, if (textShown) View.VISIBLE else View.GONE)
            if (!size.tall) v.setViewVisibility(R.id.m_space, if (textShown) View.GONE else View.VISIBLE)

            // Progress: thin on 4×1, with times from 5×1, wavy on two rows.
            val barShown = np != null && np.durationMs > 0 && size != WidgetSize.ROW_S && size != WidgetSize.ROW_M
            v.setViewVisibility(R.id.m_bar_row, if (barShown) View.VISIBLE else View.GONE)
            if (barShown) {
                v.setImageViewBitmap(R.id.m_bar, if (size.tall) frame.wavyBar else frame.rowBar)
                val timesShown = size.tall || size == WidgetSize.ROW_XL
                v.setViewVisibility(R.id.m_pos, if (timesShown) View.VISIBLE else View.GONE)
                v.setViewVisibility(R.id.m_dur, if (timesShown) View.VISIBLE else View.GONE)
                // A Chronometer: the launcher counts the seconds itself, so the time ticks every second between our redraws.
                // Its text is Android's elapsed-time format (00:05), so clock() writes the length the same way.
                val pos = np!!.positionNow()
                v.setChronometer(R.id.m_pos, SystemClock.elapsedRealtime() - pos, null, np.playing && np.speed == 1f)
                v.setTextColor(R.id.m_pos, c.variant)
                v.setTextViewText(R.id.m_dur, clock(np.durationMs)); v.setTextColor(R.id.m_dur, c.variant)
            }

            // Buttons: play always; skip from 4×1 (3×2 when tall); likes on two rows (4×2 and wider) when the player offers them;
            // never on one row: at 5×1 they squeezed the song and the times (owner, 2026-12-26).
            val skips = np != null && size != WidgetSize.ROW_S && size != WidgetSize.ROW_M
            val likes = skips && MusicSettings.likes.value && size in setOf(WidgetSize.TALL_L, WidgetSize.TALL_XL) &&
                (np!!.likeAction != null || np.dislikeAction != null)
            button(context, v, R.id.m_play, R.id.m_play_bg, R.id.m_play_ic, c.pill, c.onPill, ACTION_PLAY, true,
                if (np?.playing == true) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (np?.playing == true) "Pause" else "Play")
            button(context, v, R.id.m_prev, R.id.m_prev_bg, R.id.m_prev_ic, c.button, c.on, ACTION_PREV, skips, R.drawable.ic_skip_previous, "Previous")
            button(context, v, R.id.m_next, R.id.m_next_bg, R.id.m_next_ic, c.button, c.on, ACTION_NEXT, skips, R.drawable.ic_skip_next, "Next")
            button(context, v, R.id.m_up, R.id.m_up_bg, R.id.m_up_ic, c.button, c.on, ACTION_LIKE, likes && np?.likeAction != null, R.drawable.ic_thumb_up_off_alt, "Like")
            button(context, v, R.id.m_down, R.id.m_down_bg, R.id.m_down_ic, c.button, c.on, ACTION_DISLIKE, likes && np?.dislikeAction != null, R.drawable.ic_thumb_down_off_alt, "Dislike")

            // The art and the words open the player, or Toolkit's setup page without access.
            val open = if (!frame.access) MainActivity.openIntent(context, MainActivity.OPEN_MUSIC)
            else MusicSession.openPlayerIntent(context) ?: MainActivity.openIntent(context, MainActivity.OPEN_MUSIC)
            v.setOnClickPendingIntent(R.id.m_art, open)
            v.setOnClickPendingIntent(R.id.m_text, open)
            if (!size.tall) v.setOnClickPendingIntent(R.id.m_space, open)
            return v
        }

        private fun button(context: Context, v: RemoteViews, id: Int, bg: Int, ic: Int, fill: Int, tint: Int, action: String, shown: Boolean, icon: Int, label: String) {
            v.setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)
            if (!shown) return
            v.setInt(bg, "setColorFilter", fill)
            v.setImageViewResource(ic, icon)
            v.setInt(ic, "setColorFilter", tint)
            v.setContentDescription(id, label)
            val intent = Intent(context, MusicWidget::class.java).setAction(action)
            v.setOnClickPendingIntent(id, PendingIntent.getBroadcast(context, action.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        /** "YouTube Music", the chosen app's name, or "your music app" when following any app. */
        fun playerName(context: Context): String {
            val pkg = MusicSettings.player.value
            if (pkg.isEmpty()) return "your music app"
            return runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString() }
                .getOrDefault(if (pkg == MusicSettings.YOUTUBE_MUSIC) "YouTube Music" else pkg)
        }

        /** m:ss, or h:mm:ss for an hour or more. */
        fun clock(ms: Long): String {
            val s = (ms / 1000).coerceAtLeast(0)
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
        }

        private const val ART_PX = 192

        /** The last song's art, its rounded copy and colours, and whether they were for the dark theme. */
        @Volatile private var artCache: Triple<Bitmap?, Pair<Bitmap?, WidgetColours?>, Boolean>? = null

        /** The art scaled to [ART_PX] square (centre crop) with M3 rounded corners, so the launcher needn't clip it. */
        fun roundedArt(src: Bitmap): Bitmap {
            val out = Bitmap.createBitmap(ART_PX, ART_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val r = ART_PX * 0.22f
            canvas.drawRoundRect(RectF(0f, 0f, ART_PX.toFloat(), ART_PX.toFloat()), r, r, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            val side = minOf(src.width, src.height)
            val from = android.graphics.Rect((src.width - side) / 2, (src.height - side) / 2, (src.width + side) / 2, (src.height + side) / 2)
            canvas.drawBitmap(src, from, RectF(0f, 0f, ART_PX.toFloat(), ART_PX.toFloat()), paint)
            return out
        }

        /** The music-note square shown when there's no art (nothing playing, or a player that sends none). */
        private fun placeholderArt(context: Context, c: WidgetColours): Bitmap {
            val out = Bitmap.createBitmap(ART_PX, ART_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val r = ART_PX * 0.22f
            canvas.drawRoundRect(RectF(0f, 0f, ART_PX.toFloat(), ART_PX.toFloat()), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.button })
            ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()?.apply {
                setTint(c.variant); val s = ART_PX * 0.42f; val o = ((ART_PX - s) / 2).toInt()
                setBounds(o, o, o + s.toInt(), o + s.toInt()); draw(canvas)
            }
            return out
        }

        /** Every 6th pixel of the art, enough for its main hue. */
        private fun samplePixels(b: Bitmap): IntArray {
            val all = IntArray(b.width * b.height); b.getPixels(all, 0, b.width, 0, 0, b.width, b.height)
            return IntArray(all.size / 6) { all[it * 6] }.filter { Color.alpha(it) > 200 }.toIntArray()
        }

        /**
         * The progress bar as a small bitmap, stretched by the layout: the played part in the pill colour (wavy, like
         * the M3 Expressive player bar, while playing on two rows), a gap, the rest in the track colour, a stop mark.
         */
        fun bar(fraction: Float, c: WidgetColours, wavy: Boolean, tall: Boolean = false): Bitmap {
            // Two rows: always the 16 dp-tall bitmap (a thin line when paused), so the layout never stretches it thick.
            val w = 400; val h = if (tall) 32 else 8
            // The wave moves a quarter of its length each second (one redraw), so it travels like the M3 player's bar.
            val phase = (SystemClock.elapsedRealtime() / 1000 % 4) * 10f
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val f = fraction.coerceIn(0f, 1f)
            val x = (w * f)
            val stroke = if (tall) 7f else h.toFloat()
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
            val mid = h / 2f
            p.color = c.track
            if (x + 10 < w - stroke / 2) canvas.drawLine(minOf(w - stroke / 2, x + 10), mid, w - stroke / 2, mid, p)
            p.color = c.pill
            if (x > stroke / 2) {
                if (wavy) {
                    val path = Path(); var px = stroke / 2; path.moveTo(px, mid)
                    while (px < x - 2) { px += 2f; path.lineTo(px, mid + (h / 2f - stroke) * sin((px - phase) / 40f * 2 * PI).toFloat()) }
                    canvas.drawPath(path, p)
                } else canvas.drawLine(stroke / 2, mid, maxOf(stroke / 2, x - 2), mid, p)
            }
            if (tall) { p.strokeWidth = 6f; canvas.drawLine(x.coerceIn(3f, w - 3f), 2f, x.coerceIn(3f, w - 3f), h - 2f, p) }
            return out
        }
    }
}
