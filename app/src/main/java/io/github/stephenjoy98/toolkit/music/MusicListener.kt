package io.github.stephenjoy98.toolkit.music

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * The notification listener that unlocks other apps' media sessions (see [MusicSession]). Android binds it while the
 * person has given Toolkit notification access. It ignores every notification: the binding is all it's for.
 */
class MusicListener : NotificationListenerService() {
    override fun onListenerConnected() { MusicSession.attach(this) }
    override fun onListenerDisconnected() { MusicSession.detach() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) {}
    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}
}
