package app.tvtender.tv.data

/**
 * Tidier names for films, series and their categories. Providers write "EN - Holy Father - 2027",
 * "|UK| The Crown (2016) [MULTI-SUB]" or "VOD | EN - LATEST MOVIES"; the TV shows "Holy Father" (with 2027 in
 * the details line), "The Crown" and "LATEST MOVIES". Streaming services go too: "4K-NF - Dark (2017) (DE)" is
 * "Dark", with 2017, Germany and 4K in the details line, so a remake or a 4K copy can still be told apart.
 */
object Titles {
    /** Language and country codes providers put in front of names. A short list on purpose: "UP - …" is a film. */
    private const val CODES = "EN|ENG|US|USA|UK|GB|CA|AU|IE|NZ|FR|DE|GER|ES|ESP|IT|NL|BE|PT|BR|PL|TR|RU|AR|ARA|IN|HI|SE|SW|NO|DK|FI|GR|RO|HU|CZ|AL|EX|LAT|LATAM|MULTI|4K"

    // "EN - ", "EN | ", "EN: ", "EN| " — the code then a separator. Capitals only, and a dash needs a space after
    // it: "It: Welcome to Derry" and "Ex-Husbands" are names.
    private val CODE_SEP = Regex("""^(?:$CODES)\s*(?:[|:]\s*|[-–]\s+)""")
    // "NF - ", "D+ - ", "NF-DO - ", "4K-AMZ - ": the service it came from. Capitals only, and only before a spaced
    // dash or a bar, so "Max: A Dog's Story" stays.
    private const val SERVICES = "NF|Nf|D\\+|A\\+|P\\+|AMZ|AMZN|PCOK|MAX|HMAX|HBO|HULU|TOP"
    private val SERVICE = Regex("""^(?:4K-[A-Z0-9+]{1,6}|(?:$SERVICES))(?:-[A-Z0-9+]{1,6})?(?:\s+[-–]\s+|\s*\|\s*)""")
    // "|EN| ", "[EN] ", "(EN) " — the code in brackets or bars.
    private val CODE_BRACKETED = Regex("""^[|\[(]\s*(?:$CODES)\s*[|\])]\s*[-:]?\s*""", RegexOption.IGNORE_CASE)
    // Category names: "VOD | …", "SERIES - …", "MOVIES: …".
    private val KIND = Regex("""^(?:VOD|SERIES|MOVIES?|FILMS?)\s*[-|:–]\s*""", RegexOption.IGNORE_CASE)
    // Trailing "[HDTS]", "[MULTI-SUB]", "(4K)".
    private val TAG = Regex("""\s*\[[^\[\]]*]\s*$""")
    private val QUALITY = Regex("""\s*[(]?\b(?:4K|UHD|FHD|HD|SD|HEVC|H\.?265|HDR|1080p|720p)\b[)]?\s*$""", RegexOption.IGNORE_CASE)
    // " - 2027", " – 2027" or " (2027)" at the end; the year is kept for the details line. A bare " 2049" stays:
    // it's part of "Blade Runner 2049".
    private val YEAR = Regex("""\s*(?:[-–]\s*((?:19|20)\d{2})|\(((?:19|20)\d{2})\))\s*$""")

    // "(US)" at the end: where it was made. Capitals and known codes only, so "(Synden)" and "(II)" stay.
    private const val COUNTRIES = "US|USA|GB|UK|CA|AU|NZ|IE|FR|DE|ES|IT|PT|NL|BE|LU|AT|CH|SE|NO|DK|FI|IS|PL|CZ|SK|HU|RO|BG|GR|" +
        "HR|RS|SI|UA|RU|TR|IL|EG|SA|AE|KW|JO|LB|QA|MA|TN|DZ|IN|PK|BD|LK|CN|HK|TW|JP|KR|TH|MY|SG|ID|PH|VN|ZA|NG|KE|GH|SN|" +
        "MX|BR|AR|ARG|CO|CL|PE|UY|VE|CU|PR"
    private val COUNTRY = Regex("""\s*\(($COUNTRIES)\)\s*$""")
    private val UHD = Regex("""\b(?:4K|UHD)\b""")

    /** "DE" → "Germany"; the two everyone knows stay short. */
    private fun countryName(code: String): String = when (code) {
        "US", "USA" -> "US"
        "GB", "UK" -> "UK"
        "ARG" -> "Argentina"
        else -> java.util.Locale("", code).getDisplayCountry(java.util.Locale.US).ifBlank { code }
    }

    /** A name taken apart: what to show, and what its extras said. */
    data class Parts(val name: String, val year: String? = null, val country: String? = null, val uhd: Boolean = false) {
        /** For the details line: "Germany  ·  4K", or null. */
        val note: String? get() = listOfNotNull(country?.let(::countryName), "4K".takeIf { uhd }).joinToString("  ·  ").ifEmpty { null }
    }

    /** A film or series name without the provider's prefixes and tags, and the year it ended with, if any. */
    fun clean(raw: String): Pair<String, String?> = parts(raw).let { it.name to it.year }

    fun parts(raw: String): Parts {
        var s = raw.trim()
        var year: String? = null
        var country: String? = null
        var last: String
        do {
            last = s
            s = s.replace(SERVICE, "").replace(CODE_BRACKETED, "").replace(CODE_SEP, "")
            COUNTRY.find(s)?.let { m ->
                val rest = s.substring(0, m.range.first)
                if (rest.isNotBlank()) { if (country == null) country = m.groupValues[1]; s = rest }
            }
            s = s.replace(TAG, "").replace(QUALITY, "")
            YEAR.find(s)?.let { m ->
                val rest = s.substring(0, m.range.first).trimEnd(' ', '-', '–', ':')
                // Not when the year is the whole name ("1917", "2012").
                if (rest.isNotBlank()) { if (year == null) year = m.groupValues[1].ifEmpty { m.groupValues[2] }; s = rest }
            }
            s = s.trim()
        } while (s != last && s.isNotEmpty())
        return if (s.isBlank()) Parts(raw.trim()) else Parts(s, year, country, uhd = UHD.containsMatchIn(raw) && !UHD.containsMatchIn(s))
    }

    /** A category name without "VOD |" and the language code: "VOD | EN - LATEST MOVIES" → "LATEST MOVIES". */
    fun category(raw: String): String {
        var s = raw.trim()
        var last: String
        do {
            last = s
            s = s.replace(KIND, "").replace(CODE_BRACKETED, "").replace(CODE_SEP, "").trim()
        } while (s != last && s.isNotEmpty())
        return s.ifBlank { raw.trim() }
    }
}
