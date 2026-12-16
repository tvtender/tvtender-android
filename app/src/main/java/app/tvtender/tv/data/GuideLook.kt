package app.tvtender.tv.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * How the guide looks, from Settings → Guide. Read by the guide as Compose state, so a change shows at once.
 * [load] runs when the app starts.
 */
object GuideLook {
    private const val TWO_LINES = "guide_two_line_names"
    private const val HIDE_NUMBERS = "guide_hide_numbers"
    private const val SORT_BY_NAME = "guide_sort_by_name"
    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /**
     * Channel names in the guide on two smaller lines instead of one, so long names stay readable. On unless the
     * viewer chose one line: providers' names are often long ("4 GOLDEN - RELAX THE OCEAN UHD").
     */
    var twoLineNames by mutableStateOf(true)
        private set

    /** Channel numbers left out of the guide and the player's channel list (the banner still shows them). */
    var hideNumbers by mutableStateOf(false)
        private set

    /** Channels in each group A to Z by name instead of by number. */
    var sortByName by mutableStateOf(false)
        private set

    fun load(context: Context) {
        val p = prefs(context)
        twoLineNames = p.getBoolean(TWO_LINES, true)
        hideNumbers = p.getBoolean(HIDE_NUMBERS, false)
        sortByName = p.getBoolean(SORT_BY_NAME, false)
    }

    fun setHideNumbers(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(HIDE_NUMBERS, on).apply()
        hideNumbers = on
    }

    fun setSortByName(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(SORT_BY_NAME, on).apply()
        sortByName = on
    }

    /** [channels] in the chosen order: by number (the server's order, kept for equal numbers) or by name. */
    fun sorted(channels: List<Channel>): List<Channel> =
        if (sortByName) channels.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }) else channels.sortedBy { it.number }

    fun setTwoLineNames(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(TWO_LINES, on).apply()
        twoLineNames = on
    }
}
