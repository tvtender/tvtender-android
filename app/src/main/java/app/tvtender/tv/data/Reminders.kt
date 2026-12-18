package app.tvtender.tv.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/** A programme to be reminded of: the app asks to switch to [channelId] a minute before [startMs]. */
@Serializable
data class Reminder(
    val channelId: Int, val title: String, val startMs: Long, val endMs: Long,
    /** The programme's episode line and New/Live/Rerun flags, for the pop-up. */
    val subTitle: String = "", val flags: Int = 0,
)

/**
 * Programme reminders, kept on this TV for its login. They only ask while the app is open: a reminder
 * whose programme ended while the app was closed is dropped without a word.
 */
class Reminders(context: Context, username: String) {
    private val prefs = context.getSharedPreferences("tv-$username", Context.MODE_PRIVATE)

    /** Waiting reminders, soonest first. Compose state: the guide's bells follow it. */
    val all = mutableStateListOf<Reminder>().apply {
        addAll(runCatching { json.decodeFromString<List<Reminder>>(prefs.getString(KEY, null) ?: "[]") }.getOrDefault(emptyList()))
    }

    fun has(channelId: Int, startMs: Long) = all.any { it.channelId == channelId && it.startMs == startMs }

    fun add(r: Reminder) {
        if (has(r.channelId, r.startMs)) return
        all.add(r)
        all.sortBy { it.startMs }
        save()
    }

    fun remove(channelId: Int, startMs: Long) {
        if (all.removeAll { it.channelId == channelId && it.startMs == startMs }) save()
    }

    /** Drops reminders for programmes that have ended. */
    fun dropEnded(nowMs: Long) {
        if (all.removeAll { it.endMs <= nowMs }) save()
    }

    /** The first reminder due at [nowMs] (a minute before its programme starts), or null. */
    fun due(nowMs: Long): Reminder? = all.firstOrNull { it.startMs - EARLY_MS <= nowMs && it.endMs > nowMs }

    /** When the next reminder falls due, or null with none waiting. */
    fun nextDueAt(): Long? = all.minOfOrNull { it.startMs - EARLY_MS }

    private fun save() = prefs.edit().putString(KEY, json.encodeToString(all.toList())).apply()

    companion object {
        const val EARLY_MS = 60_000L
        private const val KEY = "reminders"
    }
}
