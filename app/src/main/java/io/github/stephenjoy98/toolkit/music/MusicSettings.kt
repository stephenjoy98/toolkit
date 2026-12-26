package io.github.stephenjoy98.toolkit.music

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The music widget's settings, in SharedPreferences "music". Call [init] from the Application.
 *
 * - [player]: the package whose media session the widget follows. YouTube Music by default; "" follows whichever app
 *   is playing.
 * - [artColours]: colour the widget from the album art while something plays. With nothing playing (or this off) the
 *   widget follows Toolkit's own theme (owner, 2026-12-26).
 * - [likes]: show thumbs up / down on the sizes that have room, when the player offers them as custom actions.
 * - [tried]: the home tile and its page stay NEW until notification access has been granted once.
 */
object MusicSettings {
    /** YouTube Music's package. Only its name is shown in the app; nothing of its look is copied. */
    const val YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"

    private lateinit var prefs: SharedPreferences
    private val _player = MutableStateFlow(YOUTUBE_MUSIC)
    val player: StateFlow<String> = _player
    private val _artColours = MutableStateFlow(true)
    val artColours: StateFlow<Boolean> = _artColours
    private val _likes = MutableStateFlow(true)
    val likes: StateFlow<Boolean> = _likes
    private val _tried = MutableStateFlow(false)
    val tried: StateFlow<Boolean> = _tried

    fun init(context: Context) {
        prefs = context.getSharedPreferences("music", Context.MODE_PRIVATE)
        _player.value = prefs.getString("player", YOUTUBE_MUSIC) ?: YOUTUBE_MUSIC
        _artColours.value = prefs.getBoolean("art_colours", true)
        _likes.value = prefs.getBoolean("likes", true)
        _tried.value = prefs.getBoolean("tried", false)
    }

    fun setPlayer(context: Context, pkg: String) { _player.value = pkg; prefs.edit().putString("player", pkg).apply(); MusicSession.refresh(context) }
    fun setArtColours(context: Context, on: Boolean) { _artColours.value = on; prefs.edit().putBoolean("art_colours", on).apply(); MusicWidget.updateAll(context) }
    fun setLikes(context: Context, on: Boolean) { _likes.value = on; prefs.edit().putBoolean("likes", on).apply(); MusicWidget.updateAll(context) }
    fun markTried() { if (!_tried.value) { _tried.value = true; prefs.edit().putBoolean("tried", true).apply() } }
}
