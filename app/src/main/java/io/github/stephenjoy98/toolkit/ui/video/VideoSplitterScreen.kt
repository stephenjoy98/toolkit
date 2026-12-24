package io.github.stephenjoy98.toolkit.ui.video

import androidx.compose.runtime.withFrameNanos
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.theme.spatialSpring
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.ui.MaterialIcon
import io.github.stephenjoy98.toolkit.ui.PageScaffold
import io.github.stephenjoy98.toolkit.ui.Page
import io.github.stephenjoy98.toolkit.ui.TipIconButton
import io.github.stephenjoy98.toolkit.video.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Saves a list of times (milliseconds) across rotation and process death, as a LongArray. */
private val TimesSaver = Saver<List<Long>, LongArray>(save = { it.toLongArray() }, restore = { it.toList() })

/** The ways to split (approved mockups: screens 3 and 5, and By size from 2026-12-24). */
private enum class Mode(val label: String) { MARKERS("Markers"), EQUAL("Equal parts"), SIZE("By size") }

/** By size's quick picks, in MB (approved mockup, 2026-12-24). */
private val QUICK_MB = listOf(10, 16, 25, 50, 100, 500)

/** Equal parts' quick picks: 10 s · 15 s · 30 s · 1 min · 2 min · 5 min · 10 min (user, 2026-12-24: add 10 s and 2 min). */
private val QUICK = listOf(10 to false, 15 to false, 30 to false, 1 to true, 2 to true, 5 to true, 10 to true)

/**
 * The Video splitter (Toolkit's second tool; mockups 1–10 approved 2026-12-24). Three states, one page:
 * 1. no video yet: [PickVideo] (photo picker, recent videos);
 * 2. a video: [Editor], with Markers or Equal parts, and the parts sheet;
 * 3. a split running or finished: [SplitProgress] (in SplitProgressScreen.kt), driven by [SplitWorker.state].
 */
@Composable
fun VideoSplitterScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val split by SplitWorker.state.collectAsStateWithLifecycle()
    var uriText by rememberSaveable { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<VideoInfo?>(null) }
    val uri = uriText?.let(Uri::parse)

    fun choose(picked: Uri) {
        scope.launch {
            // Keep access across restarts where Android allows it (the picker's own URIs, from Android 11), so the
            // recent list keeps working. Not every URI can be kept; then it simply works for this visit.
            runCatching { context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val loaded = VideoInfo.load(context, picked)
            if (loaded == null) {
                VideoSettings.forgetRecent(picked)
                snackbar.showSnackbar("Toolkit can't open that video")
            } else {
                info = loaded
                uriText = picked.toString()
                VideoSettings.addRecent(loaded.toRecent())
            }
        }
    }

    // A video shared to Toolkit from another app.
    val inbox by VideoInbox.pending.collectAsStateWithLifecycle()
    LaunchedEffect(inbox) { inbox?.let { VideoInbox.pending.value = null; SplitWorker.reset(); choose(it) } }
    // After rotation the URI is restored but the details need reading again.
    LaunchedEffect(uri) { if (uri != null && info?.uri != uri) info = VideoInfo.load(context, uri) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::choose) }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }

    PageScaffold(
        "Video splitter", onBack, snackbar,
        actions = {
            if (split is SplitState.Idle && uri != null) TipIconButton(R.drawable.ic_video_library, "Pick another video", pick)
            if (split is SplitState.Idle) TipIconButton(R.drawable.ic_settings, "Video splitter settings", { open(Page.VideoSettings) })
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val view = when {
                split !is SplitState.Idle -> 2
                uri != null && info != null -> 1
                else -> 0
            }
            AnimatedContent(view, transitionSpec = { fadeIn(effectsSpring()) togetherWith fadeOut(effectsSpring()) }, label = "view") { v ->
                when (v) {
                    2 -> SplitProgress(split, onAnother = { SplitWorker.reset(); uriText = null; info = null })
                    1 -> info?.let { Editor(it, snackbar) }
                    else -> PickVideo(pick, ::choose)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ picking

/** Screen 2: a card with "Choose a video", the recent videos, and where parts go. */
@Composable
private fun PickVideo(pick: () -> Unit, choose: (Uri) -> Unit) {
    val recent by VideoSettings.recent.collectAsStateWithLifecycle()
    val folder by VideoSettings.folder.collectAsStateWithLifecycle()
    val tree by VideoSettings.customFolder.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                    MaterialIcon(R.drawable.ic_video_library, null, Modifier.size(44.dp))
                }
                Text("Pick a video to split", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 20.dp))
                Text(
                    "Split it at markers you place, or into equal parts of any length.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
                )
                Button(onClick = tapped(onClick = pick), contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp)) {
                    MaterialIcon(R.drawable.ic_video_library, null)
                    Spacer(Modifier.width(10.dp))
                    Text("Choose a video", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (recent.isNotEmpty()) {
            Text("Recent", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp, bottom = 8.dp, start = 4.dp))
            recent.forEachIndexed { i, v -> RecentRow(v, i, recent.size) { choose(v.uri) } }
        }
        Text(
            "Toolkit only sees the video you pick.\nParts go to ${Output.baseLabel(folder, tree)} (change in Settings).",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        )
    }
}

@Composable
private fun RecentRow(video: RecentVideo, index: Int, count: Int, onClick: () -> Unit) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(null, video.uri) { value = VideoInfo.thumbnail(context, video.uri, 120) }
    Surface(
        onClick = tapped(onClick = onClick), shape = groupShape(index, count), color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(thumb, Modifier.size(80.dp, 48.dp))
            Column(Modifier.padding(start = 14.dp)) {
                Text(video.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    VideoInfo(video.uri, video.name, video.durationMs, video.width, video.height, video.size).meta,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A small rounded video frame, or a grey box while it loads. */
@Composable
internal fun Thumb(bitmap: Bitmap?, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Grouped-list shape (M3 Expressive): 24 dp outer corners at the group's ends, 4 dp between rows. */
internal fun groupShape(index: Int, count: Int) = RoundedCornerShape(
    topStart = if (index == 0) 24.dp else 4.dp, topEnd = if (index == 0) 24.dp else 4.dp,
    bottomStart = if (index == count - 1) 24.dp else 4.dp, bottomEnd = if (index == count - 1) 24.dp else 4.dp,
)

// ------------------------------------------------------------------------------------------------ editing

/**
 * Screens 3, 3b, 4 and 5: the player, Markers / Equal parts, the timeline, and Split. The markers (cuts) and the
 * equal-parts length survive rotation; the player is made again.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun Editor(info: VideoInfo, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val duration = info.durationMs

    // The player. EXACT seeking so the frame shown is the one a marker will cut at.
    val player = remember(info.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(info.uri))
            setSeekParameters(SeekParameters.EXACT)
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }
    var position by rememberSaveable(info.uri) { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var stopAt by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(player) {
        if (position > 0) player.seekTo(position)
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        })
        while (true) {
            if (player.isPlaying) {
                position = player.currentPosition
                stopAt?.let { if (position >= it) { player.pause(); stopAt = null } }
            }
            delay(40)
        }
    }
    fun seek(t: Long) { position = t.coerceIn(0, duration); player.seekTo(position) }

    var mode by rememberSaveable { mutableStateOf(Mode.MARKERS) }
    var cuts by rememberSaveable(info.uri, stateSaver = TimesSaver) { mutableStateOf(emptyList<Long>()) }
    var selected by rememberSaveable(info.uri) { mutableStateOf<Int?>(null) }
    val history = remember(info.uri) { mutableStateListOf<List<Long>>() }
    var amount by rememberSaveable { mutableStateOf("30") }
    var minutes by rememberSaveable { mutableStateOf(false) }
    val merge by VideoSettings.mergeShortLast.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf(false) }
    val zoom = rememberTimelineZoom()

    val chunkMs = amount.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { (it * (if (minutes) 60_000 else 1000)).toLong() }
    val equalCuts = remember(chunkMs, duration, merge) { chunkMs?.let { SplitPlan.equalCuts(duration, it, merge) } ?: emptyList() }
    // By size: the byte map is read once per video, the first time By size is chosen (it reads the file's index).
    var sizeAmount by rememberSaveable { mutableStateOf("25") }
    var inGb by rememberSaveable { mutableStateOf(false) }
    val exact by VideoSettings.exactCuts.collectAsStateWithLifecycle()
    var byteMap by remember(info.uri) { mutableStateOf<SizePlan.ByteMap?>(null) }
    var measuring by remember(info.uri) { mutableStateOf(false) }
    LaunchedEffect(mode, info.uri) {
        if (mode == Mode.SIZE && byteMap == null && !measuring) {
            measuring = true
            byteMap = SizePlan.read(context, info.uri, duration, info.size)
            measuring = false
        }
    }
    val limitBytes = sizeAmount.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { (it * (if (inGb) 1e9 else 1e6)).toLong() }
    val sizeCuts = remember(byteMap, limitBytes, exact) { val m = byteMap; if (m != null && limitBytes != null) SizePlan.cuts(m, limitBytes, exact) else emptyList() }
    val activeCuts = when (mode) { Mode.MARKERS -> cuts; Mode.EQUAL -> equalCuts; Mode.SIZE -> sizeCuts }
    val parts = remember(activeCuts, duration) { SplitPlan.parts(activeCuts, duration) }

    val frames by produceState(emptyList<Bitmap?>(), info.uri) { value = VideoInfo.frames(context, info.uri, duration, 10, 96) }

    fun setCuts(new: List<Long>) { history += cuts; if (history.size > 50) history.removeAt(0); cuts = new }
    fun moveCut(i: Int, t: Long) {
        val lo = (cuts.getOrNull(i - 1) ?: 0L) + SplitPlan.MIN_PART_MS
        val hi = (cuts.getOrNull(i + 1) ?: duration) - SplitPlan.MIN_PART_MS
        if (lo > hi) return
        val v = t.coerceIn(lo, hi)
        cuts = cuts.toMutableList().also { it[i] = v }
        seek(v)
    }

    val start = rememberSplitStarter(snackbar)

    // When a marker is picked, its Move card (with Remove and Done) opens below the timeline; on most phones that's
    // under the fold, behind the Split button, so the page scrolls down to show all of it.
    val scroll = rememberScrollState()
    val scrollSpring = spatialSpring<Float>()
    LaunchedEffect(selected) {
        if (selected != null) {
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue, scrollSpring)
        }
    }

    // The app draws edge to edge, so adjustResize doesn't shrink the page for the keyboard: imePadding does, and the
    // focused time or size box is then brought into view above the keyboard. Split hides while typing to leave room.
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // Typing a marker's time: keep its whole Move card (with Remove and Done) above the keyboard.
    LaunchedEffect(typing) { if (typing && selected != null) { withFrameNanos { }; scroll.animateScrollTo(scroll.maxValue, scrollSpring) } }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 16.dp)) {
            VideoBox(player, info, position, playing) {
                if (player.isPlaying) player.pause() else { stopAt = null; if (position >= duration - 50) seek(0); player.play() }
            }
            Spacer(Modifier.height(16.dp))
            ConnectedButtonGroup(Mode.entries.map { it.label }, mode.ordinal, { mode = Mode.entries[it]; selected = null })
            Spacer(Modifier.height(22.dp))

            if (mode == Mode.MARKERS) {
                VideoTimeline(
                    duration, cuts, frames, position, selected, zoom,
                    onSeek = { player.pause(); seek(it) },
                    onSelect = { s -> haptic(Haptic.SELECT); selected = s; s?.let { cuts.getOrNull(it) }?.let(::seek) },
                    onMoveCut = { i, t -> moveCut(i, t) },
                    modifier = Modifier.semantics { contentDescription = "Timeline" },
                )
                val sel = selected?.takeIf { it in cuts.indices }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(
                        if (sel != null) "Marker ${sel + 1} of ${cuts.size}" else "${cuts.size} marker${if (cuts.size == 1) "" else "s"} · ${parts.size} part${if (parts.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = if (sel != null) FontWeight.Medium else null,
                        color = if (sel != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (sel != null) "Between part ${sel + 1} and ${sel + 2}" else "Pinch to zoom",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(16.dp))
                AnimatedContent(sel, transitionSpec = { fadeIn(effectsSpring()) togetherWith fadeOut(effectsSpring()) }, label = "marker") { s ->
                    if (s != null) {
                        MoveMarkerCard(s, cuts[s], onMove = { moveCut(s, it) }, onRemove = {
                            haptic(Haptic.OFF); setCuts(cuts.filterIndexed { i, _ -> i != s }); selected = null
                        }, onDone = { selected = null })
                    } else {
                        Column {
                            MarkerToolbar(
                                onAdd = {
                                    val new = SplitPlan.clean(cuts + position, duration)
                                    if (new.size > cuts.size) { haptic(Haptic.ON); setCuts(new) }
                                    else { haptic(Haptic.REJECT); scope.launch { snackbar.showSnackbar("Too close to an end or another marker") } }
                                },
                                onPrevious = { cuts.lastOrNull { it < position - 50 }?.let { player.pause(); seek(it) } },
                                onNext = { cuts.firstOrNull { it > position + 50 }?.let { player.pause(); seek(it) } },
                                onUndo = { history.removeLastOrNull()?.let { cuts = it; selected = null } },
                                canUndo = history.isNotEmpty(),
                            )
                            Text(
                                "Tap a flag to fine-tune it · arrows jump between flags",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp),
                            )
                            PartsRow(parts) { sheet = true }
                        }
                    }
                }
            } else if (mode == Mode.SIZE) {
                SizeControls(sizeAmount, { sizeAmount = it }, inGb, { inGb = it })
                Spacer(Modifier.height(18.dp))
                VideoTimeline(
                    duration, sizeCuts, frames, position, null, zoom,
                    onSeek = { player.pause(); seek(it) }, onSelect = {}, onMoveCut = { _, _ -> },
                    interactive = false, stripHeight = 52.dp,
                )
                val map = byteMap
                Text(
                    when {
                        measuring -> "Measuring the video…"
                        map == null -> "Couldn't measure this video"
                        limitBytes == null -> "Type a size for each part"
                        else -> SizePlan.summary(parts, map, limitBytes)
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                Row(Modifier.padding(bottom = 8.dp)) {
                    MaterialIcon(R.drawable.ic_info, null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "Video is ${VideoInfo.sizeLabel(map?.total ?: info.size)}. " + if (map?.measured == false)
                            "This Android can't read the video's own sizes, so cuts are spread by length; leave some room"
                        else "Cuts land where the file reaches the size, measured from the video itself",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                SettingsGroup(null) {
                    tile { SettingRow(R.drawable.ic_splitscreen, "Parts", parts.joinToString(" · ") { SplitPlan.clock(it.durationMs) }.take(80), onClick = { sheet = true }, chevron = true) }
                }
            } else {
                EqualControls(amount, { amount = it }, minutes, { minutes = it })
                Spacer(Modifier.height(18.dp))
                VideoTimeline(
                    duration, equalCuts, frames, position, null, zoom,
                    onSeek = { player.pause(); seek(it) }, onSelect = {}, onMoveCut = { _, _ -> },
                    interactive = false, stripHeight = 52.dp,
                )
                Text(
                    if (chunkMs == null) "Type a length to cut into" else SplitPlan.summary(parts),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                SettingsGroup(null) {
                    tile {
                        SettingRow(R.drawable.ic_info, "Short last part?", "Add it to the one before, when it's under half a part",
                            checked = merge, onChecked = VideoSettings::setMergeShortLast)
                    }
                    tile { SettingRow(R.drawable.ic_splitscreen, "Parts", parts.joinToString(" · ") { SplitPlan.clock(it.durationMs) }.take(80), onClick = { sheet = true }, chevron = true) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Split stays at the bottom on its own bar, above the gesture bar. A line shows when there's more page under it,
        // so what scrolls beneath reads as going under the bar instead of being cut off against the button.
        val n = parts.size
        if (!typing) Column(Modifier.background(MaterialTheme.colorScheme.background)) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (scroll.canScrollForward) 1f else 0f))
            Button(
                onClick = tapped(Haptic.CONFIRM) { start(info, parts) },
                enabled = n >= 2,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 12.dp).navigationBarsPadding().height(56.dp),
            ) {
                MaterialIcon(R.drawable.ic_content_cut, null)
                Spacer(Modifier.width(10.dp))
                Text(if (n >= 2) "Split into $n parts" else if (mode == Mode.MARKERS) "Add a marker to split" else "Split", style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    if (sheet) PartsSheet(parts, onPlay = { p -> seek(p.startMs); stopAt = p.endMs; player.play() }, onDismiss = { sheet = false }, onSplit = { sheet = false; start(info, parts) })
}

/** The video, letterboxed in a rounded box, with a play/pause button in the middle and the time at the bottom left. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoBox(player: ExoPlayer, info: VideoInfo, position: Long, playing: Boolean, onToggle: () -> Unit) {
    val ratio = if (info.width > 0 && info.height > 0) info.width.toFloat() / info.height else 16f / 9f
    Box(
        // At most ~38% of the screen's height: a portrait video was taller than the screen's width and pushed the
        // timeline and the marker controls under the Split button. Narrow videos get black bars at the sides.
        Modifier.fillMaxWidth().aspectRatio(ratio.coerceIn(0.8f, 16f / 9f), matchHeightConstraintsFirst = false)
            .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.38f).dp)
            .clip(RoundedCornerShape(24.dp)).background(Color.Black)
            .clickable(onClick = tapped(onClick = onToggle)),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { TextureView(it) },
            update = { player.setVideoTextureView(it) },
            onRelease = { player.clearVideoTextureView(it) },
            modifier = Modifier.aspectRatio(ratio).fillMaxSize(),
        )
        Box(Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) {
            MaterialIcon(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (playing) "Pause" else "Play", Modifier.size(32.dp), Color.White)
        }
        Text(
            "${SplitPlan.clock(position)} / ${SplitPlan.clock(info.durationMs)}",
            style = MaterialTheme.typography.labelLarge, color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(13.dp))
                .background(Color.Black.copy(alpha = 0.75f)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/**
 * M3 Expressive floating toolbar (screen 3): one pill with the main action filled (Add marker) and round buttons for
 * previous flag, next flag and undo.
 */
@Composable
private fun MarkerToolbar(onAdd: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onUndo: () -> Unit, canUndo: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 3.dp) {
            Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onAdd, contentPadding = PaddingValues(horizontal = 20.dp), modifier = Modifier.height(48.dp)) {
                    MaterialIcon(R.drawable.ic_flag, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add marker", style = MaterialTheme.typography.titleSmall)
                }
                ToolbarButton(R.drawable.ic_skip_previous, "Previous marker", onPrevious)
                ToolbarButton(R.drawable.ic_skip_next, "Next marker", onNext)
                ToolbarButton(R.drawable.ic_undo, "Undo", onUndo, enabled = canUndo)
            }
        }
    }
}

@Composable
private fun ToolbarButton(icon: Int, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    FilledTonalIconButton(onClick = tapped(onClick = onClick), enabled = enabled, modifier = Modifier.size(44.dp)) { MaterialIcon(icon, label) }
}

/**
 * Screen 3b: a selected marker. − and + move it a second at a time (held, they keep going, each step a light tick);
 * the box in the middle shows its time to the hundredth and takes a typed one (m:ss, h:mm:ss or seconds).
 */
@Composable
private fun MoveMarkerCard(index: Int, timeMs: Long, onMove: (Long) -> Unit, onRemove: () -> Unit, onDone: () -> Unit) {
    val haptic = rememberHaptic()
    val focus = LocalFocusManager.current
    var editing by remember { mutableStateOf(false) }
    var text by remember(index) { mutableStateOf(SplitPlan.precise(timeMs)) }
    LaunchedEffect(timeMs, editing) { if (!editing) text = SplitPlan.precise(timeMs) }
    val currentTime by rememberUpdatedState(timeMs)
    fun commit() {
        SplitPlan.parse(text)?.let { haptic(Haptic.CONFIRM); onMove(it) } ?: haptic(Haptic.REJECT)
        editing = false
        focus.clearFocus()
    }
    Column {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Move marker ${index + 1}", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    StepButton(R.drawable.ic_remove, "Back 1 second", "−1 s") { haptic(Haptic.SELECT); onMove(currentTime - 1000) }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Time") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { commit() }),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp).onFocusChanged { f ->
                            if (f.isFocused) editing = true else if (editing) commit()
                        },
                    )
                    StepButton(R.drawable.ic_add, "Forward 1 second", "+1 s") { haptic(Haptic.SELECT); onMove(currentTime + 1000) }
                }
                Text(
                    "Hold − or + to keep moving · type m:ss or seconds",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onRemove, modifier = Modifier.weight(1f).height(56.dp)) {
                MaterialIcon(R.drawable.ic_delete, null); Spacer(Modifier.width(10.dp)); Text("Remove", style = MaterialTheme.typography.titleMedium)
            }
            Button(onClick = tapped(onClick = onDone), modifier = Modifier.weight(1f).height(56.dp)) {
                MaterialIcon(R.drawable.ic_check, null); Spacer(Modifier.width(10.dp)); Text("Done", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** A big round button that steps once when pressed and keeps stepping while held (after 400 ms, every 110 ms). */
@Composable
private fun StepButton(icon: Int, description: String, caption: String, onStep: () -> Unit) {
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp, 64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .semantics { contentDescription = description }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        step()
                        val repeat = scope.launch {
                            delay(400)
                            while (true) { step(); delay(110) }
                        }
                        waitForUpOrCancellation()
                        repeat.cancel()
                    }
                },
            contentAlignment = Alignment.Center,
        ) { MaterialIcon(icon, null) }
        Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}

/** "Parts · 0:42 · 0:53 · 0:56 · 0:39": opens the parts sheet. */
@Composable
private fun PartsRow(parts: List<SplitPlan.Part>, onOpen: () -> Unit) {
    SettingsGroup(null) {
        tile {
            SettingRow(R.drawable.ic_splitscreen, "Parts", parts.joinToString(" · ") { SplitPlan.clock(it.durationMs) }.take(80), onClick = onOpen, chevron = true)
        }
    }
}

/** Equal parts (screen 5): "Cut every", the number, Seconds / Minutes, and the quick picks in a row that scrolls. */
@Composable
private fun EqualControls(amount: String, onAmount: (String) -> Unit, minutes: Boolean, onMinutes: (Boolean) -> Unit) {
    Text("Cut every", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = amount,
            onValueChange = { v -> onAmount(v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.width(116.dp).semantics { contentDescription = "Length of each part" },
        )
        // No tick inside the buttons: with it, "Seconds" doesn't fit beside the box on a normal phone.
        ConnectedButtonGroup(listOf("Seconds", "Minutes"), if (minutes) 1 else 0, { onMinutes(it == 1) }, Modifier.weight(1f).padding(start = 12.dp), showCheck = false)
    }
    val haptic = rememberHaptic()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QUICK.forEach { (n, inMinutes) ->
            val on = amount == n.toString() && minutes == inMinutes
            FilterChip(
                selected = on,
                onClick = { haptic(Haptic.SELECT); onAmount(n.toString()); onMinutes(inMinutes) },
                label = { Text(if (inMinutes) "$n min" else "$n s") },
                leadingIcon = if (on) ({ MaterialIcon(R.drawable.ic_check, null, Modifier.size(18.dp)) }) else null,
            )
        }
    }
}

/** By size: "Each part under", the number, MB / GB, and the quick picks (approved mockup, 2026-12-24). */
@Composable
private fun SizeControls(amount: String, onAmount: (String) -> Unit, gb: Boolean, onGb: (Boolean) -> Unit) {
    Text("Each part under", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = amount,
            onValueChange = { v -> onAmount(v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.width(116.dp).semantics { contentDescription = "Size of each part" },
        )
        ConnectedButtonGroup(listOf("MB", "GB"), if (gb) 1 else 0, { onGb(it == 1) }, Modifier.weight(1f).padding(start = 12.dp))
    }
    val haptic = rememberHaptic()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QUICK_MB.forEach { n ->
            val on = amount == n.toString() && !gb
            FilterChip(
                selected = on,
                onClick = { haptic(Haptic.SELECT); onAmount(n.toString()); onGb(false) },
                label = { Text("$n MB") },
                leadingIcon = if (on) ({ MaterialIcon(R.drawable.ic_check, null, Modifier.size(18.dp)) }) else null,
            )
        }
    }
}

/** Screen 4: every part with its range and a play button, where they go, and Exact cuts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PartsSheet(parts: List<SplitPlan.Part>, onPlay: (SplitPlan.Part) -> Unit, onDismiss: () -> Unit, onSplit: () -> Unit) {
    val folder by VideoSettings.folder.collectAsStateWithLifecycle()
    val tree by VideoSettings.customFolder.collectAsStateWithLifecycle()
    val exact by VideoSettings.exactCuts.collectAsStateWithLifecycle()
    var folderDialog by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text("Parts", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 8.dp))
            Text("Tap play to watch a part · hold a flag to move it", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 12.dp))
            Text("${parts.size} parts · ${SplitPlan.clock(parts.lastOrNull()?.endMs ?: 0)}", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
            parts.forEachIndexed { i, p ->
                Surface(shape = groupShape(i, parts.size), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                    Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(partColor(p.number)), contentAlignment = Alignment.Center) {
                            Text(p.number.toString(), style = MaterialTheme.typography.labelLarge, color = Color(0xFF101010))
                        }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text("Part ${p.number}", style = MaterialTheme.typography.bodyLarge)
                            Text("${SplitPlan.clock(p.startMs)} – ${SplitPlan.clock(p.endMs)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(SplitPlan.clock(p.durationMs), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TipIconButton(R.drawable.ic_play_circle, "Play part ${p.number}", { onPlay(p); onDismiss() })
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        SettingsGroup(null) {
            tile { SettingRow(R.drawable.ic_folder, "Save to", Output.baseLabel(folder, tree), onClick = { folderDialog = true }, chevron = true) }
            tile { SettingRow(R.drawable.ic_content_cut, "Exact cuts", "Slower. Off: nearest keyframe", checked = exact, onChecked = VideoSettings::setExactCuts) }
        }
        Button(
            onClick = tapped(Haptic.CONFIRM, onSplit), enabled = parts.size >= 2,
            modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().height(56.dp),
        ) {
            MaterialIcon(R.drawable.ic_content_cut, null); Spacer(Modifier.width(10.dp))
            Text("Split into ${parts.size} parts", style = MaterialTheme.typography.titleMedium)
        }
    }
    if (folderDialog) SaveFolderDialog { folderDialog = false }
}

/**
 * What Split does: checks the folder can be written (a picked folder still allowed; on Android 8 and 9 the storage
 * permission), then hands the job to [SplitWorker]. Returns the function the buttons call.
 */
@Composable
private fun rememberSplitStarter(snackbar: SnackbarHostState): (VideoInfo, List<SplitPlan.Part>) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<VideoInfo, List<SplitPlan.Part>>?>(null) }
    var askFolder by remember { mutableStateOf(false) }

    /** A picked folder is only usable while Toolkit still holds its write permission (the user can revoke it). */
    fun canWrite(): Boolean {
        val tree = VideoSettings.customFolder.value
        return VideoSettings.folder.value != SaveFolder.CUSTOM ||
            (tree != null && context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission })
    }

    fun go(info: VideoInfo, parts: List<SplitPlan.Part>) {
        val folder = VideoSettings.folder.value
        val tree = VideoSettings.customFolder.value
        if (!canWrite()) { pending = info to parts; askFolder = true; return }
        SplitWorker.start(
            context,
            SplitJob(
                info.uri, PartNames.base(info.displayName), parts, VideoSettings.exactCuts.value, folder, tree,
                VideoSettings.folderPerVideo.value, VideoSettings.numbering.value, VideoSettings.separator.value,
            ),
        )
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val p = pending
        pending = null
        if (granted && p != null) go(p.first, p.second)
        else if (!granted) scope.launch { snackbar.showSnackbar("Toolkit needs the storage permission to save parts on this Android version") }
    }

    if (askFolder) SaveFolderDialog(onDismiss = {
        askFolder = false
        val p = pending
        pending = null
        if (p != null && canWrite()) go(p.first, p.second)
    })

    return { info, parts ->
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && VideoSettings.folder.value != SaveFolder.CUSTOM &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) { pending = info to parts; permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
        else go(info, parts)
    }
}
