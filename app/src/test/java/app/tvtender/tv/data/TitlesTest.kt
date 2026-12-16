package app.tvtender.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TitlesTest {
    private fun t(raw: String, name: String, year: String? = null) = assertEquals(raw, name to year, Titles.clean(raw))

    @Test fun languagePrefixes() {
        t("EN - Holy Father - 2027", "Holy Father", "2027")
        t("EN - Zero A.D.: The Birth of Christ - 2026 [HDTS]", "Zero A.D.: The Birth of Christ", "2026")
        t("|UK| The Crown (2016) [MULTI-SUB]", "The Crown", "2016")
        t("[FR] Amélie (2001)", "Amélie", "2001")
        t("US: Breaking Bad", "Breaking Bad")
        t("EN| Dune Part Two 4K", "Dune Part Two")
        t("EN - Tyson Fury vs. Anthony Joshua - 2026", "Tyson Fury vs. Anthony Joshua", "2026")
    }

    @Test fun leavesRealNamesAlone() {
        t("Up", "Up")
        t("UP - A Pixar Film", "UP - A Pixar Film") // not a language code
        t("1917", "1917")
        t("2012", "2012")
        t("Blade Runner 2049", "Blade Runner 2049") // part of the name, not a year tag
        t("Spinned", "Spinned")
        t("M*A*S*H", "M*A*S*H")
    }

    @Test fun categories() {
        assertEquals("LATEST MOVIES", Titles.category("VOD | EN - LATEST MOVIES"))
        assertEquals("NETFLIX MOVIES", Titles.category("VOD | EN - NETFLIX MOVIES"))
        assertEquals("STAND UP COMEDY", Titles.category("VOD | STAND UP COMEDY"))
        assertEquals("SERIES DRAMA", Titles.category("US| SERIES DRAMA"))
        assertEquals("Apple TV+", Titles.category("VOD | EN - Apple TV+"))
        assertEquals("Continue watching", Titles.category("Continue watching"))
    }
}
