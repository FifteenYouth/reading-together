package com.readingtogether.reader.reader.engine

import kotlin.math.roundToLong

/**
 * Canonical whole-book progress, independent of typography or page count.
 * The parser already counts image placeholders as UTF-16 units. A truly
 * zero-character chapter retains the reader's existing one-unit convention:
 * it has a visible page, but its only valid logical character anchor is zero.
 */
internal class ReaderBookProgress(chapterCharCounts: List<Int>) {
    private val lengths = chapterCharCounts.map { it.coerceAtLeast(0) }.toIntArray()
    private val prefixes = LongArray(lengths.size + 1).apply {
        for (index in lengths.indices) this[index + 1] = this[index] + lengths[index].coerceAtLeast(1)
    }
    val totalUnits: Long get() = prefixes.last()
    val canSeek: Boolean get() = lengths.isNotEmpty()

    data class Position(val chapterIndex: Int, val charOffset: Int)

    fun chapterUnits(chapterIndex: Int): Int = lengths.getOrNull(chapterIndex)?.coerceAtLeast(1) ?: 0

    /** The reader reports the end of its displayed page, not its index. */
    fun percent(chapterIndex: Int, pageEndOffset: Int): Float {
        if (!canSeek) return 0f
        val chapter = chapterIndex.coerceIn(lengths.indices)
        val end = pageEndOffset.coerceIn(0, chapterUnits(chapter))
        return ((prefixes[chapter] + end).toDouble() / totalUnits * 100.0).toFloat().coerceIn(0f, 100f)
    }

    /** Inverse of the exact same prefix measure; intermediate boundaries are half-open. */
    fun positionAt(percent: Float): Position? {
        if (!canSeek || !percent.isFinite()) return null
        if (percent <= 0f) return Position(0, 0)
        if (percent >= 100f) return Position(lengths.lastIndex, lengths.last())
        val target = (percent.toDouble() / 100.0 * totalUnits).roundToLong().coerceIn(0L, totalUnits - 1L)
        // Seek an actual chapter in logarithmic time even for very large books.
        var lo = 0
        var hi = lengths.lastIndex
        while (lo < hi) {
            val mid = lo + (hi - lo) / 2
            if (prefixes[mid + 1] <= target) lo = mid + 1 else hi = mid
        }
        val logicalAnchor = (target - prefixes[lo]).coerceIn(0L, lengths[lo].toLong()).toInt()
        return Position(lo, logicalAnchor)
    }
}
