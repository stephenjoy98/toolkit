package io.github.stephenjoy98.toolkit.ui

import io.github.stephenjoy98.common.sharing.SharedSettings
import io.github.stephenjoy98.toolkit.ui.video.VideoSettingsScreen
import io.github.stephenjoy98.toolkit.ui.video.VideoSplitterScreen
import io.github.stephenjoy98.toolkit.video.VideoInbox
import io.github.stephenjoy98.toolkit.ui.links.LinkAfterScreen
import io.github.stephenjoy98.toolkit.ui.links.LinkKeptScreen
import io.github.stephenjoy98.toolkit.ui.links.LinkRulesScreen
import io.github.stephenjoy98.toolkit.ui.links.LinkChangeScreen
import io.github.stephenjoy98.toolkit.ui.links.LinkRemovedScreen
import io.github.stephenjoy98.toolkit.R
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.AnimatedVisibility
import io.github.stephenjoy98.common.theme.spatialSpring
import io.github.stephenjoy98.common.ui.dockInset
import io.github.stephenjoy98.common.ui.LocalDockInset
import io.github.stephenjoy98.common.ui.DockTab
import io.github.stephenjoy98.common.ui.AppDock
import io.github.stephenjoy98.common.changelog.WhatsNewSheet
import io.github.stephenjoy98.common.ui.PredictiveBackPages
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.theme.LocalExpressive
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import io.github.stephenjoy98.toolkit.BuildConfig
import androidx.lifecycle.lifecycleScope
import io.github.stephenjoy98.toolkit.links.ClipboardCleaner
import io.github.stephenjoy98.toolkit.links.LinkSettings
import io.github.stephenjoy98.toolkit.ui.links.CommunityScreen
import io.github.stephenjoy98.toolkit.ui.links.LinkCleanerScreen
import io.github.stephenjoy98.toolkit.ui.links.LinkHistoryScreen
import io.github.stephenjoy98.toolkit.ui.links.LinkSettingsScreen
import io.github.stephenjoy98.toolkit.ui.links.OwnRulesScreen
import io.github.stephenjoy98.toolkit.ui.links.RecapKindScreen
import io.github.stephenjoy98.toolkit.ui.links.RecapScreen
import io.github.stephenjoy98.common.changelog.Changelog
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.common.changelog.Release
import io.github.stephenjoy98.toolkit.update.UpdateWorker
import io.github.stephenjoy98.toolkit.update.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Every page above the home screen. The app keeps a stack of these (see [App]); each page has a string [key] so the
 * stack survives the activity being recreated. To add a page: add a case here, in [key], in [fromKey], and in the
 * `when` inside [App].
 */
sealed interface Page {
    data object Settings : Page
    data object Look : Page
    data object Localization : Page
    data object Picker : Page
    data object Permissions : Page
    data object LinkRemoved : Page
    data object LinkChange : Page
    data object LinkRules : Page
    data object LinkKept : Page
    data object LinkAfter : Page
    data object About : Page
    data object Changelog : Page
    data object Features : Page
    data object Updates : Page

    // Link cleaner (ui/links/).
    data object LinkCleaner : Page
    data object LinkSettings : Page
    data object LinkHistory : Page
    data object LinkOwnRules : Page
    data object Recap : Page
    /** One kind of tracker in the recap, over days [fromDay]..[toDay] (yyyyMMdd). */
    data class RecapKind(val kind: String, val fromDay: Int, val toDay: Int) : Page
    data object Community : Page

    // Video splitter (ui/video/).
    data object VideoSplitter : Page
    data object VideoSettings : Page
    data object MusicWidget : Page
    // Widgets (ui/widgets/): the list, and the step counter's setup page.
    data object Widgets : Page
    data object StepCounter : Page

    fun key(): String = when (this) {
        Settings -> "settings"
        Look -> "look"
        Localization -> "localization"
        Picker -> "picker"
        Permissions -> "permissions"
        LinkRemoved -> "links/settings/removed"
        LinkChange -> "links/settings/change"
        LinkRules -> "links/settings/rules"
        LinkKept -> "links/settings/kept"
        LinkAfter -> "links/settings/after"
        About -> "about"
        Changelog -> "changelog"
        Features -> "features"
        Updates -> "updates"
        LinkCleaner -> "links"
        LinkSettings -> "links/settings"
        LinkHistory -> "links/history"
        LinkOwnRules -> "links/rules"
        Recap -> "links/recap"
        is RecapKind -> "links/kind:$kind:$fromDay:$toDay"
        Community -> "links/community"
        VideoSplitter -> "video"
        VideoSettings -> "video/settings"
        MusicWidget -> "music"
        Widgets -> "widgets"
        StepCounter -> "widgets/steps"
    }

    companion object {
        fun fromKey(key: String): Page? = when {
            key.startsWith("links/kind:") -> key.removePrefix("links/kind:").split(':').let { p ->
                if (p.size == 3) RecapKind(p[0], p[1].toIntOrNull() ?: 0, p[2].toIntOrNull() ?: 0) else null
            }
            else -> listOf(Settings, Look, LinkRemoved, LinkChange, LinkRules, LinkKept, LinkAfter, About, Changelog, Features, Updates, LinkCleaner, LinkSettings, LinkHistory, LinkOwnRules, Recap, Community, VideoSplitter, VideoSettings, MusicWidget, Widgets, StepCounter, Permissions, Localization, Picker)
                .firstOrNull { it.key() == key }
        }
    }
}

class MainActivity : ComponentActivity() {
    private var stoppedAt = 0L
    private var cleanedThisResume = false
    private val requested = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requested.value = if (savedInstanceState == null) takeSharedVideo(intent) ?: intent?.getStringExtra(EXTRA_OPEN)
            else savedInstanceState.getString(STATE_REQUESTED)
        setContent {
            ToolkitTheme {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    App(requested.value) { requested.value = null }
                    // The winter theme's snow falls in front of everything (app-common; off outside December to February).
                    io.github.stephenjoy98.common.winter.Snowfall()
                }
            }
        }
    }

    /**
     * Keeps a page that was asked for but not opened yet: Android can recreate the activity (a configuration change)
     * before the first page is drawn on a slow start, and the request would be lost.
     */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        requested.value?.let { outState.putString(STATE_REQUESTED, it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested.value = takeSharedVideo(intent) ?: intent.getStringExtra(EXTRA_OPEN)
    }

    /**
     * "Split video" in the Share menu and in "Open with": a video sent to Toolkit goes to the Video splitter through
     * [VideoInbox]. Of several shared videos the first is taken (the splitter works on one at a time). The read
     * permission Android grants with the share lasts while this activity is alive, which covers the split.
     */
    @Suppress("DEPRECATION")
    private fun takeSharedVideo(intent: Intent?): String? {
        if (intent == null) return null
        val video = intent.type?.startsWith("video/") == true
        val uri = when {
            intent.action == Intent.ACTION_SEND && video -> intent.getParcelableExtra<android.os.Parcelable>(Intent.EXTRA_STREAM) as? android.net.Uri
            intent.action == Intent.ACTION_SEND_MULTIPLE && video ->
                intent.getParcelableArrayListExtra<android.os.Parcelable>(Intent.EXTRA_STREAM)?.firstOrNull() as? android.net.Uri
            intent.action == Intent.ACTION_VIEW && video -> intent.data
            else -> null
        } ?: return null
        VideoInbox.pending.value = uri
        return OPEN_VIDEO
    }

    override fun onResume() {
        super.onResume()
        Updater.inForeground = true
        // An update still "installing" when you come back means Android's confirmation was missed: offer it again.
        if (Updater.resumeMissedInstall()) UpdatePrompt.offeredThisSession = false
    }

    override fun onPause() {
        super.onPause()
        Updater.inForeground = false
        cleanedThisResume = false
    }

    /**
     * "Clean when Toolkit opens": the clipboard can only be read once the window has focus, so this happens here
     * rather than in onResume. Once per visit, so returning focus from a dialog doesn't clean again.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || cleanedThisResume || !LinkSettings.cleanOnOpen.value) return
        cleanedThisResume = true
        lifecycleScope.launch { ClipboardCleaner.cleanClipboard(applicationContext, source = null) }
    }

    override fun onStart() {
        super.onStart()
        // Back after a while away counts as opening the app again: a new version may be offered once more.
        if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > NEW_SESSION_AFTER_MS) UpdatePrompt.offeredThisSession = false
        UpdateWorker.runNow(this)
        // "Same in all my apps": take over a date format chosen since in another of the owner's apps. Here, not in the
        // Application: reading another app starts it, so doing it at start-up would have each app start all the others.
        lifecycleScope.launch { SharedSettings.pull(applicationContext) }
        // Health Connect answers Toolkit freely while it's open: freshen the step counter widget's numbers.
        if (io.github.stephenjoy98.toolkit.steps.StepWidget.placed(this)) {
            val app = applicationContext
            lifecycleScope.launch {
                io.github.stephenjoy98.toolkit.steps.HealthData.refresh(app)
                io.github.stephenjoy98.toolkit.steps.StepWidget.updateAll(app)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
        // An update downloaded while you were using the app installs once you leave it.
        if (Prefs.autoUpdate.value) {
            val app = applicationContext
            CoroutineScope(Dispatchers.IO).launch { Updater.installIfWaiting(app) }
        }
    }

    companion object {
        const val EXTRA_OPEN = "open"
        private const val STATE_REQUESTED = "requested"
        const val OPEN_LINKS = "links"
        const val OPEN_UPDATES = "updates"
        const val OPEN_VIDEO = "video"
        /** The Music widget page: the widget opens it when Toolkit has no notification access yet. */
        const val OPEN_MUSIC = "music"
        /** The Step counter page: tapping the step counter widget opens it (and Toolkit reads Health Connect again). */
        const val OPEN_STEPS = "steps"
        /** The Widgets list (the smoke test opens it this way: its tile and filter chip share the name). */
        const val OPEN_WIDGETS = "widgets"
        private const val NEW_SESSION_AFTER_MS = 30 * 60_000L

        /** A tap target for notifications; each page gets its own request code so their intents stay distinct. */
        fun openIntent(context: Context, page: String?): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .setAction("open.${page ?: "app"}")
                .apply { if (page != null) putExtra(EXTRA_OPEN, page) }
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(context, (page ?: "app").hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}

private val stackSaver = listSaver<SnapshotStateList<Page>, String>(
    save = { list -> list.map { it.key() } },
    restore = { keys -> mutableStateListOf<Page>().apply { addAll(keys.mapNotNull(Page::fromKey)) } },
)

@Composable
private fun App(requested: String?, onHandled: () -> Unit) {
    val context = LocalContext.current
    val stack = rememberSaveable(saver = stackSaver) { mutableStateListOf() }
    var popping by remember { mutableStateOf(false) }
    var whatsNew by remember { mutableStateOf<List<Release>?>(null) }
    // Keeps each page's saved state (filter, search, scroll) while it's in the stack, so coming back restores it.
    val saved = rememberSaveableStateHolder()

    fun open(page: Page) {
        popping = false
        if (stack.lastOrNull() != page) stack.add(page)
    }

    fun pop() {
        popping = true
        if (stack.isNotEmpty()) {
            val gone = stack.removeAt(stack.lastIndex)
            if (gone !in stack) saved.removeState(gone.key())
        }
    }

    LaunchedEffect(requested) {
        val target = when (requested) {
            MainActivity.OPEN_LINKS -> Page.LinkCleaner
            MainActivity.OPEN_UPDATES -> Page.Updates
            MainActivity.OPEN_VIDEO -> Page.VideoSplitter
            MainActivity.OPEN_MUSIC -> Page.MusicWidget
            MainActivity.OPEN_STEPS -> Page.StepCounter
            MainActivity.OPEN_WIDGETS -> Page.Widgets
            // Any other page by its key (the smoke test opens Settings › Permissions this way).
            else -> requested?.let(Page::fromKey)
        }
        if (target != null) {
            stack.toList().forEach { saved.removeState(it.key()) }
            stack.clear()
            open(target)
        }
        if (requested != null) onHandled()
    }
    LaunchedEffect(Unit) {
        val last = Prefs.lastSeenVersion
        if (last != null && last != BuildConfig.VERSION_NAME) {
            whatsNew = Changelog.whatsNew(Changelog.load(context), last, BuildConfig.VERSION_NAME).ifEmpty { null }
        }
        Prefs.lastSeenVersion = BuildConfig.VERSION_NAME
    }


    // The pages, with Material 3 expressive motion and predictive back (app-common): the back gesture shrinks the
    // page over the one it goes back to.
    // The pages leave room at the bottom for the dock (app-common), which floats over them.
    CompositionLocalProvider(LocalDockInset provides dockInset()) {
        PredictiveBackPages(
            current = stack.lastOrNull(),
            previous = stack.getOrNull(stack.size - 2),
            canGoBack = stack.isNotEmpty(),
            backwards = popping,
            onBack = ::pop,
        ) { page ->
            Box(Modifier.fillMaxSize()) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    saved.SaveableStateProvider(page?.key() ?: "home") {
                        when (page) {
                            null -> HomeScreen(::open)
                            Page.Settings -> SettingsScreen(::pop, ::open)
                            Page.Look -> LookScreen(::pop)
                            Page.Localization -> LocalizationScreen(::pop)
                            Page.Picker -> io.github.stephenjoy98.toolkit.ui.picker.PickerSettingsScreen(::pop)
                            Page.Permissions -> PermissionsScreen(::pop)
                            Page.LinkRemoved -> LinkRemovedScreen(::pop)
                            Page.LinkChange -> LinkChangeScreen(::pop)
                            Page.LinkRules -> LinkRulesScreen(::pop, ::open)
                            Page.LinkKept -> LinkKeptScreen(::pop)
                            Page.LinkAfter -> LinkAfterScreen(::pop)
                            Page.About -> AboutScreen(::pop, ::open)
                            Page.Changelog -> ChangelogScreen(::pop)
                            Page.Features -> FeaturesScreen(::pop)
                            Page.Updates -> UpdatesScreen(::pop)
                            Page.LinkCleaner -> LinkCleanerScreen(::pop, ::open)
                            Page.LinkSettings -> LinkSettingsScreen(::pop, ::open)
                            Page.LinkHistory -> LinkHistoryScreen(::pop)
                            Page.LinkOwnRules -> OwnRulesScreen(::pop)
                            Page.Recap -> RecapScreen(::pop, ::open)
                            is Page.RecapKind -> RecapKindScreen(page, ::pop)
                            Page.Community -> CommunityScreen(::pop)
                            Page.VideoSplitter -> VideoSplitterScreen(::pop, ::open)
                            Page.VideoSettings -> VideoSettingsScreen(::pop)
                            Page.MusicWidget -> io.github.stephenjoy98.toolkit.ui.music.MusicWidgetScreen(::pop)
                            Page.Widgets -> io.github.stephenjoy98.toolkit.ui.widgets.WidgetsScreen(::pop, ::open)
                            Page.StepCounter -> io.github.stephenjoy98.toolkit.ui.widgets.StepCounterScreen(::pop)
                        }
                    }
                }
            }
        }
    }
    // app-common's dock, the same in every app: Tools on the left, Settings on the right. It shows on the first page
    // and on Settings; the pages opened from them have a back arrow instead.
    val onSettings = stack.lastOrNull() == Page.Settings
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = stack.isEmpty() || onSettings,
            enter = slideInVertically(spatialSpring()) { it } + fadeIn(effectsSpring()),
            exit = slideOutVertically(spatialSpring()) { it } + fadeOut(effectsSpring()),
        ) {
            AppDock(
                home = DockTab("Tools", R.drawable.ic_handyman),
                settings = DockTab("Settings", R.drawable.ic_settings),
                selected = if (onSettings) 1 else 0,
                onSelect = { i ->
                    if (i == 0) while (stack.isNotEmpty()) pop()
                    else if (!onSettings) { while (stack.isNotEmpty()) pop(); open(Page.Settings) }
                },
            )
        }
    }

    whatsNew?.let { WhatsNewSheet(it) { whatsNew = null } }
    // A newer version slides up on the home screen, once per session, never over What's new.
    UpdateSheet(onHome = stack.isEmpty() && whatsNew == null)
}
