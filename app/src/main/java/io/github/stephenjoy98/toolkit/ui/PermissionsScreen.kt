package io.github.stephenjoy98.toolkit.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.stephenjoy98.common.settings.PermissionItem
import io.github.stephenjoy98.common.settings.PermissionMemory
import io.github.stephenjoy98.common.settings.PermissionsGroup
import io.github.stephenjoy98.common.settings.openAppSettings
import io.github.stephenjoy98.common.settings.openSettingsScreen
import io.github.stephenjoy98.common.settings.permissionSummary
import io.github.stephenjoy98.common.settings.rememberResumeTick
import io.github.stephenjoy98.toolkit.links.CopyWatcherService
import io.github.stephenjoy98.toolkit.music.MusicListener
import io.github.stephenjoy98.toolkit.music.MusicSession
import io.github.stephenjoy98.toolkit.steps.HealthData
import io.github.stephenjoy98.toolkit.steps.StepSettings

/**
 * Everything Toolkit can be allowed to do, worked out fresh each time: what it's for and whether Android allows it.
 * The first group needs the person's OK; the second Android gives at install. Each tap opens Android's own dialog
 * where there is one (notifications), otherwise the settings screen for that permission.
 */
object ToolkitPermissions {
    /** The ones that need an OK. [askNotifications] runs Android's dialog (it needs an activity result launcher). */
    fun needsOk(context: Context, askNotifications: () -> Unit): List<PermissionItem> = buildList {
        val notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
        add(PermissionItem("notifications", "Notifications", "Splitting progress and update notices", notifications) {
            if (!notifications && Build.VERSION.SDK_INT >= 33) askNotifications()
            else openNotificationSettings(context)
        })
        add(PermissionItem("accessibility", "Accessibility", "Link cleaner: cleans links as you copy them", CopyWatcherService.isEnabled(context)) {
            openSettingsScreen(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
        })
        add(PermissionItem("notification_access", "Notification access", "Music widget: what's playing and its buttons", MusicSession.hasAccess(context)) {
            // Android 11+ opens Toolkit's own switch; older Android the list of apps.
            if (Build.VERSION.SDK_INT >= 30) runCatching {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, MusicListener::class.java).flattenToString())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { openSettingsScreen(context, "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS") }
            else openSettingsScreen(context, "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
        })
        // Health Connect: whether every metric the step counter shows can be read (as last checked; the Step counter
        // page and each app start check again). Only on phones that have Health Connect.
        if (HealthData.availability(context) == HealthData.Availability.AVAILABLE) {
            add(PermissionItem("health_connect", "Health Connect", "Step counter widget: ${StepSettings.shown.value.joinToString { it.label.lowercase() }}",
                HealthData.allShownAllowed()) {
                runCatching {
                    context.startActivity(androidx.health.connect.client.HealthConnectClient.getHealthConnectManageDataIntent(context, HealthData.PROVIDER)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { openAppSettings(context) }
            })
        }
        add(PermissionItem("install_apps", "Install apps", "Installs updates and My apps", context.packageManager.canRequestPackageInstalls()) {
            openSettingsScreen(context, Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, withPackage = true)
        })
        // Saving split videos needs the storage permission only on Android 8 and 9 (MediaStore needs none after).
        if (Build.VERSION.SDK_INT <= 28) {
            val storage = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            add(PermissionItem("storage", "Storage", "Video splitter: saves parts to Movies", storage) { openAppSettings(context) })
        }
    }

    /** Given at install; listed so the page tells the whole story. Taps open the app's page in Android's settings. */
    fun atInstall(context: Context): List<PermissionItem> = listOf(
        PermissionItem("internet", "Internet", "Tracker rules, updates, apps list", true) { openAppSettings(context) },
        PermissionItem("vibration", "Vibration", "A different buzz for each action", true) { openAppSettings(context) },
    )

    /** "4 allowed · 1 not yet · 1 turned off", for the Permissions row in Settings. */
    fun summary(context: Context): String =
        permissionSummary((needsOk(context) {} + atInstall(context)).map { PermissionMemory.note(context, it.key, it.allowed) })

    private fun openNotificationSettings(context: Context) = runCatching {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { openAppSettings(context) }
}

/** Settings › Permissions: app-common's layout (the same page in every app), filled with Toolkit's permissions. */
@Composable
fun PermissionsScreen(onBack: () -> Unit) = SettingsPage("Permissions", onBack) {
    val context = LocalContext.current
    val resumes = rememberResumeTick()
    var asked by remember { mutableIntStateOf(0) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        asked++
        // Android stops showing its dialog after two refusals; then only its settings can change it.
        if (!ok) runCatching {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    val needsOk = remember(resumes, asked) {
        ToolkitPermissions.needsOk(context) { if (Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
    val atInstall = remember(resumes) { ToolkitPermissions.atInstall(context) }
    PermissionsGroup("Permissions", needsOk)
    PermissionsGroup("Given when installed", atInstall, Modifier.padding(top = 8.dp))
    Text(
        "Turned off: allowed once, then taken back. Tap a permission to allow it or change it in Android's settings.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
    )
}
