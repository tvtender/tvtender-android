package app.tvtender.tv.data

data class Category(val id: String, val name: String, val count: Int)

/**
 * A programme. [start]/[end] are shown as they are ("7:00"); with [startMs]/[endMs] set, the progress
 * bar follows the clock instead of the fixed [progress].
 */
data class Programme(
    val title: String,
    val start: String,
    val end: String,
    val progress: Float,
    val startMs: Long = 0,
    val endMs: Long = 0,
    val description: String = "",
    /** The episode's own title (or a game's matchup), when the guide has one. */
    val subTitle: String = "",
    /** Genres from the guide, e.g. Sports, Hockey. */
    val categories: List<String> = emptyList(),
    /** [NEW], [RERUN], [LIVE] as the guide marks them. */
    val flags: Int = 0,
) {
    companion object {
        const val RERUN = 1
        const val NEW = 2
        const val LIVE = 4
    }

    fun progressAt(nowMs: Long): Float =
        if (endMs > startMs) ((nowMs - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f) else progress
}

data class Channel(
    val id: Int,
    val number: Int,
    val name: String,
    val categoryId: String,
    val now: Programme? = null,
    val next: Programme? = null,
    val favourite: Boolean = false,
    val logo: String? = null,
    /** Matches the guide's <programme channel="…">; null when the channel has no guide. */
    val epgId: String? = null,
)

/** The list a channel was picked from: Up/Down in the player stays in it. */
const val FAVOURITES = "fav"
