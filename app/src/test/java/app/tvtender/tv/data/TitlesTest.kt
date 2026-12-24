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

    @Test fun servicesAndCountries() {
        fun p(raw: String, name: String, year: String?, note: String?) =
            assertEquals(raw, Triple(name, year, note), Titles.parts(raw).let { Triple(it.name, it.year, it.note) })
        p("4K-TOP - How to Rob a Bank  (2026)", "How to Rob a Bank", "2026", "4K")
        p("NF - The Chosen (2019) (US)", "The Chosen", "2019", "US")
        p("4K-NF - Dark (2017) (DE)", "Dark", "2017", "Germany  ·  4K")
        p("NF-DO - Our Planet (GB)", "Our Planet", null, "UK")
        p("4K-D+ - Andor (2022)", "Andor", "2022", "4K")
        p("D+ - Locker Diaries: Coven Academy (2026) (US)", "Locker Diaries: Coven Academy", "2026", "US")
        p("PCOK - The Office (US)", "The Office", null, "US")
        p("Nf - Sin (Synden) (2025) (SE)", "Sin (Synden)", "2025", "Sweden")
        p("NF - 1899 (2022) (DE)", "1899", "2022", "Germany")
        p("NF - It: Welcome to Derry (2025) (US)", "It: Welcome to Derry", "2025", "US")
        p("TOP - Clayface", "Clayface", null, null) // saved by an earlier version
    }

    @Test fun namesThatLookLikeTags() {
        t("It: Welcome to Derry", "It: Welcome to Derry")
        t("Ex-Husbands (2023)", "Ex-Husbands", "2023")
        t("IT (2017)", "IT", "2017")
        t("Us (2019)", "Us", "2019")
        t("Max - A Dog's Story", "Max - A Dog's Story")
        t("MAX: Fury", "MAX: Fury")
        t("Top Gun: Maverick (2022)", "Top Gun: Maverick", "2022")
        t("Rocky (II)", "Rocky (II)")
        t("(US)", "(US)")
        t("9-1-1", "9-1-1")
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
