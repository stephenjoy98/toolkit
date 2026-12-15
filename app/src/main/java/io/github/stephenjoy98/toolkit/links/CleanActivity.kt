package io.github.stephenjoy98.toolkit.links

import io.github.stephenjoy98.common.haptics.*

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * An invisible window that cleans links and closes itself. It handles three kinds of request:
 *
 * - [ACTION_CLEAN_CLIPBOARD], from [CleanTileService], and from [CopyWatcherService] only when its own 1×1 focus
 *   window didn't get focus (normally it cleans without this activity): waits until the window has focus
 *   (only then may it read the clipboard on Android 10+), cleans the clipboard, and finishes. It's on screen for a
 *   split second and draws nothing.
 * - `ACTION_SEND` with text: "Clean link" in the Share menu. The cleaned text goes on the clipboard.
 * - `ACTION_PROCESS_TEXT`: "Clean link" in the menu that appears when text is selected. In a text field the
 *   selected link is replaced with the cleaned one; in read-only text the cleaned link goes on the clipboard.
 *
 * Declared in the manifest with the transparent `Theme.Toolkit.Invisible`, no animation, and kept out of Recents.
 */
class CleanActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overrideTransition()
        when (intent?.action) {
            Intent.ACTION_SEND -> handleShare()
            Intent.ACTION_PROCESS_TEXT -> handleProcessText()
            ACTION_CLEAN_CLIPBOARD -> {
                // Never wait for focus forever: if it doesn't come (screen off, another window on top), give up.
                window.decorView.postDelayed({ if (!started) finish() }, FOCUS_TIMEOUT_MS)
            }
            else -> finish()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || started || intent?.action != ACTION_CLEAN_CLIPBOARD) return
        started = true
        val source = intent.getStringExtra(EXTRA_SOURCE)
        val fromTile = intent.getBooleanExtra(EXTRA_FROM_TILE, false)
        scope.launch {
            val outcome = ClipboardCleaner.cleanClipboard(applicationContext, source)
            // From the tile the user asked explicitly, so say something even when there was nothing to do.
            Haptics.play(applicationContext, if (outcome is ClipboardCleaner.Outcome.Cleaned) Haptic.CONFIRM else Haptic.REJECT)
            if (fromTile && outcome !is ClipboardCleaner.Outcome.Cleaned) {
                val text = if (outcome is ClipboardCleaner.Outcome.AlreadyClean) "Link is already clean" else "No link on the clipboard"
                Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
            }
            finish()
        }
    }

    private fun handleShare() {
        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        started = true
        scope.launch {
            when (val outcome = ClipboardCleaner.clean(applicationContext, text, callingPackage)) {
                is ClipboardCleaner.Outcome.Cleaned -> {
                    Haptics.play(applicationContext, Haptic.CONFIRM)
                    ClipboardCleaner.write(applicationContext, outcome.result.cleaned)
                    Toast.makeText(applicationContext, ClipboardCleaner.summary(outcome.result) + " · copied", Toast.LENGTH_SHORT).show()
                }
                ClipboardCleaner.Outcome.AlreadyClean -> {
                    Haptics.play(applicationContext, Haptic.TAP)
                    ClipboardCleaner.write(applicationContext, text)
                    Toast.makeText(applicationContext, "Link is already clean · copied", Toast.LENGTH_SHORT).show()
                }
                ClipboardCleaner.Outcome.NoLink -> {
                    Haptics.play(applicationContext, Haptic.REJECT)
                    Toast.makeText(applicationContext, "No link to clean", Toast.LENGTH_SHORT).show()
                }
            }
            finish()
        }
    }

    private fun handleProcessText() {
        val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        val readOnly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
        started = true
        scope.launch {
            val outcome = ClipboardCleaner.clean(applicationContext, text, callingPackage)
            Haptics.play(applicationContext, if (outcome is ClipboardCleaner.Outcome.Cleaned) Haptic.CONFIRM else Haptic.REJECT)
            if (outcome is ClipboardCleaner.Outcome.Cleaned) {
                if (readOnly) {
                    ClipboardCleaner.write(applicationContext, outcome.result.cleaned)
                    Toast.makeText(applicationContext, ClipboardCleaner.summary(outcome.result) + " · copied", Toast.LENGTH_SHORT).show()
                } else {
                    setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, outcome.result.cleaned))
                    ClipboardCleaner.announce(applicationContext, outcome.result)
                }
            } else {
                val msg = if (outcome is ClipboardCleaner.Outcome.AlreadyClean) "Link is already clean" else "No link in the selected text"
                Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
            }
            finish()
        }
    }

    override fun finish() {
        super.finish()
        overrideTransition()
    }

    @Suppress("DEPRECATION")
    private fun overrideTransition() {
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_CLEAN_CLIPBOARD = "io.github.stephenjoy98.toolkit.CLEAN_CLIPBOARD"
        /** Package name of the app the link was copied in, when the copy watcher knows it. */
        const val EXTRA_SOURCE = "source"
        const val EXTRA_FROM_TILE = "from_tile"
        private const val FOCUS_TIMEOUT_MS = 2_000L

        fun cleanClipboardIntent(context: Context, source: String? = null, fromTile: Boolean = false): Intent =
            Intent(context, CleanActivity::class.java)
                .setAction(ACTION_CLEAN_CLIPBOARD)
                .putExtra(EXTRA_SOURCE, source)
                .putExtra(EXTRA_FROM_TILE, fromTile)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
    }
}
