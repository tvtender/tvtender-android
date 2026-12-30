package app.tvtender.tv.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import app.tvtender.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.Request
import java.io.File

/**
 * App updates from the latest release of the app's GitHub repo ([BuildConfig.UPDATE_URL]): its version is the tag,
 * the .apk attached to it is the new app. Android installs it only if it's signed with the same key as the app on
 * the TV, so a changed or broken file is refused.
 */
object Updates {
    private const val TAG = "TvUpdates"

    /** Why the last install didn't go through, for the Settings screen; null when it did or none was tried. */
    val installProblem = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    data class Available(val version: String, val apkUrl: String, val notes: String)

    @Serializable
    private data class Release(val tag_name: String = "", val body: String? = null, val draft: Boolean = false, val prerelease: Boolean = false, val assets: List<Asset> = emptyList())

    @Serializable
    private data class Asset(val name: String = "", val browser_download_url: String = "")

    /** A newer version than this app, or null (none, no release yet, or no answer: a private repo answers 404). */
    suspend fun check(): Available? = withContext(Dispatchers.IO) {
        if (BuildConfig.UPDATE_URL.isEmpty()) return@withContext null // Debug builds: see app/build.gradle.kts.
        try {
            val req = Request.Builder().url(BuildConfig.UPDATE_URL).header("Accept", "application/vnd.github+json").build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null.also { Log.i(TAG, "no update info (HTTP ${res.code})") }
                val r = json.decodeFromString<Release>(res.body!!.string())
                val version = r.tag_name.removePrefix("v")
                val apk = r.assets.firstOrNull { it.name.endsWith(".apk") } ?: return@withContext null
                if (r.draft || versionCode(version) <= versionCode(BuildConfig.VERSION_NAME)) return@withContext null
                Available(version, apk.browser_download_url, r.body.orEmpty())
            }
        } catch (e: Exception) {
            Log.i(TAG, "update check failed: ${e.javaClass.simpleName}")
            null
        }
    }

    /** Same order as versionCode in app/build.gradle.kts: 1.2.3-rc.4 < 1.2.3 < 1.2.4. Unreadable versions rank lowest. */
    fun versionCode(version: String): Long {
        val m = Regex("""^(\d+)\.(\d+)\.(\d+)(?:-rc\.(\d+))?$""").matchEntire(version) ?: return -1
        val (major, minor, patch, rc) = m.destructured
        return ((major.toLong() * 1000 + minor.toLong()) * 1000 + patch.toLong()) * 100 + (rc.toLongOrNull() ?: 99)
    }

    /** Downloads the new app into the cache, reporting progress 0..1. */
    suspend fun download(context: Context, url: String, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "update.apk")
        http.newCall(Request.Builder().url(url).build()).execute().use { res ->
            if (!res.isSuccessful) error("download failed (HTTP ${res.code})")
            val body = res.body!!
            val total = body.contentLength()
            body.byteStream().use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
        }
        file
    }

    /**
     * Android 8+ asks once whether TV Tender may install apps. False means that setting is off: [openInstallSetting]
     * takes the viewer there.
     */
    fun mayInstall(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallSetting(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Hands the file to Android's installer, which asks the viewer to confirm and then replaces this app. */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input -> session.openWrite("app.apk", 0, apk.length()).use { out -> input.copyTo(out); session.fsync(out) } }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val done = PendingIntent.getBroadcast(context, id, Intent(context, InstallResult::class.java), flags)
            session.commit(done.intentSender)
        }
    }
}

/** Android's answer to an install: shows its confirm screen when it asks for one, otherwise just logs the result. */
class InstallResult : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
            }
            PackageInstaller.STATUS_SUCCESS -> Log.i("TvUpdates", "update installed")
            else -> {
                Log.w("TvUpdates", "update not installed: status $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()}")
                Updates.installProblem.value = when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "The update was canceled."
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough space on this TV for the update."
                    PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                        "This update doesn't fit the app on this TV. Ask the person who runs TV Tender for you."
                    else -> "The update couldn't be installed. Try again later."
                }
            }
        }
    }
}
