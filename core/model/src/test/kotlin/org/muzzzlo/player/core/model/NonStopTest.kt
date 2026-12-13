package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.random.Random

/** Rules of non-stop (task 2.9.5). */
class NonStopTest {
    private val now = 100L * DAY_MS

    private fun track(
        id: Long,
        artist: String,
        rating: Int? = null,
    ) = Track(id, "content://$id", "T$id", listOf(artist), null, null, 1_000, null, ratingTenths = rating)

    private fun facts(
        track: Track,
        genres: List<String> = emptyList(),
        favorite: Boolean = false,
        lastPlayedDaysAgo: Int? = null,
    ) = TrackFacts(
        track,
        track.title.lowercase(),
        isFavorite = favorite,
        lastPlayedAtMs = lastPlayedDaysAgo?.let { now - it * DAY_MS },
        genres = genres,
    )

    private fun pick(
        queue: List<Track>,
        facts: List<TrackFacts>,
        listens: List<MixListen> = emptyList(),
        banned: Set<Long> = emptySet(),
        size: Int = NonStop.BATCH,
    ) = NonStop.pick(NonStopInput(queue, facts, listens, now, banned), size, Random(7))

    @ParameterizedTest(name = "enabled={0} repeat={1} size={2} index={3} -> {4}")
    @CsvSource(
        "true, OFF, 10, 8, true",
        "true, OFF, 10, 9, true",
        "true, OFF, 10, 7, false",
        "false, OFF, 10, 9, false",
        "true, ALL, 10, 9, false",
        "true, ONE, 10, 9, false",
        "true, OFF, 0, -1, false",
        "true, OFF, 1, 0, true",
    )
    fun `non-stop adds only near the end of a queue without repeat`(
        enabled: Boolean,
        repeat: RepeatMode,
        size: Int,
        index: Int,
        expected: Boolean,
    ) = assertEquals(expected, NonStop.needsMore(enabled, repeat, size, index))

    @Test
    fun `tracks of the seed artists come first, then the genre, and the queue is never repeated`() {
        val seed = track(1, "Alpha")
        val library =
            listOf(
                facts(seed, listOf("Rock")),
                facts(track(2, "Alpha")),
                facts(track(3, "Gamma"), listOf("rock")),
                facts(track(4, "Delta")),
            )
        assertEquals(listOf(2L, 3L), pick(listOf(seed), library, size = 2))
    }

    @Test
    fun `artists listened together with the seed are neighbours`() {
        val seed = track(1, "Alpha")
        val listens =
            listOf(
                MixListen(10, listOf("Alpha"), startedAtMs = 0, epochDay = 0),
                MixListen(11, listOf("Beta"), startedAtMs = 60_000, epochDay = 0),
                // Two hours later: not together.
                MixListen(12, listOf("Omega"), startedAtMs = 2 * 3_600_000L, epochDay = 0),
            )
        assertEquals(setOf("beta"), NonStop.neighbours(listens, setOf("alpha")))
        val library = listOf(facts(seed), facts(track(2, "Beta")), facts(track(3, "Omega")))
        assertEquals(listOf(2L), pick(listOf(seed), library, listens, size = 1))
    }

    @Test
    fun `recent, low rated and banned tracks are left out, unrated tracks stay`() {
        val seed = track(1, "Alpha")
        val library =
            listOf(
                facts(track(2, "Alpha"), lastPlayedDaysAgo = 1),
                facts(track(3, "Alpha", rating = 69)),
                facts(track(4, "Alpha"), lastPlayedDaysAgo = 3),
                facts(track(5, "Alpha", rating = 70)),
                facts(track(6, "Alpha")),
                facts(track(7, "Alpha", rating = 95)),
            )
        val picked = pick(listOf(seed), library, banned = setOf(6))
        assertEquals(setOf(4L, 5L, 7L), picked.toSet())
    }

    @Test
    fun `a favorite with a high rating wins over a plain track of the same artist`() {
        val seed = track(1, "Alpha")
        val library =
            listOf(facts(track(2, "Alpha")), facts(track(3, "Alpha", rating = 100), favorite = true))
        assertEquals(listOf(3L), pick(listOf(seed), library, size = 1))
    }

    @Test
    fun `one artist gives at most three tracks and random tracks fill the rest`() {
        val seed = track(1, "Alpha")
        val library = (2L..8L).map { facts(track(it, "Alpha")) } + (20L..30L).map { facts(track(it, "Other $it")) }
        val picked = pick(listOf(seed), library)
        assertEquals(NonStop.BATCH, picked.size)
        assertEquals(NonStop.PER_ARTIST, picked.count { it in 2L..8L })
        assertEquals(picked.size, picked.toSet().size)
    }

    @Test
    fun `nothing left to add gives an empty list`() {
        val seed = track(1, "Alpha")
        assertTrue(pick(listOf(seed), listOf(facts(seed))).isEmpty())
        assertFalse(pick(listOf(seed), listOf(facts(track(2, "Zed")))).isEmpty())
    }

    @Test
    fun `many scored tracks are ordered without breaking the sort`() {
        // A daily mix as the queue: five seed artists sharing a genre with much of the library. The chance in the
        // order once made the sort compare inconsistently, it threw and non-stop added nothing.
        val queue = (1L..5L).map { track(it, "Seed$it") }
        val library =
            queue.map { facts(it, listOf("Rock")) } +
                (100L until 1_100L).map { id ->
                    facts(track(id, "Artist${id % 300}", rating = 70 + (id % 31).toInt()), listOf("rock"))
                }
        repeat(50) { seed ->
            val picked = NonStop.pick(NonStopInput(queue, library, emptyList(), now), random = Random(seed))
            assertEquals(NonStop.BATCH, picked.size)
        }
    }

    private companion object {
        const val DAY_MS = 86_400_000L
    }
}
