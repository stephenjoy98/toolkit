package io.github.stephenjoy98.toolkit.music

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log

/**
 * Debug builds only: plays a pretend song so the smoke test can see the music widget with art, times and buttons
 * (the emulator has no YouTube Music). `am broadcast -n <pkg>/.music.DebugMediaReceiver --es do play|pause|stop`.
 * The session belongs to Toolkit itself, so the test switches the widget to "Any app" first.
 */
class DebugMediaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val s = session ?: MediaSession(context.applicationContext, "toolkit-debug").also { session = it }
        when (intent.getStringExtra("do") ?: "play") {
            "stop" -> { s.isActive = false; s.release(); session = null }
            else -> {
                val playing = intent.getStringExtra("do") != "pause"
                s.setCallback(object : MediaSession.Callback() {
                    override fun onPlay() = state(s, true)
                    override fun onPause() = state(s, false)
                    override fun onSkipToNext() { Log.i(TAG, "next pressed") }
                    override fun onSkipToPrevious() { Log.i(TAG, "previous pressed") }
                    override fun onCustomAction(action: String, extras: android.os.Bundle?) { Log.i(TAG, "custom $action") }
                })
                s.setMetadata(MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "Golden Hour Drive")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "The Paper Lanterns")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 232_000)
                    .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art())
                    .build())
                state(s, playing)
                s.isActive = true
            }
        }
        Log.i(TAG, "debug session ${intent.getStringExtra("do") ?: "play"}")
    }

    private fun state(s: MediaSession, playing: Boolean) {
        s.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .addCustomAction(PlaybackState.CustomAction.Builder("thumbs_up", "Like", android.R.drawable.star_off).build())
            .addCustomAction(PlaybackState.CustomAction.Builder("thumbs_down", "Dislike", android.R.drawable.star_off).build())
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, 98_000, 1f, SystemClock.elapsedRealtime())
            .build())
        Log.i(TAG, if (playing) "playing" else "paused")
    }

    /** A warm gradient square, standing in for album art. */
    private fun art(): Bitmap {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawRect(0f, 0f, 300f, 300f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, 300f, 0xFFE87A4C.toInt(), 0xFF5A223A.toInt(), Shader.TileMode.CLAMP) })
        c.drawCircle(200f, 210f, 90f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC9A84E.toInt() })
        return b
    }

    companion object {
        private const val TAG = "DebugMedia"
        private var session: MediaSession? = null
    }
}
