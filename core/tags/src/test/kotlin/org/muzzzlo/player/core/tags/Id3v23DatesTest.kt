package org.muzzzlo.player.core.tags

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** The dates ID3v2.3 keeps (the owner's file with `2023/11/10` could not be saved, 2026-12-14). */
class Id3v23DatesTest {
    @ParameterizedTest(name = "DATE \"{0}\" -> \"{1}\"")
    @CsvSource(
        "2023-11-10, 2023-11-10",
        "2023/11/10, 2023-11-10",
        "2023.1.5, 2023-01-05",
        "' 2023/11/10 ', 2023-11-10",
        "10.11.2023, 2023-11-10",
        "11/25/2023, 2023-11-25",
        "2023-11-10T12:30:45, 2023-11-10T12:30",
        "2023-11, 2023",
        "2023, 2023",
        "2023/13/40, 2023",
        "Released 1999, 1999",
        "abcdef, abcd",
        "abc, ",
        "'', ",
    )
    fun `a date becomes the form ID3v2_3 keeps`(
        value: String,
        expected: String?,
    ) = assertEquals(expected, Id3v23Dates.date(value))

    @ParameterizedTest(name = "ORIGINALDATE \"{0}\" -> \"{1}\"")
    @CsvSource(
        "2020/01/02, 2020",
        "2020-01-02, 2020",
        "1999, 1999",
        "xy, ",
    )
    fun `an original date keeps its year`(
        value: String,
        expected: String?,
    ) = assertEquals(expected, Id3v23Dates.originalDate(value))
}
