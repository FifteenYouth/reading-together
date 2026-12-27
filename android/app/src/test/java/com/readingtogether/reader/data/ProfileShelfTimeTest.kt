package com.readingtogether.reader.data

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.viewModelScope
import com.readingtogether.reader.reader.parser.LocalBookRepository
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
@LooperMode(LooperMode.Mode.PAUSED)
class ProfileShelfTimeTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private fun until(description: String, condition: () -> Boolean) {
        val main = shadowOf(Looper.getMainLooper())
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (System.nanoTime() < deadline) {
            main.idleFor(60, TimeUnit.MILLISECONDS)
            if (condition()) return
            Thread.sleep(8)
        }
        assertTrue(description, condition())
    }

    @Test fun actualProfileMembershipHistoryAndOfflineRestorationAreIndependentOfCloudAggregate() {
        val prefs = AppPreferences(app)
        runBlocking { prefs.clearAuthSession(); check(prefs.setServerBaseUrl("")) }
        val online = AtomicBoolean(true)
        val batchSupported = AtomicBoolean(true)
        val fallbackRead = AtomicBoolean(false)
        val account = AtomicReference("alice")
        val aOnShelf = AtomicBoolean(true)
        val bOnShelf = AtomicBoolean(false)
        val server = LoopbackJsonServer { request ->
            if (!online.get()) 503 to """{"message":"offline fixture"}"""
            else 200 to when {
                request.path == "/api/auth/me" -> """{"user":{"id":"${account.get()}","username":"reader"}}"""
                request.path == "/api/books" ->
                    """{"books":[{"id":"bk-current","title":"当前书籍","author":"作者","inShelf":${aOnShelf.get()}},{"id":"bk-outside","title":"未加入","author":"作者","inShelf":${bOnShelf.get()}}]}"""
                request.path == "/api/members" -> """{"members":[]}"""
                request.path == "/api/coread/rounds" -> """{"rounds":[]}"""
                request.path == "/api/stats/profile" ->
                    if (!batchSupported.get()) """{"stats":{"localSeconds":999999,"wereadSeconds":999999}}"""
                    else if (account.get() == "alice")
                        """{"stats":{"localSeconds":999999,"wereadSeconds":999999,"bookTimes":[{"bookId":"bk-current","readerSeconds":800,"wereadSeconds":700},{"bookId":"bk-outside","readerSeconds":600,"wereadSeconds":500}]}}"""
                    else """{"stats":{"localSeconds":999999,"wereadSeconds":999999,"bookTimes":[]}}"""
                request.path.endsWith("/shelf") -> {
                    val value = JSONObject(request.body.decodeToString()).getBoolean("inShelf")
                    if (request.path.contains("bk-current")) aOnShelf.set(value) else bOnShelf.set(value)
                    "{}"
                }
                request.path.endsWith("/reading-stats") -> {
                    fallbackRead.set(true)
                    if (account.get() != "alice") """{"readerSeconds":0,"wereadSeconds":0}"""
                    else if ("bk-current" in request.path) """{"readerSeconds":800,"wereadSeconds":700}"""
                    else """{"readerSeconds":600,"wereadSeconds":500}"""
                }
                else -> "{}"
            }
        }
        val repo = AnnotationRepository(app)
        var vm = ReaderViewModel(app)
        try {
            val file = File(app.cacheDir, "profile-private.txt").apply { writeText("书名：灯页札记\n作者：某人\n第一章\n实际测试正文。") }
            vm.importLocalBookFromUri(Uri.fromFile(file))
            until("Private file must be imported") { vm.uiState.value.shelfImportedBookId != null }
            val localId = vm.uiState.value.shelfImportedBookId!!
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            runBlocking { repo.upsertWeReadBookStats(localId, 200L, mapOf(today to 1200L)) }
            vm.recordReadingSeconds(localId, 60)
            until("Actual SQLite local and imported records must be shown") {
                vm.uiState.value.profileStats.localSeconds == 60L && vm.uiState.value.profileStats.wereadSeconds == 200L
            }
            // Deliberately wildly different cloud aggregates cannot overwrite the device
            // lifetime or supply imported time for off-shelf books.
            runBlocking {
                prefs.saveAuthSession("fixture-alice", "alice", "alice", "", "", "", false, serverUrl = server.url)
            }
            until("Exact scoped cloud rows plus private shelf row") {
                vm.uiState.value.profileStats.localSeconds == 60L && vm.uiState.value.profileStats.wereadSeconds == 900L &&
                    !vm.uiState.value.isSyncingCloud
            }
            val historical = vm.uiState.value.profileStats.heatmapLevels
            assertTrue(historical.any { it > 0 })
            vm.toggleHideBook("bk-current")
            assertEquals(200L, vm.uiState.value.profileStats.wereadSeconds)
            vm.setShelfFilter("hidden")
            vm.openDetail("bk-current")
            vm.toggleHideBook("bk-current")
            assertEquals(null, vm.uiState.value.detailBook)
            assertTrue("bk-current" in vm.uiState.value.hiddenBookIds)
            vm.unlockHiddenShelf()
            vm.openDetail("bk-current")
            assertEquals("bk-current", vm.uiState.value.detailBook?.id)
            vm.lockHiddenShelf()
            assertEquals(null, vm.uiState.value.detailBook)
            vm.unlockHiddenShelf()
            vm.toggleHideBook("bk-current")
            vm.lockHiddenShelf()
            // Offline remove and re-add update the computed summary immediately.
            online.set(false)
            vm.enterShelfManageMode("bk-current")
            vm.removeSelectedFromShelf()
            assertEquals(200L, vm.uiState.value.profileStats.wereadSeconds)
            assertEquals(60L, vm.uiState.value.profileStats.localSeconds)
            assertEquals(historical, vm.uiState.value.profileStats.heatmapLevels)
            vm.toggleBookInShelf("bk-current")
            assertEquals(900L, vm.uiState.value.profileStats.wereadSeconds)
            vm.toggleBookInShelf("bk-outside")
            assertEquals(1400L, vm.uiState.value.profileStats.wereadSeconds)
            vm.toggleBookInShelf("bk-outside")
            assertEquals(900L, vm.uiState.value.profileStats.wereadSeconds)
            val owner = readingStatsOwnerKey(server.url, "alice")!!
            until("Offline changed membership must be durably persisted") {
                // AtomicFile.openRead can restore the backup during an API 28 write.
                // Do not race a second repository against queued membership saves.
                !vm.previewLocalWritesPending() && runBlocking {
                    val snap = LocalBookRepository(app).loadCloudShelfSnapshot(owner)
                    snap.books.any { it.id == "bk-current" && it.inShelf } &&
                        snap.books.any { it.id == "bk-outside" && !it.inShelf } &&
                        snap.pending["bk-current"] == true && snap.pending["bk-outside"] == false
                }
            }
            vm.viewModelScope.cancel()
            vm = ReaderViewModel(app)
            until("Same authenticated owner reopens offline with cached shelf and real times") {
                vm.uiState.value.books.any { it.id == "bk-current" && it.inShelf } &&
                    vm.uiState.value.profileStats.wereadSeconds == 900L && vm.uiState.value.profileStats.localSeconds == 60L &&
                    !vm.uiState.value.isSyncingCloud
            }
            online.set(true)
            vm.syncWithCloudServer()
            until("Explicit pending changes replay without replacing profile aggregates") {
                !vm.uiState.value.isSyncingCloud && vm.uiState.value.pendingCloudShelfChanges.isEmpty() &&
                    vm.uiState.value.profileStats.wereadSeconds == 900L
            }
            // Deployed old server responses may still include the historical
            // aggregate but omit per-book batch support. Exact book endpoint only.
            batchSupported.set(false)
            vm.syncWithCloudServer()
            until("Older server must use the authenticated exact per-book fallback") {
                fallbackRead.get() && !vm.uiState.value.isSyncingCloud &&
                    vm.uiState.value.profileStats.wereadSeconds == 900L
            }
            assertEquals(60L, vm.uiState.value.profileStats.localSeconds)
            // A different account on the same endpoint must not inherit cached
            // public membership or imported time, even if that book ID exists.
            online.set(false)
            account.set("bob")
            runBlocking { prefs.saveAuthSession("fixture-bob", "bob", "bob", "", "", "", false, serverUrl = server.url) }
            until("Old account public shelf disappears, local lifetime remains") {
                vm.uiState.value.currentUserId == "bob" &&
                    vm.uiState.value.books.none { it.id == "bk-current" } &&
                    vm.uiState.value.profileStats.wereadSeconds == 200L
            }
            assertEquals(60L, vm.uiState.value.profileStats.localSeconds)
            vm.enterShelfManageMode(localId)
            vm.removeSelectedFromShelf()
            assertEquals(0L, vm.uiState.value.profileStats.wereadSeconds)
            assertEquals(60L, vm.uiState.value.profileStats.localSeconds)
            assertEquals(historical, vm.uiState.value.profileStats.heatmapLevels)
            vm.toggleBookInShelf(localId)
            assertEquals(200L, vm.uiState.value.profileStats.wereadSeconds)
            vm.enterShelfManageMode(localId)
            vm.deleteSelectedShelfBooks()
            until("Private permanent deletion subtracts imported book time but retains reader lifetime") {
                vm.uiState.value.books.none { it.id == localId } && vm.uiState.value.profileStats.wereadSeconds == 0L
            }
            assertEquals(60L, vm.uiState.value.profileStats.localSeconds)
            vm.importLocalBookFromUri(Uri.fromFile(file))
            until("Byte-identical permanent reimport restores only imported time") {
                vm.uiState.value.shelfImportedBookId?.let { it != localId } == true &&
                    vm.uiState.value.profileStats.wereadSeconds == 200L
            }
            assertEquals(60L, vm.uiState.value.profileStats.localSeconds)
            assertEquals(historical, vm.uiState.value.profileStats.heatmapLevels)
            // A reader's disposal can outlive the catalogue entry or session.
            // Both seconds remain device lifetime; the old public owner is not
            // falsely reassigned to the now-active account.
            vm.recordReadingSeconds(localId, 4)
            vm.recordReadingSeconds("bk-current", 6, owner)
            until("Final heartbeat never disappears or attaches to the new account") {
                vm.uiState.value.profileStats.localSeconds == 70L
            }
            assertEquals(200L, vm.uiState.value.profileStats.wereadSeconds)
            val otherOwner = readingStatsOwnerKey(server.url, "bob")!!
            assertFalse(runBlocking { repo.loadShelfBookTimes(emptySet(), setOf("bk-current"), otherOwner) }.containsKey("bk-current"))
        } finally {
            vm.viewModelScope.cancel()
            runBlocking { prefs.clearAuthSession() }
            server.close()
        }
    }

    @Test fun failedOrIncompleteWeReadImportPreservesVerifiedTimeNotesAndEditionBinding() {
        val prefs = AppPreferences(app)
        val mode = AtomicReference("missingTime")
        val server = LoopbackJsonServer { req ->
            val endpoint = JSONObject(req.body.decodeToString()).getString("api_name")
            200 to when (endpoint) {
                "/book/getprogress" -> if (mode.get() == "switch") """{"book":{"progress":17,"readingTime":240}}"""
                    else if (mode.get() == "missingTime") """{"book":{"progress":30}}"""
                    else """{"book":{"progress":35,"readingTime":800}}"""
                "/book/readinfo" -> if (mode.get() == "switch") """{"readingTime":240,"underlineCount":1,"reviewCount":0}"""
                    else if (mode.get() == "missingTime")
                    """{"readDetail":{"data":[{"readDate":1700000000,"readTime":9000}]}}"""
                    else """{"readDetail":{"totalReadingTime":800,"data":[]}}"""
                "/book/bookmarklist" -> if (mode.get() == "switch")
                    """{"updated":[{"bookmarkId":"new","bookId":"another-edition","chapterUid":1,"markText":"实际测试正文","range":"0-6","type":1}]}"""
                    else """{"updated":[]}"""
                "/review/list/mine" -> if (mode.get() == "switch") """{"totalCount":0,"hasMore":0,"reviews":[]}""" else "{}" // Missing list is not confirmed empty.
                "/shelf/sync" -> """{"books":[{"bookId":"another-edition","title":"导入测试","author":"作者"}]}"""
                else -> "{}"
            }
        }
        val library = LocalBookRepository(app)
        val src = File(app.cacheDir, "weread-failure.txt").apply { writeText("书名：导入测试\n作者：作者\n第一章\n实际测试正文。") }
        val book = runBlocking {
            prefs.clearAuthSession()
            check(prefs.setServerBaseUrl(""))
            prefs.setWeReadConfig("wrk-fixture", server.url, "测试")
            val candidate = library.importPrivateFromUri(Uri.fromFile(src), emptyList()).getOrThrow().copy(wereadBookId = "verified-edition")
            library.saveState(listOf(candidate), emptyMap())
            candidate
        }
        val repo = AnnotationRepository(app)
        val annotation = BookAnnotation("verified-note", book.id, 0, "第一章", 0, 3, "测试正文", source = "WEREAD")
        runBlocking {
            repo.upsertWeReadBookStats(book.id, 500L, emptyMap())
            repo.upsertAnnotation(annotation)
        }
        val vm = ReaderViewModel(app)
        try {
            until("Original linked edition and imported time must restore") {
                vm.uiState.value.isWeReadConnected && vm.uiState.value.profileStats.wereadSeconds == 500L
            }
            vm.syncWeReadFromDetail(book.id)
            until("Missing explicit cumulative fields should fail, even when daily data exists") {
                vm.uiState.value.toastMessage?.contains("未取得该书的可核实累计读时") == true && !vm.uiState.value.isSyncingDetail
            }
            assertEquals(500L, vm.uiState.value.profileStats.wereadSeconds)
            assertEquals(listOf("verified-note"), runBlocking { repo.getAnnotationsForBook(book.id).map { it.id } })
            mode.set("partialNotes")
            vm.syncWeReadFromDetail(book.id)
            until("Verified lifetime updates, but incomplete notes never delete old notes") {
                vm.uiState.value.profileStats.wereadSeconds == 800L &&
                    vm.uiState.value.toastMessage?.contains("原记录保留") == true && !vm.uiState.value.isSyncingDetail
            }
            assertEquals(listOf("verified-note"), runBlocking { repo.getAnnotationsForBook(book.id).map { it.id } })
            vm.openWeReadRecordImport(book.id)
            vm.importWeReadRecordForBook("another-edition", 0)
            until("Rebinding existing imported time is rejected rather than relabeling it") {
                vm.uiState.value.wereadImportError?.contains("原关联版本") == true
            }
            assertEquals("verified-edition", vm.uiState.value.books.single { it.id == book.id }.wereadBookId)
            assertEquals(800L, vm.uiState.value.profileStats.wereadSeconds)
            vm.importWeReadRecordForBook("another-edition", 0, "verified-edition")
            until("Incomplete replacement keeps the original notes") {
                vm.uiState.value.importingWeReadId == null && vm.uiState.value.wereadImportError?.contains("未完整") == true
            }
            assertEquals(listOf("verified-note"), runBlocking { repo.getAnnotationsForBook(book.id).map { it.id } })
            runBlocking { repo.upsertAnnotation(annotation.copy(id = "mine", source = "LOCAL")) }
            mode.set("switch")
            vm.importWeReadRecordForBook("another-edition", 0, "verified-edition")
            until("Confirmed edition replaces even a higher old verified total") {
                vm.uiState.value.importingWeReadId == null && vm.uiState.value.profileStats.wereadSeconds == 240L
            }
            assertEquals("another-edition", vm.uiState.value.books.single { it.id == book.id }.wereadBookId)
            val notes = runBlocking { repo.getAnnotationsForBook(book.id) }
            assertEquals("实际测试正文", notes.single { it.isFromWeRead }.quoteText)
            assertTrue(notes.any { it.id == "mine" })
            assertEquals(240L, runBlocking { repo.loadBookReadingStatSummary(book.id).bookWeReadSeconds })
            val owner = readingStatsOwnerKey("https://example.invalid", "alice")!!
            val other = readingStatsOwnerKey("https://example.invalid", "bob")!!
            val public = book.copy(id = "public", isRemoteBook = true, isPrivateImport = false)
            runBlocking {
                repo.recordReadingSeconds(public.id, 45, owner)
                repo.upsertWeReadBookStats(public.id, 5700, mapOf(readingDateKey() to 700L), owner)
                repo.upsertWeReadBookStats(public.id, 90, emptyMap(), other)
                repo.switchWeReadEdition(public, owner, "another-edition", 240, mapOf(readingDateKey() to 60L), emptyList())
                repo.cacheVerifiedCloudBookTimes(owner, mapOf(public.id to BookReadingTime(600, 5700)))
                val result = repo.loadBookReadingStatSummary(public.id, owner)
                assertEquals(45L, result.deviceSeconds)
                assertEquals(240L, result.bookWeReadSeconds)
                assertEquals(60L, result.last7Days.last().wereadSeconds)
                assertEquals(90L, repo.loadBookReadingStatSummary(public.id, other).bookWeReadSeconds)
                repo.cacheVerifiedCloudBookTimes(owner, mapOf(public.id to BookReadingTime(600, 300, "another-edition")))
                assertEquals(300L, repo.loadBookReadingStatSummary(public.id, owner).bookWeReadSeconds)
            }
        } finally {
            vm.viewModelScope.cancel()
            runBlocking { prefs.clearWeReadConfig(); prefs.clearAuthSession() }
            server.close()
        }
    }

    @Test fun exactAutomaticMatchRejectsAmbiguousOrFuzzyEditions() {
        fun w(id: String, title: String, author: String) = WeReadShelfBook(id,title,author,"","",0L,0)
        val exact = w("same", "《纸灯》", "林七")
        val fuzzy = w("fuzzy", "纸灯故事", "林七")
        val author = w("other", "纸灯", "另一位")
        assertEquals(exact, exactWeReadShelfMatch("纸灯", "林七", listOf(exact, fuzzy, author)))
        assertNull(exactWeReadShelfMatch("纸灯", "林七", listOf(exact, exact.copy(bookId = "second"))))
        assertNull(exactWeReadShelfMatch("纸灯", "未知作者", listOf(exact)))
        assertNull(exactWeReadShelfMatch("纸灯", "林七", listOf(fuzzy, author)))
    }
}
