package app.tvtender.tv.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// The Sports screen's data, from TV Tender's player_api.php?action=get_sports (server 0.9.4 and later):
// games live now or coming up with this TV's channels that show them, and the favorite teams' cards.

data class SportsTeam(
    val name: String,
    val location: String,
    val short: String,
    val abbr: String,
    val logo: String?,
    val score: String?,
    /** Hex without "#". */
    val color: String?,
    val record: String?,
    /** College poll rank, 1–25. */
    val rank: Int?,
)

/** A top player: this game's while it's on, else the season's. */
data class Leader(val team: String?, val stat: String, val name: String, val value: String, val headshot: String?)

/** Football: [down], [possession], [redZone]. Baseball: the count, [outs] and [bases]. */
data class Situation(
    val down: String? = null,
    val possession: String? = null,
    val redZone: Boolean = false,
    val balls: Int? = null,
    val strikes: Int? = null,
    val outs: Int? = null,
    val bases: List<Boolean>? = null,
    val lastPlay: String? = null,
)

/** A channel showing a game, by this TV's id for it. [event]: an event slot rather than the channel's own guide. */
data class GameChannel(val streamId: Int, val name: String, val event: Boolean)

data class SportsGame(
    val id: String,
    val league: String,
    val leagueName: String,
    val name: String,
    val startMs: Long,
    val live: Boolean,
    /** "Q3 5:12", "Halftime", "Bot 7th" while on. */
    val status: String,
    val tv: List<String>,
    /** Away team first; empty for races. */
    val teams: List<SportsTeam>,
    val venue: String?,
    val note: String?,
    val leaders: List<Leader>,
    val situation: Situation?,
    val channels: List<GameChannel>,
) {
    val away: SportsTeam? get() = teams.getOrNull(0)
    val home: SportsTeam? get() = teams.getOrNull(1)
    fun has(league: String, abbr: String) = this.league == league && teams.any { it.abbr.equals(abbr, ignoreCase = true) }
}

data class TeamGame(
    val startMs: Long,
    val opponentAbbr: String,
    val opponentName: String,
    val opponentLogo: String?,
    val home: Boolean,
    val score: String?,
    val opponentScore: String?,
    val won: Boolean?,
    val tv: List<String>,
)

data class TeamCard(
    /** "NFL|phi". */
    val id: String,
    val league: String,
    val name: String,
    val short: String,
    val abbr: String,
    val logo: String,
    val color: String?,
    val record: String?,
    val standing: String?,
    val last: TeamGame?,
    val next: TeamGame?,
)

data class Sports(val nowMs: Long, val failed: List<String>, val teams: List<TeamCard>, val games: List<SportsGame>) {
    /** The game a team is playing in now or next, when it's in the list. */
    fun gameOf(t: TeamCard): SportsGame? =
        games.filter { it.has(t.league, t.abbr) }.minWithOrNull(compareBy({ !it.live }, { it.startMs }))

    companion object {
        /** Null for a server too old to know get_sports (it answers an empty list). */
        fun parse(e: JsonElement): Sports? {
            val o = e as? JsonObject ?: return null
            return Sports(
                nowMs = o.long("now") ?: System.currentTimeMillis(),
                failed = o.arr("failed").mapNotNull { (it as? JsonObject)?.str("name") },
                teams = o.arr("teams").mapNotNull { (it as? JsonObject)?.let(::card) },
                games = o.arr("games").mapNotNull { (it as? JsonObject)?.let(::game) }.distinctBy { it.id },
            )
        }

        private fun team(o: JsonObject) = SportsTeam(
            name = o.str("name").orEmpty(), location = o.str("location").orEmpty(), short = o.str("short").orEmpty(),
            abbr = o.str("abbr").orEmpty(), logo = o.str("logo"), score = o.str("score"), color = o.str("color"),
            record = o.str("record"), rank = o.str("rank")?.toIntOrNull(),
        )

        private fun game(o: JsonObject): SportsGame? {
            val s = o["situation"] as? JsonObject
            return SportsGame(
                id = o.str("id") ?: return null,
                league = o.str("league").orEmpty(),
                leagueName = o.str("league_name").orEmpty(),
                name = o.str("name").orEmpty(),
                startMs = o.long("start") ?: return null,
                live = o.str("live") == "true",
                status = o.str("status").orEmpty(),
                tv = o.arr("tv").mapNotNull { it.str() },
                teams = o.arr("teams").mapNotNull { (it as? JsonObject)?.let(::team) },
                venue = o.str("venue"),
                note = o.str("note"),
                leaders = o.arr("leaders").mapNotNull { l ->
                    val x = l as? JsonObject ?: return@mapNotNull null
                    Leader(x.str("team"), x.str("stat").orEmpty(), x.str("name") ?: return@mapNotNull null, x.str("value").orEmpty(), x.str("headshot"))
                },
                situation = s?.let {
                    Situation(
                        down = it.str("down"), possession = it.str("possession"), redZone = it.str("redZone") == "true",
                        balls = it.str("balls")?.toIntOrNull(), strikes = it.str("strikes")?.toIntOrNull(), outs = it.str("outs")?.toIntOrNull(),
                        bases = (it["bases"] as? JsonArray)?.map { b -> b.str() == "true" },
                        lastPlay = it.str("lastPlay"),
                    )
                },
                channels = o.arr("channels").mapNotNull { c ->
                    val x = c as? JsonObject ?: return@mapNotNull null
                    GameChannel(x.str("stream_id")?.toIntOrNull() ?: return@mapNotNull null, x.str("name").orEmpty(), x.str("event") == "true")
                },
            )
        }

        private fun teamGame(o: JsonObject?): TeamGame? {
            o ?: return null
            val opp = o["opponent"] as? JsonObject
            return TeamGame(
                startMs = o.long("start") ?: return null,
                opponentAbbr = opp?.str("abbr").orEmpty(), opponentName = opp?.str("name").orEmpty(), opponentLogo = opp?.str("logo"),
                home = o.str("home") == "true", score = o.str("score"), opponentScore = o.str("opponentScore"),
                won = o.str("won")?.toBooleanStrictOrNull(), tv = o.arr("tv").mapNotNull { it.str() },
            )
        }

        private fun card(o: JsonObject) = TeamCard(
            id = o.str("id").orEmpty(), league = o.str("league").orEmpty(), name = o.str("name").orEmpty(), short = o.str("short").orEmpty(),
            abbr = o.str("abbr").orEmpty(), logo = o.str("logo").orEmpty(), color = o.str("color"), record = o.str("record"),
            standing = o.str("standing"), last = teamGame(o["last"] as? JsonObject), next = teamGame(o["next"] as? JsonObject),
        )

        /** The teams a TV can pick, from get_sports_teams (server 0.9.6 and later); null for an older server. */
        fun parseChoices(e: JsonElement): TeamChoices? {
            val o = e as? JsonObject ?: return null
            val leagues = o.arr("leagues").mapNotNull { l ->
                val x = l as? JsonObject ?: return@mapNotNull null
                LeagueTeams(
                    x.str("league") ?: return@mapNotNull null,
                    x.arr("teams").mapNotNull { t ->
                        val y = t as? JsonObject ?: return@mapNotNull null
                        TeamChoice(y.str("id") ?: return@mapNotNull null, y.str("name").orEmpty(), y.str("short").orEmpty(), y.str("logo"))
                    },
                )
            }
            if (leagues.isEmpty()) return null
            return TeamChoices(o.arr("household").mapNotNull { it.str() }, leagues)
        }

        private fun JsonElement.str(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
        private fun JsonObject.str(k: String): String? = this[k]?.str()
        private fun JsonObject.long(k: String): Long? = str(k)?.toDoubleOrNull()?.toLong()
        private fun JsonObject.arr(k: String): List<JsonElement> = (this[k] as? JsonArray).orEmpty()
    }
}

/** A team the TV can pick as a favorite: id "NHL|det", name "Detroit Red Wings", short "Red Wings". */
data class TeamChoice(val id: String, val name: String, val short: String, val logo: String?)
data class LeagueTeams(val league: String, val teams: List<TeamChoice>)

/** Every pickable team by league, and the household's favorites (Admin → Sports) for a TV with none of its own. */
data class TeamChoices(val household: List<String>, val leagues: List<LeagueTeams>) {
    fun team(id: String): TeamChoice? = leagues.firstNotNullOfOrNull { l -> l.teams.firstOrNull { it.id == id } }
}
