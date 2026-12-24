package app.tvtender.tv.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class GuideTextTest {
    @Test fun `long times are in hours`() {
        assertEquals("1 min", minutes(5_000))
        assertEquals("59 min", minutes(59 * 60_000L))
        assertEquals("2 h", minutes(120 * 60_000L))
        assertEquals("8 h 53 min", minutes(533 * 60_000L))
    }

    @Test fun `letters for a missing logo skip the country`() {
        assertEquals("HBO", logoLetters("US: HBO ZONE HD"))
        assertEquals("A&E", logoLetters("US: A&E HD"))
        assertEquals("NBA", logoLetters("NBA:"))
        assertEquals("BBC", logoLetters("BBC One"))
        assertEquals("", logoLetters(""))
    }
}
