package io.github.stephenjoy98.toolkit

import io.github.stephenjoy98.common.localization.Localization
import io.github.stephenjoy98.toolkit.video.SplitWorker
import io.github.stephenjoy98.toolkit.video.VideoSettings
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.links.CommunityUploadWorker
import io.github.stephenjoy98.toolkit.links.LinkSettings
import io.github.stephenjoy98.toolkit.links.LinkStore
import io.github.stephenjoy98.toolkit.links.RulesUpdateWorker
import io.github.stephenjoy98.toolkit.update.UpdateWorker
import io.github.stephenjoy98.toolkit.update.Updater

/**
 * Starts everything once per process: settings, the link store, the notification channel and background jobs.
 * Every entry point (the app, the copy watcher, the tile, the Share menu) goes through here first.
 */
class ToolkitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        // Settings › Localization (app-common): the date format, kept in Toolkit's own prefs and shared with the owner's other
        // apps when "Same in all my apps" is on. Their choices are read in MainActivity.onStart, never here (see SharedSettings.pull).
        Localization.init(getSharedPreferences("toolkit", MODE_PRIVATE))
        LinkSettings.init(this)
        LinkStore.init(this)
        VideoSettings.init(this)
        io.github.stephenjoy98.toolkit.picker.PickerSettings.init(this)
        io.github.stephenjoy98.toolkit.video.ShareCleanup.init(this)
        io.github.stephenjoy98.toolkit.music.MusicSettings.init(this)
        io.github.stephenjoy98.toolkit.steps.StepSettings.init(this)
        io.github.stephenjoy98.toolkit.steps.HealthData.init(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(Updater.CHANNEL_ID, "Updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A new version of Toolkit is available or ready to install"
            },
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(SplitWorker.CHANNEL_ID, "Video splitter", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progress while a video is being split, and when its parts are saved"
            },
        )
        UpdateWorker.schedule(this)
        RulesUpdateWorker.schedule(this)
        CommunityUploadWorker.schedule(this)
    }
}
