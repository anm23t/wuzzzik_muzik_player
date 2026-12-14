package org.muzzzlo.player.core.playback

import kotlin.random.Random

/**
 * Shuffle as a real reorder of the queue (task 2.5.3): the queue on screen is always the order of playback.
 *
 * Both functions return a permutation: element `i` of the result is the old index of the item that goes to place
 * `i`. The caller moves its own items, so their extras (the playlist mark) stay with them.
 *
 * Tracks added by non-stop (the `nonStop` indices) are never mixed in: they stay at the end of the queue in their own
 * order, so they play only after the tracks the user chose.
 */
internal object QueueShuffle {
    /**
     * Turning shuffle on: the item at [currentIndex] goes first, the others follow in random order. With no current
     * item ([currentIndex] out of range) everything is shuffled. Items in [nonStop] other than the current one go
     * last, unshuffled.
     */
    fun shuffledOrder(
        size: Int,
        currentIndex: Int,
        random: Random,
        nonStop: Set<Int> = emptySet(),
    ): List<Int> {
        val others = (0 until size).filter { it != currentIndex }
        val (tail, mixed) = others.partition { it in nonStop }
        val head = if (currentIndex in 0 until size) listOf(currentIndex) else emptyList()
        return head + mixed.shuffled(random) + tail
    }

    /**
     * Turning shuffle off: the queue goes back to [original], the order it had when shuffle was turned on.
     *
     * - Items of [original] still in [queue] take their original order; removed ones are simply gone.
     * - Items added while shuffled (not matched in [original]) stay together in their current order and go right
     *   after the current item. When the current item is itself an added one, the block goes after the nearest
     *   original item before it in [queue], or to the start when there is none.
     * - Items added while shuffled that are in [nonStop] go to the end instead, in their current order.
     * - The same track may stand in the queue more than once: ids are matched by count, in queue order.
     *
     * Moves made while shuffled are not kept: the original order wins.
     */
    fun unshuffledOrder(
        queue: List<Long>,
        currentIndex: Int,
        original: List<Long>,
        nonStop: Set<Int> = emptySet(),
    ): List<Int> {
        val free = HashMap<Long, ArrayDeque<Int>>()
        queue.forEachIndexed { index, id -> free.getOrPut(id) { ArrayDeque() }.addLast(index) }
        val restored = original.mapNotNull { id -> free[id]?.removeFirstOrNull() }
        val taken = restored.toHashSet()
        val (addedNonStop, added) = queue.indices.filter { it !in taken }.partition { it in nonStop }
        if (added.isEmpty()) return restored + addedNonStop
        val anchor =
            if (currentIndex in taken) {
                currentIndex
            } else {
                (currentIndex - 1 downTo 0).firstOrNull { it in taken }
            }
        val insertAt = if (anchor == null) 0 else restored.indexOf(anchor) + 1
        return restored.subList(0, insertAt) + added + restored.subList(insertAt, restored.size) + addedNonStop
    }
}
