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

    // Invented names only: these screens are on the website.
    val channels = listOf(
        Channel(1, 1, "Channel One", "local", p("Breakfast Table", "7:00", "9:00", 0.62f), p("The Long Way Home", "9:00", "10:00", 0f), true),
        Channel(2, 2, "Harbor TV", "local", p("Harbor Morning", "7:00", "9:00", 0.62f), p("Around the Bay", "9:00", "10:00", 0f), true),
        Channel(3, 3, "River City", "local", p("Morning Update", "7:00", "9:00", 0.62f), p("Talk of the Town", "9:00", "10:00", 0f)),
        Channel(4, 4, "North 4", "local", p("Good Day North", "7:00", "10:00", 0.41f), p("The Hazel Moore Show", "10:00", "11:00", 0f)),
        Channel(5, 5, "Park TV", "local", p("Garden Hour", "8:00", "8:30", 0.24f), p("Trails", "8:30", "9:00", 0f)),
        Channel(6, 6, "Weather Now", "news", p("Morning Forecast", "8:00", "9:00", 0.25f), p("Weather Update", "9:00", "10:00", 0f), true),
        Channel(7, 7, "World News 24", "news", p("Headlines", "8:00", "8:30", 0.5f), p("Business Today", "8:30", "9:00", 0f)),
        Channel(8, 8, "Sports Central", "sports", p("Morning Highlights", "7:30", "9:30", 0.4f), p("Golf: Final Round", "9:30", "13:00", 0f), true),
        Channel(9, 9, "Movie Barn", "movies", p("The Last Ferry", "7:15", "9:20", 0.55f), p("Summer Matinee", "9:20", "11:10", 0f)),
        Channel(10, 10, "Cartoon Time", "kids", p("Morning Cartoons", "6:00", "10:00", 0.55f), p("Adventure Hour", "10:00", "11:00", 0f)),
    )
}

/** Made-up schedules around now for the guide preview. */
object DemoGuide {
    private val shows = mapOf(
        1 to listOf("Breakfast Table" to 120, "The Long Way Home" to 60, "Kitchen Garden" to 60, "News at Noon" to 30, "Maple Street" to 60, "Second Chances" to 60),
        2 to listOf("Harbor Morning" to 120, "Around the Bay" to 60, "Boats and Tides" to 60, "Harbor News" to 30, "The Lighthouse" to 60, "Market Day" to 30),
        3 to listOf("Morning Update" to 120, "Talk of the Town" to 60, "Name That Place" to 60, "River City Stories" to 60, "Old Town Road Trip" to 30),
        4 to listOf("Good Day North" to 180, "The Hazel Moore Show" to 60, "Fix It Fast" to 30, "Small Claims" to 30, "Neighbors" to 60),
        5 to listOf("Garden Hour" to 30, "Trails" to 30, "Lakes" to 30, "Birds at Dawn" to 30, "Campfire" to 30, "Wild Woods" to 30, "Tiny Farm" to 30, "Meadow" to 30, "Rock Pools" to 30, "Night Sky" to 30, "Seeds" to 30, "Rivers" to 30),
        6 to listOf("Morning Forecast" to 60, "Weather Update" to 60, "Storm Watch" to 30, "Forecast Midday" to 90, "Weather Update" to 60),
        7 to listOf("Headlines" to 30, "Business Today" to 30, "World Report" to 60, "Headlines" to 30, "Newsroom" to 90, "The Briefing" to 60),
        8 to listOf("Morning Highlights" to 120, "Golf: Final Round" to 210, "Postgame" to 30, "Sports Tonight" to 60),
        9 to listOf("The Last Ferry" to 125, "Summer Matinee" to 110, "Night Train" to 95, "Wide Country" to 120),
        10 to listOf("Morning Cartoons" to 240, "Adventure Hour" to 60, "Cartoon Classics" to 120),
    )

    // Episode titles, genres and new/live/rerun marks on a few programmes, for the details card.
    private val extras = mapOf(
        "Sports Tonight" to Triple("Rivals Week", listOf("Sports", "Basketball"), Programme.NEW or Programme.LIVE),
        "Small Claims" to Triple("Neighbor Dispute", listOf("Series", "Reality"), Programme.RERUN),
        "Night Train" to Triple("", listOf("Movie", "Thriller"), Programme.RERUN),
        "The Briefing" to Triple("", listOf("News"), Programme.NEW),
        "Name That Place" to Triple("Harbor Towns", listOf("Game show"), Programme.NEW),
        "Fix It Fast" to Triple("The Leaky Tap", listOf("Game show"), Programme.RERUN),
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
