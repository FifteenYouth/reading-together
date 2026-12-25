package com.readingtogether.reader.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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
    val finishReading: Int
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
    val hasVerifiedReadingTime: Boolean = true
)

data class WeReadDailyEntry(
    val dateKey: String,
    val readSeconds: Long
)

data class WeReadReadInfo(
    val totalReadingTime: Long,
    val dailyEntries: List<WeReadDailyEntry>,
    val finishedDate: Long = 0L,
    val underlineCount: Int = 0,
    val reviewCount: Int = 0,
    val hasVerifiedTotal: Boolean = true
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
                            throw WeReadApiException(WeReadErrorKind.API, "微信读书返回异常（$code）", raw.take(200))
                        }

                        val json = try {
                            JSONObject(raw)
                        } catch (e: Exception) {
                            throw WeReadApiException(WeReadErrorKind.SCHEMA, "微信读书返回了无法识别的响应", e.message.orEmpty())
                        }

                        val errcode = optLong(json, "errcode")
                        if (errcode != null && errcode != 0L) {
                            throw mapError(errcode, json.optString("errmsg"))
                        }
                        return@withLock json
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

    suspend fun fetchUser(): WeReadUser {
        val j = call("/user")
        return WeReadUser(
            userVid = optString(j, "userVid"),
            name = optString(j, "name").ifBlank { "微信读书用户" },
            avatar = optString(j, "avatar"),
            signature = optString(j, "signature")
        )
    }

    suspend fun fetchShelf(): List<WeReadShelfBook> {
        val j = call("/shelf/sync")
        val arr = j.optJSONArray("books") ?: return emptyList()
        val out = mutableListOf<WeReadShelfBook>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val bookId = optString(o, "bookId")
            if (bookId.isBlank()) continue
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

    suspend fun fetchBookInfo(bookId: String): WeReadBookDetail {
        val j = call("/book/info", mapOf("bookId" to bookId))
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
        val finishTime = optLong(b, "finishTime") ?: 0L
        val rawProg = optDouble(b, "progress") ?: 0.0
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
            hasVerifiedReadingTime = readingTime != null || recordReadingTime != null
        )
    }

    suspend fun fetchReadInfo(bookId: String): WeReadReadInfo {
        val j = call("/book/readinfo", mapOf("bookId" to bookId))
        val detail = j.optJSONObject("readDetail")
        val dailySums = linkedMapOf<String, Long>()
        val dataArr = detail?.optJSONArray("data")
        if (dataArr != null) {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            }
            for (i in 0 until dataArr.length()) {
                val item = dataArr.optJSONObject(i) ?: continue
                val rawDate = optLong(item, "readDate") ?: continue
                val rawTime = optLong(item, "readTime")?.takeIf { it >= 0L } ?: continue
                val millis = if (rawDate > 100_000_000_000L) rawDate else rawDate * 1000L
                val dateKey = fmt.format(Date(millis))
                dailySums[dateKey] = (dailySums[dateKey] ?: 0L) + rawTime.coerceAtLeast(0L)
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
            underlineCount = (optLong(j, "underlineCount") ?: 0L).toInt(),
            reviewCount = (optLong(j, "reviewCount") ?: 0L).toInt(),
            hasVerifiedTotal = reported.isNotEmpty()
        )
    }

    suspend fun fetchBookmarks(bookId: String): List<WeReadBookmarkItem> {
        val j = call("/book/bookmarklist", mapOf("bookId" to bookId))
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
        val out = mutableListOf<WeReadBookmarkItem>()
        for (i in 0 until updatedArr.length()) {
            val u = updatedArr.optJSONObject(i) ?: continue
            val markText = optString(u, "markText")
            if (markText.isBlank()) continue
            val bmId = optString(u, "bookmarkId").ifBlank { "bm_${i}_${markText.hashCode()}" }
            val chUid = optLong(u, "chapterUid")
            val createSec = optLong(u, "createTime") ?: 0L
            out.add(
                WeReadBookmarkItem(
                    bookmarkId = bmId,
                    chapterUid = chUid,
                    chapterTitle = chUid?.let { chapterTitles[it] },
                    markText = markText,
                    range = optString(u, "range").takeIf { it.isNotBlank() },
                    createTime = if (createSec > 100_000_000_000L) createSec else createSec * 1000L
                )
            )
        }
        return out
    }

    /** 想法分页拉取（注意官方接口参数名为小写 bookid） */
    suspend fun fetchAllThoughts(bookId: String): List<WeReadThoughtItem> {
        val out = mutableListOf<WeReadThoughtItem>()
        var synckey = 0L
        for (page in 0 until 40) {
            val j = call(
                "/review/list/mine",
                mapOf("bookid" to bookId, "synckey" to synckey, "count" to 50)
            )
            val reviewsArr = j.optJSONArray("reviews")
                ?: throw WeReadApiException(WeReadErrorKind.SCHEMA, "微信读书未返回完整想法列表")
            for (i in 0 until reviewsArr.length()) {
                val wrapper = reviewsArr.optJSONObject(i) ?: continue
                val r = wrapper.optJSONObject("review") ?: wrapper
                val content = optString(r, "content")
                if (content.isBlank()) continue
                val id = optString(r, "reviewId").ifBlank { "rv_${page}_${i}_${content.hashCode()}" }
                val createSec = optLong(r, "createTime") ?: 0L
                out.add(
                    WeReadThoughtItem(
                        reviewId = id,
                        content = content,
                        abstractText = optString(r, "abstract").takeIf { it.isNotBlank() },
                        range = optString(r, "range").takeIf { it.isNotBlank() },
                        chapterUid = optLong(r, "chapterUid"),
                        chapterName = optString(r, "chapterName").takeIf { it.isNotBlank() },
                        createTime = if (createSec > 100_000_000_000L) createSec else createSec * 1000L
                    )
                )
            }
            val hasMore = (optLong(j, "hasMore") ?: 0L) != 0L
            val nextKey = optLong(j, "synckey")
            if (!hasMore) return out
            if (nextKey == null || nextKey == synckey) throw WeReadApiException(
                WeReadErrorKind.SCHEMA, "微信读书想法分页不完整，已保留旧记录")
            synckey = nextKey
        }
        throw WeReadApiException(WeReadErrorKind.API, "微信读书想法尚未读取完整，已保留旧记录")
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
                "$errcode: $errmsg"
            )
            authHint.containsMatchIn(errmsg) || errcode == -2010L || errcode == 401L -> WeReadApiException(
                WeReadErrorKind.AUTH,
                "微信读书连接已失效，请重新配置 API Key",
                "$errcode: $errmsg"
            )
            else -> WeReadApiException(
                WeReadErrorKind.API,
                errmsg.ifBlank { "这次没取到微信读书数据" },
                "$errcode: $errmsg"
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
            is Number -> raw.toLong()
            is String -> raw.trim().toLongOrNull() ?: raw.trim().toDoubleOrNull()?.toLong()
            else -> null
        }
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
