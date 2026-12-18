package app.tvtender.tv.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsTest {
    // The shape TV Tender 0.9.4 sends for player_api.php?action=get_sports.
    private val body = """
        {"now":1766000000000,"failed":[{"league":"F1","name":"Formula 1"}],
         "teams":[{"id":"NHL|fla","league":"NHL","name":"Florida Panthers","short":"Panthers","abbr":"FLA","logo":"https://x/fla.png",
                   "color":"041e42","record":"22-9-3","standing":"1st in Atlantic Division",
                   "last":{"start":1765800000000,"opponent":{"abbr":"TB","name":"Lightning","logo":null},"home":true,"score":"4","opponentScore":"2","won":true,"tv":[]},
                   "next":{"start":1766003600000,"opponent":{"abbr":"NYI","name":"Islanders","logo":"https://x/nyi.png"},"home":false,"score":null,"opponentScore":null,"won":null,"tv":["ESPN"]}}],
         "games":[{"id":"MLB-6","league":"MLB","league_name":"MLB","name":"New York Yankees at Boston Red Sox","start":1765996400000,"live":true,"status":"Bot 7th","tv":["YES"],
                   "teams":[{"name":"Yankees","location":"New York","short":"Yankees","abbr":"NYY","logo":null,"score":"3","color":"041e42","record":"10-5","rank":null},
                            {"name":"Red Sox","location":"Boston","short":"Red Sox","abbr":"BOS","logo":null,"score":"2","color":null,"record":null,"rank":4}],
                   "venue":"Test Arena","note":null,
                   "leaders":[{"team":"NYY","stat":"PTS","name":"A. Judge","value":"27","headshot":"https://x/h.png"}],
                   "situation":{"balls":2,"strikes":1,"outs":2,"bases":[true,false,true],"lastPlay":"Devers singled to right."},
                   "channels":[{"stream_id":104,"name":"ESPN","event":false},{"stream_id":"x","name":"bad","event":false}]}]}
    """.trimIndent()

    @Test fun parsesGamesAndTeams() {
        val s = Sports.parse(Json.parseToJsonElement(body))!!
        assertEquals(listOf("Formula 1"), s.failed)
        val g = s.games.single()
        assertTrue(g.live)
        assertEquals(1765996400000L, g.startMs)
        assertEquals(listOf("3", "2"), g.teams.map { it.score })
        assertEquals(4, g.home?.rank)
        assertEquals(listOf(true, false, true), g.situation?.bases)
        assertEquals(2, g.situation?.outs)
        assertEquals(listOf(GameChannel(104, "ESPN", false)), g.channels)
        assertEquals("A. Judge", g.leaders.single().name)
        val t = s.teams.single()
        assertEquals(true, t.last?.won)
        assertEquals("4", t.last?.score)
        assertEquals(false, t.next?.home)
        assertNull(t.next?.won)
        assertEquals(listOf("ESPN"), t.next?.tv)
    }

    @Test fun olderServerHasNoSports() {
        assertNull(Sports.parse(Json.parseToJsonElement("[]")))
    }

    @Test fun gameOfPicksTheLiveGame() {
        val s = Sports.parse(Json.parseToJsonElement(body))!!
        val card = s.teams.single().copy(league = "MLB", abbr = "BOS")
        assertEquals("MLB-6", s.gameOf(card)?.id)
    }
}
