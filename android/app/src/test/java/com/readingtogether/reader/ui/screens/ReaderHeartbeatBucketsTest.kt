package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.data.readingDateKey
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReaderHeartbeatBucketsTest {
    @Test fun fifteenSecondHeartbeatAcrossMidnightKeepsTrueDatesAndDrainsOnlyOnce() {
        val zone = ZoneId.systemDefault()
        val midnight = LocalDate.of(2026, 12, 25).atStartOfDay(zone).toInstant().toEpochMilli()
        val buckets = ReaderHeartbeatBuckets()
        for (second in -7..7) buckets.tick(readingDateKey(midnight + second * 1000L))
        assertEquals(15, buckets.totalSeconds)
        assertEquals(linkedMapOf("2026-12-24" to 7, "2026-12-25" to 8), buckets.drain())
        assertEquals(0, buckets.totalSeconds)
        assertTrue("A pause immediately followed by disposal must not double count", buckets.drain().isEmpty())
        repeat(3) { buckets.tick(readingDateKey(midnight + 60_000L + it * 1000L)) }
        assertEquals(mapOf("2026-12-25" to 3), buckets.drain())
        assertTrue(buckets.drain().isEmpty())
    }
}
