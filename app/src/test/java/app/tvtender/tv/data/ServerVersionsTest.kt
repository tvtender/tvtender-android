package app.tvtender.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerVersionsTest {
    private fun app(version: String, min: String?) = ServerVersions("1.0.0", min).appTooOld(version)
    private fun server(version: String) = ServerVersions(version, null).serverTooOld()

    @Test fun appIsTooOldOnlyBelowTheServersMinimum() {
        assertEquals(listOf(true, true, false, false), listOf(app("0.2.9", "0.3.0"), app("0.3.0-rc.1", "0.3.0"), app("0.3.0", "0.3.0"), app("0.10.0", "0.3.0")))
        assertEquals(false, app("0.2.0", null)) // a server that doesn't say
        assertEquals(false, app("0.2.0", "soon")) // or says something unreadable
    }

    @Test fun serverIsTooOldBelowWhatThisAppUses() {
        assertEquals(listOf(true, false, false, false), listOf(server("0.9.2"), server("0.9.11"), server("1.0.0"), server("dev")))
    }
}
