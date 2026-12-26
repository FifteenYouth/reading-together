package com.readingtogether.reader.data

import com.readingtogether.reader.reader.parser.BookFormat
import com.readingtogether.reader.reader.parser.BookFormatRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

class DengyeApiException(
    val statusCode: Int,
    val errorCode: String,
    val friendlyMessage: String
) : Exception(friendlyMessage)

data class ServerHealthDto(
    val ok: Boolean,
    val version: String,
    val usersCount: Int,
    val booksCount: Int
)

data class ServerUserDto(
    val id: String,
    val username: String,
    val displayName: String,
    val initial: String,
    val motto: String,
    val avatarUrl: String?,
    val accentLamp: String,
    val themeMode: String,
    val defaultCoreadOn: Boolean,
    val readerPrefs: JSONObject = JSONObject(),
    val isAdmin: Boolean,
    val isSuperAdmin: Boolean,
    val wereadConnected: Boolean,
    val wereadGatewayUrl: String,
    val wereadUserName: String
)

data class ServerAuthResult(
    val token: String,
    val user: ServerUserDto
)

data class ServerMemberDto(
    val id: String,
    val username: String,
    val displayName: String,
    val initial: String,
    val motto: String,
    val avatarUrl: String?,
    val accentLamp: String,
    val isAdmin: Boolean,
    val isSuperAdmin: Boolean,
    val isFriend: Boolean,
    val blocked: Boolean,
    val unread: Int,
    val isMe: Boolean
)

data class DirectMessageDto(val id: Long, val sender: String, val content: String, val createdAt: Long)

data class ServerBookDto(
    val id: String,
    val title: String,
    val author: String,
    val translator: String,
    val publisher: String,
    val words: String,
    val category: String,
    val kicker: String,
    val intro: String,
    val format: String,
    val chapterCount: Int,
    val coreadFeatured: Boolean,
    val wereadBookId: String?,
    val uploadedBy: String? = null,
    val progressUpdatedAt: Long = 0L,
    val hasFile: Boolean,
    val fileUrl: String?,
    val coverUrl: String?,
    val inShelf: Boolean,
    val currentChapter: Int,
    val currentCharOffset: Int,
    val progress: Float,
    val wereadProgress: Float,
    val wereadChapterTitle: String?,
    val wereadSyncAt: String?,
    val coreadThoughtCount: Int
)

data class ServerCoReadRoundParticipantDto(
    val userId: String,
    val name: String,
    val initial: String,
    val accentLamp: String,
    val avatarUrl: String?,
    val progress: Float,
    val isMe: Boolean
)

data class ServerCoReadRoundDto(
    val id: String,
    val bookId: String,
    val roundNumber: Int,
    val title: String,
    val initiatorName: String,
    val initiatorInitial: String,
    val status: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val noteCount: Int,
    val participants: List<ServerCoReadRoundParticipantDto>
)

data class ServerCoReadReplyDto(
    val id: String,
    val annotationId: String,
    val authorName: String,
    val authorInitial: String,
    val authorAccentLamp: String,
    val isMe: Boolean,
    val content: String,
    val createdAt: Long,
    val authorAvatarUrl: String? = null
)

data class ServerCoReadItemDto(
    val id: String,
    val bookId: String,
    val authorId: String,
    val authorName: String,
    val authorInitial: String,
    val authorAccentLamp: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val startOffset: Int,
    val endOffset: Int,
    val quoteText: String,
    val thoughtText: String,
    val isSpoiler: Boolean,
    val createdAt: Long,
    val replies: List<ServerCoReadReplyDto>,
    val authorAvatarUrl: String? = null
)

data class BookReadingTime(val readerSeconds: Long, val wereadSeconds: Long, val wereadBookId: String? = null)

data class ServerProfileStatsDto(
    val localSeconds: Long,
    val wereadSeconds: Long,
    val todayLocalSeconds: Long,
    val streakDays: Int,
    val totalAnnotations: Int,
    val totalNotes: Int,
    val heatmapLevels: List<Int>,
    // Null on older deployments; a global imported total is not a substitute for exact book rows.
    val bookTimes: Map<String, BookReadingTime>? = null,
    val dailyHistory: ServerReadingHistory? = null,
    val totalUnderlines: Int? = null
)

/**
 * 零外部依赖原生云端后端客户端（HttpURLConnection + org.json），1:1 对接 server/ 路由
 */
class DengyeApiClient(
    baseUrl: String,
    private val token: String = ""
) {
    val baseUrl: String = normalizeBaseUrl(baseUrl)

    companion object {
        fun normalizeBaseUrl(raw: String): String = ServerAddressPolicy.normalizeBaseUrl(raw)
        fun isSameOrigin(base: String, target: String): Boolean = ServerAddressPolicy.isSameOrigin(base, target)

        suspend fun checkHealth(rawBaseUrl: String): ServerHealthDto {
            val client = DengyeApiClient(rawBaseUrl, "")
            val json = client.requestJson("GET", "/api/health", null, authRequired = false)
            return ServerHealthDto(
                ok = json.optBoolean("ok", false),
                version = json.optString("version", "1.0.0"),
                usersCount = json.optInt("usersCount", 0),
                booksCount = json.optInt("booksCount", 0)
            )
        }
    }

    fun resolveUrl(urlOrPath: String): String {
        val clean = urlOrPath.trim()
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) return clean
        return if (clean.startsWith("/")) "$baseUrl$clean" else "$baseUrl/$clean"
    }

    // ==================== Auth ====================

    suspend fun register(
        username: String,
        password: String,
        displayName: String,
        inviteCode: String,
        deviceName: String = "Android"
    ): ServerAuthResult {
        val body = JSONObject().apply {
            put("username", username.trim())
            put("password", password)
            put("displayName", displayName.trim())
            put("inviteCode", inviteCode.trim())
            put("deviceName", deviceName)
        }
        val json = requestJson("POST", "/api/auth/register", body, authRequired = false)
        return ServerAuthResult(
            token = json.getString("token"),
            user = parseUser(json.getJSONObject("user"))
        )
    }

    suspend fun login(
        username: String,
        password: String,
        deviceName: String = "Android"
    ): ServerAuthResult {
        val body = JSONObject().apply {
            put("username", username.trim())
            put("password", password)
            put("deviceName", deviceName)
        }
        val json = requestJson("POST", "/api/auth/login", body, authRequired = false)
        return ServerAuthResult(
            token = json.getString("token"),
            user = parseUser(json.getJSONObject("user"))
        )
    }

    suspend fun logout() {
        runCatching { requestJson("POST", "/api/auth/logout", JSONObject(), authRequired = true) }
    }

    suspend fun fetchMe(): ServerUserDto {
        val json = requestJson("GET", "/api/auth/me", null, authRequired = true)
        return parseUser(json.getJSONObject("user"))
    }

    suspend fun fetchWeReadConfig(): Triple<String, String, String> {
        val json = requestJson("GET", "/api/me/weread", null, authRequired = true)
        return Triple(json.optString("apiKey", ""), json.optString("gatewayUrl", StoredPrefs.DEFAULT_WEREAD_GATEWAY), json.optString("userName", ""))
    }

    // ==================== Profile & Avatar & WeRead ====================

    suspend fun updateProfile(
        displayName: String? = null,
        motto: String? = null,
        accentLamp: String? = null,
        themeMode: String? = null,
        defaultCoreadOn: Boolean? = null,
        readerPrefs: JSONObject? = null
    ): ServerUserDto {
        val body = JSONObject().apply {
            if (displayName != null) put("displayName", displayName.trim())
            if (motto != null) put("motto", motto.trim())
            if (accentLamp != null) put("accentLamp", accentLamp)
            if (themeMode != null) put("themeMode", themeMode)
            if (defaultCoreadOn != null) put("defaultCoreadOn", defaultCoreadOn)
            if (readerPrefs != null) put("readerPrefs", readerPrefs)
        }
        val json = requestJson("PATCH", "/api/me/profile", body, authRequired = true)
        return parseUser(json.getJSONObject("user"))
    }

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        val body = JSONObject().apply {
            put("currentPassword", currentPassword)
            put("newPassword", newPassword)
        }
        requestJson("PUT", "/api/me/password", body, authRequired = true)
    }

    suspend fun uploadAvatar(jpegBytes: ByteArray, fileName: String = "avatar.jpg"): ServerUserDto {
        val json = requestMultipart(
            method = "POST",
            path = "/api/me/avatar",
            fields = emptyMap(),
            files = listOf(MultipartFile("avatar", fileName, "image/jpeg", jpegBytes))
        )
        return parseUser(json.getJSONObject("user"))
    }

    suspend fun deleteAvatar(): ServerUserDto {
        val json = requestJson("DELETE", "/api/me/avatar", null, authRequired = true)
        return parseUser(json.getJSONObject("user"))
    }

    suspend fun saveWeReadConfig(apiKey: String, gatewayUrl: String, wereadUserName: String): ServerUserDto {
        val body = JSONObject().apply {
            put("apiKey", apiKey.trim())
            put("gatewayUrl", gatewayUrl.trim())
            put("wereadUserName", wereadUserName.trim())
        }
        val json = requestJson("PUT", "/api/me/weread", body, authRequired = true)
        return parseUser(json.getJSONObject("user"))
    }

    suspend fun deleteWeReadConfig(): ServerUserDto {
        val json = requestJson("DELETE", "/api/me/weread", null, authRequired = true)
        return parseUser(json.getJSONObject("user"))
    }

    // ==================== Members & Admin ====================

    suspend fun fetchMembers(): List<ServerMemberDto> {
        val json = requestJson("GET", "/api/members", null, authRequired = true)
        val arr = json.optJSONArray("members") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    ServerMemberDto(
                        id = o.getString("id"),
                        username = o.optString("username", ""),
                        displayName = o.optString("displayName", ""),
                        initial = o.optString("initial", "D"),
                        motto = o.optString("motto", ""),
                        avatarUrl = o.optNullableString("avatarUrl"),
                        accentLamp = o.optString("accentLamp", "maple"),
                        isAdmin = o.optBoolean("isAdmin", false),
                        isSuperAdmin = o.optBoolean("isSuperAdmin", false),
                        isFriend = o.optBoolean("isFriend", false),
                        blocked = o.optBoolean("blocked", false),
                        unread = o.optInt("unread", 0),
                        isMe = o.optBoolean("isMe", false)
                    )
                )
            }
        }
    }

    suspend fun updateMemberRole(memberId: String, isAdmin: Boolean, isSuperAdmin: Boolean = false) {
        val body = JSONObject().apply { put("isAdmin", isAdmin); put("isSuperAdmin", isSuperAdmin) }
        requestJson("PATCH", "/api/members/${encodeSegment(memberId)}/role", body, authRequired = true)
    }

    suspend fun deleteMember(memberId: String) { requestJson("DELETE", "/api/members/${encodeSegment(memberId)}", null, authRequired = true) }

    suspend fun fetchConversation(memberId: String): List<DirectMessageDto> {
        val json = requestJson("GET", "/api/friends/${encodeSegment(memberId)}/messages", null, authRequired = true)
        val rows = json.optJSONArray("messages") ?: JSONArray()
        return buildList { for (i in 0 until rows.length()) { val o = rows.getJSONObject(i); add(DirectMessageDto(o.optLong("id"), o.optString("sender"), o.optString("content"), o.optLong("createdAt"))) } }
    }
    suspend fun sendDirectMessage(memberId: String, content: String) {
        requestJson("POST", "/api/friends/${encodeSegment(memberId)}/messages", JSONObject().put("content", content), authRequired = true)
    }

    suspend fun setFriendBlocked(memberId: String, blocked: Boolean) {
        requestJson("PUT", "/api/friends/${encodeSegment(memberId)}/block",
            JSONObject().put("blocked", blocked), authRequired = true)
    }

    suspend fun fetchInviteCode(): String {
        val json = requestJson("GET", "/api/admin/invite", null, authRequired = true)
        return json.optString("inviteCode", "")
    }

    suspend fun updateInviteCode(code: String): String {
        val body = JSONObject().apply { put("inviteCode", code.trim()) }
        val json = requestJson("PUT", "/api/admin/invite", body, authRequired = true)
        return json.optString("inviteCode", "")
    }

    // ==================== Shared Books ====================

    suspend fun fetchBooks(): List<ServerBookDto> {
        val json = requestJson("GET", "/api/books", null, authRequired = true)
        val arr = json.optJSONArray("books") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                add(parseBook(arr.getJSONObject(i)))
            }
        }
    }

    suspend fun createBookMultipart(
        title: String,
        author: String,
        translator: String,
        publisher: String,
        words: String,
        category: String,
        intro: String,
        format: String,
        chapterCount: Int,
        coreadFeatured: Boolean,
        wereadBookId: String?,
        bookFile: File,
        bookFileName: String,
        coverBytes: ByteArray?
    ): ServerBookDto {
        val fields = linkedMapOf(
            "title" to title,
            "author" to author,
            "translator" to translator,
            "publisher" to publisher,
            "words" to words,
            "category" to category,
            "intro" to intro,
            "format" to format,
            "chapterCount" to chapterCount.toString(),
            "coreadFeatured" to if (coreadFeatured) "true" else "false"
        )
        if (!wereadBookId.isNullOrBlank()) fields["wereadBookId"] = wereadBookId
        val files = mutableListOf<MultipartFile>()
        val resolvedFmt = BookFormatRegistry.resolveBookFormat(format, bookFileName)
        files.add(MultipartFile("file", bookFileName, resolvedFmt.primaryMime, file = bookFile))
        if (coverBytes != null && coverBytes.isNotEmpty()) {
            files.add(MultipartFile("cover", "cover.jpg", "image/jpeg", coverBytes))
        }
        val json = requestMultipart("POST", "/api/books", fields, files)
        return parseBook(json.getJSONObject("book"))
    }

    suspend fun updateBook(bookId: String, fields: JSONObject): ServerBookDto {
        val json = requestJson("PATCH", "/api/books/${encodeSegment(bookId)}", fields, authRequired = true)
        return parseBook(json.getJSONObject("book"))
    }

    suspend fun updateBookMultipart(
        bookId: String,
        fields: Map<String, String>,
        coverBytes: ByteArray? = null
    ): ServerBookDto {
        val files = if (coverBytes != null && coverBytes.isNotEmpty()) {
            listOf(MultipartFile("cover", "cover.jpg", "image/jpeg", coverBytes))
        } else emptyList()
        val json = requestMultipart("PATCH", "/api/books/${encodeSegment(bookId)}", fields, files)
        return parseBook(json.getJSONObject("book"))
    }

    suspend fun deleteBook(bookId: String) {
        requestJson("DELETE", "/api/books/${encodeSegment(bookId)}", null, authRequired = true)
    }

    suspend fun downloadBookFile(bookId: String, destFile: File): File = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) throw DengyeApiException(0, "no_server", "未配置服务器地址")
        val conn = (URL("$baseUrl/api/books/${encodeSegment(bookId)}/file").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 45_000
            if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw parseError(code, conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty())
            }
            val targetFormat = BookFormat.fromFileName(destFile.name) ?: BookFormat.EPUB
            val limitBytes = targetFormat.maxBytes
            val contentLength = conn.getHeaderField("Content-Length")?.toLongOrNull()
            require(contentLength == null || contentLength in 1..limitBytes) { "服务器正文为空或超过下载大小限制" }
            val contentType = conn.contentType.orEmpty().substringBefore(';').lowercase(java.util.Locale.ROOT)
            val rejectedTypes = if (targetFormat == BookFormat.HTML) {
                setOf("application/json", "application/problem+json")
            } else {
                setOf("text/html", "application/json", "application/problem+json")
            }
            require(contentType !in rejectedTypes) { "服务器没有返回电子书正文" }
            destFile.parentFile?.mkdirs()
            var copied = 0L
            conn.inputStream.use { input ->
                destFile.outputStream().use { out ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val size = input.read(buffer)
                        if (size == -1) break
                        copied += size
                        require(copied <= limitBytes) { "服务器正文超过下载大小限制" }
                        out.write(buffer, 0, size)
                    }
                }
            }
            require(copied > 0 && (contentLength == null || copied == contentLength)) { "正文下载不完整，请重试" }
            destFile
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadBytes(urlOrPath: String): ByteArray? = withContext(Dispatchers.IO) {
        if (urlOrPath.isBlank()) return@withContext null
        val target = resolveUrl(urlOrPath)
        runCatching {
            val conn = (URL(target).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 20_000
                if (token.isNotBlank() && isSameOrigin(baseUrl, target)) {
                    instanceFollowRedirects = false
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            try {
                if (conn.responseCode !in 200..299) null else conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    // ==================== Authenticated Book Reviews ====================

    suspend fun fetchBookReviews(bookId: String, kind: ReviewKind? = null, offset: Int = 0,
                                 limit: Int = BookReviewValidation.DEFAULT_PAGE_SIZE): BookReviewPage {
        BookReviewValidation.requirePage(offset, limit)
        val route = "/api/books/${encodeSegment(bookId)}/reviews?offset=$offset&limit=$limit" +
            (kind?.let { "&kind=${it.key}" } ?: "")
        val json = requestReviewJson("GET", route, null)
        return parseReviewResponse {
            val rows = json.getJSONArray("reviews")
            val reviews = List(rows.length()) { parseBookReview(rows.getJSONObject(it), bookId) }
            val shortCount = json.getInt("shortCount")
            val longCount = json.getInt("longCount")
            require(shortCount >= 0 && longCount >= 0 && reviews.size <= limit &&
                (kind == null || reviews.all { it.kind == kind }) && reviews.map { it.id }.distinct().size == reviews.size)
            require(json.has("nextOffset"))
            val next = if (json.isNull("nextOffset")) null else json.getInt("nextOffset")
            require(next == null || (reviews.isNotEmpty() && next == offset + reviews.size))
            BookReviewPage(reviews, shortCount, longCount, next)
        }
    }

    suspend fun createBookReview(bookId: String, kind: ReviewKind, title: String, content: String): BookReview {
        val body = reviewDraft(kind, title, content)
        val json = requestReviewJson("POST", "/api/books/${encodeSegment(bookId)}/reviews", body)
        return parseReviewResponse { parseBookReview(json.getJSONObject("review"), bookId).also { require(it.isMine && it.kind == kind) } }
    }

    suspend fun updateBookReview(bookId: String, reviewId: String, kind: ReviewKind, title: String, content: String): BookReview {
        val body = reviewDraft(kind, title, content)
        val json = requestReviewJson("PUT", "/api/books/${encodeSegment(bookId)}/reviews/${encodeSegment(reviewId)}", body)
        return parseReviewResponse {
            parseBookReview(json.getJSONObject("review"), bookId).also { require(it.isMine && it.kind == kind && it.id == reviewId) }
        }
    }

    suspend fun deleteBookReview(bookId: String, reviewId: String) {
        requestReviewJson("DELETE", "/api/books/${encodeSegment(bookId)}/reviews/${encodeSegment(reviewId)}", null)
    }

    private fun reviewDraft(kind: ReviewKind, title: String, content: String): JSONObject {
        BookReviewValidation.requireValid(kind, title, content)
        return JSONObject().put("kind", kind.key).put("title", title.trim()).put("content", content.trim())
    }

    private suspend fun requestReviewJson(method: String, path: String, body: JSONObject?): JSONObject = try {
        requestJson(method, path, body, authRequired = true)
    } catch (err: DengyeApiException) {
        // Older server distributions have no reviews routes. Never treat that as an empty library,
        // and never fall back to a pretend public review stored locally.
        if (err.statusCode == 404 && err.errorCode in setOf("not_found", "http_404")) {
            throw DengyeApiException(404, "review_api_unavailable", "服务器版本尚不支持书评，请升级服务器后重试")
        }
        throw err
    }

    private fun <T> parseReviewResponse(parse: () -> T): T = try { parse() } catch (err: Exception) {
        throw DengyeApiException(0, "invalid_review_response", "服务器返回的书评数据不完整，请稍后重试")
    }

    private fun parseBookReview(o: JSONObject, bookId: String): BookReview {
        require(o.getString("bookId") == bookId)
        val kind = requireNotNull(ReviewKind.fromKey(o.getString("kind")))
        val title = o.getString("title")
        val content = o.getString("content")
        BookReviewValidation.requireValid(kind, title, content)
        val id = o.getString("id")
        val authorId = o.getString("authorId")
        val authorName = o.getString("authorName")
        val createdAt = o.getLong("createdAt")
        val updatedAt = o.getLong("updatedAt")
        require(id.isNotBlank() && authorId.isNotBlank() && authorName.isNotBlank() && createdAt > 0 && updatedAt >= createdAt)
        return BookReview(id, bookId, kind, title, content, authorId, authorName, o.getString("authorInitial"),
            o.optString("authorAccentLamp", "maple"), o.optNullableString("authorAvatarUrl"), o.getBoolean("isMine"),
            createdAt, updatedAt, false)
    }

    // ==================== Reading State & Stats ====================

    suspend fun fetchBookReadingStats(bookId: String): BookReadingTime {
        val json = requestJson("GET", "/api/books/${encodeSegment(bookId)}/reading-stats", null, authRequired = true)
        return try {
            BookReadingTime(json.getLong("readerSeconds").coerceAtLeast(0L), json.getLong("wereadSeconds").coerceAtLeast(0L), json.optNullableString("wereadBookId"))
        } catch (err: Exception) {
            throw DengyeApiException(0, "invalid_reading_stats", "服务器返回的本书阅读时长不完整")
        }
    }

    suspend fun updateShelf(bookId: String, inShelf: Boolean) {
        val body = JSONObject().apply { put("inShelf", inShelf) }
        requestJson("PUT", "/api/books/${encodeSegment(bookId)}/shelf", body, authRequired = true)
    }

    suspend fun updateProgress(
        bookId: String,
        currentChapter: Int,
        currentCharOffset: Int,
        progress: Float,
        wereadProgress: Float? = null,
        wereadChapterTitle: String? = null,
        wereadSyncAt: String? = null,
        updatedAt: Long? = null
    ): Long {
        val body = JSONObject().apply {
            put("currentChapter", currentChapter)
            put("currentCharOffset", currentCharOffset)
            put("progress", progress.toDouble())
            if (updatedAt != null) put("updatedAt", updatedAt)
            if (wereadProgress != null) put("wereadProgress", wereadProgress.toDouble())
            if (wereadChapterTitle != null) put("wereadChapterTitle", wereadChapterTitle)
            if (wereadSyncAt != null) put("wereadSyncAt", wereadSyncAt)
        }
        val result = requestJson("PUT", "/api/books/${encodeSegment(bookId)}/progress", body, authRequired = true)
        return result.optLong("lastReadAt", updatedAt ?: System.currentTimeMillis())
    }

    suspend fun fetchAnnotations(bookId: String): List<BookAnnotation> {
        val json = requestJson("GET", "/api/books/${encodeSegment(bookId)}/annotations", null, authRequired = true)
        val arr = json.getJSONArray("annotations")
        val ids = mutableSetOf<String>()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.getString("id")
                val source = o.getString("source")
                require(id.isNotBlank() && ids.add(id) && o.getString("bookId") == bookId &&
                    source in setOf("LOCAL", "WEREAD")) { "云端笔记不属于此书或标识无效" }
                fun textField(key: String): String {
                    if (!o.has(key) || o.isNull(key)) return ""
                    return (o.get(key) as? String) ?: throw IllegalArgumentException("云端笔记文本无效")
                }
                fun coordinate(key: String): Int? {
                    if (!o.has(key) || o.isNull(key)) return null
                    val number = o.get(key) as? Number ?: throw IllegalArgumentException("云端笔记位置无效")
                    val long = number.toLong()
                    require(long in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() && number.toDouble() == long.toDouble()) {
                        "云端笔记位置无效"
                    }
                    return long.toInt()
                }
                val quote = textField("quoteText")
                val note = textField("noteText")
                val chapter = coordinate("chapterIndex")
                val start = coordinate("startOffset")
                val end = coordinate("endOffset")
                val anchored = chapter != null && chapter >= 0 && start != null && start >= 0 && end != null && end > start
                // Some earlier deployments omitted all positions or had a
                // zero chapter default with negative offsets. Keep their real
                // quotations/notes as unanchored; never manufacture page zero.
                val unanchored = chapter == null && start == null && end == null ||
                    chapter != null && start != null && end != null && start < 0 && end < 0
                require(anchored || unanchored) { "云端笔记位置不完整或无效" }
                require(quote.isNotBlank() || (source == "WEREAD" && note.isNotBlank() && unanchored)) {
                    "云端笔记缺少真实引文或独立想法"
                }
                val created = o.optLong("createdAt", 0L).coerceAtLeast(0L)
                add(
                    BookAnnotation(
                        id = id,
                        bookId = bookId,
                        chapterIndex = if (anchored) chapter!! else -1,
                        chapterTitle = o.optString("chapterTitle", ""),
                        startOffset = if (anchored) start!! else -1,
                        endOffset = if (anchored) end!! else -1,
                        quoteText = quote,
                        noteText = note,
                        style = HighlightStyle.fromKey(o.optString("style", "wave")),
                        color = HighlightColor.fromKey(o.optString("color", "lamp")),
                        source = source,
                        createdAt = created,
                        updatedAt = o.optLong("updatedAt", created).coerceAtLeast(created)
                    )
                )
            }
        }
    }

    suspend fun upsertAnnotations(
        bookId: String,
        annotations: List<BookAnnotation>,
        replaceWeRead: Boolean = false
    ) {
        val arr = JSONArray()
        annotations.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("chapterIndex", a.chapterIndex)
                    put("chapterTitle", a.chapterTitle)
                    put("startOffset", a.startOffset)
                    put("endOffset", a.endOffset)
                    put("quoteText", a.quoteText)
                    put("noteText", a.noteText)
                    put("style", a.style.key)
                    put("color", a.color.key)
                    put("source", a.source)
                    put("createdAt", a.createdAt)
                    put("updatedAt", a.updatedAt)
                }
            )
        }
        val body = JSONObject().apply {
            put("replaceWeRead", replaceWeRead)
            put("annotations", arr)
        }
        requestJson("PUT", "/api/books/${encodeSegment(bookId)}/annotations", body, authRequired = true)
    }

    suspend fun deleteAnnotation(bookId: String, annId: String) {
        requestJson("DELETE", "/api/books/${encodeSegment(bookId)}/annotations/${encodeSegment(annId)}", null, authRequired = true)
    }

    suspend fun fetchBookmarks(bookId: String): List<BookBookmark> {
        val json = requestJson("GET", "/api/books/${encodeSegment(bookId)}/bookmarks", null, authRequired = true)
        val arr = json.optJSONArray("bookmarks") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    BookBookmark(
                        id = o.getString("id"),
                        bookId = o.getString("bookId"),
                        chapterIndex = o.optInt("chapterIndex", 0),
                        chapterTitle = o.optString("chapterTitle", ""),
                        charOffset = o.optInt("charOffset", 0),
                        excerpt = o.optString("excerpt", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }
    }

    suspend fun createBookmark(bm: BookBookmark) {
        val body = JSONObject().apply {
            put("id", bm.id)
            put("chapterIndex", bm.chapterIndex)
            put("chapterTitle", bm.chapterTitle)
            put("charOffset", bm.charOffset)
            put("excerpt", bm.excerpt)
        }
        requestJson("POST", "/api/books/${encodeSegment(bm.bookId)}/bookmarks", body, authRequired = true)
    }

    suspend fun deleteBookmark(bookId: String, bmId: String) {
        requestJson("DELETE", "/api/books/${encodeSegment(bookId)}/bookmarks/${encodeSegment(bmId)}", null, authRequired = true)
    }

    suspend fun recordReadingStats(
        bookId: String,
        readerDeltaSeconds: Int = 0,
        totalWeReadSeconds: Long? = null,
        wereadDailyMap: Map<String, Long>? = null,
        dateKey: String? = null,
        wereadBookId: String? = null,
        switchEdition: Boolean = false,
        operationId: String? = null
    ) {
        val body = JSONObject().apply {
            put("bookId", bookId)
            if (readerDeltaSeconds > 0) put("readerDeltaSeconds", readerDeltaSeconds)
            if (operationId != null && readerDeltaSeconds > 0) put("operationId", operationId)
            dateKey?.let { require(isReadingDateKey(it)); put("dateKey", it) }
            wereadBookId?.let { put("wereadBookId", it) }
            if (switchEdition) put("switchEdition", true)
            if (totalWeReadSeconds != null) put("totalWeReadSeconds", totalWeReadSeconds)
            if (wereadDailyMap != null) {
                put("wereadDailyMap", JSONObject().apply {
                    wereadDailyMap.forEach { (k, v) -> put(k, v) }
                })
            }
        }
        requestJson("POST", "/api/stats/reading", body, authRequired = true)
    }

    suspend fun fetchProfileStats(): ServerProfileStatsDto {
        // Match the device's calendar, including near midnight outside Asia/Shanghai.
        val endDate = readingDateKey()
        val json = requestJson("GET", "/api/stats/profile?endDate=${encodeSegment(endDate)}", null, authRequired = true)
        val s = json.getJSONObject("stats")
        val lvArr = s.optJSONArray("heatmapLevels") ?: JSONArray()
        val levels = buildList {
            for (i in 0 until lvArr.length()) add(lvArr.optInt(i, 0))
        }
        val bookTimes = s.optJSONArray("bookTimes")?.let { rows ->
            buildMap<String, BookReadingTime> {
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val id = row.getString("bookId")
                    require(id.isNotBlank() && id !in this) { "云端单书读时标识无效" }
                    put(id, BookReadingTime(row.getLong("readerSeconds").coerceAtLeast(0L), row.getLong("wereadSeconds").coerceAtLeast(0L), row.optNullableString("wereadBookId")))
                }
            }
        }
        return ServerProfileStatsDto(
            localSeconds = s.optLong("localSeconds", 0L),
            wereadSeconds = s.optLong("wereadSeconds", 0L),
            todayLocalSeconds = s.optLong("todayLocalSeconds", 0L),
            streakDays = s.optInt("streakDays", 0),
            totalAnnotations = s.optInt("totalAnnotations", 0),
            totalNotes = s.optInt("totalNotes", 0),
            heatmapLevels = if (levels.size == 84) levels else List(84) { 0 },
            bookTimes = bookTimes,
            dailyHistory = decodeDailyHistory(s, endDate),
            totalUnderlines = if (s.has("totalUnderlines") && !s.isNull("totalUnderlines")) s.getInt("totalUnderlines").coerceAtLeast(0) else null
        )
    }

    private fun decodeDailyHistory(stats: JSONObject,endDate:String):ServerReadingHistory? {
        // Old deployments omit both arrays. Invalid optional data never becomes fabricated
        // zero-filled book records or breaks the verified lifetime statistics.
        val totals=stats.optJSONArray("dailyTotals") ?: return null
        val books=stats.optJSONArray("dailyBookTimes") ?: return null
        return runCatching {
            fun JSONObject.optionalText(key:String)=if(isNull(key)) null else getString(key).takeIf(String::isNotBlank)
            fun JSONObject.nonnegative(key:String)=getLong(key).also { require(it>=0) }
            val days=(0 until totals.length()).map { i ->
                val row=totals.getJSONObject(i)
                val date=row.getString("dateKey")
                require(isReadingDateKey(date))
                ServerDailyReadingTotal(date,row.nonnegative("readerSeconds"),row.nonnegative("wereadSeconds"),
                    row.nonnegative("unattributedReaderSeconds"),row.nonnegative("unattributedWeReadSeconds")).also {
                    require(it.unattributedReaderSeconds<=it.readerSeconds&&it.unattributedWeReadSeconds<=it.wereadSeconds)
                }
            }
            val expected=(6L downTo 0L).map { java.time.LocalDate.parse(endDate).minusDays(it).toString() }
            require(days.map { it.dateKey }==expected)
            val rows=(0 until books.length()).map { i ->
                val row=books.getJSONObject(i)
                val date=row.getString("dateKey");val id=row.getString("bookId")
                require(date in expected&&id.isNotBlank())
                ServerDailyBookTime(date,id,row.optionalText("title"),row.optionalText("author"),row.optionalText("wereadBookId"),
                    row.nonnegative("readerSeconds"),row.nonnegative("wereadSeconds"))
            }
            require(rows.map { it.dateKey to it.bookId }.distinct().size==rows.size)
            ServerReadingHistory(days,rows)
        }.getOrNull()
    }

    // ==================== Co-Reading & Multi-Round ====================

    suspend fun fetchCoRead(bookId: String): List<ServerCoReadItemDto> {
        val json = requestJson("GET", "/api/books/${encodeSegment(bookId)}/coread", null, authRequired = true)
        val arr = json.optJSONArray("items") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val rArr = o.optJSONArray("replies") ?: JSONArray()
                val replies = buildList {
                    for (j in 0 until rArr.length()) {
                        val r = rArr.getJSONObject(j)
                        add(
                            ServerCoReadReplyDto(
                                id = r.getString("id"),
                                annotationId = r.getString("annotationId"),
                                authorName = r.optString("authorName", ""),
                                authorInitial = r.optString("authorInitial", "D"),
                                authorAccentLamp = r.optString("authorAccentLamp", "maple"),
                                isMe = r.optBoolean("isMe", false),
                                content = r.optString("content", ""),
                                createdAt = r.optLong("createdAt", 0L),
                                authorAvatarUrl = r.optNullableString("authorAvatarUrl")
                            )
                        )
                    }
                }
                add(
                    ServerCoReadItemDto(
                        id = o.getString("id"),
                        bookId = o.getString("bookId"),
                        authorId = o.getString("authorId"),
                        authorName = o.optString("authorName", ""),
                        authorInitial = o.optString("authorInitial", "D"),
                        authorAccentLamp = o.optString("authorAccentLamp", "cyan"),
                        chapterIndex = o.optInt("chapterIndex", 0),
                        chapterTitle = o.optString("chapterTitle", ""),
                        startOffset = o.optInt("startOffset", 0),
                        endOffset = o.optInt("endOffset", 0),
                        quoteText = o.optString("quoteText", ""),
                        thoughtText = o.optString("thoughtText", ""),
                        isSpoiler = o.optBoolean("isSpoiler", false),
                        createdAt = o.optLong("createdAt", 0L),
                        replies = replies,
                        authorAvatarUrl = o.optNullableString("authorAvatarUrl")
                    )
                )
            }
        }
    }

    suspend fun createCoRead(
        bookId: String,
        chapterIndex: Int,
        chapterTitle: String,
        startOffset: Int,
        endOffset: Int,
        quoteText: String,
        thoughtText: String,
        isSpoiler: Boolean
    ) {
        val body = JSONObject().apply {
            put("chapterIndex", chapterIndex)
            put("chapterTitle", chapterTitle)
            put("startOffset", startOffset)
            put("endOffset", endOffset)
            put("quoteText", quoteText)
            put("thoughtText", thoughtText)
            put("isSpoiler", isSpoiler)
        }
        requestJson("POST", "/api/books/${encodeSegment(bookId)}/coread", body, authRequired = true)
    }

    suspend fun deleteCoRead(bookId: String, crId: String) {
        requestJson("DELETE", "/api/books/${encodeSegment(bookId)}/coread/${encodeSegment(crId)}", null, authRequired = true)
    }

    suspend fun createCoReadReply(crId: String, content: String): ServerCoReadReplyDto {
        val body = JSONObject().apply { put("content", content) }
        val json = requestJson("POST", "/api/coread/${encodeSegment(crId)}/replies", body, authRequired = true)
        val r = json.getJSONObject("reply")
        return ServerCoReadReplyDto(
            id = r.getString("id"),
            annotationId = r.getString("annotationId"),
            authorName = r.optString("authorName", ""),
            authorInitial = r.optString("authorInitial", "D"),
            authorAccentLamp = r.optString("authorAccentLamp", "maple"),
            isMe = r.optBoolean("isMe", true),
            content = r.optString("content", content),
            createdAt = r.optLong("createdAt", System.currentTimeMillis()),
            authorAvatarUrl = r.optNullableString("authorAvatarUrl")
        )
    }

    suspend fun deleteCoReadReply(replyId: String) {
        requestJson("DELETE", "/api/coread/replies/${encodeSegment(replyId)}", null, authRequired = true)
    }

    suspend fun fetchAllCoReadRounds(): List<ServerCoReadRoundDto> {
        val json = requestJson("GET", "/api/coread/rounds", null, authRequired = true)
        val arr = json.optJSONArray("rounds") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) add(parseRound(arr.getJSONObject(i)))
        }
    }

    suspend fun createCoReadRound(bookId: String, title: String): ServerCoReadRoundDto {
        val body = JSONObject().apply { put("title", title.trim()) }
        val json = requestJson("POST", "/api/books/${encodeSegment(bookId)}/rounds", body, authRequired = true)
        return parseRound(json.getJSONObject("round"))
    }

    suspend fun joinCoReadRound(roundId: String) {
        requestJson("POST", "/api/rounds/${encodeSegment(roundId)}/join", JSONObject(), authRequired = true)
    }

    suspend fun leaveCoReadRound(roundId: String) {
        requestJson("POST", "/api/rounds/${encodeSegment(roundId)}/leave", JSONObject(), authRequired = true)
    }

    suspend fun finishCoReadRound(roundId: String) {
        requestJson("POST", "/api/rounds/${encodeSegment(roundId)}/finish", JSONObject(), authRequired = true)
    }

    // ==================== HTTP Plumbing ====================

    private data class MultipartFile(
        val fieldName: String,
        val fileName: String,
        val contentType: String,
        val bytes: ByteArray? = null,
        val file: File? = null
    )

    private suspend fun requestJson(
        method: String,
        path: String,
        body: JSONObject?,
        authRequired: Boolean
    ): JSONObject = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) throw DengyeApiException(0, "no_server", "请先填写服务器地址")
        if (authRequired && token.isBlank()) throw DengyeApiException(401, "unauthorized", "请先登录云端账号")

        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            instanceFollowRedirects = false
            if (authRequired && token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code == 204) return@withContext JSONObject()
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) throw parseError(code, text)
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: DengyeApiException) {
            throw e
        } catch (e: Exception) {
            throw DengyeApiException(0, "network_error", "无法连接服务器：${e.message ?: "请检查地址与网络"}")
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun requestMultipart(
        method: String,
        path: String,
        fields: Map<String, String>,
        files: List<MultipartFile>
    ): JSONObject = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) throw DengyeApiException(0, "no_server", "请先填写服务器地址")
        if (token.isBlank()) throw DengyeApiException(401, "unauthorized", "请先登录云端账号")

        val boundary = "----DengyeBoundary${UUID.randomUUID().toString().replace("-", "")}"
        val fieldsPart = buildString {
            for ((k, v) in fields) {
                append("--$boundary\r\nContent-Disposition: form-data; name=\"$k\"\r\n")
                append("Content-Type: text/plain; charset=UTF-8\r\n\r\n$v\r\n")
            }
        }.toByteArray(Charsets.UTF_8)
        val parts = files.map { f ->
            val safeName = f.fileName.replace(Regex("[\r\n\"]"), "_")
            val header = ("--$boundary\r\nContent-Disposition: form-data; name=\"${f.fieldName}\"; " +
                "filename=\"$safeName\"\r\nContent-Type: ${f.contentType}\r\n\r\n").toByteArray(Charsets.UTF_8)
            header to f
        }
        val crlf = "\r\n".toByteArray()
        val end = "--$boundary--\r\n".toByteArray()
        val length = fieldsPart.size.toLong() + end.size + parts.sumOf { (header, f) ->
            header.size + (f.file?.length() ?: requireNotNull(f.bytes).size.toLong()) + crlf.size
        }
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setFixedLengthStreamingMode(length)
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            conn.outputStream.buffered().use { out ->
                out.write(fieldsPart)
                parts.forEach { (header, f) ->
                    out.write(header)
                    if (f.file != null) f.file.inputStream().use { it.copyTo(out, 32 * 1024) }
                    else out.write(requireNotNull(f.bytes))
                    out.write(crlf)
                }
                out.write(end)
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) throw parseError(code, text)
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: DengyeApiException) {
            throw e
        } catch (e: Exception) {
            throw DengyeApiException(0, "network_error", "上传失败：${e.message ?: "请检查网络"}")
        } finally {
            conn.disconnect()
        }
    }

    private fun parseError(code: Int, rawText: String): DengyeApiException {
        val parsed = runCatching { JSONObject(rawText) }.getOrNull()
        val errCode = parsed?.optString("error").orEmpty().ifBlank { "http_$code" }
        val msg = parsed?.optString("message").orEmpty().ifBlank {
            when (code) {
                401 -> "登录已过期，请重新登录"
                403 -> "没有权限执行此操作"
                404 -> "目标资源不存在"
                409 -> "数据冲突或已存在"
                413 -> "文件体积超过服务器限制"
                else -> "服务器返回异常（HTTP $code）"
            }
        }
        return DengyeApiException(code, errCode, msg)
    }

    private fun parseUser(o: JSONObject): ServerUserDto = ServerUserDto(
        id = o.getString("id"),
        username = o.optString("username", ""),
        displayName = o.optString("displayName", ""),
        initial = o.optString("initial", "D"),
        motto = o.optString("motto", ""),
        avatarUrl = o.optNullableString("avatarUrl"),
        accentLamp = o.optString("accentLamp", "maple"),
        themeMode = o.optString("themeMode", AppThemeMode.SYSTEM.wireKey),
        defaultCoreadOn = o.optBoolean("defaultCoreadOn", true),
        readerPrefs = o.optJSONObject("readerPrefs") ?: JSONObject(),
        isAdmin = o.optBoolean("isAdmin", false),
        isSuperAdmin = o.optBoolean("isSuperAdmin", false),
        wereadConnected = o.optBoolean("wereadConnected", false),
        wereadGatewayUrl = o.optString("wereadGatewayUrl", StoredPrefs.DEFAULT_WEREAD_GATEWAY),
        wereadUserName = o.optString("wereadUserName", "")
    )

    private fun parseBook(o: JSONObject): ServerBookDto = ServerBookDto(
        id = o.getString("id"),
        title = o.optString("title", "未命名"),
        author = o.optString("author", "佚名"),
        translator = o.optString("translator", ""),
        publisher = o.optString("publisher", "馆藏"),
        words = o.optString("words", "—"),
        category = o.optString("category", "文学"),
        kicker = o.optString("kicker", "EDITION"),
        intro = o.optString("intro", ""),
        format = o.optString("format", "EPUB"),
        chapterCount = o.optInt("chapterCount", 1),
        coreadFeatured = o.optBoolean("coreadFeatured", false),
        wereadBookId = o.optNullableString("wereadBookId"),
        uploadedBy = o.optNullableString("uploadedBy"),
        progressUpdatedAt = o.optLong("progressUpdatedAt", 0L).coerceAtLeast(0L),
        hasFile = o.optBoolean("hasFile", false),
        fileUrl = o.optNullableString("fileUrl"),
        coverUrl = o.optNullableString("coverUrl"),
        inShelf = o.optBoolean("inShelf", false),
        currentChapter = o.optInt("currentChapter", 0),
        currentCharOffset = o.optInt("currentCharOffset", 0),
        progress = o.optDouble("progress", 0.0).toFloat(),
        wereadProgress = o.optDouble("wereadProgress", 0.0).toFloat(),
        wereadChapterTitle = o.optNullableString("wereadChapterTitle"),
        wereadSyncAt = o.optNullableString("wereadSyncAt"),
        coreadThoughtCount = o.optInt("coreadThoughtCount", 0)
    )

    private fun parseRound(o: JSONObject): ServerCoReadRoundDto {
        val pArr = o.optJSONArray("participants") ?: JSONArray()
        val parts = buildList {
            for (i in 0 until pArr.length()) {
                val p = pArr.getJSONObject(i)
                add(
                    ServerCoReadRoundParticipantDto(
                        userId = p.getString("userId"),
                        name = p.optString("name", ""),
                        initial = p.optString("initial", "D"),
                        accentLamp = p.optString("accentLamp", "maple"),
                        avatarUrl = p.optNullableString("avatarUrl"),
                        progress = p.optDouble("progress", 0.0).toFloat(),
                        isMe = p.optBoolean("isMe", false)
                    )
                )
            }
        }
        return ServerCoReadRoundDto(
            id = o.getString("id"),
            bookId = o.getString("bookId"),
            roundNumber = o.optInt("roundNumber", 1),
            title = o.optString("title", "共读"),
            initiatorName = o.optString("initiatorName", ""),
            initiatorInitial = o.optString("initiatorInitial", "D"),
            status = o.optString("status", "ACTIVE"),
            startedAt = o.optLong("startedAt", System.currentTimeMillis()),
            finishedAt = if (o.isNull("finishedAt")) null else o.optLong("finishedAt"),
            noteCount = o.optInt("noteCount", 0),
            participants = parts
        )
    }

    private fun encodeSegment(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }
}
