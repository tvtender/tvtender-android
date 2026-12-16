package app.tvtender.tv.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import app.tvtender.tv.MainActivity

/**
 * "Open TV Tender when the box turns on" (off unless the viewer switches it on in Settings).
 *
 * Android only lets an app open itself in the background, as it must at start-up, when it's allowed to
 * "display over other apps". So switching this on also asks for that: [mayOpen] says whether it's allowed,
 * [openPermissionSetting] takes the viewer to the screen where they allow it.
 */
object StartOnBoot {
    private const val KEY = "open_on_boot"
    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun isOn(context: Context) = prefs(context).getBoolean(KEY, false)

    fun set(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY, on).apply()

    fun mayOpen(context: Context) = Settings.canDrawOverlays(context)

    fun openPermissionSetting(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** Runs once the box has started; opens TV Tender if the viewer asked for that. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != "android.intent.action.QUICKBOOT_POWERON") return
        if (!StartOnBoot.isOn(context)) return
        if (!StartOnBoot.mayOpen(context)) { Log.w("TvBoot", "open on start-up is on, but 'display over other apps' isn't allowed"); return }
        // A moment's wait: the home screen is still settling, and would otherwise come up over the app.
        val done = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                context.startActivity(
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
                )
                Log.i("TvBoot", "opened at start-up")
            } catch (e: Exception) {
                Log.w("TvBoot", "couldn't open at start-up", e)
            } finally {
                done.finish()
            }
        }, 3_000)
    }
}
