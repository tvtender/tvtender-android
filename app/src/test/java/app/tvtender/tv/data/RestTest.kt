package app.tvtender.tv.data

import app.tvtender.tv.data.Rest.Step
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class RestTest {
    private val min = 60_000L
    private val hour = 60 * min
    @After fun off() { Rest.sleepAt = null }

    @Test fun nothingHappensUnlessChosen() =
        assertEquals(Step.Carry, Rest.step(now = 90 * hour, lastKey = 0, sleepAt = null, askMs = 0, watching = true))

    @Test fun asksAfterTheChosenHoursThenStops() {
        fun at(t: Long, watching: Boolean = true) = Rest.step(t, lastKey = hour, sleepAt = null, askMs = 2 * hour, watching = watching)
        assertEquals(Step.Carry, at(3 * hour - 1))
        assertEquals(Step.Ask(false, 120), at(3 * hour))
        assertEquals(Step.Ask(false, 1), at(3 * hour + 2 * min - 1))
        assertEquals(Step.Stop(false), at(3 * hour + 2 * min))
        assertEquals(Step.Carry, at(9 * hour, watching = false)) // a paused movie, or the settings
    }

    @Test fun sleepTimerWarnsAMinuteAheadAndStopsEvenWhenPaused() {
        fun at(t: Long, watching: Boolean = true) = Rest.step(t, lastKey = 0, sleepAt = 30 * min, askMs = 0, watching = watching)
        assertEquals(Step.Carry, at(29 * min - 1))
        assertEquals(Step.Ask(true, 60), at(29 * min))
        assertEquals(Step.Carry, at(29 * min, watching = false))
        assertEquals(Step.Stop(true), at(30 * min, watching = false))
    }

    @Test fun labels() {
        assertEquals("Off", Rest.sleepLabel(0))
        Rest.sleepIn(90, now = 0)
        assertEquals("1 h 30 min left", Rest.sleepLabel(0))
        assertEquals("1 h left", Rest.sleepLabel(30 * min))
        assertEquals("1 min left", Rest.sleepLabel(90 * min - 1))
        Rest.sleepIn(0, now = 0)
        assertEquals("Off", Rest.sleepLabel(0))
        assertEquals(listOf("Off", "15 minutes", "1 hour", "90 minutes", "2 hours"), listOf(0, 15, 60, 90, 120).map(Rest::lengthLabel))
    }
}
