package app.tvtender.tv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * When the app stops playing by itself: the sleep timer, and "Still watching?" after hours without a button press.
 * Times are elapsedRealtime, which also counts while the TV sleeps.
 */
object Rest {
    /** The last button press (MainActivity.dispatchKeyEvent). */
    @Volatile var lastKeyAt = 0L

    /** When the sleep timer ends; null without one. It isn't kept: a restarted app has no timer. */
    var sleepAt by mutableStateOf<Long?>(null)

    /** Moves every few seconds while a timer runs, so "23 min left" stays right on screen. */
    var tick by mutableLongStateOf(0L)

    /** The minutes a timer can be set to; 0 is off. */
    val SLEEP_CHOICES = listOf(0, 15, 30, 45, 60, 90, 120)

    fun sleepIn(minutes: Int, now: Long) { sleepAt = if (minutes == 0) null else now + minutes * 60_000L }

    /** "Off", or how long is left. */
    fun sleepLabel(now: Long): String = sleepAt?.let { left(it - now) + " left" } ?: "Off"

    fun lengthLabel(minutes: Int): String = when {
        minutes == 0 -> "Off"
        minutes == 60 -> "1 hour"
        minutes % 60 == 0 -> "${minutes / 60} hours"
        else -> "$minutes minutes"
    }

    private fun left(ms: Long): String {
        val m = ((ms + 59_999) / 60_000).coerceAtLeast(1)
        return if (m < 60) "$m min" else if (m % 60 == 0L) "${m / 60} h" else "${m / 60} h ${m % 60} min"
    }

    /** How long each card waits for a button before the picture stops. */
    const val SLEEP_NOTICE_MS = 60_000L
    const val ASK_NOTICE_MS = 2 * 60_000L

    sealed interface Step {
        data object Carry : Step
        /** A card: any button keeps playing. */
        data class Ask(val sleepTimer: Boolean, val secondsLeft: Int) : Step
        data class Stop(val sleepTimer: Boolean) : Step
    }

    /**
     * What to do at [now]. [watching]: something plays (a paused movie doesn't count, except for the sleep timer).
     * [askMs] is 0 when it should never ask.
     */
    fun step(now: Long, lastKey: Long, sleepAt: Long?, askMs: Long, watching: Boolean): Step {
        if (sleepAt != null) {
            if (now >= sleepAt) return Step.Stop(true)
            if (now >= sleepAt - SLEEP_NOTICE_MS && watching) return Step.Ask(true, seconds(sleepAt - now))
        }
        if (askMs > 0 && watching) {
            val stopAt = lastKey + askMs + ASK_NOTICE_MS
            if (now >= stopAt) return Step.Stop(false)
            if (now >= lastKey + askMs) return Step.Ask(false, seconds(stopAt - now))
        }
        return Step.Carry
    }

    private fun seconds(ms: Long) = ((ms + 999) / 1000).toInt()
}
