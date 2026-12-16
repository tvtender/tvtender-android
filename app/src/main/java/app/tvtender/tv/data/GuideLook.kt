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
    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /**
     * Channel names in the guide on two smaller lines instead of one, so long names stay readable. On unless the
     * viewer chose one line: providers' names are often long ("4 GOLDEN - RELAX THE OCEAN UHD").
     */
    var twoLineNames by mutableStateOf(true)
        private set

    fun load(context: Context) {
        twoLineNames = prefs(context).getBoolean(TWO_LINES, true)
    }

    fun setTwoLineNames(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(TWO_LINES, on).apply()
        twoLineNames = on
    }
}
