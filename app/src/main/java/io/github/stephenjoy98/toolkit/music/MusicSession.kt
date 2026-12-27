package io.github.stephenjoy98.toolkit.music

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the widget shows: one song from one player, or nothing. Position is extrapolated from [updatedAt]. */
data class NowPlaying(
    val pkg: String,
    val appName: String,
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val durationMs: Long,
    val positionMs: Long,
    val updatedAt: Long,
    val speed: Float,
    val playing: Boolean,
    /** Custom action id for thumbs up, when the player publishes one (there is no standard like action). */
    val likeAction: String?,
    /** The player's repeat mode, or null when it can't be read or changed from outside (the button is hidden then). */
    val repeat: Repeat?,
) {
    /** Where the song is now: the last reported position plus the time since, at the reported speed. */
    fun positionNow(now: Long = SystemClock.elapsedRealtime()): Long {
        val p = if (playing) positionMs + ((now - updatedAt) * speed).toLong() else positionMs
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }
}

/**
 * The player's repeat mode as the widget shows it. YouTube Music's button goes off → all (the whole queue) → one song.
 * [customAction] is set when the player offers repeat only as its own custom action; then tapping sends that.
 */
data class Repeat(val mode: Mode, val customAction: String? = null) {
    enum class Mode { OFF, ALL, ONE }
    /** The mode a tap moves to, in YouTube Music's order. */
    val next: Mode get() = when (mode) { Mode.OFF -> Mode.ALL; Mode.ALL -> Mode.ONE; Mode.ONE -> Mode.OFF }
}

/**
 * Follows the music player's media session and keeps [nowPlaying] up to date for the widget and the Music widget page.
 *
 * Android hands other apps' media sessions only to an app with notification access, through
 * [MediaSessionManager.getActiveSessions] with the component of its [MusicListener]. So everything starts when the
 * system binds that listener ([attach]) and stops when it unbinds ([detach]). Toolkit never reads notifications
 * themselves: the listener exists only as the key to the sessions.
 *
 * While a song plays, the screen is on and a widget is placed, the widget is redrawn every [TICK_MS] so its progress
 * bar moves (widgets can't animate by themselves; the time is a Chronometer the launcher counts
 * itself); with the screen off nothing ticks. Each tick redraws only the bar: the art and its colours are cached.
 */
object MusicSession {
    private const val TAG = "MusicSession"
    /** How often the progress bar moves while playing. Widgets are drawn by the launcher, so not every frame. */
    const val TICK_MS = 1_000L

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying
    private val _connected = MutableStateFlow(false)
    /** True while the system has the listener bound, so sessions can be read. */
    val connected: StateFlow<Boolean> = _connected

    private var app: Context? = null
    private var manager: MediaSessionManager? = null
    private var controller: MediaController? = null
    /**
     * The same session through androidx.media's compat controller. Android's own MediaController can't read or set the
     * repeat mode; players built on MediaSessionCompat or Media3 (YouTube Music among them) answer it through the compat
     * session's extra binder, which this controller fetches in the background (so the mode shows a moment later).
     */
    private var compat: MediaControllerCompat? = null
    private val compatCallback = object : MediaControllerCompat.Callback() {
        override fun onRepeatModeChanged(repeatMode: Int) = publish()
        override fun onSessionReady() = publish()
    }
    private val main = Handler(Looper.getMainLooper())

    /** True when the person has given Toolkit notification access (the listener is in the system's enabled list). */
    fun hasAccess(context: Context): Boolean {
        val list = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(context, MusicListener::class.java)
        return list.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { pick() }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() = pick()
    }

    /** Redraws on screen on/off and theme changes (the widget's colours are baked in, so a dark/light switch needs it). */
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_ON || intent.action == Intent.ACTION_CONFIGURATION_CHANGED) MusicWidget.updateAll(context)
            schedule()
        }
    }

    /** Called by [MusicListener.onListenerConnected]: start following sessions. */
    fun attach(context: Context) {
        val c = context.applicationContext; app = c
        val m = c.getSystemService(MediaSessionManager::class.java); manager = m
        runCatching { m.addOnActiveSessionsChangedListener(sessionsChanged, ComponentName(c, MusicListener::class.java), main) }
            .onFailure { Log.w(TAG, "no session access: $it") }
        runCatching {
            c.registerReceiver(screen, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            })
        }
        _connected.value = true
        MusicSettings.markTried()
        pick()
    }

    /** Called by [MusicListener.onListenerDisconnected]: access was taken away or the system unbound us. */
    fun detach() {
        val c = app
        runCatching { manager?.removeOnActiveSessionsChangedListener(sessionsChanged) }
        runCatching { c?.unregisterReceiver(screen) }
        controller?.unregisterCallback(callback); controller = null
        compat?.unregisterCallback(compatCallback); compat = null
        _connected.value = false
        _nowPlaying.value = null
        main.removeCallbacks(tick)
        c?.let { MusicWidget.updateAll(it) }
    }

    /** Settings changed (the player to follow): pick the session again and redraw. */
    fun refresh(context: Context) { if (_connected.value) pick() else MusicWidget.updateAll(context) }

    /** Chooses the session to follow: the chosen player's, or (when following any app) the one playing, else the first. */
    private fun pick() {
        val c = app ?: return
        val m = manager ?: return
        val sessions = runCatching { m.getActiveSessions(ComponentName(c, MusicListener::class.java)) }.getOrElse { emptyList() }
        val want = MusicSettings.player.value
        // Some apps keep an empty session around (the Google app does): following any app, only sessions with a song count.
        val withSong = sessions.filter { hasSong(it) }
        val chosen = if (want.isNotEmpty()) sessions.firstOrNull { it.packageName == want }
        else withSong.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: withSong.firstOrNull()
        if (chosen?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            compat?.unregisterCallback(compatCallback); compat = null
            controller = chosen
            chosen?.registerCallback(callback, main)
            compat = chosen?.let { ch ->
                runCatching { MediaControllerCompat(c, MediaSessionCompat.Token.fromToken(ch.sessionToken)) }
                    .onFailure { Log.w(TAG, "no compat controller: $it") }.getOrNull()
            }
            compat?.registerCallback(compatCallback, main)
        }
        Log.i(TAG, "sessions ${sessions.map { it.packageName }}, following ${chosen?.packageName ?: "none"}")
        publish()
    }

    /** Reads the followed session into [nowPlaying] and redraws the widgets. */
    private fun publish() {
        val c = app ?: return
        val ctl = controller
        val md = ctl?.metadata
        val st = ctl?.playbackState
        _nowPlaying.value = if (ctl == null || md == null || !hasSong(ctl)) null else {
            val actions = st?.customActions.orEmpty()
            fun find(vararg words: String) = actions.firstOrNull { a ->
                val n = (a.name?.toString() ?: "") + " " + a.action
                words.any { n.contains(it, ignoreCase = true) }
            }?.action
            val dislike = find("dislike", "thumbs down", "thumb_down", "thumbsdown")
            val like = actions.firstOrNull { a ->
                val n = (a.name?.toString() ?: "") + " " + a.action
                a.action != dislike && listOf("like", "thumbs up", "thumb_up", "thumbsup").any { n.contains(it, ignoreCase = true) }
            }?.action
            val repeat = repeatOf(ctl, actions)
            NowPlaying(
                pkg = ctl.packageName,
                appName = runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(ctl.packageName, 0)).toString() }.getOrDefault(ctl.packageName),
                title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "",
                artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: "",
                art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
                durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
                positionMs = st?.position ?: 0,
                updatedAt = st?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
                speed = st?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                playing = st?.state == PlaybackState.STATE_PLAYING || st?.state == PlaybackState.STATE_BUFFERING,
                likeAction = like, repeat = repeat,
            )
        }
        MusicWidget.updateAll(c)
        schedule()
    }

    /**
     * The repeat mode, read in this order: the compat session (once it's ready and answers a real mode), then a custom
     * action named "repeat" or "loop" (its name says the mode where it can: "one", "all"), else null.
     */
    private fun repeatOf(ctl: MediaController, actions: List<PlaybackState.CustomAction>): Repeat? {
        val cc = compat
        if (cc != null && cc.isSessionReady) {
            val supported = (ctl.playbackState?.actions ?: 0L) and PlaybackStateCompat.ACTION_SET_REPEAT_MODE != 0L
            val mode = when (cc.repeatMode) {
                PlaybackStateCompat.REPEAT_MODE_NONE -> Repeat.Mode.OFF
                PlaybackStateCompat.REPEAT_MODE_ONE -> Repeat.Mode.ONE
                PlaybackStateCompat.REPEAT_MODE_ALL, PlaybackStateCompat.REPEAT_MODE_GROUP -> Repeat.Mode.ALL
                else -> null
            }
            // A player that says it can set the mode, or that is repeating already, gets the button.
            if (mode != null && (supported || mode != Repeat.Mode.OFF)) return Repeat(mode)
        }
        val custom = actions.firstOrNull { a ->
            val n = (a.name?.toString() ?: "") + " " + a.action
            n.contains("repeat", ignoreCase = true) || n.contains("loop", ignoreCase = true)
        } ?: return null
        val n = (custom.name?.toString() ?: "").lowercase()
        val mode = when { "one" in n || "1" in n || "song" in n || "track" in n -> Repeat.Mode.ONE; "all" in n || "queue" in n || "playlist" in n -> Repeat.Mode.ALL; else -> Repeat.Mode.OFF }
        return Repeat(mode, custom.action)
    }

    /** Moves the repeat mode on one step (off → all → one), the way the player's own button does. */
    fun cycleRepeat() {
        val r = _nowPlaying.value?.repeat ?: return
        if (r.customAction != null) { custom(r.customAction); return }
        val mode = when (r.next) {
            Repeat.Mode.OFF -> PlaybackStateCompat.REPEAT_MODE_NONE
            Repeat.Mode.ALL -> PlaybackStateCompat.REPEAT_MODE_ALL
            Repeat.Mode.ONE -> PlaybackStateCompat.REPEAT_MODE_ONE
        }
        compat?.transportControls?.setRepeatMode(mode)
        // Show the new mode straight away; the player's own answer (onRepeatModeChanged) follows and wins.
        _nowPlaying.value = _nowPlaying.value?.copy(repeat = r.copy(mode = r.next))
        app?.let { MusicWidget.updateAll(it) }
    }

    /** True when [c] names a song (a title or an artist); an empty session is shown as "Nothing playing". */
    private fun hasSong(c: MediaController): Boolean {
        val md = c.metadata ?: return false
        return listOf(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_ARTIST)
            .any { !md.getString(it).isNullOrBlank() }
    }

    private val tick = Runnable { app?.let { MusicWidget.updateAll(it) }; schedule() }

    /** Keeps the progress bar moving while something plays and the screen is on. */
    private fun schedule() {
        main.removeCallbacks(tick)
        val c = app ?: return
        val on = c.getSystemService(PowerManager::class.java).isInteractive
        // Only while a widget is on a home screen (or the Music widget page, which runs its own tick, is open).
        val placed = runCatching { AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, MusicWidget::class.java)).isNotEmpty() }.getOrDefault(true)
        if (on && placed && _nowPlaying.value?.playing == true) main.postDelayed(tick, TICK_MS)
    }

    /**
     * Play or pause. With a followed session that's its transport controls. With none, Android's media key goes to the
     * app that played last (no permission needed), which usually resumes YouTube Music where it stopped.
     */
    fun playPause(context: Context) {
        val ctl = controller
        if (ctl != null) {
            if (ctl.playbackState?.state == PlaybackState.STATE_PLAYING) ctl.transportControls.pause() else ctl.transportControls.play()
        } else {
            val audio = context.getSystemService(AudioManager::class.java)
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
        }
    }

    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }

    /** Sends one of the player's own custom actions (thumbs up, or repeat when that's how it offers it). */
    fun custom(action: String?) { if (action != null) controller?.transportControls?.sendCustomAction(action, null) }

    /**
     * Where tapping the widget goes: the player's own "now playing" screen, else its launcher activity; with nothing
     * playing, the chosen player or YouTube Music.
     */
    fun openPlayerIntent(context: Context): android.app.PendingIntent? {
        controller?.sessionActivity?.let { return it }
        val pkg = _nowPlaying.value?.pkg ?: MusicSettings.player.value.ifEmpty { MusicSettings.YOUTUBE_MUSIC }
        val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return null
        return android.app.PendingIntent.getActivity(context, 7202, launch, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
