package com.readingtogether.reader.data

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class ProfileReadingStatsTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private val a = readingStatsOwnerKey("https://example.invalid", "member-a")!!
    private val b = readingStatsOwnerKey("https://example.invalid", "member-b")!!
    private val otherServer = readingStatsOwnerKey("https://other.invalid", "member-a")!!
    private val today get() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    @Test fun realSqliteUpgradePreservesUnscopedHistoryAndOnlyAttributesKnownPrivateRows() = runBlocking {
        val localId = "private-legacy"
        val publicId = "bk_legacy_public"
        val helper = DengyeDatabaseHelper(app)
        val db = helper.writableDatabase
        // Recreate a v6 installation with real legacy records and no account attribution.
        listOf("scoped_book_reading_stats", "scoped_weread_book_daily", "known_local_stats_books",
            "private_import_reading_receipts", "private_stats_identity").forEach { db.execSQL("DROP TABLE $it") }
        db.execSQL("INSERT INTO book_reading_stats VALUES (?, ?, ?, ?)", arrayOf<Any>(localId, 120, 100, 1))
        db.execSQL("INSERT INTO book_reading_stats VALUES (?, ?, ?, ?)", arrayOf<Any>(publicId, 999, 5000, 1))
        db.execSQL("INSERT INTO weread_book_daily VALUES (?, ?, ?, ?)", arrayOf<Any>(localId, today, 60, 1))
        db.execSQL("INSERT INTO weread_book_daily VALUES (?, ?, ?, ?)", arrayOf<Any>(publicId, today, 5000, 1))
        db.execSQL("INSERT INTO daily_reading_stats VALUES (?, ?, ?, ?)", arrayOf<Any>(today, 120, 99_999, 1))
        db.version = 6
        helper.close()

        val repo = AnnotationRepository(app)
        assertEquals(BookReadingTime(120, 100), repo.loadShelfBookTimes(setOf(localId), emptySet(), null)[localId])
        assertTrue(repo.loadShelfBookTimes(emptySet(), setOf(publicId), a).isEmpty())
        val privateHistory = repo.loadProfileStats(setOf(localId), null)
        assertEquals(120L, privateHistory.localSeconds)
        assertEquals(100L, privateHistory.wereadSeconds)
        assertEquals(1, privateHistory.heatmapLevels.last()) // not 99,999 legacy aggregate
        assertTrue(privateHistory.hasUnassignedWeReadHistory)
        val stillThere = DengyeDatabaseHelper(app).readableDatabase
        stillThere.rawQuery("SELECT weread_seconds FROM book_reading_stats WHERE book_id=?", arrayOf(publicId)).use {
            assertTrue(it.moveToFirst()); assertEquals(5000L, it.getLong(0))
        }
        stillThere.rawQuery("SELECT weread_seconds FROM daily_reading_stats WHERE date_key=?", arrayOf(today)).use {
            assertTrue(it.moveToFirst()); assertEquals(99_999L, it.getLong(0))
        }

        repo.recordReadingSeconds(localId, 50)
        repo.recordReadingSeconds(publicId, 30, a)
        repo.upsertWeReadBookStats(publicId, 300, mapOf(today to 300), a)
        repo.upsertWeReadBookStats(publicId, 800, mapOf(today to 2000), b)
        repo.upsertWeReadBookStats(publicId, 900, mapOf(today to 3000), otherServer)
        repo.cacheVerifiedCloudBookTimes(a, mapOf(publicId to BookReadingTime(3600, 500)))
        repo.cacheVerifiedCloudBookTimes(a, mapOf(publicId to BookReadingTime(3600, 500)))
        repo.cacheVerifiedCloudBookTimes(a, mapOf(publicId to BookReadingTime(1, 400)))
        val exact = repo.loadShelfBookTimes(setOf(localId), setOf(publicId), a)
        assertEquals(BookReadingTime(170, 100), exact[localId])
        assertEquals(BookReadingTime(3600, 500), exact[publicId])
        assertEquals(BookReadingTime(0, 800), repo.loadShelfBookTimes(emptySet(), setOf(publicId), b)[publicId])
        assertEquals(BookReadingTime(0, 900), repo.loadShelfBookTimes(emptySet(), setOf(publicId), otherServer)[publicId])
        assertTrue(repo.loadShelfBookTimes(emptySet(), setOf(publicId), null).isEmpty())
        val withShelf = repo.loadProfileStats(setOf(publicId), a)
        assertEquals(200L, withShelf.localSeconds) // never adds 3600 cloud-synced seconds
        assertEquals(500L, withShelf.wereadSeconds)
        assertEquals(200L, withShelf.todayLocalSeconds)
        assertEquals(1, withShelf.heatmapLevels.last()) // 200 + 60 known device + 300 current owner
        assertEquals(3, repo.loadProfileStats(setOf(publicId), b).heatmapLevels.last()) // 200 + 60 + 2000
        val removed = repo.loadProfileStats(emptySet(), a)
        assertEquals(0L, removed.wereadSeconds); assertEquals(200L, removed.localSeconds)
        assertEquals(withShelf.heatmapLevels, removed.heatmapLevels)
        assertEquals(500L, AnnotationRepository(app).loadProfileStats(setOf(publicId), a).wereadSeconds)
        repo.deleteAllDataForBook(publicId)
        assertEquals(500L, repo.loadShelfBookTimes(emptySet(), setOf(publicId), a)[publicId]?.wereadSeconds)
        assertEquals(200L, repo.loadProfileStats(emptySet(), a).localSeconds)
        assertEquals(0L, repo.loadProfileStats(emptySet(), null).wereadSeconds)
        assertTrue(runCatching { repo.cacheVerifiedCloudBookTimes(UNASSIGNED_REMOTE_STATS_OWNER, mapOf(publicId to BookReadingTime(9, 99))) }.isFailure)
    }

    @Test fun exactPrivateFileReimportRestoresOnlyVerifiedImportedTimeNotDuplicateLifetimeOrDaily() = runBlocking {
        val repo = AnnotationRepository(app)
        val original = "private-old"
        val replacement = "private-new"
        val sha = "a".repeat(64)
        repo.recordReadingSeconds(original, 27)
        repo.upsertWeReadBookStats(original, 300, mapOf(today to 50))
        val originalHistory = repo.loadProfileStats(setOf(original))
        repo.archivePrivateImportReadingTime(sha, original, "weread-source-123")
        repo.deleteAllDataForBook(original)
        assertEquals(0L, repo.loadProfileStats(emptySet()).wereadSeconds)
        assertEquals(27L, repo.loadProfileStats(emptySet()).localSeconds)
        assertNull(repo.restorePrivateImportReadingTime("b".repeat(64), "private-different"))
        assertEquals("weread-source-123", repo.restorePrivateImportReadingTime(sha, replacement))
        assertEquals("weread-source-123", repo.restorePrivateImportReadingTime(sha, replacement))
        val restored = repo.loadProfileStats(setOf(replacement))
        assertEquals(300L, restored.wereadSeconds)
        assertEquals(27L, restored.localSeconds)
        assertEquals(originalHistory.heatmapLevels, restored.heatmapLevels)
        val summary = AnnotationRepository(app).loadBookReadingStatSummary(replacement)
        assertEquals(0L, summary.bookLocalSeconds); assertEquals(300L, summary.bookWeReadSeconds)
        assertEquals(300L, summary.allWeReadSeconds) // same bytes under a new UUID, not two historical imports
        assertEquals(50L, summary.last7Days.last().wereadSeconds)
        assertEquals(27L, summary.allLocalSeconds)
        // A real subsequent refresh of the exact imported file can contain those same days.
        // Proven SHA identity avoids adding the deleted UUID's days a second time.
        repo.upsertWeReadBookStats(replacement, 300, mapOf(today to 50))
        val refreshed = repo.loadBookReadingStatSummary(replacement)
        assertEquals(50L, refreshed.last7Days.last().wereadSeconds)
        assertEquals(300L, refreshed.allWeReadSeconds)
        assertEquals(originalHistory.heatmapLevels, repo.loadProfileStats(setOf(replacement)).heatmapLevels)
        assertTrue(runCatching { repo.restorePrivateImportReadingTime("not-a-digest", replacement) }.isFailure)
    }

    @Test fun ownerKeyUsesExactServerAndAccountButNotEquivalentHostSpelling() {
        assertEquals(a, readingStatsOwnerKey("HTTPS://EXAMPLE.invalid:443/", "member-a"))
        assertNotEquals(a, b); assertNotEquals(a, otherServer)
        assertNotEquals(a, readingStatsOwnerKey("https://example.invalid/path", "member-a"))
        assertNotEquals(a, readingStatsOwnerKey("http://example.invalid", "member-a"))
        assertNull(readingStatsOwnerKey("", "member-a")); assertNull(readingStatsOwnerKey("https://example.invalid", ""))
        assertNull(readingStatsOwnerKey("https://user:pass@example.invalid", "member-a"))
    }

    @Test fun olderServerProfileAggregateIsNotFabricatedIntoBookTimes() = runBlocking {
        val supportsExact = AtomicBoolean(false)
        val server = LoopbackJsonServer { call ->
            assertTrue(call.hasAuthorization)
            val exact = if (supportsExact.get()) ",\"bookTimes\":[{\"bookId\":\"bk-one\",\"readerSeconds\":120,\"wereadSeconds\":90}]" else ""
            200 to """{"stats":{"localSeconds":9000,"wereadSeconds":50000$exact}}"""
        }
        try {
            val client = DengyeApiClient(server.url, "fixture-session")
            val legacy = client.fetchProfileStats()
            assertEquals(50_000L, legacy.wereadSeconds); assertNull(legacy.bookTimes)
            supportsExact.set(true)
            val verified = client.fetchProfileStats()
            assertEquals(mapOf("bk-one" to BookReadingTime(120, 90)), verified.bookTimes)
        } finally { server.close() }
    }
}
