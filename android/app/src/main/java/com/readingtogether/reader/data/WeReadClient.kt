package com.readingtogether.reader.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

enum class WeReadErrorKind { AUTH, NETWORK, RATE_LIMIT, API, SCHEMA }

class WeReadApiException(
    val kind: WeReadErrorKind,
    val friendlyMessage: String,
    val detail: String = ""
) : Exception(friendlyMessage)

data class WeReadUser(
    val userVid: String,
    val name: String,
    val avatar: String,
    val signature: String
)

data class WeReadShelfBook(
    val bookId: String,
    val title: String,
    val author: String,
    val cover: String,
    val category: String,
    val readUpdateTime: Long,
    val finishReading: Int,
    val knownUnderlineCount: Int? = null,
    val knownReviewCount: Int? = null,
    val fromNotebook: Boolean = false
)

data class WeReadBookDetail(
    val bookId: String,
    val title: String,
    val author: String,
    val translator: String,
    val cover: String,
    val intro: String,
    val publisher: String,
    val wordCount: Long,
    val newRating: Int
)

data class WeReadProgress(
    val progress: Float,
    val chapterUid: Long?,
    val chapterOffset: Int?,
    val readingTime: Long,
    val recordReadingTime: Long,
    val updateTime: Long,
    val finishTime: Long = 0L,
    val hasVerifiedReadingTime: Boolean = true,
    val hasVerifiedProgress: Boolean = true
)

data class WeReadDailyEntry(
    val dateKey: String,
    val readSeconds: Long
)

data class WeReadReadInfo(
    val totalReadingTime: Long,
    val dailyEntries: List<WeReadDailyEntry>,
    val finishedDate: Long = 0L,
    val underlineCount: Int? = null,
    val reviewCount: Int? = null,
    val hasVerifiedTotal: Boolean = true,
    val readingProgress: Float? = null,
    val dailyAvailable: Boolean = false
)

data class WeReadBookmarkItem(
    val bookmarkId: String,
    val chapterUid: Long?,
    val chapterTitle: String?,
    val markText: String,
    val range: String?,
    val createTime: Long
)

data class WeReadThoughtItem(
    val reviewId: String,
    val content: String,
    val abstractText: String?,
    val range: String?,
    val chapterUid: Long?,
    val chapterName: String?,
    val createTime: Long
)

/** Valid rows are retained even when a later page or malformed row means
 * the response cannot safely replace an earlier complete import. */
data class WeReadBatch<T>(
    val items: List<T>,
    val complete: Boolean,
    val returnedCount: Int,
    val reportedCount: Int? = null,
    val warning: String? = null
)

data class WeReadPersonalBookIndex(
    val books: List<WeReadShelfBook>,
    val complete: Boolean,
    val warnings: List<String> = emptyList()
)

data class WeReadSearchBook(
    val bookId: String,
    val title: String,
    val author: String,
    val translator: String,
    val publisher: String,
    val cover: String,
    val intro: String,
    val newRating: Int
)

/**
 * 纯原生 Kotlin 微信读书 Agent API Gateway 客户端：
 * - 与归档项目 web/lib/weread/client.ts 保持协议完全一致
 * - 使用 Mutex 串行化请求，间隔 >= 1050ms，避免触发网关限流
 * - 零新增第三方依赖（HttpURLConnection + org.json）
 */
class WeReadClient(
    private val apiKey: String,
    private val gatewayUrl: String = StoredPrefs.DEFAULT_WEREAD_GATEWAY,
    private val skillVersion: String = "1.0.7"
) {
    private val rateMutex = Mutex()
    private var lastRequestAtMs = 0L

    private suspend fun call(apiName: String, params: Map<String, Any?> = emptyMap()): JSONObject =
        withContext(Dispatchers.IO) {
            rateMutex.withLock {
                val payload = JSONObject().apply {
                    put("api_name", apiName)
                    params.forEach { (k, v) -> if (v != null) put(k, v) }
                    put("skill_version", skillVersion)
                }.toString()

                val retryStatuses = setOf(429, 500, 502, 503, 504)
                val backoffs = longArrayOf(1000L, 3500L)
                var lastErr: WeReadApiException? = null

                for (attempt in 0..backoffs.size) {
                    val waitMs = lastRequestAtMs + 1050L - System.currentTimeMillis()
                    if (waitMs > 0L) delay(waitMs)
                    lastRequestAtMs = System.currentTimeMillis()

                    val conn = try {
                        (URL(gatewayUrl.trim().ifBlank { StoredPrefs.DEFAULT_WEREAD_GATEWAY }).openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"
                            // Do not forward a personal bearer token to an
                            // unexpected redirect destination.
                            instanceFollowRedirects = false
                            connectTimeout = 10_000
                            readTimeout = 15_000
                            doOutput = true
                            doInput = true
                            useCaches = false
                            setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                            setRequestProperty("Accept", "application/json")
                        }
                    } catch (e: Exception) {
                        lastErr = WeReadApiException(WeReadErrorKind.NETWORK, "微信读书暂时无法连接，请检查网络", e.message.orEmpty())
                        if (attempt < backoffs.size) {
                            delay(backoffs[attempt])
                            continue
                        }
                        throw lastErr
                    }

                    try {
                        val bytes = payload.toByteArray(Charsets.UTF_8)
                        conn.outputStream.use { it.write(bytes) }
                        val code = conn.responseCode
                        if (code == 401 || code == 403) {
                            throw WeReadApiException(
                                WeReadErrorKind.AUTH,
                                "API Key 无效或已过期，请检查后重试",
                                "HTTP $code"
                            )
                        }
                        if (code in retryStatuses) {
                            lastErr = WeReadApiException(
                                kind = if (code == 429) WeReadErrorKind.RATE_LIMIT else WeReadErrorKind.NETWORK,
                                friendlyMessage = if (code == 429) "请求过于频繁，稍后自动重试" else "微信读书暂时没有回应，稍后重试",
                                detail = "HTTP $code"
                            )
                            if (attempt < backoffs.size) {
                                delay(backoffs[attempt])
                                continue
                            }
                            throw lastErr
                        }

                        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                        val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                        if (code !in 200..299) {
                            throw WeReadApiException(WeReadErrorKind.API, "微信读书返回异常（HTTP $code）", "HTTP $code · $apiName")
                        }

                        val json = try {
                            JSONObject(raw)
                        } catch (e: Exception) {
                            throw WeReadApiException(WeReadErrorKind.SCHEMA, "微信读书返回了无法识别的响应", e.message.orEmpty())
                        }

                        return@withLock checkedPayload(apiName, json)
                    } catch (e: WeReadApiException) {
                        if (e.kind == WeReadErrorKind.AUTH || e.kind == WeReadErrorKind.SCHEMA || e.kind == WeReadErrorKind.API) {
                            throw e
                        }
                        lastErr = e
                        if (attempt < backoffs.size) {
                            delay(backoffs[attempt])
                            continue
                        }
                        throw e
                    } catch (e: IOException) {
                        lastErr = WeReadApiException(WeReadErrorKind.NETWORK, "网络连接中断，请稍后再试", e.message.orEmpty())
                        if (attempt < backoffs.size) {
                            delay(backoffs[attempt])
                            continue
                        }
                        throw lastErr
                    } finally {
                        conn.disconnect()
                    }
                }
                throw lastErr ?: WeReadApiException(WeReadErrorKind.NETWORK, "同步失败，请稍后重试")
            }
        }

    /** Tencent returns endpoint fields at the top level. A configured proxy
     * may wrap exactly that payload in a successful JSON data envelope; do not
     * mistake the envelope or a failed status for verified empty data. */
    private fun checkedPayload(apiName: String, root: JSONObject): JSONObject {
        fun validate(j: JSONObject) {
            if (j.has("errcode") && !j.isNull("errcode")) {
                val code = optLong(j, "errcode") ?: schema("错误码格式无效")
                if (code != 0L) throw mapError(code, j.optString("errmsg"))
            }
        }
        validate(root)
        val wrapperCode = optLong(root, "code")
        val looksLikeEnvelope = root.has("data") || root.has("success") ||
            root.has("message") || root.has("error")
        if (root.opt("success") == false || (looksLikeEnvelope && wrapperCode != null && wrapperCode != 0L))
            throw WeReadApiException(WeReadErrorKind.API, "微信读书返回失败状态，未导入", apiName)
        val expected = when (apiName) {
            "/user" -> setOf("userVid", "vid")
            "/shelf/sync", "/user/notebooks" -> setOf("books")
            "/book/getprogress" -> setOf("book", "bookId")
            "/book/readinfo" -> setOf("readingTime", "readDetail", "readingProgress", "underlineCount", "reviewCount", "showDetail")
            "/book/bookmarklist" -> setOf("updated")
            "/review/list/mine" -> setOf("reviews")
            "/store/search" -> setOf("results")
            "/book/info" -> setOf("bookId", "title")
            else -> emptySet()
        }
        if (expected.any(root::has)) return root
        val wrapped = root.optJSONObject("data")
        if (wrapped != null) {
            val code = optLong(root, "code")
            val explicitSuccess = optLong(root, "errcode") == 0L || code == 0L ||
                (root.opt("success") == true && code == null)
            if ((code != null && code != 0L) || root.opt("success") == false)
                throw WeReadApiException(WeReadErrorKind.API, "微信读书网关返回失败状态", apiName)
            validate(wrapped)
            if (explicitSuccess && expected.any(wrapped::has)) return wrapped
        }
        return root
    }

    private fun schema(message: String): Nothing = throw WeReadApiException(WeReadErrorKind.SCHEMA, message)

    private fun verifyBookId(expected: String, vararg values: JSONObject?) {
        for (value in values) {
            val actual = optString(value, "bookId")
            if (actual.isNotBlank() && actual != expected) schema("微信读书返回了另一版本的记录，未导入")
        }
    }

    suspend fun fetchUser(): WeReadUser {
        val j = call("/user")
        val id = optString(j, "userVid").ifBlank { optString(j, "vid") }
        if (id.isBlank()) schema("微信读书未返回当前用户身份，不能确认连接")
        return WeReadUser(
            userVid = id,
            name = optString(j, "name").ifBlank { "微信读书用户" },
            avatar = optString(j, "avatar"),
            signature = optString(j, "signature")
        )
    }

    suspend fun fetchShelf(): List<WeReadShelfBook> {
        val j = call("/shelf/sync")
        val arr = j.optJSONArray("books") ?: schema("微信读书未返回书架列表")
        val out = mutableListOf<WeReadShelfBook>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: schema("微信读书书架条目格式不完整")
            val bookId = optString(o, "bookId")
            if (bookId.isBlank() || optString(o, "title").isBlank()) schema("微信读书书架条目标识缺失")
            out.add(
                WeReadShelfBook(
                    bookId = bookId,
                    title = optString(o, "title"),
                    author = optString(o, "author"),
                    cover = optString(o, "cover"),
                    category = optString(o, "category"),
                    readUpdateTime = optLong(o, "readUpdateTime") ?: 0L,
                    finishReading = (optLong(o, "finishReading") ?: 0L).toInt()
                )
            )
        }
        return out
    }

    /** /user/notebooks contains personal record IDs, including books no
     * longer on the WeRead shelf. Notebook counts are NOT textual exports. */
    suspend fun fetchNotebooks(): WeReadBatch<WeReadShelfBook> {
        val out = linkedMapOf<String, WeReadShelfBook>()
        val cursors = hashSetOf<Long>()
        var cursor: Long? = null
        var expected: Int? = null
        var malformed = false
        repeat(80) {
            val j = try { call("/user/notebooks", mapOf("count" to 100, "lastSort" to cursor)) }
            catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                if (out.isEmpty()) throw failure
                return WeReadBatch(out.values.toList(), false, out.size, expected, "个人笔记本分页未取全")
            }
            val arr = j.optJSONArray("books")
                ?: return WeReadBatch(out.values.toList(), false, out.size, expected, "个人笔记本列表不可核实")
            expected = optCount(j, "totalBookCount") ?: expected
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i)
                val book = row?.optJSONObject("book")
                val id = optString(row, "bookId")
                if (row == null || book == null || id.isBlank()) { malformed = true; continue }
                verifyBookId(id, book)
                val title = optString(book, "title")
                if (title.isBlank()) { malformed = true; continue }
                out[id] = WeReadShelfBook(id, title, optString(book, "author"), optString(book, "cover"),
                    optString(book, "category"), optLong(row, "sort") ?: 0L,
                    (optLong(row, "markedStatus") ?: 0L).toInt(),
                    knownUnderlineCount = optCount(row, "noteCount"), knownReviewCount = optCount(row, "reviewCount"),
                    fromNotebook = true)
            }
            val more = flag(j, "hasMore")
            if (j.has("hasMore") && more == null) malformed = true
            if (more != true) {
                val complete = !malformed && (expected == null || out.size >= expected!!)
                return WeReadBatch(out.values.toList(), complete, out.size, expected,
                    if (complete) null else "个人笔记本部分条目缺失")
            }
            val next = optLong(arr.optJSONObject(arr.length() - 1), "sort")
            if (next == null || !cursors.add(next))
                return WeReadBatch(out.values.toList(), false, out.size, expected, "个人笔记本分页游标无效")
            cursor = next
        }
        return WeReadBatch(out.values.toList(), false, out.size, expected, "个人笔记本尚未读取完整")
    }

    suspend fun fetchPersonalBookIndex(): WeReadPersonalBookIndex {
        var firstFailure: Exception? = null
        val shelf = try { fetchShelf() }
            catch (c: CancellationException) { throw c }
            catch (e: Exception) { firstFailure = e; null }
        val notes = try { fetchNotebooks() }
            catch (c: CancellationException) { throw c }
            catch (e: Exception) { if (firstFailure == null) firstFailure = e; null }
        if (shelf == null && notes == null) throw firstFailure
            ?: WeReadApiException(WeReadErrorKind.NETWORK, "未读取到个人记录")
        val merged = linkedMapOf<String, WeReadShelfBook>()
        for (book in shelf.orEmpty()) merged[book.bookId] = book
        for (record in notes?.items.orEmpty()) {
            val previous = merged[record.bookId]
            merged[record.bookId] = previous?.copy(
                knownUnderlineCount = record.knownUnderlineCount, knownReviewCount = record.knownReviewCount,
                fromNotebook = true, readUpdateTime = maxOf(previous.readUpdateTime, record.readUpdateTime)
            ) ?: record
        }
        return WeReadPersonalBookIndex(merged.values.toList(), shelf != null && notes?.complete == true,
            listOfNotNull(if (shelf == null) "个人书架暂不可用" else null,
                if (notes == null) "个人笔记本暂不可用" else notes.warning))
    }

    suspend fun fetchBookInfo(bookId: String): WeReadBookDetail {
        val j = call("/book/info", mapOf("bookId" to bookId))
        verifyBookId(bookId, j)
        return WeReadBookDetail(
            bookId = optString(j, "bookId").ifBlank { bookId },
            title = optString(j, "title"),
            author = optString(j, "author"),
            translator = optString(j, "translator"),
            cover = optString(j, "cover"),
            intro = optString(j, "intro"),
            publisher = optString(j, "publisher"),
            wordCount = optLong(j, "wordCount") ?: 0L,
            newRating = (optLong(j, "newRating") ?: 0L).toInt()
        )
    }

    suspend fun fetchProgress(bookId: String): WeReadProgress? {
        val j = call("/book/getprogress", mapOf("bookId" to bookId))
        val b = j.optJSONObject("book") ?: return null
        verifyBookId(bookId, j, b)
        val finishTime = optLong(b, "finishTime") ?: 0L
        val reportedProgress = optDouble(b, "progress")?.takeIf { it.isFinite() && it in 0.0..100.0 }
        val rawProg = reportedProgress ?: 0.0
        val clamped = if (finishTime > 0L && rawProg <= 0.0) 100f else rawProg.toFloat().coerceIn(0f, 100f)
        val readingTime = optLong(b, "readingTime")?.takeIf { it >= 0L }
        val recordReadingTime = optLong(b, "recordReadingTime")?.takeIf { it >= 0L }
        return WeReadProgress(
            progress = clamped,
            chapterUid = optLong(b, "chapterUid"),
            chapterOffset = optLong(b, "chapterOffset")?.toInt(),
            readingTime = readingTime ?: 0L,
            recordReadingTime = recordReadingTime ?: 0L,
            updateTime = optLong(b, "updateTime") ?: 0L,
            finishTime = finishTime,
            hasVerifiedReadingTime = readingTime != null || recordReadingTime != null,
            hasVerifiedProgress = reportedProgress != null || finishTime > 0L
        )
    }

    suspend fun fetchReadInfo(bookId: String): WeReadReadInfo {
        val j = call("/book/readinfo", mapOf("bookId" to bookId))
        val detail = j.optJSONObject("readDetail")
        verifyBookId(bookId, j, detail)
        val dailySums = linkedMapOf<String, Long>()
        // Explicitly unavailable detail must not be read as a zero-day report.
        // A legacy response may omit the flag but still include actual rows.
        val dataArr = detail?.optJSONArray("data").takeUnless { flag(j, "showDetail") == false }
        if (dataArr != null) {
            for (i in 0 until dataArr.length()) {
                val item = dataArr.optJSONObject(i) ?: continue
                val rawDate = optLong(item, "readDate") ?: continue
                val rawTime = optLong(item, "readTime")?.takeIf { it >= 0L } ?: continue
                val millis = if (rawDate > 100_000_000_000L) rawDate else rawDate * 1000L
                val dateKey = runCatching { readingDateKey(millis) }.getOrNull()?.takeIf(::isReadingDateKey) ?: continue
                // The official endpoint provides one total per calendar day.
                // Repeated instances of the same day must not double count.
                dailySums[dateKey] = maxOf(dailySums[dateKey] ?: 0L, rawTime)
            }
        }
        // Explicit lifetime fields are required. A partial daily history
        // cannot prove cumulative time for this edition.
        val reported = listOfNotNull(optLong(detail, "totalReadingTime"), optLong(j, "readingTime"))
            .filter { it >= 0L }
        val total = reported.maxOrNull() ?: 0L
        return WeReadReadInfo(
            totalReadingTime = total.coerceAtLeast(0L),
            dailyEntries = dailySums.entries.map { WeReadDailyEntry(it.key, it.value) },
            finishedDate = optLong(j, "finishedDate") ?: 0L,
            underlineCount = optCount(j, "underlineCount"),
            reviewCount = optCount(j, "reviewCount"),
            hasVerifiedTotal = reported.isNotEmpty(),
            readingProgress = optDouble(j, "readingProgress")?.takeIf { it.isFinite() && it in 0.0..100.0 }?.toFloat(),
            dailyAvailable = dataArr != null
        )
    }

    suspend fun fetchBookmarks(bookId: String): WeReadBatch<WeReadBookmarkItem> {
        val j = call("/book/bookmarklist", mapOf("bookId" to bookId))
        verifyBookId(bookId, j, j.optJSONObject("book"))
        val chapterTitles = mutableMapOf<Long, String>()
        val chArr = j.optJSONArray("chapters")
        if (chArr != null) {
            for (i in 0 until chArr.length()) {
                val c = chArr.optJSONObject(i) ?: continue
                val uid = optLong(c, "chapterUid") ?: continue
                val title = optString(c, "title")
                if (title.isNotBlank()) chapterTitles[uid] = title
            }
        }

        val updatedArr = j.optJSONArray("updated")
            ?: throw WeReadApiException(WeReadErrorKind.SCHEMA, "微信读书未返回完整划线列表")
        val out = linkedMapOf<String, WeReadBookmarkItem>()
        var incomplete = false
        for (i in 0 until updatedArr.length()) {
            val u = updatedArr.optJSONObject(i)
            if (u == null) { incomplete = true; continue }
            verifyBookId(bookId, u)
            if (optLong(u, "type") == 0L) continue // provider filters bookmarks, not textual underlines
            val markText = optString(u, "markText")
            val bmId = optString(u, "bookmarkId")
            if (markText.isBlank() || bmId.isBlank()) { incomplete = true; continue }
            val chUid = optLong(u, "chapterUid")
            val createSec = optLong(u, "createTime") ?: 0L
            out[bmId] = WeReadBookmarkItem(
                    bookmarkId = bmId,
                    chapterUid = chUid,
                    chapterTitle = chUid?.let { chapterTitles[it] },
                    markText = markText,
                    range = optString(u, "range").takeIf { it.isNotBlank() },
                    createTime = if (createSec > 100_000_000_000L) createSec else createSec * 1000L
                )
        }
        return WeReadBatch(out.values.toList(), !incomplete, out.size,
            warning = if (incomplete) "划线列表有缺失或格式异常的条目" else null)
    }

    /** 想法分页拉取（注意官方接口参数名为小写 bookid） */
    suspend fun fetchAllThoughts(bookId: String): WeReadBatch<WeReadThoughtItem> {
        val out = linkedMapOf<String, WeReadThoughtItem>()
        val seenIds = hashSetOf<String>()
        val cursors = hashSetOf(0L)
        var synckey = 0L
        var totalCount: Int? = null
        var malformed = false
        fun result(complete: Boolean, warning: String? = null) = WeReadBatch(
            out.values.toList(), complete, seenIds.size, totalCount, warning)
        repeat(80) {
            val j = try { call("/review/list/mine", mapOf("bookid" to bookId, "synckey" to synckey, "count" to 50)) }
            catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                if (seenIds.isEmpty()) throw failure
                return result(false, "部分想法分页未取到")
            }
            verifyBookId(bookId, j)
            totalCount = optCount(j, "totalCount") ?: totalCount
            val reviewsArr = j.optJSONArray("reviews") ?: return result(false, "想法列表未返回")
            for (i in 0 until reviewsArr.length()) {
                val wrapper = reviewsArr.optJSONObject(i)
                if (wrapper == null) { malformed = true; continue }
                val r = wrapper.optJSONObject("review") ?: wrapper
                verifyBookId(bookId, r)
                val id = optString(r, "reviewId")
                if (id.isBlank()) { malformed = true; continue }
                seenIds.add(id)
                val content = optString(r, "content")
                // Rating-only reviews have no text to import, but are still
                // real records toward the provider's reported total.
                if (content.isBlank()) continue
                val createSec = optLong(r, "createTime") ?: 0L
                out[id] = WeReadThoughtItem(
                    reviewId = id, content = content,
                    abstractText = optString(r, "abstract").takeIf { value -> value.isNotBlank() },
                    range = optString(r, "range").takeIf { value -> value.isNotBlank() },
                    chapterUid = optLong(r, "chapterUid"),
                    chapterName = optString(r, "chapterName").takeIf { value -> value.isNotBlank() },
                    createTime = if (createSec > 100_000_000_000L) createSec else createSec * 1000L
                )
            }
            val hasMore = flag(j, "hasMore")
            if (j.has("hasMore") && hasMore == null) malformed = true
            if (hasMore != true) {
                val complete = !malformed && (totalCount == null || seenIds.size >= totalCount!!)
                return result(complete, if (complete) null else "个人想法返回条数不足或有异常条目")
            }
            val nextKey = optLong(j, "synckey")
            if (nextKey == null || !cursors.add(nextKey)) return result(false, "微信读书想法分页游标无效")
            synckey = nextKey
        }
        return result(false, "微信读书想法尚未读取完整")
    }

    suspend fun searchStore(keyword: String): List<WeReadSearchBook> {
        val clean = keyword.trim()
        if (clean.isEmpty()) return emptyList()
        val j = call(
            "/store/search",
            mapOf("keyword" to clean, "scope" to 10, "context" to "图书信息刮削")
        )
        val results = j.optJSONArray("results") ?: return emptyList()
        val seen = linkedSetOf<String>()
        val out = mutableListOf<WeReadSearchBook>()
        for (i in 0 until results.length()) {
            val group = results.optJSONObject(i) ?: continue
            val booksArr = group.optJSONArray("books") ?: continue
            for (k in 0 until booksArr.length()) {
                val item = booksArr.optJSONObject(k) ?: continue
                val info = item.optJSONObject("bookInfo") ?: continue
                val bookId = optString(info, "bookId")
                if (bookId.isBlank() || !seen.add(bookId)) continue
                out.add(
                    WeReadSearchBook(
                        bookId = bookId,
                        title = optString(info, "title"),
                        author = optString(info, "author"),
                        translator = optString(info, "translator"),
                        publisher = optString(info, "publisher"),
                        cover = optString(info, "cover"),
                        intro = optString(info, "intro"),
                        newRating = (optLong(item, "newRating") ?: optLong(info, "newRating") ?: 0L).toInt()
                    )
                )
            }
        }
        return out
    }

    private fun mapError(errcode: Long, errmsg: String): WeReadApiException {
        val rateHint = Regex("(频繁|限流|frequen|rate)", RegexOption.IGNORE_CASE)
        val authHint = Regex("(key|token|鉴权|授权|登录|失效|过期|unauthor|invalid)", RegexOption.IGNORE_CASE)
        return when {
            rateHint.containsMatchIn(errmsg) -> WeReadApiException(
                WeReadErrorKind.RATE_LIMIT,
                "同步太频繁了，过一会儿再试",
                "errcode $errcode"
            )
            authHint.containsMatchIn(errmsg) || errcode == -2010L || errcode == 401L -> WeReadApiException(
                WeReadErrorKind.AUTH,
                "微信读书连接已失效，请重新配置 API Key",
                "errcode $errcode"
            )
            else -> WeReadApiException(
                WeReadErrorKind.API,
                "微信读书返回错误（$errcode），请检查连接后重试",
                "errcode $errcode"
            )
        }
    }

    private fun optString(obj: JSONObject?, key: String): String {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return ""
        return obj.optString(key, "").trim()
    }

    private fun optLong(obj: JSONObject?, key: String): Long? {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return null
        val raw = obj.opt(key) ?: return null
        return when (raw) {
            is Number, is String -> try { raw.toString().trim().toBigDecimal().longValueExact() }
                catch (_: Exception) { null }
            else -> null
        }
    }

    private fun optCount(obj: JSONObject?, key: String): Int? =
        optLong(obj, key)?.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt()

    private fun flag(obj: JSONObject, key: String): Boolean? = when (val raw = obj.opt(key)) {
        is Boolean -> raw
        is String -> when (raw.trim().lowercase(Locale.ROOT)) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
        }
        is Number -> optLong(obj, key)?.let { it != 0L }
        else -> null
    }

    private fun optDouble(obj: JSONObject?, key: String): Double? {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return null
        val raw = obj.opt(key) ?: return null
        return when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull()
            else -> null
        }
    }

    companion object {
        private val coverBitmapCache = LruCache<String, Bitmap>(32)

        fun normalizeCoverUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("http://", ignoreCase = true)) {
                "https://" + trimmed.substring(7)
            } else trimmed
        }

        suspend fun downloadCoverBytes(rawUrl: String, preferHighRes: Boolean = true): ByteArray? =
            withContext(Dispatchers.IO) {
                val base = normalizeCoverUrl(rawUrl)
                if (base.isEmpty()) return@withContext null
                val candidates = if (preferHighRes && base.contains("/s_")) {
                    listOf(base.replace("/s_", "/t6_"), base)
                } else listOf(base)

                for (candidate in candidates) {
                    val bytes = fetchRawBytes(candidate)
                    if (bytes != null && bytes.isNotEmpty()) return@withContext bytes
                }
                null
            }

        suspend fun loadThumbnailBitmap(rawUrl: String): Bitmap? = withContext(Dispatchers.IO) {
            val key = normalizeCoverUrl(rawUrl)
            if (key.isEmpty()) return@withContext null
            coverBitmapCache.get(key)?.let { return@withContext it }
            val bytes = downloadCoverBytes(key, preferHighRes = false) ?: return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 260) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return@withContext null
            coverBitmapCache.put(key, bmp)
            bmp
        }

        private fun fetchRawBytes(urlStr: String): ByteArray? = runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 12_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DengyeReader/1.0")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { it.readBytes() }
                } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
