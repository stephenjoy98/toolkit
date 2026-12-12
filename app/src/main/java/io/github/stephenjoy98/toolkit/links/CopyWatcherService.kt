package io.github.stephenjoy98.toolkit.links

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * "Clean as you copy". Android doesn't tell apps when something is copied, and since Android 10 only the app whose
 * window has focus (or the keyboard) may read the clipboard. This accessibility service watches for the signs of a
 * copy and then reads, cleans and rewrites the clipboard from a focus window ([cleanClipboardNow]).
 *
 * The focus window: a 1×1 px transparent `TYPE_ACCESSIBILITY_OVERLAY` that the service adds over everything,
 * which takes window focus for the few milliseconds the read needs and is removed again. It isn't an activity, so
 * there's no screen switch, no animation, nothing in Recents, and the app underneath keeps running. Accessibility
 * overlays need no "display over other apps" permission. If the window doesn't get focus in time (some phones may
 * refuse it), the service falls back to opening the invisible [CleanActivity], which does the same thing.
 *
 * Signs of a copy it looks for (see `res/xml/copy_watcher.xml` for the event types it receives):
 * 1. A tap on a button or menu item labelled "Copy…" ("Copy", "Copy link", "Copy link address", in the phone's
 *    language via `android.R.string.copy`).
 * 2. A toast or notification saying something was copied ("Link copied to clipboard").
 * 3. Android 13+'s clipboard pop-up (a System UI window) appearing, which shows after every copy.
 *
 * Privacy: the service only reads the label of what was tapped and the text of those pop-ups (it can't read
 * window contents: `canRetrieveWindowContent` is false), stores none of it, and sends nothing anywhere.
 * Some apps copy without any of these signs; the Quick Settings tile and "Clean link" menus cover those.
 */
class CopyWatcherService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastTrigger = 0L
    private var lastPackage: String? = null
    private val copyWord by lazy { getString(android.R.string.copy).lowercase() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** The focus window while it's on screen; null otherwise. */
    private var focusWindow: View? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = this
    }

    override fun onDestroy() {
        running = null
        removeFocusWindow()
        scope.cancel()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString()
        if (pkg == packageName || LinkSettings.watchPaused.value) return
        if (pkg != null && pkg != SYSTEM_UI) lastPackage = pkg
        if (!looksLikeCopy(event, pkg)) return

        val now = System.currentTimeMillis()
        // One copy can cause several signs (tap + toast + pop-up), and our own rewrite causes a pop-up too.
        if (now - lastTrigger < DEBOUNCE_MS || now - ClipboardCleaner.lastWriteAt < OWN_WRITE_MS) return
        lastTrigger = now
        val source = lastPackage
        // The app writes the clipboard just after the tap; give it a moment.
        handler.postDelayed({ cleanClipboardNow(source) }, AFTER_COPY_MS)
    }

    /**
     * Reads, cleans and rewrites the clipboard from the focus window (see the class comment). [source] is the
     * package the link was copied in, for history. Falls back to [CleanActivity] if focus doesn't arrive within
     * [FOCUS_TIMEOUT_MS].
     */
    fun cleanClipboardNow(source: String?) {
        if (focusWindow != null) return
        val wm = getSystemService(WindowManager::class.java)
        var handled = false
        val view = object : View(this) {
            override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
                super.onWindowFocusChanged(hasWindowFocus)
                if (!hasWindowFocus || handled) return
                handled = true
                scope.launch {
                    val outcome = runCatching { ClipboardCleaner.cleanClipboard(applicationContext, source) }.getOrNull()
                    Log.i(TAG, "Read the clipboard from the focus window: ${outcome?.javaClass?.simpleName}")
                    removeFocusWindow()
                }
            }
        }
        val params = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Not touchable: taps go straight through to the app below. ALT_FOCUSABLE_IM: the window never takes
            // over the keyboard. No FLAG_NOT_FOCUSABLE, because focus is the whole point.
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
            PixelFormat.TRANSPARENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        val added = runCatching { wm.addView(view, params) }
            .onFailure { Log.w(TAG, "Couldn't add the focus window", it) }
            .isSuccess
        if (!added) {
            openCleanActivity(source)
            return
        }
        focusWindow = view
        handler.postDelayed({
            if (!handled) {
                handled = true
                Log.i(TAG, "No focus for the focus window; opening the cleaner instead")
                removeFocusWindow()
                openCleanActivity(source)
            }
        }, FOCUS_TIMEOUT_MS)
    }

    private fun removeFocusWindow() {
        val view = focusWindow ?: return
        focusWindow = null
        runCatching { getSystemService(WindowManager::class.java).removeView(view) }
    }

    private fun openCleanActivity(source: String?) {
        runCatching { startActivity(CleanActivity.cleanClipboardIntent(this, source)) }
            .onFailure { Log.w(TAG, "Couldn't open the cleaner", it) }
    }

    private fun looksLikeCopy(event: AccessibilityEvent, pkg: String?): Boolean {
        val words = (event.text.joinToString(" ") + " " + (event.contentDescription ?: "")).lowercase().trim()
        return when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED ->
                words.startsWith(copyWord) || words.startsWith("copy") || words in COPY_LABELS
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED ->
                "copied" in words || "clipboard" in words
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                pkg == SYSTEM_UI && (event.className?.toString()?.contains("clipboard", ignoreCase = true) == true || "copied" in words)
            else -> false
        }
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val TAG = "CopyWatcher"
        private const val SYSTEM_UI = "com.android.systemui"
        private const val DEBOUNCE_MS = 800L
        private const val OWN_WRITE_MS = 2_500L
        private const val AFTER_COPY_MS = 250L
        /** How long the focus window waits for focus before falling back to [CleanActivity]. */
        private const val FOCUS_TIMEOUT_MS = 600L

        /** The running service, if the user has switched it on (used by the debug-only test hook). */
        @Volatile var running: CopyWatcherService? = null
            private set

        /** Labels that mean "copy" without starting with the word (share sheets, some browsers). */
        private val COPY_LABELS = setOf("copy link", "copy url", "copy link address", "copy to clipboard", "link kopieren", "copier le lien")

        /** Whether the user has switched the service on in Android's accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            val me = ComponentName(context, CopyWatcherService::class.java).flattenToString()
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return enabled.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
