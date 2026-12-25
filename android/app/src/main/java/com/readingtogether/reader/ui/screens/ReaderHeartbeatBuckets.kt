package com.readingtogether.reader.ui.screens

/** Completed active reading seconds, grouped by their actual local calendar date. */
internal class ReaderHeartbeatBuckets {
    private val byDate = linkedMapOf<String, Int>()
    var totalSeconds: Int = 0
        private set

    fun tick(dateKey: String) {
        byDate[dateKey] = (byDate[dateKey] ?: 0) + 1
        totalSeconds++
    }

    /** Clear first so a pause immediately followed by disposal cannot send the same batch twice. */
    fun drain(): Map<String, Int> {
        if (totalSeconds == 0) return emptyMap()
        val batch = LinkedHashMap(byDate)
        byDate.clear()
        totalSeconds = 0
        return batch
    }
}
