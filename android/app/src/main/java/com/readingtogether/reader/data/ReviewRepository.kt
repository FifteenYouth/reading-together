package com.readingtogether.reader.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Only device-local books use this repository. The file belongs to the same private, backup-excluded
 * book directory as its content. Removing a book file directory also removes its reviews; simply
 * hiding/removing a shelf entry does not. It has no cloud client, sync worker, or export side effect.
 */
class ReviewRepository(context: Context) {
    private val root = File(context.applicationContext.filesDir, "dengye_books")

    companion object {
        private const val LOCAL_AUTHOR = "local-device"
        private val writes = Mutex()
        private val identifier = Regex("[A-Za-z0-9_-]{1,160}")
    }

    suspend fun listReviews(book: BookItem, kind: ReviewKind? = null, offset: Int = 0,
                            limit: Int = BookReviewValidation.DEFAULT_PAGE_SIZE): BookReviewPage = withContext(Dispatchers.IO) {
        BookReviewValidation.requirePage(offset, limit)
        writes.withLock {
            val all = read(book, reviewFile(book))
            val ordered = all.filter { kind == null || it.kind == kind }.sortedWith(
                compareByDescending<BookReview> { it.updatedAt }.thenByDescending { it.createdAt }.thenByDescending { it.id }
            )
            val page = ordered.drop(offset).take(limit)
            BookReviewPage(page, all.count { it.kind == ReviewKind.SHORT }, all.count { it.kind == ReviewKind.LONG },
                (offset + page.size).takeIf { it < ordered.size })
        }
    }

    suspend fun createReview(book: BookItem, kind: ReviewKind, title: String, content: String,
                             authorName: String = "我", authorAccentLamp: String = "maple"): BookReview = withContext(Dispatchers.IO) {
        BookReviewValidation.requireValid(kind, title, content)
        writes.withLock {
            val file = reviewFile(book, createParent = true)
            val existing = read(book, file)
            val name = authorName.trim().filterNot(Char::isISOControl).take(120).ifBlank { "我" }
            val initial = String(Character.toChars(name.codePointAt(0))).uppercase(Locale.ROOT)
            val now = System.currentTimeMillis()
            val review = BookReview("local-review-${UUID.randomUUID()}", book.id, kind, title.trim(), content.trim(),
                LOCAL_AUTHOR, name, initial, authorAccentLamp, null, true, now, now, true)
            write(file, existing + review)
            review
        }
    }

    suspend fun updateReview(book: BookItem, reviewId: String, kind: ReviewKind, title: String,
                             content: String): BookReview = withContext(Dispatchers.IO) {
        BookReviewValidation.requireValid(kind, title, content)
        writes.withLock {
            val file = reviewFile(book)
            val existing = read(book, file)
            val prior = existing.firstOrNull { it.id == reviewId } ?: throw IllegalArgumentException("未找到该条本机点评")
            val next = prior.copy(kind = kind, title = title.trim(), content = content.trim(), updatedAt = maxOf(prior.updatedAt, System.currentTimeMillis()))
            write(file, existing.map { if (it.id == reviewId) next else it })
            next
        }
    }

    suspend fun deleteReview(book: BookItem, reviewId: String): Unit = withContext(Dispatchers.IO) {
        writes.withLock {
            val file = reviewFile(book)
            val existing = read(book, file)
            require(existing.any { it.id == reviewId }) { "未找到该条本机点评" }
            write(file, existing.filterNot { it.id == reviewId })
        }
    }

    private fun reviewFile(book: BookItem, createParent: Boolean = false): AtomicFile {
        // Legacy offline editions may predate the explicit private marker. A real shared edition
        // must not silently degrade into local storage after a failed network operation.
        require(book.isPrivateImport || !book.isRemoteBook) { "公共书库点评必须在登录后向服务器提交" }
        require(identifier.matches(book.id)) { "书籍标识无效" }
        val dir = File(root, book.id)
        val file = File(dir, "reviews.json")
        require(dir.canonicalFile == File(root.canonicalFile, book.id) &&
            file.canonicalFile == File(dir.canonicalFile, "reviews.json")) {
            "本机点评存储路径无效"
        }
        if (createParent) check(dir.isDirectory || dir.mkdirs()) { "无法创建本机点评目录" }
        return AtomicFile(file)
    }

    private fun read(book: BookItem, file: AtomicFile): List<BookReview> {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return emptyList()
        // A damaged index is reported rather than mistaken for an empty list and overwritten.
        val data = JSONObject(file.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() })
        require(data.getInt("version") == 1) { "本机点评格式不受支持" }
        val rows = data.getJSONArray("reviews")
        return buildList {
            for (index in 0 until rows.length()) {
                val row = rows.getJSONObject(index)
                val kind = ReviewKind.fromKey(row.getString("kind")) ?: error("本机点评类型损坏")
                val title = row.getString("title")
                val content = row.getString("content")
                BookReviewValidation.requireValid(kind, title, content)
                require(row.getString("bookId") == book.id) { "本机点评不属于此书" }
                val id = row.getString("id")
                require(id.startsWith("local-review-") && identifier.matches(id) && none { it.id == id }) { "本机点评标识损坏" }
                add(BookReview(id, book.id, kind, title, content, LOCAL_AUTHOR, row.getString("authorName"),
                    row.getString("authorInitial"), row.optString("authorAccentLamp", "maple"), null, true,
                    row.getLong("createdAt"), row.getLong("updatedAt"), true))
            }
        }
    }

    private fun write(file: AtomicFile, reviews: List<BookReview>) {
        val rows = JSONArray()
        reviews.forEach { review -> rows.put(JSONObject().apply {
            put("id", review.id); put("bookId", review.bookId); put("kind", review.kind.key)
            put("title", review.title); put("content", review.content); put("authorName", review.authorName)
            put("authorInitial", review.authorInitial); put("authorAccentLamp", review.authorAccentLamp)
            put("createdAt", review.createdAt); put("updatedAt", review.updatedAt)
        }) }
        val data = JSONObject().put("version", 1).put("reviews", rows)
        val stream = file.startWrite()
        try {
            stream.write(data.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (err: Throwable) {
            file.failWrite(stream)
            throw err
        }
    }
}
