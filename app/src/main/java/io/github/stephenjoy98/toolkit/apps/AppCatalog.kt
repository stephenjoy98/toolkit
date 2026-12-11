/*
 * Shared by every app built by @stephenjoy98 (copy this file and AppsSection.kt, change only the package line).
 * The list lives in https://github.com/stephenjoy98/apps (apps.json + icons/).
 */
package io.github.stephenjoy98.toolkit.apps

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** One app from the list. */
data class CatalogApp(
    val id: String,
    val name: String,
    val packageName: String,
    val summary: String,
    val description: String,
    val iconUrl: String,
    val repo: String,
    val apkPattern: Regex,
) {
    val releasesUrl get() = "https://github.com/$repo/releases"
}

/**
 * The apps in stephenjoy98/apps: fetched when About opens, kept in a file so the list (and icons) show offline,
 * and installed with Android's package installer.
 */
object AppCatalog {
    private const val TAG = "AppCatalog"
    private const val RAW = "https://raw.githubusercontent.com/stephenjoy98/apps/main/"
    private const val LIST = RAW + "apps.json"

    private val _apps = MutableStateFlow<List<CatalogApp>?>(null)
    val apps: StateFlow<List<CatalogApp>?> = _apps

    /** Install progress per app id, for the details sheet. */
    sealed interface Install {
        data object Idle : Install
        data class Downloading(val fraction: Float) : Install
        data object Waiting : Install
        data class Failed(val message: String) : Install
    }

    private val _install = MutableStateFlow<Map<String, Install>>(emptyMap())
    val install: StateFlow<Map<String, Install>> = _install

    private fun setInstall(id: String, state: Install) { _install.value = _install.value + (id to state) }

    /** Loads the saved list straight away, then the latest from GitHub. */
    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        val saved = File(context.filesDir, "apps.json")
        if (_apps.value == null) runCatching { _apps.value = parse(saved.readText()) }
        val fresh = get(LIST) ?: return@withContext
        runCatching { parse(fresh) }.onSuccess {
            _apps.value = it
            saved.writeText(fresh)
        }.onFailure { Log.w(TAG, "bad apps.json", it) }
    }

    private fun parse(text: String): List<CatalogApp> {
        val list = JSONObject(text).getJSONArray("apps")
        return (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            runCatching {
                CatalogApp(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    packageName = o.getString("package"),
                    summary = o.optString("summary"),
                    description = o.optString("description"),
                    iconUrl = o.optString("icon").let { if (it.startsWith("http")) it else RAW + it },
                    repo = o.getString("repo"),
                    apkPattern = Regex(o.optString("apk", ".*\\.apk$")),
                )
            }.getOrNull()
        }
    }

    /** The installed version name, or null if it isn't installed (needs the launcher <queries> in the manifest). */
    fun installedVersion(context: Context, app: CatalogApp): String? = runCatching {
        context.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"
    }.getOrNull()

    fun open(context: Context, app: CatalogApp): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return false
        return runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** The app's icon: from the file cache, else downloaded once. */
    suspend fun icon(context: Context, app: CatalogApp): Bitmap? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "app-icons").apply { mkdirs() }
        val file = File(dir, app.id + ".png")
        if (!file.exists() || System.currentTimeMillis() - file.lastModified() > ICON_MAX_AGE_MS) {
            runCatching { download(app.iconUrl, file) { } }.onFailure { Log.w(TAG, "icon ${app.id}", it) }
        }
        runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull()
    }

    /** The newest stable release's version and APK link. */
    class Latest(val version: String, val apkUrl: String?)

    suspend fun latest(app: CatalogApp): Latest? = withContext(Dispatchers.IO) {
        val json = get("https://api.github.com/repos/${app.repo}/releases/latest") ?: return@withContext null
        runCatching {
            val o = JSONObject(json)
            val assets: JSONArray = o.optJSONArray("assets") ?: JSONArray()
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { app.apkPattern.containsMatchIn(it.optString("name")) }
            Latest(o.optString("tag_name").removePrefix("v"), apk?.optString("browser_download_url"))
        }.getOrNull()
    }

    /** Downloads the newest stable APK and hands it to Android's installer, which asks you to confirm. */
    suspend fun installLatest(context: Context, app: CatalogApp) = withContext(Dispatchers.IO) {
        setInstall(app.id, Install.Downloading(0f))
        val latest = latest(app)
        val url = latest?.apkUrl
        if (url == null) {
            setInstall(app.id, Install.Failed("No APK in ${app.name}'s latest release"))
            return@withContext
        }
        val file = File(File(context.cacheDir, "app-installs").apply { mkdirs() }, app.id + ".apk")
        val ok = runCatching { download(url, file) { setInstall(app.id, Install.Downloading(it)) } }
            .onFailure { Log.w(TAG, "download ${app.id}", it) }.isSuccess
        if (!ok) {
            setInstall(app.id, Install.Failed("Couldn't download ${app.name}"))
            return@withContext
        }
        runCatching {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(app.packageName)
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("app.apk", 0, file.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val intent = Intent(context, CatalogInstallReceiver::class.java).putExtra(EXTRA_ID, app.id)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getBroadcast(context, app.id.hashCode(), intent, flags).intentSender)
            }
            setInstall(app.id, Install.Waiting)
        }.onFailure {
            Log.w(TAG, "install ${app.id}", it)
            setInstall(app.id, Install.Failed("Couldn't install ${app.name}: ${it.message}"))
        }
    }

    internal fun finished(id: String, error: String?) = setInstall(id, if (error == null) Install.Idle else Install.Failed(error))

    private fun get(url: String): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }.getOrNull()

    private fun download(url: String, to: File, progress: (Float) -> Unit) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val total = c.contentLengthLong
            val tmp = File(to.path + ".part")
            c.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) progress(done / total.toFloat())
                    }
                }
            }
            check(tmp.renameTo(to) || (tmp.copyTo(to, overwrite = true).exists() && tmp.delete()))
        } finally {
            c.disconnect()
        }
    }

    /** Whether version [a] is higher than [b], comparing the numbers (betas of the same version count as equal). */
    fun isNewer(a: String, b: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    const val EXTRA_ID = "catalog_app_id"
    private const val ICON_MAX_AGE_MS = 7L * 24 * 3600 * 1000
}

/** Hears back from the installer: opens the confirmation, or reports how the install ended. */
class CatalogInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(AppCatalog.EXTRA_ID).orEmpty()
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm == null || runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) {
                    AppCatalog.finished(id, "Android didn't show the install screen")
                }
            }
            PackageInstaller.STATUS_SUCCESS -> AppCatalog.finished(id, null)
            PackageInstaller.STATUS_FAILURE_ABORTED -> AppCatalog.finished(id, null)
            else -> AppCatalog.finished(id, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed")
        }
    }
}

/** Whether [packageName] is installed, for re-reading after an install. */
fun isInstalled(context: Context, packageName: String): Boolean =
    runCatching { context.packageManager.getPackageInfo(packageName, PackageManager.GET_META_DATA); true }.getOrDefault(false)
