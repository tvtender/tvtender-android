package app.tvtender.tv.data

import android.os.Process
import android.os.SystemClock
import android.util.Log

/**
 * Timings for start-up and channel changes, in logcat under TvSpeed (`adb logcat -s TvSpeed`).
 * Milliseconds and step names only: never addresses, which carry the login.
 */
object Speed {
    private const val TAG = "TvSpeed"
    private var switchAt = 0L

    /** Milliseconds since the app's process started. */
    fun sinceStart(step: String) {
        val ms = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        Log.i(TAG, "start: $step at $ms ms")
    }

    /** How long [block] took. */
    inline fun <T> timed(step: String, block: () -> T): T {
        val t = SystemClock.elapsedRealtime()
        return block().also { log("$step took ${SystemClock.elapsedRealtime() - t} ms") }
    }

    fun log(text: String) { Log.i(TAG, text) }

    /** A channel change began (the old stream is being closed). */
    fun switchStarted() { switchAt = SystemClock.elapsedRealtime() }

    /** A step of the current channel change, timed from [switchStarted]. */
    fun switchStep(step: String) {
        if (switchAt == 0L) return
        log("channel: $step at ${SystemClock.elapsedRealtime() - switchAt} ms")
    }

    fun switchDone(step: String) { switchStep(step); switchAt = 0L }
}
