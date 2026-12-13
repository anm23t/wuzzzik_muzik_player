package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.Flow
import kotlin.random.Random

/**
 * What [NonStop.pick] chooses from.
 *
 * @property queue the queue in play order; its last tracks are the seed and none of its tracks is picked again.
 * @property facts every present track of the library with its marks and listens.
 * @property listens counted listens, for the artists listened to together with the seed.
 * @property banned tracks the user said not to suggest (task 2.9.6).
 */
data class NonStopInput(
    val queue: List<Track>,
    val facts: List<TrackFacts>,
    val listens: List<MixListen>,
    val nowMs: Long,
    val banned: Set<Long> = emptySet(),
)

/**
 * Non-stop (task 2.9.5): when the queue is about to end and repeat is off, the player adds tracks that go on in the
 * spirit of what played, so the music does not stop where choosing an album is not possible.
 *
 * - Seed: the artists and genres of the last [SEED_TRACKS] tracks of the queue.
 * - Artists listened together: two counted listens no more than [TOGETHER_GAP_MS] apart pair their artists; the
 *   artists paired with the seed artists are its neighbours.
 * - A track scores [SEED_ARTIST_SCORE] for a seed artist, [NEIGHBOUR_SCORE] for a neighbour, [GENRE_SCORE] for a
 *   shared genre, [FAVORITE_SCORE] as a favorite, and up to [RATING_SCORE] for a rating from [MIN_RATING_TENTHS].
 * - Never picked: tracks of the queue, banned tracks, tracks played in the last [RECENT_DAYS] days, rated tracks under
 *   [MIN_RATING_TENTHS]. Tracks without a rating can be picked.
 * - The best scores win with a little chance mixed in, at most [PER_ARTIST] tracks of one artist; when too few
 *   tracks score, random tracks of the rest fill the [BATCH].
 */
object NonStop {
    /** The tracks left in the queue, the current one included, when non-stop adds more. */
    const val TRIGGER_LEFT = 2
    const val BATCH = 10
    const val SEED_TRACKS = 5
    const val RECENT_DAYS = 3
    const val MIN_RATING_TENTHS = 70
    const val PER_ARTIST = 3
    const val TOGETHER_GAP_MS = 30 * 60_000L

    const val SEED_ARTIST_SCORE = 4.0
    const val NEIGHBOUR_SCORE = 2.0
    const val GENRE_SCORE = 1.0
    const val FAVORITE_SCORE = 1.0
    const val RATING_SCORE = 2.0

    /** The random share added to a score: enough to vary the order of close scores, not to beat a seed artist. */
    private const val CHANCE = 1.5
    private const val DAY_MS = 86_400_000L
    private const val MAX_RATING_TENTHS = 100

    /**
     * True when non-stop should add tracks: it is [enabled], repeat is off and at most [TRIGGER_LEFT] tracks are
     * left from [currentIndex] on.
     */
    fun needsMore(
        enabled: Boolean,
        repeatMode: RepeatMode,
        queueSize: Int,
        currentIndex: Int,
    ): Boolean =
        enabled && repeatMode == RepeatMode.OFF && currentIndex in 0 until queueSize &&
            queueSize - currentIndex <= TRIGGER_LEFT

    /** Up to [size] track ids to add, in the order to play them. */
    fun pick(
        input: NonStopInput,
        size: Int = BATCH,
        random: Random = Random.Default,
    ): List<Long> {
        val eligible = input.facts.filter { isEligible(it, input) }
        val seed = input.queue.takeLast(SEED_TRACKS)
        val seedArtists = seed.flatMapTo(HashSet()) { track -> track.artists.map(NameNormalizer::key) }
        val factsById = input.facts.associateBy { it.track.id }
        val seedGenres = seed.flatMapTo(HashSet()) { track -> factsById[track.id]?.genres.orEmpty().map(::genreKey) }
        val neighbours = neighbours(input.listens, seedArtists)

        val scored =
            eligible
                .map { it to score(it, seedArtists, neighbours, seedGenres) }
                .filter { (_, score) -> score > 0.0 }
                // The chance is drawn once per track: drawn inside the comparison it broke the sort of long lists.
                .map { (facts, score) -> facts to score + random.nextDouble() * CHANCE }
                .sortedByDescending { (_, score) -> score }
        val picked = mutableListOf<TrackFacts>()
        val perArtist = HashMap<String, Int>()

        fun take(candidates: List<TrackFacts>) {
            for (facts in candidates) {
                if (picked.size == size) return
                val lead = leadArtist(facts)
                if ((perArtist[lead] ?: 0) >= PER_ARTIST || facts in picked) continue
                perArtist[lead] = (perArtist[lead] ?: 0) + 1
                picked += facts
            }
        }
        take(scored.map { it.first })
        // Too few tracks score: random tracks of other artists, then of any artist.
        take(eligible.shuffled(random))
        if (picked.size < size) {
            picked += eligible.filter { it !in picked }.shuffled(random).take(size - picked.size)
        }
        return picked.map { it.track.id }
    }

    private fun leadArtist(facts: TrackFacts): String =
        facts.track.artists.firstOrNull()?.let(NameNormalizer::key).orEmpty()

    private fun isEligible(
        facts: TrackFacts,
        input: NonStopInput,
    ): Boolean {
        val id = facts.track.id
        val rating = facts.track.ratingTenths
        val lastPlayed = facts.lastPlayedAtMs
        return input.queue.none { it.id == id } &&
            id !in input.banned &&
            (rating == null || rating >= MIN_RATING_TENTHS) &&
            (lastPlayed == null || input.nowMs - lastPlayed >= RECENT_DAYS * DAY_MS)
    }

    private fun score(
        facts: TrackFacts,
        seedArtists: Set<String>,
        neighbours: Set<String>,
        seedGenres: Set<String>,
    ): Double {
        val artists = facts.track.artists.map(NameNormalizer::key)
        var score = 0.0
        if (artists.any { it in seedArtists }) {
            score += SEED_ARTIST_SCORE
        } else if (artists.any { it in neighbours }) {
            score += NEIGHBOUR_SCORE
        }
        if (facts.genres.any { genreKey(it) in seedGenres }) score += GENRE_SCORE
        if (score == 0.0) return 0.0
        if (facts.isFavorite) score += FAVORITE_SCORE
        val rating = facts.track.ratingTenths
        if (rating != null && rating >= MIN_RATING_TENTHS) {
            score += RATING_SCORE * (rating - MIN_RATING_TENTHS + 1) / (MAX_RATING_TENTHS - MIN_RATING_TENTHS + 1)
        }
        return score
    }

    /** The artists listened to within [TOGETHER_GAP_MS] of a listen of a seed artist, the seed artists left out. */
    internal fun neighbours(
        listens: List<MixListen>,
        seedArtists: Set<String>,
    ): Set<String> {
        val ordered = listens.sortedBy { it.startedAtMs }
        val found = HashSet<String>()
        ordered.zipWithNext { a, b ->
            if (b.startedAtMs - a.startedAtMs > TOGETHER_GAP_MS) return@zipWithNext
            val first = a.artists.map(NameNormalizer::key)
            val second = b.artists.map(NameNormalizer::key)
            if (first.any { it in seedArtists }) found += second
            if (second.any { it in seedArtists }) found += first
        }
        return found - seedArtists
    }

    private fun genreKey(genre: String): String = genre.trim().lowercase()
}

/**
 * The tracks the user said not to suggest in non-stop (task 2.9.6): the cross on a track non-stop added. They stay
 * out until the user takes them back in the settings. Kept in the database and the backup. Implemented in
 * `core:library`.
 */
interface NonStopBans {
    /** The banned tracks, the latest first. */
    fun observeBannedIds(): Flow<List<Long>>

    suspend fun ban(trackId: Long)

    suspend fun unban(trackId: Long)
}

/** Picks the tracks non-stop adds (task 2.9.5). Implemented in `core:library`. */
interface NonStopSource {
    /** Up to [NonStop.BATCH] tracks that go on after [queue]; empty when the library has nothing left to add. */
    suspend fun pick(queue: List<Track>): List<Track>
}
