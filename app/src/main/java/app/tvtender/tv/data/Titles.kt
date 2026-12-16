package app.tvtender.tv.data

/**
 * Tidier names for films, series and their categories. Providers write "EN - Holy Father - 2027",
 * "|UK| The Crown (2016) [MULTI-SUB]" or "VOD | EN - LATEST MOVIES"; the TV shows "Holy Father" (with 2027 in
 * the details line), "The Crown" and "LATEST MOVIES".
 */
object Titles {
    /** Language and country codes providers put in front of names. A short list on purpose: "UP - …" is a film. */
    private const val CODES = "EN|ENG|US|USA|UK|GB|CA|AU|IE|NZ|FR|DE|GER|ES|ESP|IT|NL|BE|PT|BR|PL|TR|RU|AR|ARA|IN|HI|SE|SW|NO|DK|FI|GR|RO|HU|CZ|AL|EX|LAT|LATAM|MULTI|4K"

    // "EN - ", "EN | ", "EN: ", "EN| " — the code then a separator.
    private val CODE_SEP = Regex("""^(?:$CODES)\s*[-|:–]\s*""", RegexOption.IGNORE_CASE)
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

    /** A film or series name without the provider's prefixes and tags, and the year it ended with, if any. */
    fun clean(raw: String): Pair<String, String?> {
        var s = raw.trim()
        var year: String? = null
        var last: String
        do {
            last = s
            s = s.replace(CODE_BRACKETED, "").replace(CODE_SEP, "")
            s = s.replace(TAG, "").replace(QUALITY, "")
            YEAR.find(s)?.let { m ->
                val rest = s.substring(0, m.range.first).trimEnd(' ', '-', '–', ':')
                // Not when the year is the whole name ("1917", "2012").
                if (rest.isNotBlank()) { if (year == null) year = m.groupValues[1].ifEmpty { m.groupValues[2] }; s = rest }
            }
            s = s.trim()
        } while (s != last && s.isNotEmpty())
        return if (s.isBlank()) raw.trim() to null else s to year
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
