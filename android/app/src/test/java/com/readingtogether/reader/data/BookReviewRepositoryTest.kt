package com.readingtogether.reader.data

import android.app.Application
import android.net.Uri
import com.readingtogether.reader.reader.parser.LocalBookRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class BookReviewRepositoryTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private suspend fun local(title: String): BookItem {
        val source = File(app.cacheDir, "$title.txt").apply { writeText("书名：$title\n作者：测试\n第一章\n离线书籍真实测试正文。") }
        return LocalBookRepository(app).importPrivateFromUri(Uri.fromFile(source), emptyList()).getOrThrow()
    }

    @Test fun privateReviewsPersistSeparatelyAndRejectPublicOrCrossBookWrites() = runBlocking {
        val book = local("本机书甲")
        val other = local("本机书乙")
        val repo = ReviewRepository(app)
        val short = repo.createReview(book, ReviewKind.SHORT, "", "📖".repeat(500))
        val long = repo.createReview(book, ReviewKind.LONG, "书后札记", "首段。\n\n次段。")
        assertTrue(short.isLocal && short.isMine)
        assertEquals("local-device", short.authorId)
        assertEquals("我", short.authorName)
        assertNull(short.authorAvatarUrl)
        assertEquals(500, BookReviewValidation.length(short.content))
        assertTrue(runCatching { repo.createReview(book, ReviewKind.SHORT, "", "📖".repeat(501)) }.isFailure)
        assertTrue(runCatching { repo.createReview(book, ReviewKind.LONG, "", "长评缺少标题") }.isFailure)
        assertTrue(runCatching { repo.createReview(book, ReviewKind.LONG, "题".repeat(121), "内容") }.isFailure)
        assertTrue(runCatching { repo.createReview(book, ReviewKind.SHORT, "", "内容\u0000") }.isFailure)
        assertTrue(runCatching { repo.createReview(book, ReviewKind.LONG, "标题", "字".repeat(12001)) }.isFailure)
        assertEquals(BookReviewPage(), repo.listReviews(other))
        assertTrue(runCatching { repo.updateReview(other, long.id, ReviewKind.LONG, "冒改", "不同书") }.isFailure)
        assertTrue(runCatching { repo.deleteReview(other, short.id) }.isFailure)
        // A genuine shared edition must not be used as a local fallback even if its id/path is identical.
        val remote = book.copy(isPrivateImport = false, isRemoteBook = true)
        assertTrue(runCatching { repo.listReviews(remote) }.isFailure)
        assertTrue(runCatching { repo.createReview(remote, ReviewKind.SHORT, "", "禁止伪本地公共点评") }.isFailure)
        assertTrue(runCatching { repo.listReviews(book.copy(id = "../outside")) }.isFailure)
        val saved = File(app.filesDir, "dengye_books/${book.id}/reviews.json")
        assertTrue(saved.isFile)
        assertTrue(saved.readText().contains("书后札记"))
        // Legacy offline edition retains local scope and original author identity when reopened.
        val legacy = book.copy(isPrivateImport = false, isRemoteBook = false)
        val reopened = ReviewRepository(app)
        val first = reopened.listReviews(legacy, limit = 1)
        assertEquals(1, first.shortCount); assertEquals(1, first.longCount)
        assertEquals(1, first.nextOffset)
        val second = reopened.listReviews(book, offset = 1, limit = 1)
        assertNotEquals(first.reviews.single().id, second.reviews.single().id)
        assertNull(second.nextOffset)
        assertEquals(listOf(short.id), reopened.listReviews(book, ReviewKind.SHORT).reviews.map { it.id })
        val edited = reopened.updateReview(book, long.id, ReviewKind.LONG, "修订札记", "保留作者和段落。\n下一段。")
        assertEquals(long.createdAt, edited.createdAt); assertEquals(long.authorId, edited.authorId)
        assertTrue(edited.updatedAt >= long.updatedAt)
        val durable = ReviewRepository(app).listReviews(book, ReviewKind.LONG).reviews.single()
        assertEquals(edited, durable)
        reopened.deleteReview(book, short.id)
        assertEquals(0, reopened.listReviews(book).shortCount)
        LocalBookRepository(app).deleteLocalBookFiles(book.id)
        assertFalse(saved.exists())
        assertEquals(BookReviewPage(), reopened.listReviews(book))
    }

    @Test fun reviewHttpClientUsesBookScopedAuthenticatedCallsAndNeverFakesOlderServerSuccess() = runBlocking {
        val mode = AtomicInteger(0)
        val requests = CopyOnWriteArrayList<LoopbackJsonServer.Call>()
        val bookId = "bk fixture"
        val route = "/api/books/bk%20fixture/reviews"
        fun review(kind: String = "short", content: String = "真实点评", returnedBook: String = bookId): JSONObject = JSONObject().apply {
            put("id", "rv_test"); put("bookId", returnedBook); put("kind", kind)
            put("title", if (kind == "long") "长评标题" else ""); put("content", content)
            put("authorId", "server-user"); put("authorName", "服务端书友"); put("authorInitial", "服")
            put("authorAccentLamp", "pine"); put("authorAvatarUrl", "/api/avatars/demo.png"); put("isMine", true)
            put("createdAt", 1700000000000L); put("updatedAt", 1700000001000L)
        }
        val server = LoopbackJsonServer { request ->
            requests.add(request)
            when {
                mode.get() == 1 -> 404 to """{"error":"not_found","message":"未找到接口"}"""
                request.path == "/api/books/bk%20fixture/reading-stats" -> 200 to """{"readerSeconds":71,"wereadSeconds":22}"""
                request.method == "GET" && request.path == route -> {
                    val item = review(returnedBook = if (mode.get() == 2) "another-book" else bookId)
                    200 to JSONObject().put("reviews", org.json.JSONArray().put(item)).put("shortCount", 2)
                        .put("longCount", 1).put("nextOffset", 1).toString()
                }
                request.method == "POST" && request.path == route -> 201 to JSONObject().put("review", review(content = "真实点评")).toString()
                request.method == "PUT" && request.path == "$route/rv_test" -> 200 to JSONObject().put("review", review("long", "两段。\n第二段。")).toString()
                request.method == "DELETE" && request.path == "$route/rv_test" -> 204 to ""
                else -> 404 to """{"error":"book_not_found","message":"未找到该书籍"}"""
            }
        }
        try {
            val client = DengyeApiClient(server.url, "fixture-token")
            val page = client.fetchBookReviews(bookId, ReviewKind.SHORT, limit = 1)
            assertEquals(2, page.shortCount); assertEquals(1, page.longCount); assertEquals(1, page.nextOffset)
            assertEquals("服务端书友", page.reviews.single().authorName)
            assertTrue(page.reviews.single().isMine); assertFalse(page.reviews.single().isLocal)
            assertTrue(requests.last().rawTarget.contains("kind=short")); assertTrue(requests.last().rawTarget.contains("limit=1"))
            val short = client.createBookReview(bookId, ReviewKind.SHORT, "", "真实点评")
            val posted = JSONObject(requests.last().body.decodeToString())
            assertEquals(setOf("kind", "title", "content"), posted.keys().asSequence().toSet())
            assertEquals("server-user", short.authorId)
            val edited = client.updateBookReview(bookId, short.id, ReviewKind.LONG, "长评标题", "两段。\n第二段。")
            assertEquals(ReviewKind.LONG, edited.kind); assertEquals(short.id, edited.id)
            assertEquals("PUT", requests.last().method)
            client.deleteBookReview(bookId, short.id)
            assertEquals("DELETE", requests.last().method)
            assertEquals(BookReadingTime(71, 22), client.fetchBookReadingStats(bookId))
            assertTrue(requests.all { it.hasAuthorization })
            val before = requests.size
            val noAuth = runCatching { DengyeApiClient(server.url).fetchBookReviews(bookId) }.exceptionOrNull() as DengyeApiException
            assertEquals(401, noAuth.statusCode); assertEquals(before, requests.size)
            assertTrue(runCatching { client.createBookReview(bookId, ReviewKind.SHORT, "", " ") }.isFailure)
            assertEquals(before, requests.size)
            mode.set(1)
            val old = runCatching { client.fetchBookReviews(bookId) }.exceptionOrNull() as DengyeApiException
            assertEquals("review_api_unavailable", old.errorCode)
            assertTrue(runCatching { client.createBookReview(bookId, ReviewKind.SHORT, "", "不应假装发布") }.isFailure)
            assertTrue(runCatching { client.fetchBookReadingStats(bookId) }.isFailure)
            mode.set(2)
            val wrongBook = runCatching { client.fetchBookReviews(bookId) }.exceptionOrNull() as DengyeApiException
            assertEquals("invalid_review_response", wrongBook.errorCode)
        } finally { server.close() }
    }
}
