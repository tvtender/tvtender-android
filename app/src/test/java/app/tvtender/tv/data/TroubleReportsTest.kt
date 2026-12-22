package app.tvtender.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TroubleReportsTest {
    private var now = 1_000_000L
    private val sent = mutableListOf<String>()
    private val r = TroubleReports({ now }) { id, event, reason, since -> sent += listOfNotNull(id, event, reason, since.takeIf { it > 0 }).joinToString(" ") }

    /** [secs] seconds of the same state, one update a second. */
    private fun run(secs: Int, id: Int = 7, reason: String? = null, failures: Int = 0, playing: Boolean = false) =
        repeat(secs) { r.update(id, reason, failures, playing); now += 1_000 }

    @Test fun aHiccupFixedByTheFirstRetryIsNotReported() {
        run(60, playing = true); run(3, reason = "stopped", failures = 1); run(60, playing = true)
        assertEquals(emptyList<String>(), sent)
    }

    @Test fun reportedFromTheSecondFailureThenEveryTwoMinutesThenOk() {
        run(6, reason = "refused", failures = 1); run(230, reason = "refused", failures = 2)
        assertEquals(listOf("7 trouble refused 6", "7 trouble refused 126"), sent)
        run(4, playing = true)
        assertEquals(2, sent.size) // not steady yet
        run(4, playing = true); run(600, playing = true)
        assertEquals(listOf("7 ok"), sent.drop(2))
    }

    @Test fun aStreamThatKeepsDyingIsNotOk() {
        run(5, reason = "no_answer", failures = 2)
        repeat(3) { run(3, playing = true); run(4, reason = "stopped", failures = 3) }
        assertEquals(listOf("7 trouble no_answer"), sent)
    }

    @Test fun leavingABrokenChannelAndPlayingAnotherSaysBoth() {
        run(5, reason = "refused", failures = 2); run(3, id = 8); run(8, id = 8, playing = true)
        assertEquals(listOf("7 trouble refused", "7 left", "8 ok"), sent)
    }

    @Test fun leavingAChannelThatWasFineSaysNothing() {
        run(20, playing = true); r.leave(); run(20, id = 8, playing = true)
        assertEquals(emptyList<String>(), sent)
    }

    @Test fun closingThePlayerInTroubleThenComingBack() {
        run(5, reason = "cant_play", failures = 2); r.leave(); r.leave(); run(8, id = 9, playing = true)
        assertEquals(listOf("7 trouble cant_play", "7 left", "9 ok"), sent)
    }
}
