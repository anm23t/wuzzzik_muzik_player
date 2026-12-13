package org.muzzzlo.player.core.tags

/**
 * Dates in the form ID3v2.3 keeps. ID3v2.3 has no full date frame: TagLib saves `DATE` as `TYER` (the first four
 * characters) plus `TDAT` (day and month) only when the date is ISO `YYYY-MM-DD`, and `ORIGINALDATE` as `TORY` (the
 * first four characters). A date such as `2023/11/10` therefore came back as `2023`, the check after the write saw
 * another value than expected and refused to save (found on the owner's phone, 2026-12-14).
 *
 * The editor brings both keys into the form that survives the save, so nothing is lost silently and the check
 * compares like with like: a full date in another common spelling becomes ISO, anything else keeps what TagLib would
 * keep.
 */
internal object Id3v23Dates {
    private val isoWithTime = Regex("""^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2})""")
    private val yearFirst = Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})$""")
    private val yearLast = Regex("""^(\d{1,2})[-/.](\d{1,2})[-/.](\d{4})$""")
    private val leadingYear = Regex("""^\d{4}""")
    private val anyYear = Regex("""(?<!\d)(\d{4})(?!\d)""")

    private const val YEAR_CHARS = 4
    private const val MONTHS = 12
    private const val DAYS = 31

    /**
     * The `DATE` value to write: ISO with a time cut to minutes (TagLib keeps no seconds), a full date with `/` or `.`
     * as ISO (day first when the year comes last, as written in Russia, unless only month first is possible), else
     * the year. Null when nothing of the value can be kept.
     */
    fun date(value: String): String? {
        val text = value.trim()
        return isoWithTime.find(text)?.groupValues?.get(1)
            ?: yearFirst.matchEntire(text)?.destructured?.let { (year, month, day) ->
                iso(year, month.toInt(), day.toInt())
            }
            ?: yearLast.matchEntire(text)?.destructured?.let { (first, second, year) ->
                iso(year, month = second.toInt(), day = first.toInt())
                    ?: iso(year, month = first.toInt(), day = second.toInt())
            }
            ?: year(text)
    }

    /** The `ORIGINALDATE` value to write: `TORY` holds a year only. */
    fun originalDate(value: String): String? = year(value.trim())

    /** The year of [text]; else its first four characters, which is what TagLib writes; null when shorter. */
    private fun year(text: String): String? =
        leadingYear.find(text)?.value
            ?: anyYear.find(text)?.groupValues?.get(1)
            ?: text.takeIf { it.length >= YEAR_CHARS }?.take(YEAR_CHARS)

    private fun iso(
        year: String,
        month: Int,
        day: Int,
    ): String? = if (month in 1..MONTHS && day in 1..DAYS) "$year-${pad(month)}-${pad(day)}" else null

    private fun pad(number: Int): String = number.toString().padStart(2, '0')
}
