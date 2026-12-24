package app.tvtender.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CandidatesTest {
    @Test fun internetNameIsOnlyTriedOverHttps() =
        assertEquals(listOf("https://tv.example.com"), TvTenderServer.candidates(" tv.example.com/ "))

    @Test fun homeAddressesTryHttpFirst() {
        for (a in listOf("192.168.1.10:3100", "mediabox", "mediabox:3100", "nas.local", "TV.lan:3100", "localhost:3100"))
            assertEquals(listOf("http://$a", "https://$a"), TvTenderServer.candidates(a))
    }

    @Test fun nameWithAPortFallsBackToHttp() =
        assertEquals(listOf("https://example.com:3100", "http://example.com:3100"), TvTenderServer.candidates("example.com:3100"))

    @Test fun aTypedSchemeIsKept() {
        assertEquals(listOf("http://tv.example.com"), TvTenderServer.candidates("http://tv.example.com"))
        assertEquals(listOf("https://tv.example.com"), TvTenderServer.candidates("https://tv.example.com/"))
        assertEquals(emptyList<String>(), TvTenderServer.candidates("  "))
    }
}
