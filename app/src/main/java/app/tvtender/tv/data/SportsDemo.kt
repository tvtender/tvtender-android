package app.tvtender.tv.data

// Made-up games and team cards for screenshots of the Sports screen (`--es screen sports` / `sports-all`),
// on the demo channels (Demo.channels). Logos and headshots are ESPN's.
object SportsDemo {
    private const val MIN = 60_000L
    private fun logo(league: String, code: String) = "https://a.espncdn.com/i/teamlogos/$league/500-dark/$code.png"
    private fun t(league: String, code: String, name: String, location: String, score: String? = null, color: String? = null, record: String? = null, rank: Int? = null, abbr: String = code.uppercase()) =
        SportsTeam(name, location, name, abbr, logo(league, code), score, color, record, rank)

    fun data(now: Long = System.currentTimeMillis()): Sports {
        val games = listOf(
            SportsGame(
                "NBA-1", "NBA", "NBA", "New York Knicks at Washington Wizards", now - 120 * MIN, true, "Q4 7:24", listOf("MNMT"),
                listOf(t("nba", "ny", "Knicks", "New York", "104", "1d428a", "15-12"), t("nba", "wsh", "Wizards", "Washington", "97", "002b5c", "6-20")),
                "Capital One Arena", null,
                listOf(
                    Leader("NY", "PTS", "J. Brunson", "31", "https://a.espncdn.com/i/headshots/nba/players/full/3934672.png"),
                    Leader("WSH", "PTS", "J. Poole", "24", "https://a.espncdn.com/i/headshots/nba/players/full/4277956.png"),
                ),
                null, listOf(GameChannel(8, "Sports Central", false), GameChannel(4, "North 4", false)),
            ),
            SportsGame(
                "NHL-2", "NHL", "NHL", "Detroit Red Wings at Philadelphia Flyers", now - 95 * MIN, true, "3rd 4:55", listOf("NBCSP"),
                listOf(t("nhl", "det", "Red Wings", "Detroit", "3", "ce1126", "18-12-3"), t("nhl", "phi", "Flyers", "Philadelphia", "3", "fa4616", "13-17-4")),
                "Wells Fargo Center", null,
                listOf(Leader("PHI", "G", "T. Konecny", "2", "https://a.espncdn.com/i/headshots/nhl/players/full/3900169.png")),
                null, listOf(GameChannel(2, "Harbor TV", false)),
            ),
            SportsGame(
                "NCAAF-3", "NCAAF", "College football", "UConn Huskies at Florida Atlantic Owls", now - 70 * MIN, true, "3rd 10:22", listOf("ESPNU"),
                listOf(t("ncaa", "41", "Huskies", "UConn", "17", "000e2f", "8-4", abbr = "CONN"), t("ncaa", "2226", "Owls", "Florida Atlantic", "14", "003366", "7-5", rank = 24, abbr = "FAU")),
                "FAU Stadium", "Boca Raton Bowl",
                listOf(Leader("CONN", "PYDS", "J. Fagnano", "212 YDS, 2 TD", null)),
                Situation(down = "3rd & 4 at FAU 18", possession = "CONN", redZone = true, lastPlay = "Fagnano pass to Marshall for 9 yards"),
                listOf(GameChannel(3, "River City", false)),
            ),
            SportsGame(
                "MLB-4", "MLB", "MLB", "New York Yankees at Boston Red Sox", now - 150 * MIN, true, "Bot 7th", listOf("YES"),
                listOf(t("mlb", "nyy", "Yankees", "New York", "3", "132448", "61-44"), t("mlb", "bos", "Red Sox", "Boston", "2", "bd3039", "55-50")),
                "Fenway Park", null, emptyList(),
                Situation(balls = 2, strikes = 1, outs = 2, bases = listOf(true, false, true), lastPlay = "Devers singled to right."),
                emptyList(),
            ),
            SportsGame(
                "NCAAB-5", "NCAAB", "College basketball", "North Carolina Tar Heels at Kentucky Wildcats", now + 18 * 60 * MIN, false, "", listOf("CBS"),
                listOf(t("ncaa", "153", "Tar Heels", "North Carolina", color = "7bafd4", record = "9-2", rank = 11, abbr = "UNC"), t("ncaa", "96", "Wildcats", "Kentucky", color = "0033a0", record = "8-3", rank = 4, abbr = "UK")),
                "Madison Square Garden", "CBS Sports Classic",
                listOf(Leader("UK", "PTS", "O. Robinson", "17.4", null), Leader("UNC", "PTS", "S. Lubin", "15.9", null)),
                null, listOf(GameChannel(3, "River City", false)),
            ),
            SportsGame(
                "NFL-6", "NFL", "NFL", "Seattle Seahawks at Philadelphia Eagles", now + 21 * 60 * MIN, false, "", listOf("FOX"),
                listOf(t("nfl", "sea", "Seahawks", "Seattle", color = "002a5c", record = "8-5"), t("nfl", "phi", "Eagles", "Philadelphia", color = "06424d", record = "4-9")),
                "Lincoln Financial Field", null,
                listOf(Leader("SEA", "PYDS", "S. Darnold", "2060 YDS, 17 TD", "https://a.espncdn.com/i/headshots/nfl/players/full/3912547.png")),
                null, listOf(GameChannel(4, "North 4", false)),
            ),
            SportsGame(
                "NBA-7", "NBA", "NBA", "Portland Trail Blazers at Charlotte Hornets", now + 22 * 60 * MIN, false, "", listOf("KUNP"),
                listOf(t("nba", "por", "Trail Blazers", "Portland", record = "10-16"), t("nba", "cha", "Hornets", "Charlotte", record = "8-17")),
                "Spectrum Center", null, emptyList(), null, emptyList(),
            ),
        )
        fun tg(daysAgo: Int, opp: String, oppName: String, league: String, home: Boolean, us: String? = null, them: String? = null, won: Boolean? = null, tv: List<String> = emptyList()) =
            TeamGame(now - daysAgo * 24 * 60 * MIN, opp.uppercase(), oppName, logo(league, opp), home, us, them, won, tv)
        val teams = listOf(
            TeamCard("NBA|ny", "NBA", "New York Knicks", "Knicks", "NY", logo("nba", "ny"), "1d428a", "15-12", "3rd in Atlantic", tg(2, "no", "Pelicans", "nba", false, "114", "113", true), tg(-4, "cle", "Cavaliers", "nba", false)),
            TeamCard("NHL|phi", "NHL", "Philadelphia Flyers", "Flyers", "PHI", logo("nhl", "phi"), "fa4616", "13-17-4", null, tg(2, "nyr", "Rangers", "nhl", true, "4", "2", true), tg(-3, "bos", "Bruins", "nhl", false)),
            TeamCard("NFL|phi", "NFL", "Philadelphia Eagles", "Eagles", "PHI", logo("nfl", "phi"), "06424d", "4-9", "3rd in NFC East", tg(5, "ind", "Colts", "nfl", true, "0", "27", false), tg(-1, "sea", "Seahawks", "nfl", true, tv = listOf("FOX"))),
            TeamCard("NFL|sf", "NFL", "San Francisco 49ers", "49ers", "SF", logo("nfl", "sf"), "aa0000", "13-1", "1st in NFC West", tg(1, "lac", "Chargers", "nfl", false, "31", "21", true), tg(-9, "kc", "Chiefs", "nfl", false, tv = listOf("CBS"))),
        )
        return Sports(now, emptyList(), teams, games)
    }
    /** Settings → Sports' team list: the NHL in full, a few teams of the others; the household picks are the demo cards'. */
    fun choices(): TeamChoices {
        fun lg(league: String, vararg t: Pair<String, String>) = LeagueTeams(
            league, t.map { (code, name) -> TeamChoice("$league|$code", name, name.substringAfterLast(' ').let { if (name.endsWith("Wings") || name.endsWith("Leafs") || name.endsWith("Jackets") || name.endsWith("Knights") || name.endsWith("Sox")) name.split(' ').takeLast(2).joinToString(" ") else it }, logo(league.lowercase(), code)) }.sortedBy { it.name },
        )
        return TeamChoices(
            household = listOf("NHL|phi", "NBA|ny", "NFL|phi", "NFL|sf"),
            leagues = listOf(
                lg("NFL", "phi" to "Philadelphia Eagles", "sf" to "San Francisco 49ers", "det" to "Detroit Lions", "dal" to "Dallas Cowboys", "kc" to "Kansas City Chiefs", "buf" to "Buffalo Bills", "gb" to "Green Bay Packers", "pit" to "Pittsburgh Steelers"),
                lg("NBA", "ny" to "New York Knicks", "bos" to "Boston Celtics", "det" to "Detroit Pistons", "lal" to "Los Angeles Lakers", "gs" to "Golden State Warriors", "mia" to "Miami Heat", "chi" to "Chicago Bulls", "den" to "Denver Nuggets"),
                lg(
                    "NHL", "ana" to "Anaheim Ducks", "bos" to "Boston Bruins", "buf" to "Buffalo Sabres", "cgy" to "Calgary Flames", "car" to "Carolina Hurricanes",
                    "chi" to "Chicago Blackhawks", "col" to "Colorado Avalanche", "cbj" to "Columbus Blue Jackets", "dal" to "Dallas Stars", "det" to "Detroit Red Wings",
                    "edm" to "Edmonton Oilers", "fla" to "Florida Panthers", "la" to "Los Angeles Kings", "min" to "Minnesota Wild", "mtl" to "Montreal Canadiens",
                    "nsh" to "Nashville Predators", "nj" to "New Jersey Devils", "nyi" to "New York Islanders", "nyr" to "New York Rangers", "ott" to "Ottawa Senators",
                    "phi" to "Philadelphia Flyers", "pit" to "Pittsburgh Penguins", "sj" to "San Jose Sharks", "sea" to "Seattle Kraken", "stl" to "St. Louis Blues",
                    "tb" to "Tampa Bay Lightning", "tor" to "Toronto Maple Leafs", "utah" to "Utah Mammoth", "van" to "Vancouver Canucks", "vgk" to "Vegas Golden Knights",
                    "wsh" to "Washington Capitals", "wpg" to "Winnipeg Jets",
                ),
                lg("MLB", "det" to "Detroit Tigers", "nyy" to "New York Yankees", "bos" to "Boston Red Sox", "lad" to "Los Angeles Dodgers", "chc" to "Chicago Cubs", "atl" to "Atlanta Braves", "hou" to "Houston Astros", "sea" to "Seattle Mariners"),
            ),
        )
    }
}
