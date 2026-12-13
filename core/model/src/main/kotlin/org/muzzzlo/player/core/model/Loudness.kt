package org.muzzzlo.player.core.model

import java.io.ByteArrayOutputStream
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Loudness by ITU-R BS.1770-4 / EBU R128 (`docs/decisions/020-measured-replaygain.md`): the constants and the gated
 * loudness of a histogram of block loudness values.
 */
object Loudness {
    /** The loudness a measured gain brings a track to (ReplayGain 2.0). */
    const val REFERENCE_LUFS = -18.0

    /** Length of a gating block. */
    const val BLOCK_MS = 400

    /** Step between blocks (75 % overlap). */
    const val STEP_MS = 100

    const val ABSOLUTE_GATE_LUFS = -70.0
    const val RELATIVE_GATE_LU = -10.0

    /** Lowest bin of the histogram; blocks under it never pass the absolute gate. */
    const val HISTOGRAM_MIN_LUFS = ABSOLUTE_GATE_LUFS

    /** Blocks above go into the last bin. */
    const val HISTOGRAM_MAX_LUFS = 5.0
    const val HISTOGRAM_STEP_LU = 0.1
    const val HISTOGRAM_BINS = 751

    /** A measured gain is clamped to this range. */
    const val MIN_GAIN_DB = -30.0
    const val MAX_GAIN_DB = 20.0

    /** Bump when the algorithm changes; measurements of an older version count as not measured. */
    const val ANALYZER_VERSION = 1

    /** The loudness of the mean energy 1, from BS.1770. */
    private const val OFFSET_LUFS = -0.691
    private const val DB_PER_DECADE = 10.0
    private const val BIN_CENTRE = 0.5

    /** Block loudness of a mean weighted square; minus infinity for silence. */
    fun lufsOf(energy: Double): Double = OFFSET_LUFS + DB_PER_DECADE * log10(energy)

    /** The bin of a block of [lufs] ([HISTOGRAM_MIN_LUFS] or louder). */
    fun binOf(lufs: Double): Int =
        floor((minOf(lufs, HISTOGRAM_MAX_LUFS) - HISTOGRAM_MIN_LUFS) / HISTOGRAM_STEP_LU)
            .toInt()
            .coerceIn(0, HISTOGRAM_BINS - 1)

    /** The gain that brings [lufs] to [REFERENCE_LUFS], clamped to [MIN_GAIN_DB]..[MAX_GAIN_DB]. */
    fun gainDb(lufs: Double): Float = (REFERENCE_LUFS - lufs).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB).toFloat()

    private fun centreLufs(bin: Int): Double = HISTOGRAM_MIN_LUFS + (bin + BIN_CENTRE) * HISTOGRAM_STEP_LU

    private val binEnergies = DoubleArray(HISTOGRAM_BINS) { 10.0.pow((centreLufs(it) - OFFSET_LUFS) / DB_PER_DECADE) }

    /** Gated integrated loudness of the blocks in [histogram]; null when none of them passes the gates. */
    fun integrated(histogram: LoudnessHistogram): Double? {
        val gate = meanLufs(histogram, from = 0)?.plus(RELATIVE_GATE_LU) ?: return null
        val first = (0 until HISTOGRAM_BINS).firstOrNull { centreLufs(it) >= gate } ?: return null
        return meanLufs(histogram, first)
    }

    /** Loudness of the mean energy of the blocks from the bin [from] up; null without blocks. */
    private fun meanLufs(
        histogram: LoudnessHistogram,
        from: Int,
    ): Double? {
        var count = 0L
        var energy = 0.0
        for (bin in from until HISTOGRAM_BINS) {
            val blocks = histogram.count(bin)
            count += blocks
            energy += blocks * binEnergies[bin]
        }
        return if (count == 0L) null else lufsOf(energy / count)
    }
}

/**
 * How many gating blocks of a track (or an album) have each loudness, in [Loudness.HISTOGRAM_BINS] bins. Histograms
 * of tracks add up to the histogram of their album.
 */
class LoudnessHistogram(
    counts: IntArray = IntArray(Loudness.HISTOGRAM_BINS),
) {
    private val counts = counts.copyOf()

    init {
        require(counts.size == Loudness.HISTOGRAM_BINS) { "A histogram has ${Loudness.HISTOGRAM_BINS} bins" }
    }

    /** Blocks in [bin]. */
    fun count(bin: Int): Int = counts[bin]

    operator fun plus(other: LoudnessHistogram): LoudnessHistogram =
        LoudnessHistogram(IntArray(counts.size) { counts[it] + other.counts[it] })

    /**
     * The version byte, then for every non-empty bin a pair of unsigned LEB128 varints: the distance from the
     * previous bin (the first one from −1) and the number of blocks.
     */
    fun encode(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(VERSION)
        var previous = -1
        counts.forEachIndexed { bin, blocks ->
            if (blocks != 0) {
                out.writeVarint(bin - previous)
                out.writeVarint(blocks)
                previous = bin
            }
        }
        return out.toByteArray()
    }

    override fun equals(other: Any?): Boolean = other is LoudnessHistogram && counts.contentEquals(other.counts)

    override fun hashCode(): Int = counts.contentHashCode()

    override fun toString(): String = "LoudnessHistogram(${counts.sumOf { it.toLong() }} blocks)"

    companion object {
        private const val VERSION = 1
        private const val DATA_BITS = 7
        private const val DATA_MASK = 0x7F
        private const val MORE = 0x80

        /** The histogram written by [encode]; null for a broken or another blob. */
        fun decode(bytes: ByteArray): LoudnessHistogram? {
            if (bytes.isEmpty() || bytes[0].toInt() != VERSION) return null
            val counts = IntArray(Loudness.HISTOGRAM_BINS)
            val reader = VarintReader(bytes, start = 1)
            var bin = -1
            var valid = true
            while (valid && !reader.atEnd) {
                val distance = reader.next() ?: 0
                val blocks = reader.next() ?: 0
                valid = distance > 0 && blocks > 0 && distance < counts.size - bin
                if (valid) {
                    bin += distance
                    counts[bin] = blocks
                }
            }
            return if (valid) LoudnessHistogram(counts) else null
        }

        private fun ByteArrayOutputStream.writeVarint(value: Int) {
            var rest = value
            while (rest ushr DATA_BITS != 0) {
                write(rest and DATA_MASK or MORE)
                rest = rest ushr DATA_BITS
            }
            write(rest)
        }

        private class VarintReader(
            private val bytes: ByteArray,
            start: Int,
        ) {
            private var position = start

            val atEnd: Boolean get() = position >= bytes.size

            /** The next number; null when it is cut off or does not fit an [Int]. */
            fun next(): Int? {
                var value = 0L
                var shift = 0
                var more = true
                while (more && position < bytes.size && shift < Int.SIZE_BITS) {
                    val byte = bytes[position++].toInt()
                    value = value or ((byte and DATA_MASK).toLong() shl shift)
                    more = byte and MORE != 0
                    shift += DATA_BITS
                }
                return value.takeIf { !more && it <= Int.MAX_VALUE }?.toInt()
            }
        }
    }
}

/** What one measurement of a file gives (task 2.10.1). */
data class TrackLoudness(
    val integratedLufs: Double,
    /** Largest absolute sample over all channels, 1.0 = full scale. */
    val samplePeak: Float,
    val histogram: LoudnessHistogram,
) {
    /** The gain that brings the track to [Loudness.REFERENCE_LUFS]. */
    fun gainDb(): Float = Loudness.gainDb(integratedLufs)
}
