package com.readingtogether.reader.data

import kotlinx.coroutines.flow.first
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
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
@LooperMode(LooperMode.Mode.PAUSED)
class WeReadImportRecoveryTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun until(description: String, test: () -> Boolean) {
        val main = shadowOf(Looper.getMainLooper())
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(35)
        while (System.nanoTime() < deadline) {
            main.idleFor(70, TimeUnit.MILLISECONDS)
            if (test()) return
            Thread.sleep(10)
        }
        assertTrue(description, test())
    }

    @Test fun notebookOnlyPersonalEditionRepairsEmptyCatalogueBindingAndImportsActualUnderlines() {
        val calls = CopyOnWriteArrayList<JSONObject>()
        val readingDay = LocalDate.now()
        val todayMillis = readingDay.atTime(12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()
        val gateway = LoopbackJsonServer { req ->
            assertTrue(req.hasAuthorization)
            val payload = JSONObject(req.body.decodeToString())
            calls += payload
            assertEquals("1.0.7", payload.getString("skill_version"))
            assertFalse(payload.has("params"))
            val response = when (payload.getString("api_name")) {
                "/shelf/sync" -> """{"books":[]}"""
                "/user/notebooks" -> if (!payload.has("lastSort")) """
                    {"totalBookCount":2,"hasMore":true,"books":[{"bookId":"unrelated","book":{"title":"另一书","author":"他人"},"sort":20,"noteCount":1,"reviewCount":0}]}
                """.trimIndent() else {
                    assertEquals(20L, payload.getLong("lastSort"))
                    """{"totalBookCount":2,"hasMore":false,"books":[{"bookId":"personal-exact","book":{"title":"真实版本","author":"作者"},"sort":10,"noteCount":2,"reviewCount":1}]}"""
                }
                "/book/getprogress" -> {
                    assertEquals("personal-exact", payload.getString("bookId"))
                    """{"bookId":"personal-exact","book":{"progress":45,"recordReadingTime":5400,"chapterUid":1}}"""
                }
                "/book/readinfo" -> {
                    assertEquals("personal-exact", payload.getString("bookId"))
                    """{"bookId":"personal-exact","readingTime":5400,"underlineCount":2,"reviewCount":1,"showDetail":1,"readDetail":{"data":[{"readDate":$todayMillis,"readTime":600}]}}"""
                }
                "/book/bookmarklist" -> {
                    assertEquals("personal-exact", payload.getString("bookId"))
                    """{"book":{"bookId":"personal-exact"},"chapters":[{"chapterUid":1,"title":"第一章"}],"updated":[{"bookmarkId":"b1","bookId":"personal-exact","chapterUid":1,"markText":"甲处真实划线","range":"0-6","type":1},{"bookmarkId":"b2","bookId":"personal-exact","chapterUid":1,"markText":"乙处真实划线","range":"8-14","type":1}]}"""
                }
                "/review/list/mine" -> {
                    assertEquals("personal-exact", payload.getString("bookid"))
                    assertFalse(payload.has("bookId"))
                    """{"totalCount":1,"hasMore":0,"reviews":[{"review":{"reviewId":"r1","chapterUid":1,"chapterName":"第一章","abstract":"甲处真实划线","range":"0-6","content":"实际思考"}}]}"""
                }
                else -> error("Unexpected request ${payload.getString("api_name")}")
            }
            200 to response
        }
        val prefs = AppPreferences(app)
        var vm: ReaderViewModel? = null
        try {
            val library = LocalBookRepository(app)
            val file = File(app.cacheDir,"personal-edition.txt").apply {
                writeText("书名：真实版本\n作者：作者\n第一章\n甲处真实划线。乙处真实划线。")
            }
            val book = runBlocking {
                prefs.clearAuthSession(); check(prefs.setServerBaseUrl(""))
                prefs.setWeReadConfig("wrk-fixture", gateway.url, "测试用户")
                val parsed = library.importPrivateFromUri(Uri.fromFile(file), emptyList()).getOrThrow()
                    .copy(title = "真实版本", displayTitle = "真实版本", author = "作者", wereadBookId = "catalog-empty")
                library.saveState(listOf(parsed), emptyMap()); parsed
            }
            val model = ReaderViewModel(app).also { vm = it }
            val repo = AnnotationRepository(app)
            until("Local edition restored") { model.uiState.value.isWeReadConnected && model.uiState.value.books.any { it.id == book.id } }
            model.openDetail(book.id)
            model.syncWeReadFromDetail(book.id)
            until("Actual source data imported from notebook-only verified book ID") {
                !model.uiState.value.isSyncingDetail && model.uiState.value.profileStats.wereadSeconds == 5400L &&
                    model.uiState.value.books.single { it.id == book.id }.wereadBookId == "personal-exact" &&
                    model.uiState.value.activeBookAnnotations.count { it.isFromWeRead } >= 2
            }
            val annotations = runBlocking { repo.getAnnotationsForBook(book.id) }
            assertEquals("A thought attached to the same underline is not a third duplicated highlight", 2, annotations.count { it.isFromWeRead })
            assertTrue(annotations.any { it.noteText == "实际思考" && it.quoteText.contains("甲处真实划线") })
            assertTrue(annotations.any { it.quoteText.contains("乙处真实划线") })
            assertTrue(calls.none { it.optString("bookId") == "catalog-empty" || it.optString("bookid") == "catalog-empty" })
            assertEquals(600L, model.uiState.value.readingHistory.days.single { it.dateKey == readingDay.toString() }.wereadSeconds)
        } finally {
            vm?.viewModelScope?.cancel()
            runBlocking { prefs.clearWeReadConfig(); prefs.clearAuthSession() }
            gateway.close()
        }
    }

    @Test fun successfulNotesAndDailyHistorySurviveUnknownLifetimeAndPartialEndpoint() {
        val readingDay = LocalDate.now()
        val today = readingDay.atTime(12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()
        val gateway = LoopbackJsonServer { req ->
            val body = JSONObject(req.body.decodeToString())
            200 to when (body.getString("api_name")) {
                "/shelf/sync" -> """{"books":[{"bookId":"known","title":"测试书","author":"作者"}]}"""
                "/user/notebooks" -> """{"totalBookCount":1,"hasMore":0,"books":[{"bookId":"known","book":{"title":"测试书","author":"作者"},"sort":1,"noteCount":2,"reviewCount":1}]}"""
                "/book/getprogress" -> """{"bookId":"known","book":{"progress":30}}"""
                "/book/readinfo" -> """{"showDetail":1,"underlineCount":2,"reviewCount":1,"readDetail":{"data":[{"readDate":$today,"readTime":420}]}}"""
                "/book/bookmarklist" -> """{"updated":[{"bookmarkId":"new-note","bookId":"known","chapterUid":1,"markText":"新的真实划线","type":1}]}"""
                "/review/list/mine" -> """{"success":false,"code":9,"reviews":[]}"""
                else -> "{}"
            }
        }
        val prefs = AppPreferences(app)
        var vm: ReaderViewModel? = null
        try {
            val library = LocalBookRepository(app)
            val source = File(app.cacheDir,"partial-source.txt").apply { writeText("书名：测试书\n作者：作者\n第一章\n新的真实划线。") }
            val book = runBlocking {
                prefs.clearAuthSession(); check(prefs.setServerBaseUrl(""))
                prefs.setWeReadConfig("wrk-fixture", gateway.url, "测试")
                val parsed = library.importPrivateFromUri(Uri.fromFile(source), emptyList()).getOrThrow()
                    .copy(title = "测试书", displayTitle = "测试书", author = "作者", wereadBookId = "known")
                library.saveState(listOf(parsed), emptyMap()); parsed
            }
            val repo = AnnotationRepository(app)
            runBlocking { repo.upsertAnnotation(BookAnnotation("preserved-idea",book.id,-1,"边注",-1,-1,"","旧想法",source="WEREAD")) }
            val model = ReaderViewModel(app).also { vm = it }
            until("Local book and connection ready") { model.uiState.value.isWeReadConnected && model.uiState.value.books.any { it.id == book.id } }
            model.setHighlightPreferences(HighlightStyle.UNDERLINE, null)
            model.setHighlightPreferences(HighlightStyle.MARKER, HighlightColor.CYAN)
            until("Highlight preference is durable") {
                runBlocking { prefs.prefsFlow.first().highlightPreferences } == HighlightPreferences(HighlightStyle.MARKER, HighlightColor.CYAN)
            }
            val restarted = ReaderViewModel(app)
            try {
                until("Default survives reopening") {
                    restarted.uiState.value.highlightPreferences == HighlightPreferences(HighlightStyle.MARKER, HighlightColor.CYAN)
                }
            } finally { restarted.viewModelScope.cancel() }
            model.openDetail(book.id)
            model.syncWeReadFromDetail(book.id)
            until("Partial data commits despite unknown cumulative and failed review endpoint") {
                !model.uiState.value.isSyncingDetail &&
                    model.uiState.value.activeBookAnnotations.any { it.quoteText.contains("新的真实划线") } &&
                    model.uiState.value.readingHistory.days.firstOrNull { it.dateKey == readingDay.toString() }?.wereadSeconds == 420L
            }
            assertEquals(0L, model.uiState.value.profileStats.wereadSeconds)
            assertFalse("No fake lifetime row", runBlocking { repo.loadShelfBookTimes(setOf(book.id), emptySet(), null) }.containsKey(book.id))
            val notes = runBlocking { repo.getAnnotationsForBook(book.id) }
            val fresh = notes.single { it.quoteText.contains("新的真实划线") }
            assertEquals(HighlightStyle.MARKER, fresh.style)
            assertEquals(HighlightColor.CYAN, fresh.color)
            assertTrue(notes.any { it.id == "preserved-idea" && it.noteText == "旧想法" })
            assertTrue(model.uiState.value.toastMessage?.contains("累计读时未知") == true)
            assertTrue(model.uiState.value.toastMessage?.contains("微信读书报告 2 条划线，本次仅取得 1 条") == true)
        } finally {
            vm?.viewModelScope?.cancel()
            runBlocking { prefs.clearWeReadConfig(); prefs.clearAuthSession() }
            gateway.close()
        }
    }

    @Test fun explicitFailureEnvelopeAndPositiveThoughtPaginationCountsAreNotZeroSuccess() = runBlocking {
        val page = AtomicInteger(0)
        val gateway = LoopbackJsonServer { req ->
            val p = JSONObject(req.body.decodeToString())
            200 to when (p.getString("api_name")) {
                "/book/readinfo" -> """{"success":false,"code":9,"readingTime":0,"readDetail":{"totalReadingTime":0}}"""
                "/review/list/mine" -> {
                    if (page.getAndIncrement() == 0) {
                        assertEquals(0,p.getInt("synckey"))
                        """{"reviews":[{"review":{"reviewId":"one","content":"甲"}}],"totalCount":2,"hasMore":true,"synckey":123}"""
                    } else {
                        assertEquals(123,p.getInt("synckey"))
                        """{"reviews":[{"review":{"reviewId":"two","content":"乙"}}],"totalCount":2,"hasMore":false}"""
                    }
                }
                else -> "{}"
            }
        }
        try {
            val client = WeReadClient("wrk-fixture", gateway.url)
            val failure = runCatching { client.fetchReadInfo("personal") }.exceptionOrNull()
            assertTrue(failure is WeReadApiException)
            val result = client.fetchAllThoughts("personal")
            assertTrue(result.complete)
            assertEquals(2, result.returnedCount)
            assertEquals(listOf("one","two"), result.items.map { it.reviewId })
            assertEquals(2, page.get())
        } finally { gateway.close() }
    }

    @Test fun freshCloudReaderLoadsActualOwnAnnotationsAlongsideVerifiedRemoteReadingTime() {
        val prefs = AppPreferences(app)
        val fetched = AtomicInteger(0)
        val server = LoopbackJsonServer { req ->
            200 to when (req.path) {
                "/api/auth/me" -> """{"user":{"id":"owner","username":"owner"}}"""
                "/api/books" -> """{"books":[{"id":"public-book","title":"公共书","author":"作者","inShelf":true}]}"""
                "/api/members" -> """{"members":[]}"""
                "/api/coread/rounds" -> """{"rounds":[]}"""
                "/api/stats/profile" -> """{"stats":{"bookTimes":[{"bookId":"public-book","readerSeconds":0,"wereadSeconds":5040}]}}"""
                "/api/books/public-book/reading-stats" -> """{"readerSeconds":0,"wereadSeconds":5040}"""
                "/api/books/public-book/annotations" -> {
                    assertTrue(req.hasAuthorization); fetched.incrementAndGet()
                    """{"annotations":[{"id":"own-cloud-note","bookId":"public-book","chapterIndex":0,"chapterTitle":"第一章","startOffset":0,"endOffset":6,"quoteText":"已验证的划线","source":"WEREAD","createdAt":100,"updatedAt":100}]}"""
                }
                "/api/books/public-book/coread" -> """{"items":[]}"""
                else -> "{}"
            }
        }
        var vm: ReaderViewModel? = null
        try {
            runBlocking {
                prefs.clearAuthSession(); check(prefs.setServerBaseUrl(""))
                prefs.saveAuthSession("owner-token","owner","owner","","","",false,serverUrl=server.url)
            }
            val model = ReaderViewModel(app).also { vm = it }
            until("Cloud time restored") { model.uiState.value.profileStats.wereadSeconds == 5040L }
            model.openDetail("public-book")
            until("Actual own cloud annotation was fetched and displayed") {
                fetched.get() > 0 && model.uiState.value.activeBookAnnotations.any { it.id == "own-cloud-note" }
            }
            val owner = readingStatsOwnerKey(server.url,"owner")!!
            val other = readingStatsOwnerKey(server.url,"another")!!
            val repo = AnnotationRepository(app)
            assertTrue(runBlocking { repo.getAnnotationsForBook("public-book",owner) }.any { it.id == "own-cloud-note" })
            assertTrue(runBlocking { repo.getAnnotationsForBook("public-book",other) }.isEmpty())
            assertEquals(5040L, model.uiState.value.profileStats.wereadSeconds)
        } finally {
            vm?.viewModelScope?.cancel()
            runBlocking { prefs.clearAuthSession() }
            server.close()
        }
    }
}
