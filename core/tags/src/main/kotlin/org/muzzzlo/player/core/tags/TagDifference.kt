package org.muzzzlo.player.core.tags

/**
 * Describes how the tags read back after a write differ from the expected ones, short enough for the dialog that
 * shows a failed check: only the keys that differ, at most [MAX_KEYS] of them, every value cut to
 * [MAX_VALUE_CHARS] characters with its full length, line breaks written as `\n` and `\r`. Long values such as
 * lyrics stay readable this way, and the key still tells what TagLib did not keep.
 */
internal object TagDifference {
    const val MAX_KEYS = 3
    const val MAX_VALUE_CHARS = 40

    fun describe(
        after: Map<String, List<String>>,
        expected: Map<String, List<String>>,
    ): String {
        val keys = (expected.keys + after.keys).filter { after[it] != expected[it] }
        val shown =
            keys.take(MAX_KEYS).joinToString("; ") { key ->
                "$key ${show(after[key])} ≠ ${show(expected[key])}"
            }
        val more = keys.size - MAX_KEYS
        return if (more > 0) "$shown; +$more" else shown
    }

    private fun show(values: List<String>?): String =
        if (values == null) "—" else values.joinToString(" | ", "[", "]") { quoted(it) }

    private fun quoted(value: String): String {
        val escaped = value.replace("\r", "\\r").replace("\n", "\\n")
        return if (escaped.length <= MAX_VALUE_CHARS) {
            "\"$escaped\""
        } else {
            "\"${escaped.take(MAX_VALUE_CHARS)}…\" (${value.length})"
        }
    }
}
