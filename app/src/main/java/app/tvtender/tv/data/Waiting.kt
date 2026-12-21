package app.tvtender.tv.data

import android.os.SystemClock
import kotlinx.coroutines.delay

/**
 * Waits [ms], counting the time the TV spends asleep. delay() alone stands still while a TV box sleeps, so on a
 * box that is never restarted "every few hours" would come round after days. Checked once a minute, so after a
 * sleep it returns within a minute of waking.
 */
suspend fun waitCountingSleep(ms: Long, clock: () -> Long = SystemClock::elapsedRealtime) {
    val end = clock() + ms
    while (true) {
        val left = end - clock()
        if (left <= 0) return
        delay(left.coerceAtMost(60_000L))
    }
}
