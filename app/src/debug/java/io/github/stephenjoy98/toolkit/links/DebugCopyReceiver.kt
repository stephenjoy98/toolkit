package io.github.stephenjoy98.toolkit.links

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Debug builds only (not in release APKs). Lets the emulator smoke test act out "a link was copied in another app":
 *
 *     adb shell am broadcast -n io.github.stephenjoy98.toolkit/.links.DebugCopyReceiver --es text "https://…"
 *
 * It puts the text on the clipboard as any app would (not through [ClipboardCleaner.write], which Toolkit would
 * recognise as its own), then asks the running [CopyWatcherService] to clean it, exactly as after a real copy.
 */
class DebugCopyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = intent.getStringExtra("text") ?: return
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("test", text))
        val service = CopyWatcherService.running
        Log.i("CopyWatcher", "Debug copy; service running: ${service != null}")
        Handler(Looper.getMainLooper()).postDelayed({ service?.cleanClipboardNow("debug") }, 300)
    }
}
