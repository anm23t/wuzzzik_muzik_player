package org.muzzzlo.player.core.tags

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The short text of a failed check after writing tags. */
class TagDifferenceTest {
    @Test
    fun `only the keys that differ are named`() =
        assertEquals(
            "DATE [\"2019\"] ≠ [\"2019-05-01\"]",
            TagDifference.describe(
                mapOf("TITLE" to listOf("A"), "DATE" to listOf("2019")),
                mapOf("TITLE" to listOf("A"), "DATE" to listOf("2019-05-01")),
            ),
        )

    @Test
    fun `a missing key and an extra key are shown as a dash`() =
        assertEquals(
            "COMMENT — ≠ [\"x\"]; MOOD [\"y\"] ≠ —",
            TagDifference.describe(mapOf("MOOD" to listOf("y")), mapOf("COMMENT" to listOf("x"))),
        )

    @Test
    fun `long values are cut with their length and line breaks are written out`() {
        val lyrics = "[00:01.00] line\n".repeat(30)
        val text = TagDifference.describe(mapOf("LYRICS" to listOf(lyrics + "x")), mapOf("LYRICS" to listOf(lyrics)))
        assertEquals(
            "LYRICS [\"[00:01.00] line\\n[00:01.00] line\\n[00:01…\" (481)] ≠ " +
                "[\"[00:01.00] line\\n[00:01.00] line\\n[00:01…\" (480)]",
            text,
        )
    }

    @Test
    fun `at most three keys, the rest counted`() {
        val expected = (1..5).associate { "K$it" to listOf("v") }
        assertEquals(
            "K1 — ≠ [\"v\"]; K2 — ≠ [\"v\"]; K3 — ≠ [\"v\"]; +2",
            TagDifference.describe(emptyMap(), expected),
        )
    }
}
