package io.github.stephenjoy98.toolkit.links

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/**
 * "Clean as you copy". Android doesn't tell apps when something is copied, and since Android 10 only the app on
 * screen may read the clipboard. This accessibility service watches for the signs of a copy and then opens
 * [CleanActivity] for a split second, which reads, cleans and rewrites the clipboard.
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
        handler.postDelayed({
            runCatching { startActivity(CleanActivity.cleanClipboardIntent(this, source)) }
                .onFailure { Log.w(TAG, "Couldn't open the cleaner", it) }
        }, AFTER_COPY_MS)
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
