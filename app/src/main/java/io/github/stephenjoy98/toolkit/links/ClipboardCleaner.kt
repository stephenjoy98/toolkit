package io.github.stephenjoy98.toolkit.links

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The one place that cleans text and remembers the result, used by every way in: clean as you copy, the Quick
 * Settings tile, "Clean link" in the text-selection menu, the Share menu, opening Toolkit, and the test field.
 *
 * Android 10 and later only let the app that has focus (or the keyboard) read the clipboard. [cleanClipboard]
 * must therefore be called while a window of ours has focus: the copy watcher's 1×1 focus window
 * ([CopyWatcherService.cleanClipboardNow]), [CleanActivity] for the tile and as a fallback, or `MainActivity` when
 * Toolkit itself is open.
 */
object ClipboardCleaner {
    /** Text Toolkit last put on the clipboard, so reading it back doesn't clean (or count) it twice. */
    @Volatile private var lastWritten: String? = null

    /** When Toolkit last wrote the clipboard; the copy watcher ignores the clipboard pop-up this causes. */
    @Volatile var lastWriteAt = 0L
        private set

    sealed interface Outcome {
        /** The clipboard (or text) had links and at least one changed. */
        data class Cleaned(val result: TextCleanResult) : Outcome
        /** Links were there, but already clean. */
        data object AlreadyClean : Outcome
        /** No link in the text (or nothing on the clipboard, or it couldn't be read). */
        data object NoLink : Outcome
    }

    /**
     * Cleans every link in [text] with the user's options, expanding short links first if that's on, and saves the
     * result to history and the recap counts. Doesn't touch the clipboard.
     */
    suspend fun clean(context: Context, text: String, source: String?): Outcome {
        if (TextLinks.find(text).isEmpty()) return Outcome.NoLink
        val prepared = if (LinkSettings.expandShort.value) withContext(Dispatchers.IO) { expandShortLinks(text) } else text
        val result = withContext(Dispatchers.Default) { RulesStore.cleaner(context).cleanText(prepared, LinkSettings.options.value) }
        // Expanding alone counts as a change, so compare with what was copied, not the expanded text.
        val final = result.copy(original = text)
        if (!final.changed) return Outcome.AlreadyClean
        withContext(Dispatchers.IO) { final.links.filter { it.changed }.forEach { LinkStore.record(it, source) } }
        return Outcome.Cleaned(final)
    }

    /** Reads the clipboard, cleans it and writes it back. Call only while a window of ours has focus. */
    suspend fun cleanClipboard(context: Context, source: String?, quiet: Boolean = false): Outcome {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val text = runCatching { cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() }
            .getOrNull()
        if (text.isNullOrEmpty() || text.length > MAX_TEXT || text == lastWritten) return Outcome.NoLink
        val outcome = clean(context, text, source)
        if (outcome is Outcome.Cleaned) {
            write(context, outcome.result.cleaned)
            if (!quiet) announce(context, outcome.result)
        }
        return outcome
    }

    /** Puts [text] on the clipboard as plain text. */
    fun write(context: Context, text: String) {
        lastWritten = text
        lastWriteAt = System.currentTimeMillis()
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Link", text))
    }

    /** The "Link cleaned · 2 removed" pop-up, if the user wants it. */
    fun announce(context: Context, result: TextCleanResult) {
        if (!LinkSettings.toast.value) return
        Toast.makeText(context, summary(result), Toast.LENGTH_SHORT).show()
    }

    /** "Link cleaned · 2 removed", "3 links cleaned · 5 removed", "Link cleaned" (only unwrapped or changed). */
    fun summary(result: TextCleanResult): String {
        val links = result.links.count { it.changed }
        val removed = result.removedCount
        val head = if (links == 1) "Link cleaned" else "$links links cleaned"
        return if (removed > 0) "$head · $removed removed" else head
    }

    private fun expandShortLinks(text: String): String {
        val ranges = TextLinks.find(text).filter { ShortLinks.isShort(text.substring(it)) }
        if (ranges.isEmpty()) return text
        val out = StringBuilder(text)
        for (r in ranges.reversed()) {
            val expanded = runCatching { ShortLinks.expand(text.substring(r)) }.getOrNull() ?: continue
            out.replace(r.first, r.last + 1, expanded)
        }
        return out.toString()
    }

    /** Longer clipboard text is left alone (it's a document, not a link someone is about to paste). */
    private const val MAX_TEXT = 20_000
}
