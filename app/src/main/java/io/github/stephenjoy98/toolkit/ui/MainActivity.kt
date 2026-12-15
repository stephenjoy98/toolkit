package io.github.stephenjoy98.toolkit.ui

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
import io.github.stephenjoy98.toolkit.data.Changelog
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.data.Release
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

    fun key(): String = when (this) {
        Settings -> "settings"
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
    }

    companion object {
        fun fromKey(key: String): Page? = when {
            key.startsWith("links/kind:") -> key.removePrefix("links/kind:").split(':').let { p ->
                if (p.size == 3) RecapKind(p[0], p[1].toIntOrNull() ?: 0, p[2].toIntOrNull() ?: 0) else null
            }
            else -> listOf(Settings, About, Changelog, Features, Updates, LinkCleaner, LinkSettings, LinkHistory, LinkOwnRules, Recap, Community)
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
        if (savedInstanceState == null) requested.value = intent?.getStringExtra(EXTRA_OPEN)
        setContent {
            ToolkitTheme {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    App(requested.value) { requested.value = null }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested.value = intent.getStringExtra(EXTRA_OPEN)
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
        const val OPEN_LINKS = "links"
        const val OPEN_UPDATES = "updates"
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
    var backProgress by remember { mutableFloatStateOf(0f) }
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
            else -> null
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

    // Predictive back: the page shrinks a little with the gesture, then goes.
    PredictiveBackHandler(enabled = stack.isNotEmpty()) { progress ->
        try {
            progress.collect { backProgress = it.progress }
            backProgress = 0f
            pop()
        } catch (e: CancellationException) {
            backProgress = 0f
            throw e
        }
    }

    // Material 3 expressive motion: pages slide on the spatial spring (a little bounce with Material expressive) and

    // fade on the effects spring.

    val expressive = LocalExpressive.current

    AnimatedContent(
        targetState = stack.lastOrNull(),
        transitionSpec = {
            val dir = if (popping) -1 else 1
            val slide = if (expressive) spring<IntOffset>(dampingRatio = 0.8f, stiffness = 380f) else spring(stiffness = 600f)
            (slideInHorizontally(slide) { dir * it / 5 } + fadeIn(effectsSpring()))
                .togetherWith(slideOutHorizontally(slide) { -dir * it / 5 } + fadeOut(effectsSpring()))
        },
        label = "pages",
    ) { page ->
        val scale = if (page != null && page == stack.lastOrNull()) 1f - 0.08f * backProgress else 1f
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            },
        ) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                saved.SaveableStateProvider(page?.key() ?: "home") {
                    when (page) {
                        null -> HomeScreen(::open)
                        Page.Settings -> SettingsScreen(::pop, ::open)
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
                    }
                }
            }
        }
    }

    whatsNew?.let { WhatsNewSheet(it) { whatsNew = null } }
    // A newer version slides up on the home screen, once per session, never over What's new.
    UpdateSheet(onHome = stack.isEmpty() && whatsNew == null)
}
