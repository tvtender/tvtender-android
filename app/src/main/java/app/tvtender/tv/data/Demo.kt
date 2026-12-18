package app.tvtender.tv.data

// Made-up channels for screen previews until the app talks to a TV Tender server.
object Demo {
    val categories = listOf(
        Category("fav", "Favorites", 6),
        Category("local", "Local", 8),
        Category("news", "News", 6),
        Category("sports", "Sports", 9),
        Category("movies", "Movies", 7),
        Category("kids", "Kids", 5),
    )

    private fun p(title: String, start: String, end: String, progress: Float) = Programme(title, start, end, progress)

    val channels = listOf(
        Channel(1, 1, "ABC 7", "local", p("Good Morning America", "7:00", "9:00", 0.62f), p("Live with Kelly and Mark", "9:00", "10:00", 0f), true),
        Channel(2, 2, "NBC 4", "local", p("Today", "7:00", "9:00", 0.62f), p("Today with Jenna", "9:00", "10:00", 0f), true),
        Channel(3, 3, "CBS 2", "local", p("CBS Mornings", "7:00", "9:00", 0.62f), p("Let's Make a Deal", "9:00", "10:00", 0f)),
        Channel(4, 4, "FOX 11", "local", p("Good Day", "7:00", "10:00", 0.41f), p("The Kelly Clarkson Show", "10:00", "11:00", 0f)),
        Channel(5, 5, "PBS", "local", p("Sesame Street", "8:00", "8:30", 0.24f), p("Daniel Tiger", "8:30", "9:00", 0f)),
        Channel(6, 6, "Weather Now", "news", p("Morning Forecast", "8:00", "9:00", 0.25f), p("Weather Update", "9:00", "10:00", 0f), true),
        Channel(7, 7, "World News 24", "news", p("Headlines", "8:00", "8:30", 0.5f), p("Business Today", "8:30", "9:00", 0f)),
        Channel(8, 8, "Sports Central", "sports", p("Morning Highlights", "7:30", "9:30", 0.4f), p("Golf: Final Round", "9:30", "13:00", 0f), true),
        Channel(9, 9, "Classic Movies", "movies", p("The Long Voyage", "7:15", "9:20", 0.55f), p("Summer Matinee", "9:20", "11:10", 0f)),
        Channel(10, 10, "Cartoon Time", "kids", p("Morning Cartoons", "6:00", "10:00", 0.55f), p("Adventure Hour", "10:00", "11:00", 0f)),
    )
}

/** Made-up schedules around now for the guide preview. */
object DemoGuide {
    private val shows = mapOf(
        1 to listOf("Good Morning America" to 120, "Live with Kelly and Mark" to 60, "GMA3" to 60, "Local News at Noon" to 30, "General Hospital" to 60, "Tamron Hall" to 60),
        2 to listOf("Today" to 120, "Today with Jenna" to 60, "Today 3rd Hour" to 60, "News 4 at Noon" to 30, "Days of Our Lives" to 60, "Access Daily" to 30),
        3 to listOf("CBS Mornings" to 120, "Let's Make a Deal" to 60, "The Price Is Right" to 60, "The Young and the Restless" to 60, "The Bold and the Beautiful" to 30),
        4 to listOf("Good Day" to 180, "The Kelly Clarkson Show" to 60, "Judge Judy" to 30, "Hot Bench" to 30, "The People's Court" to 60),
        5 to listOf("Sesame Street" to 30, "Daniel Tiger" to 30, "Curious George" to 30, "Wild Kratts" to 30, "Nature Cat" to 30, "Arthur" to 30, "Clifford" to 30, "Molly of Denali" to 30, "Pinkalicious" to 30, "Elinor Wonders Why" to 30, "Work It Out Wombats" to 30, "Lyla in the Loop" to 30),
        6 to listOf("Morning Forecast" to 60, "Weather Update" to 60, "Storm Watch" to 30, "Forecast Midday" to 90, "Weather Update" to 60),
        7 to listOf("Headlines" to 30, "Business Today" to 30, "World Report" to 60, "Headlines" to 30, "Newsroom" to 90, "Inside Politics" to 60),
        8 to listOf("Morning Highlights" to 120, "Golf: Final Round" to 210, "Postgame" to 30, "Sports Tonight" to 60),
        9 to listOf("The Long Voyage" to 125, "Summer Matinee" to 110, "Night Train" to 95, "The Big Country" to 120),
        10 to listOf("Morning Cartoons" to 240, "Adventure Hour" to 60, "Cartoon Classics" to 120),
    )

    // Episode titles, genres and new/live/rerun marks on a few programmes, for the details card.
    private val extras = mapOf(
        "Sports Tonight" to Triple("Lakers at Celtics", listOf("Sports", "Basketball"), Programme.NEW or Programme.LIVE),
        "The People's Court" to Triple("Neighbor Dispute", listOf("Series", "Reality"), Programme.RERUN),
        "Night Train" to Triple("", listOf("Movie", "Thriller"), Programme.RERUN),
        "Inside Politics" to Triple("", listOf("News"), Programme.NEW),
        "Let's Make a Deal" to Triple("Big Deal of the Day", listOf("Game show"), Programme.NEW),
        "The Price Is Right" to Triple("Showcase Showdown", listOf("Game show"), Programme.RERUN),
    )

    /** Starts two hours ago, lined up so programmes are on at now (like the list's demo). */
    fun programmes(channel: Channel): List<Programme> {
        val list = shows[channel.id] ?: return emptyList()
        val fmt = java.text.SimpleDateFormat("h:mm a", java.util.Locale.US)
        val hour = 3600_000L
        var t = System.currentTimeMillis() / (hour / 2) * (hour / 2) - 2 * hour + (channel.id % 3) * 15 * 60_000L
        return list.map { (title, minutes) ->
            val start = t
            t += minutes * 60_000L
            val (sub, cats, flags) = extras[title] ?: Triple("", emptyList(), 0)
            Programme(title, fmt.format(java.util.Date(start)), fmt.format(java.util.Date(t)), 0f, start, t, "A made-up description of $title, a few sentences about what happens in this episode.", sub, cats, flags)
        }
    }
}
