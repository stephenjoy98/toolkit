package io.github.stephenjoy98.toolkit.video

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import io.github.stephenjoy98.toolkit.data.Prefs.enumOr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Where parts are saved (Settings › Video splitter › Save parts to). */
enum class SaveFolder(val label: String) {
    /** Movies/VideoSplits: the default; MediaStore needs no permission for it on Android 10+. */
    VIDEO_SPLITS("Movies › VideoSplits"),
    MOVIES("Movies"),
    /** A folder picked with Android's folder picker ([VideoSettings.customFolder]); Toolkit keeps its permission. */
    CUSTOM("Another folder"),
}

/** A video picked before, for the "Recent" list on the Video splitter's first screen. */
data class RecentVideo(val uri: Uri, val name: String, val durationMs: Long, val width: Int, val height: Int, val size: Long)

/**
 * Video splitter settings (SharedPreferences "video"), as StateFlows like [io.github.stephenjoy98.toolkit.data.Prefs].
 * Call [init] once from the Application.
 */
object VideoSettings {
    private lateinit var prefs: SharedPreferences

    private val _folder = MutableStateFlow(SaveFolder.VIDEO_SPLITS)
    val folder: StateFlow<SaveFolder> = _folder.asStateFlow()
    private val _customFolder = MutableStateFlow<Uri?>(null)
    /** The tree URI from ACTION_OPEN_DOCUMENT_TREE when [folder] is [SaveFolder.CUSTOM]. */
    val customFolder: StateFlow<Uri?> = _customFolder.asStateFlow()
    private val _folderPerVideo = MutableStateFlow(false)
    val folderPerVideo: StateFlow<Boolean> = _folderPerVideo.asStateFlow()
    private val _exactCuts = MutableStateFlow(true)
    val exactCuts: StateFlow<Boolean> = _exactCuts.asStateFlow()
    private val _numbering = MutableStateFlow(Numbering.TWO)
    val numbering: StateFlow<Numbering> = _numbering.asStateFlow()
    private val _separator = MutableStateFlow(Separator.DASH)
    val separator: StateFlow<Separator> = _separator.asStateFlow()
    private val _mergeShortLast = MutableStateFlow(false)
    val mergeShortLast: StateFlow<Boolean> = _mergeShortLast.asStateFlow()
    private val _recent = MutableStateFlow<List<RecentVideo>>(emptyList())
    val recent: StateFlow<List<RecentVideo>> = _recent.asStateFlow()
    private val _tried = MutableStateFlow(false)
    /** True once a video has been split: the home tile stops showing NEW. */
    val tried: StateFlow<Boolean> = _tried.asStateFlow()
    private val _deleteAfter = MutableStateFlow(DeleteAfter.DAY)
    /** How long "Share all and delete" keeps shared parts ([ShareCleanup]). */
    val deleteAfter: StateFlow<DeleteAfter> = _deleteAfter.asStateFlow()
    private val _deleteTried = MutableStateFlow(false)
    /** True once "Share all and delete" has been used: its settings tile stops showing NEW. */
    val deleteTried: StateFlow<Boolean> = _deleteTried.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("video", Context.MODE_PRIVATE)
        _folder.value = enumOr(prefs.getString("folder", null), SaveFolder.VIDEO_SPLITS)
        _customFolder.value = prefs.getString("custom_folder", null)?.let(Uri::parse)
        _folderPerVideo.value = prefs.getBoolean("folder_per_video", false)
        _exactCuts.value = prefs.getBoolean("exact_cuts", true)
        _numbering.value = enumOr(prefs.getString("numbering", null), Numbering.TWO)
        _separator.value = enumOr(prefs.getString("separator", null), Separator.DASH)
        _mergeShortLast.value = prefs.getBoolean("merge_short_last", false)
        _tried.value = prefs.getBoolean("tried", false)
        _deleteAfter.value = enumOr(prefs.getString("delete_after", null), DeleteAfter.DAY)
        _deleteTried.value = prefs.getBoolean("delete_tried", false)
        _recent.value = runCatching {
            val a = JSONArray(prefs.getString("recent", "[]"))
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                RecentVideo(Uri.parse(o.getString("u")), o.getString("n"), o.getLong("d"), o.optInt("w"), o.optInt("h"), o.optLong("s"))
            }
        }.getOrDefault(emptyList())
    }

    fun setFolder(v: SaveFolder, custom: Uri? = _customFolder.value) {
        _folder.value = v; _customFolder.value = custom
        prefs.edit().putString("folder", v.name).putString("custom_folder", custom?.toString()).apply()
    }
    fun setFolderPerVideo(v: Boolean) { _folderPerVideo.value = v; prefs.edit().putBoolean("folder_per_video", v).apply() }
    fun setExactCuts(v: Boolean) { _exactCuts.value = v; prefs.edit().putBoolean("exact_cuts", v).apply() }
    fun setNumbering(v: Numbering) { _numbering.value = v; prefs.edit().putString("numbering", v.name).apply() }
    fun setSeparator(v: Separator) { _separator.value = v; prefs.edit().putString("separator", v.name).apply() }
    fun setMergeShortLast(v: Boolean) { _mergeShortLast.value = v; prefs.edit().putBoolean("merge_short_last", v).apply() }
    fun setDeleteAfter(v: DeleteAfter) { _deleteAfter.value = v; prefs.edit().putString("delete_after", v.name).apply() }
    fun markDeleteTried() { if (!_deleteTried.value) { _deleteTried.value = true; prefs.edit().putBoolean("delete_tried", true).apply() } }
    fun markTried() { if (!_tried.value) { _tried.value = true; prefs.edit().putBoolean("tried", true).apply() } }

    /** Puts [video] at the top of the recent list (newest first, at most [MAX_RECENT]). */
    fun addRecent(video: RecentVideo) {
        val list = (listOf(video) + _recent.value.filter { it.uri != video.uri }).take(MAX_RECENT)
        _recent.value = list
        save(list)
    }

    /** Drops [uri] from the recent list, e.g. when the video can no longer be opened. */
    fun forgetRecent(uri: Uri) {
        val list = _recent.value.filter { it.uri != uri }
        if (list.size != _recent.value.size) { _recent.value = list; save(list) }
    }

    private fun save(list: List<RecentVideo>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("u", it.uri.toString()).put("n", it.name).put("d", it.durationMs).put("w", it.width).put("h", it.height).put("s", it.size)) }
        prefs.edit().putString("recent", a.toString()).apply()
    }

    const val MAX_RECENT = 3
}
