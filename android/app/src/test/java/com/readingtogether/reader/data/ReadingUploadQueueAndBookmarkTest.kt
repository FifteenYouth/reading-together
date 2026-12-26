package com.readingtogether.reader.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ReadingUploadQueueAndBookmarkTest {
    @Test fun readingUploadQueuePersistsUntilAcknowledgedAndBookmarksAreOwnerScoped() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = AnnotationRepository(context)
        val owner = readingStatsOwnerKey("https://server.example.com", "user-q")!!
        repo.recordReadingSeconds("b-q", 45, owner, dateKey = "2026-12-26")
        repo.recordReadingSeconds("b-q", 30, owner, dateKey = "2026-12-26")
        val pending = repo.pendingReadingUploads(owner)
        assertEquals(2, pending.size)
        assertEquals(45, pending[0].seconds)
        repo.acknowledgeReadingUploads(listOf(pending[0].operationId))
        assertEquals(listOf(pending[1].operationId), repo.pendingReadingUploads(owner).map { it.operationId })

        repo.addBookmark(BookBookmark("bm-a", "b-q", 1, "Ch1", 10, "a", 100L), owner)
        repo.addBookmark(BookBookmark("bm-local", "b-q", 1, "Ch1", 20, "local", 90L), null)
        assertEquals(listOf("bm-a"), repo.getBookmarksForBook("b-q", owner).map { it.id })
        assertEquals(listOf("bm-local"), repo.getBookmarksForBook("b-q", null).map { it.id })

        val remote = listOf(BookBookmark("bm-cloud", "b-q", 2, "Ch2", 30, "c", 200L))
        repo.deleteBookmark("bm-a", owner, "b-q")
        val (toPush, merged) = repo.reconcileCloudBookmarks("b-q", owner, remote)
        assertTrue(toPush.isEmpty())
        assertEquals(setOf("bm-cloud"), merged.map { it.id }.toSet())
        assertEquals(listOf("bm-cloud"), repo.getBookmarksForBook("b-q", owner).map { it.id })
    }
}
