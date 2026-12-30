package com.readingtogether.reader.reader.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.AtomicFile
import androidx.compose.ui.graphics.Color
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.CoverMotif
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile

data class SavedBookProgress(
    val chapterIndex: Int,
    val charOffset: Int,
    val progressPercent: Float,
    val lastReadText: String,
    val updatedAt: Long = 0L
)

data class BookMetaOverride(
    val title: String? = null,
    val author: String? = null,
    val translator: String? = null,
    val publisher: String? = null,
    val words: String? = null,
    val category: String? = null,
    val intro: String? = null,
    val coverImagePath: String? = null,
    val wereadBookId: String? = null,
    val wereadProgress: Float? = null,
    val wereadSyncAt: String? = null,
    val wereadChapterTitle: String? = null,
    val coread: Boolean? = null
)

data class LoadedRepoState(
    val localBooks: List<BookItem>,
    val progressMap: Map<String, SavedBookProgress>,
    val metaOverrides: Map<String, BookMetaOverride>
)

/** Last verified catalogue for exactly one authenticated server/account.
 * Pending explicit shelf changes remain visible and retry after reconnect. */
internal data class CloudShelfSnapshot(
    val books: List<BookItem> = emptyList(),
    val pending: Map<String, Boolean> = emptyMap(),
    val dirtyProgress: Map<String, SavedBookProgress> = emptyMap()
)

private data class CoverPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val spine: Color,
    val aura: Color,
    val motif: CoverMotif
)

/**
 * 本地电子书仓库：
 * - 统一管理 app 私有目录 `filesDir/dengye_books/`
 * - 支持 Android SAF (content://) 导入全格式电子书与文档（EPUB / TXT / PDF / MD / MOBI / AZW3 / DOCX / FB2 / HTML / RTF / CBZ）
 * - 持久化已导入书目列表与全部书籍的阅读进度（chapterIndex + charOffset + percent）
 * - 提供多格式统一内嵌插图安全降采样加载（EPUB / DOCX / CBZ / FB2 / MOBI / AZW3 / Markdown / HTML）
 */
class LocalBookRepository(private val context: Context) {

    private val rootDir = File(context.filesDir, "dengye_books").apply { mkdirs() }
    private val indexFile = AtomicFile(File(rootDir, "index.json"))
    private val documentLock = Mutex()
    private data class CachedDocument(val path: String, val size: Long, val modified: Long, val document: ReaderDocument)
    // The detail and reader share the same validated parse, rather than parsing a long novel twice.
    private var lastDocument: CachedDocument? = null

    private val palettes = listOf(
        CoverPalette(Color(0xFF1D40A8), Color(0xFF122668), Color(0xFF1A3894), Color(0xFF4C7BFF), CoverMotif.RIVER),
        CoverPalette(Color(0xFF9C3022), Color(0xFF621B12), Color(0xFF8C2A1E), Color(0xFFE85A3F), CoverMotif.ARCH),
        CoverPalette(Color(0xFF16181E), Color(0xFF0A0B0E), Color(0xFF181B22), Color(0xFF5B87FF), CoverMotif.ORBIT),
        CoverPalette(Color(0xFF1F332C), Color(0xFF111C18), Color(0xFF1E3029), Color(0xFF45A17D), CoverMotif.SUN),
        CoverPalette(Color(0xFF343842), Color(0xFF1E2128), Color(0xFF2D313A), Color(0xFF8C96AA), CoverMotif.MOON),
        CoverPalette(Color(0xFF48443C), Color(0xFF25231E), Color(0xFF3F3B34), Color(0xFFD99A3B), CoverMotif.WINDOW)
    )

    suspend fun loadState(): LoadedRepoState = withContext(Dispatchers.IO) {
        if (!indexFile.baseFile.exists() && !File(rootDir, "index.json.bak").exists()) {
            return@withContext LoadedRepoState(emptyList(), emptyMap(), emptyMap())
        }
        runCatching {
            val json = JSONObject(indexFile.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() })
            val booksArr = json.optJSONArray("books") ?: JSONArray()
            val books = mutableListOf<BookItem>()
            for (i in 0 until booksArr.length()) {
                val obj = booksArr.getJSONObject(i)
                books.add(decodeStoredBook(obj, i))
            }

            val progObj = json.optJSONObject("progress") ?: JSONObject()
            val progMap = mutableMapOf<String, SavedBookProgress>()
            progObj.keys().forEach { key ->
                if (key in com.readingtogether.reader.data.LEGACY_DEMO_BOOK_IDS) return@forEach
                val p = progObj.optJSONObject(key) ?: return@forEach
                progMap[key] = SavedBookProgress(
                    chapterIndex = p.optInt("chapterIndex", 0),
                    charOffset = p.optInt("charOffset", 0),
                    progressPercent = p.optDouble("percent", 0.0).toFloat(),
                    lastReadText = p.optString("lastRead", "刚刚"),
                    updatedAt = p.optLong("updatedAt", 0L).coerceAtLeast(0L)
                )
            }

            val ovObj = json.optJSONObject("metaOverrides") ?: JSONObject()
            val ovMap = mutableMapOf<String, BookMetaOverride>()
            ovObj.keys().forEach { key ->
                if (key in com.readingtogether.reader.data.LEGACY_DEMO_BOOK_IDS) return@forEach
                val o = ovObj.optJSONObject(key) ?: return@forEach
                val cover = o.optString("coverImagePath").takeIf { it.isNotBlank() && File(it).exists() }
                ovMap[key] = BookMetaOverride(
                    title = o.optString("title").takeIf { it.isNotBlank() },
                    author = o.optString("author").takeIf { it.isNotBlank() },
                    translator = if (o.has("translator")) o.optString("translator") else null,
                    publisher = o.optString("publisher").takeIf { it.isNotBlank() },
                    words = o.optString("words").takeIf { it.isNotBlank() },
                    category = o.optString("category").takeIf { it.isNotBlank() },
                    intro = o.optString("intro").takeIf { it.isNotBlank() },
                    coverImagePath = cover,
                    wereadBookId = o.optString("wereadBookId").takeIf { it.isNotBlank() },
                    wereadProgress = if (o.has("wereadProgress")) o.optDouble("wereadProgress", 0.0).toFloat() else null,
                    wereadSyncAt = o.optString("wereadSyncAt").takeIf { it.isNotBlank() },
                    wereadChapterTitle = o.optString("wereadChapterTitle").takeIf { it.isNotBlank() },
                    coread = if (o.has("coread")) o.optBoolean("coread") else null
                )
            }

            LoadedRepoState(books, progMap.toMap(), ovMap.toMap())
        }.getOrElse {
            LoadedRepoState(emptyList(), emptyMap(), emptyMap())
        }
    }

    private fun decodeStoredBook(obj: JSONObject, index: Int): BookItem {
        val filePath = obj.optString("localFilePath").takeIf { it.isNotBlank() }
        // Preserve the shelf entry when the actual cached file is absent.
        val palette = palettes[obj.optInt("paletteIdx", index).mod(palettes.size)]
        return BookItem(
            id = obj.getString("id"),
            title = obj.getString("title"),
            author = obj.optString("author", "佚名"),
            translator = obj.optString("translator", ""),
            publisher = obj.optString("publisher", "本地导入"),
            words = obj.optString("words", "—"),
            category = obj.optString("category", "文学"),
            kicker = obj.optString("kicker", "LOCAL EDITION"),
            bgTop = palette.bgTop,
            bgBottom = palette.bgBottom,
            spineBg = palette.spine,
            aura = palette.aura,
            motif = palette.motif,
            inShelf = obj.optBoolean("inShelf", true),
            progress = obj.optDouble("progress", 0.0).toFloat(),
            lastRead = obj.optString("lastRead", "尚未翻开"),
            currentChapter = obj.optInt("currentChapter", 0),
            coread = obj.optBoolean("coread", false),
            wereadProgress = obj.optDouble("wereadProgress", 0.0).toFloat(),
            wereadSyncAt = obj.optString("wereadSyncAt", "未同步"),
            intro = obj.optString("intro", "本地导入电子书。"),
            localFilePath = filePath,
            coverImagePath = obj.optString("coverImagePath").takeIf { it.isNotBlank() && File(it).exists() },
            format = obj.optString("format", "EPUB"),
            chapterCount = obj.optInt("chapterCount", 1),
            currentCharOffset = obj.optInt("currentCharOffset", 0),
            progressUpdatedAt = obj.optLong("progressUpdatedAt", 0L).coerceAtLeast(0L),
            uploadedBy = obj.optString("uploadedBy").takeIf { it.isNotBlank() },
            wereadBookId = obj.optString("wereadBookId").takeIf { it.isNotBlank() },
            wereadChapterTitle = obj.optString("wereadChapterTitle").takeIf { it.isNotBlank() },
            isRemoteBook = obj.optBoolean("isRemoteBook", false),
            // Old local records have no trustworthy proof of publication. Keep them private.
            isPrivateImport = obj.optBoolean("isPrivateImport", !obj.optBoolean("isRemoteBook") && filePath != null),
            contentSha256 = obj.optString("contentSha256").takeIf { it.isNotBlank() },
            remoteCoverUrl = obj.optString("remoteCoverUrl").takeIf { it.isNotBlank() },
            remoteFileUrl = obj.optString("remoteFileUrl").takeIf { it.isNotBlank() }
        )
    }

    private fun encodeStoredBook(b: BookItem, idx: Int): JSONObject =
        JSONObject().apply {
            put("id", b.id)
            put("title", b.title)
            put("author", b.author)
            put("translator", b.translator)
            put("publisher", b.publisher)
            put("words", b.words)
            put("category", b.category)
            put("kicker", b.kicker)
            put("paletteIdx", (b.id.hashCode() + idx).mod(palettes.size))
            put("inShelf", b.inShelf)
            put("progress", b.progress.toDouble())
            put("lastRead", b.lastRead)
            put("currentChapter", b.currentChapter)
            put("coread", b.coread)
            put("wereadProgress", b.wereadProgress.toDouble())
            put("wereadSyncAt", b.wereadSyncAt)
            put("wereadBookId", b.wereadBookId ?: "")
            put("wereadChapterTitle", b.wereadChapterTitle ?: "")
            put("intro", b.intro)
            put("localFilePath", b.localFilePath ?: "")
            put("coverImagePath", b.coverImagePath ?: "")
            put("format", b.format)
            put("chapterCount", b.chapterCount)
            put("currentCharOffset", b.currentCharOffset)
            put("progressUpdatedAt", b.progressUpdatedAt)
            put("uploadedBy", b.uploadedBy)
            put("isRemoteBook", b.isRemoteBook)
            put("isPrivateImport", b.isPrivateImport)
            b.contentSha256?.let { put("contentSha256", it) }
            put("remoteCoverUrl", b.remoteCoverUrl ?: "")
            put("remoteFileUrl", b.remoteFileUrl ?: "")
        }

    private fun cloudShelfFile(ownerKey: String): AtomicFile {
        require(Regex("cloud-[a-f0-9]{64}").matches(ownerKey))
        return AtomicFile(File(rootDir, "shelf-$ownerKey.json"))
    }

    internal suspend fun loadCloudShelfSnapshot(ownerKey: String): CloudShelfSnapshot = withContext(Dispatchers.IO) {
        val file = cloudShelfFile(ownerKey)
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return@withContext CloudShelfSnapshot()
        runCatching {
            val json = JSONObject(file.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() })
            require(json.getString("owner") == ownerKey)
            val array = json.getJSONArray("books")
            val books = (0 until array.length()).map { decodeStoredBook(array.getJSONObject(it), it) }
                .filter { it.isRemoteBook && !it.isPrivateImport }.distinctBy { it.id }
            val pendingObject = json.optJSONObject("pending") ?: JSONObject()
            val ids = books.mapTo(hashSetOf()) { it.id }
            val pending = pendingObject.keys().asSequence().filter { it in ids }
                .associateWith { pendingObject.getBoolean(it) }
            val dirtyObject = json.optJSONObject("dirtyProgress") ?: JSONObject()
            val dirty = buildMap {
                dirtyObject.keys().forEach { key ->
                    val p = dirtyObject.optJSONObject(key) ?: return@forEach
                    put(key, SavedBookProgress(
                        chapterIndex = p.optInt("chapterIndex", 0),
                        charOffset = p.optInt("charOffset", 0),
                        progressPercent = p.optDouble("percent", 0.0).toFloat(),
                        lastReadText = p.optString("lastRead", "刚刚"),
                        updatedAt = p.optLong("updatedAt", 0L).coerceAtLeast(0L)
                    ))
                }
            }
            CloudShelfSnapshot(books, pending, dirty)
        }.getOrDefault(CloudShelfSnapshot())
    }

    internal suspend fun saveCloudShelfSnapshot(ownerKey: String, snapshot: CloudShelfSnapshot) = withContext(Dispatchers.IO) {
        val file = cloudShelfFile(ownerKey)
        val books = snapshot.books.filter { it.isRemoteBook && !it.isPrivateImport }.distinctBy { it.id }
        val array = JSONArray()
        books.forEachIndexed { idx, b -> array.put(encodeStoredBook(b, idx)) }
        val pending = JSONObject()
        val ids = books.mapTo(hashSetOf()) { it.id }
        snapshot.pending.filterKeys { it in ids }.forEach { (id, value) -> pending.put(id, value) }
        val dirty = JSONObject()
        snapshot.dirtyProgress.filterKeys { it in ids }.forEach { (id, p) ->
            dirty.put(id, JSONObject().apply {
                put("chapterIndex", p.chapterIndex)
                put("charOffset", p.charOffset)
                put("percent", p.progressPercent.toDouble())
                put("lastRead", p.lastReadText)
                put("updatedAt", p.updatedAt)
            })
        }
        val json = JSONObject().put("owner", ownerKey).put("books", array).put("pending", pending).put("dirtyProgress", dirty)
        val stream = file.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (err: Throwable) {
            file.failWrite(stream)
            throw err
        }
    }

    suspend fun saveState(
        books: List<BookItem>,
        progressMap: Map<String, SavedBookProgress>,
        metaOverrides: Map<String, BookMetaOverride> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        val localBooks = books.filter { it.localFilePath != null }
        val json = JSONObject()
        val booksArr = JSONArray()
        localBooks.forEachIndexed { idx, b ->
            booksArr.put(encodeStoredBook(b, idx))
        }
        val progObj = JSONObject()
        progressMap.forEach { (id, p) ->
            progObj.put(
                id,
                JSONObject().apply {
                    put("chapterIndex", p.chapterIndex)
                    put("charOffset", p.charOffset)
                    put("percent", p.progressPercent.toDouble())
                    put("lastRead", p.lastReadText)
                    put("updatedAt", p.updatedAt)
                }
            )
        }
        val ovObj = JSONObject()
        metaOverrides.forEach { (id, o) ->
            ovObj.put(
                id,
                JSONObject().apply {
                    o.title?.let { put("title", it) }
                    o.author?.let { put("author", it) }
                    o.translator?.let { put("translator", it) }
                    o.publisher?.let { put("publisher", it) }
                    o.words?.let { put("words", it) }
                    o.category?.let { put("category", it) }
                    o.intro?.let { put("intro", it) }
                    o.coverImagePath?.let { put("coverImagePath", it) }
                    o.wereadBookId?.let { put("wereadBookId", it) }
                    o.wereadProgress?.let { put("wereadProgress", it.toDouble()) }
                    o.wereadSyncAt?.let { put("wereadSyncAt", it) }
                    o.wereadChapterTitle?.let { put("wereadChapterTitle", it) }
                    o.coread?.let { put("coread", it) }
                }
            )
        }
        json.put("books", booksArr)
        json.put("progress", progObj)
        json.put("metaOverrides", ovObj)
        val stream = indexFile.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            indexFile.finishWrite(stream)
        } catch (err: Throwable) {
            indexFile.failWrite(stream)
            throw err
        }
    }

    suspend fun saveScrapedCover(bookId: String, bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        if (bytes.isEmpty()) return@withContext null
        runCatching {
            val safeDirName = bookId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val bookDir = File(rootDir, safeDirName).apply { mkdirs() }
            bookDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("cover_") && f.name.endsWith(".jpg")) f.delete()
            }
            val dest = File(bookDir, "cover_${System.currentTimeMillis()}.jpg")
            dest.writeBytes(bytes)
            dest.absolutePath
        }.getOrNull()
    }

    suspend fun inspectUri(uri: Uri): Result<Pair<ImportedBookMeta, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri).orEmpty()
            val format = detectBookFormat(displayName, uri)
            val tmpFile = File.createTempFile("inspect_", ".${format.extension}", context.cacheDir)
            try {
                copyBookAndHash(uri, tmpFile, format)
                inspectBook(tmpFile, format, displayName) to displayName
            } finally {
                tmpFile.delete()
            }
        }
    }

    /**
     * A shelf import is deliberately a different entry point from publishing. Only other private
     * editions participate in deduplication. A public/downloaded copy is an independent identity.
     */
    suspend fun importPrivateFromUri(uri: Uri, existingBooks: List<BookItem>): Result<BookItem> =
        importBook(uri, privateImport = true, existingBooks = existingBooks)

    suspend fun preparePublishedBook(
        uri: Uri,
        overrideTitle: String?,
        overrideAuthor: String?,
        overrideTranslator: String?,
        overridePublisher: String?,
        category: String,
        overrideIntro: String?,
        overrideCoverBytes: ByteArray?,
        wereadBookId: String?,
        coread: Boolean
    ): Result<BookItem> = importBook(
        uri, privateImport = false, overrideTitle = overrideTitle, overrideAuthor = overrideAuthor,
        overrideTranslator = overrideTranslator, overridePublisher = overridePublisher, category = category,
        overrideIntro = overrideIntro, overrideCoverBytes = overrideCoverBytes, wereadBookId = wereadBookId,
        coread = coread
    )

    private suspend fun importBook(
        uri: Uri,
        privateImport: Boolean,
        existingBooks: List<BookItem> = emptyList(),
        overrideTitle: String? = null,
        overrideAuthor: String? = null,
        overrideTranslator: String? = null,
        overridePublisher: String? = null,
        category: String = "未分类",
        overrideIntro: String? = null,
        overrideCoverBytes: ByteArray? = null,
        wereadBookId: String? = null,
        coread: Boolean = false
    ): Result<BookItem> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri).orEmpty()
            val format = detectBookFormat(displayName, uri)
            val ext = format.extension
            val id = (if (privateImport) "private-" else "local-") + UUID.randomUUID()
            val bookDir = File(rootDir, id)
            check(bookDir.mkdir()) { "无法创建本地存储目录" }
            var keep = false
            try {
                val dest = File(bookDir, "book.$ext")
                val digest = copyBookAndHash(uri, dest, format)
                // Pre-upgrade private books acquire their digest lazily; IDs, notes and progress stay intact.
                if (privateImport) {
                    val same = existingBooks.firstOrNull { candidate ->
                        if (!candidate.isPrivateImport) return@firstOrNull false
                        val file = candidate.localFilePath?.let(::File) ?: return@firstOrNull false
                        if (!file.isFile || file.length() != dest.length()) return@firstOrNull false
                        val existingDigest = candidate.contentSha256 ?: file.inputStream().use {
                            hashAndCopy(it, null, file.length())
                        }
                        existingDigest == digest
                    }
                    if (same != null) return@runCatching same.copy(inShelf = true, contentSha256 = digest)
                }
                val meta = inspectBook(dest, format, displayName)
                val coverPath = (overrideCoverBytes?.takeIf { it.isNotEmpty() } ?: meta.coverBytes)?.let { bytes ->
                    File(bookDir, "cover_original").also { it.writeBytes(bytes) }.absolutePath
                }
                val palette = palettes[id.hashCode().mod(palettes.size)]
                BookItem(
                    id = id,
                    title = overrideTitle?.trim()?.ifBlank { null } ?: meta.title,
                    author = overrideAuthor?.trim()?.ifBlank { null } ?: meta.author,
                    translator = overrideTranslator?.trim()?.ifBlank { null } ?: meta.translator,
                    publisher = overridePublisher?.trim()?.ifBlank { null } ?: meta.publisher,
                    words = meta.wordCountText,
                    category = category,
                    kicker = "${format.code} EDITION",
                    bgTop = palette.bgTop, bgBottom = palette.bgBottom, spineBg = palette.spine,
                    aura = palette.aura, motif = palette.motif,
                    inShelf = true, progress = 0f, lastRead = "尚未翻开",
                    coread = coread,
                    intro = overrideIntro?.trim()?.ifBlank { null } ?: meta.intro,
                    localFilePath = dest.absolutePath,
                    coverImagePath = coverPath,
                    format = format.code,
                    chapterCount = meta.chapterCount,
                    wereadBookId = wereadBookId,
                    isPrivateImport = privateImport,
                    contentSha256 = digest
                ).also { keep = true }
            } finally {
                if (!keep) bookDir.deleteRecursively()
            }
        }
    }

    private fun inspectBook(file: File, format: BookFormat, displayName: String): ImportedBookMeta {
        val rawBase = displayName.substringAfterLast('/').substringAfterLast('\\')
        val cleanName = if (rawBase.lowercase(Locale.ROOT).endsWith(".fb2.zip")) {
            rawBase.dropLast(8)
        } else {
            rawBase.substringBeforeLast('.')
        }
        val fallbackTitle = cleanName.ifBlank { "未命名书籍" }
        return BookFormatRegistry.inspectMeta(format, file, fallbackTitle).getOrThrow()
    }

    private fun copyBookAndHash(uri: Uri, dest: File, format: BookFormat): String {
        val input = context.contentResolver.openInputStream(uri) ?: error("无法打开所选文件")
        return input.use { src -> dest.outputStream().use { out -> hashAndCopy(src, out, format.maxBytes) } }
    }

    private fun hashAndCopy(input: java.io.InputStream, output: OutputStream?, limitBytes: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32 * 1024)
        var copied = 0L
        while (true) {
            val size = input.read(buffer)
            if (size == -1) break
            copied += size
            require(copied <= limitBytes) { "文件过大（上限 ${limitBytes / 1024 / 1024} MiB）" }
            digest.update(buffer, 0, size)
            output?.write(buffer, 0, size)
        }
        require(copied > 0L) { "文件内容为空" }
        return digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    suspend fun loadDocument(book: BookItem, includePdfOutline: Boolean = true): ReaderDocument = withContext(Dispatchers.IO) {
        val document = documentLock.withLock { readDocument(book) }
        // The details screen can request bookmarks without blocking a concurrent quick open.
        if (!includePdfOutline) return@withContext document
        val detailed = PdfDocumentParser.withOutline(document)
        if (detailed !== document) documentLock.withLock {
            // A different book or edition may have opened while the outline was being read.
            val cached = lastDocument
            if (cached != null && cached.document.chapters === document.chapters) {
                lastDocument = cached.copy(document = detailed)
            }
        }
        detailed
    }

    /**
     * Resolve a real document before navigating. Download to a sibling temporary file and parse
     * before publishing it into the cache; a network/format error must not create a fake chapter,
     * replace a valid cached file, or change the book's saved reading position.
     */
    suspend fun prepareReadableBook(
        book: BookItem,
        download: (suspend (File) -> File)?
    ): BookItem = withContext(Dispatchers.IO) {
        documentLock.withLock {
            if (book.localFilePath != null) {
                try {
                    val parsed = readDocument(book)
                    return@withLock book.copy(chapterCount = parsed.chapters.size)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (err: Exception) {
                    if (book.isPrivateImport || !book.isRemoteBook) throw err
                }
            }
            require(book.isRemoteBook && !book.isPrivateImport) { "本地正文不可用，请重新导入原文件" }
            val format = BookFormatRegistry.resolveBookFormat(book.format, book.localFilePath)
            val ext = format.extension
            require(book.id.matches(Regex("[A-Za-z0-9_-]{1,160}"))) { "书籍标识无效" }
            val dir = File(rootDir, book.id)
            check(dir.isDirectory || dir.mkdirs()) { "无法创建本地正文目录" }
            val dest = File(dir, "book.$ext")
            // A concurrently opened or synchronized copy may have completed since the caller's snapshot.
            if (dest.isFile && dest.absolutePath != book.localFilePath) {
                val cached = book.copy(localFilePath = dest.absolutePath)
                try {
                    val parsed = readDocument(cached)
                    return@withLock cached.copy(chapterCount = parsed.chapters.size)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) { /* re-fetch invalid cache */ }
            }
            requireNotNull(download) { "正文尚未下载，请登录云端后重试" }
            val temporary = File.createTempFile("download_", ".$ext", dir)
            try {
                download(temporary)
                val parsed = readDocument(book.copy(localFilePath = temporary.absolutePath))
                // Same-directory rename is atomic on Android/Linux; no reader can observe a partial file.
                check(temporary.renameTo(dest)) { "无法保存已下载的正文" }
                val installed = parsed.copy(
                    epubFilePath = if (format in setOf(BookFormat.EPUB, BookFormat.DOCX, BookFormat.CBZ)) dest.absolutePath else null,
                    sourceFilePath = dest.absolutePath
                )
                lastDocument = CachedDocument(dest.path, dest.length(), dest.lastModified(), installed)
                book.copy(localFilePath = dest.absolutePath, chapterCount = installed.chapters.size)
            } finally {
                temporary.delete()
                if (lastDocument?.path == temporary.absolutePath) lastDocument = null
            }
        }
    }

    private fun readDocument(book: BookItem): ReaderDocument {
        val file = requireNotNull(book.localFilePath?.let(::File)) { "本地正文尚未下载" }
        require(file.isFile && file.length() > 0) { "本地正文不存在或为空" }
        val format = BookFormatRegistry.resolveBookFormat(book.format, file.name)
        require(file.length() <= format.maxBytes) { "正文文件过大" }
        val hit = lastDocument?.takeIf {
            it.path == file.absolutePath && it.size == file.length() && it.modified == file.lastModified() &&
                it.document.bookId == book.id
        }?.document
        if (hit != null) return hit.copy(title = book.title, author = book.author)
        // Release the previous novel before allocating a new one.
        lastDocument = null
        val parsed = try {
            if (format == BookFormat.PDF) PdfDocumentParser.openForReading(book.id, book.title, file)
            else BookFormatRegistry.parseDocument(format, book.id, book.title, file).getOrThrow()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (memory: OutOfMemoryError) {
            throw IllegalArgumentException("正文排版超出设备可用内存，请关闭后台应用或尝试更小的版本", memory)
        } catch (depth: StackOverflowError) {
            throw IllegalArgumentException("电子书结构过深，无法安全读取", depth)
        } catch (err: Exception) {
            throw IllegalArgumentException(err.message ?: "正文无法阅读，文件可能已损坏或格式不受支持", err)
        }
        require(parsed.chapters.isNotEmpty()) { "正文没有可阅读的章节" }
        lastDocument = CachedDocument(file.absolutePath, file.length(), file.lastModified(), parsed)
        return parsed.copy(title = book.title, author = book.author)
    }

    suspend fun loadBitmapFromEpub(epubPath: String, entryPath: String, maxWidthPx: Int): Bitmap? =
        loadBitmapFromZip(epubPath, entryPath, maxWidthPx)

    /**
     * 统一多格式插图按需降采样加载：
     * - 支持 data:image Base64 内嵌图（Markdown / HTML）
     * - 支持本地相对路径图（Markdown）
     * - 支持 FB2 `<binary>` 按需解码 (`fb2://id`)
     * - 支持 MOBI / AZW3 PalmDB 图片记录按需读取 (`mobi-img://recordIdx`)
     * - 支持 EPUB / DOCX / CBZ Zip 条目读取
     */
    suspend fun loadBookImage(
        sourceFilePath: String?,
        entryPath: String,
        localFilePath: String?,
        maxWidthPx: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes: ByteArray? = when {
                entryPath.startsWith("data:image/", ignoreCase = true) -> {
                    val b64 = entryPath.substringAfter("base64,", "")
                    if (b64.isNotEmpty()) java.util.Base64.getDecoder().decode(b64.replace(Regex("\\s+"), "")) else null
                }
                !localFilePath.isNullOrBlank() && !sourceFilePath.isNullOrBlank() -> {
                    val root = File(sourceFilePath).canonicalFile.parentFile ?: return@withContext null
                    val image = File(localFilePath).canonicalFile
                    if (!image.toPath().startsWith(root.toPath()) || !image.isFile ||
                        image.length() !in 1..16L * 1024 * 1024) return@withContext null
                    image.readBytes()
                }
                entryPath.startsWith(Fb2Parser.BINARY_URI_PREFIX) && !sourceFilePath.isNullOrBlank() -> {
                    Fb2Parser.readEmbeddedBinary(File(sourceFilePath), entryPath)
                }
                entryPath.startsWith(MobiAzw3Parser.IMAGE_URI_PREFIX) && !sourceFilePath.isNullOrBlank() -> {
                    MobiAzw3Parser.readImageRecord(File(sourceFilePath), entryPath)
                }
                !sourceFilePath.isNullOrBlank() -> {
                    ZipFile(File(sourceFilePath)).use { zip -> EpubParser.readEntryBytes(zip, entryPath) }
                }
                else -> null
            }
            if (bytes == null || bytes.isEmpty()) return@withContext null
            decodeDownsampledBitmap(bytes, maxWidthPx)
        }.getOrNull()
    }

    private suspend fun loadBitmapFromZip(zipPath: String, entryPath: String, maxWidthPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                ZipFile(File(zipPath)).use { zip ->
                    val bytes = EpubParser.readEntryBytes(zip, entryPath) ?: return@use null
                    decodeDownsampledBitmap(bytes, maxWidthPx)
                }
            }.getOrNull()
        }

    private fun decodeDownsampledBitmap(bytes: ByteArray, maxWidthPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val targetW = maxWidthPx.coerceAtLeast(320)
        // Bound both dimensions and pixel count for tall webtoon strips.
        while (bounds.outWidth / sample > targetW * 1.5f ||
            bounds.outHeight / sample > 8192 ||
            (bounds.outWidth.toLong() / sample) * (bounds.outHeight / sample) > 4_000_000L) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    suspend fun importCustomBackgroundImage(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bgDir = File(context.filesDir, "dengye_bg").apply { mkdirs() }
            val tmpFile = File(context.cacheDir, "bg_pick_${System.currentTimeMillis()}.tmp")
            try {
                copyUriToFile(uri, tmpFile)
                val rawBytes = tmpFile.readBytes()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    throw IllegalStateException("所选文件不是有效图片")
                }
                var sample = 1
                while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 2600) {
                    sample *= 2
                }
                val bmp = BitmapFactory.decodeByteArray(
                    rawBytes, 0, rawBytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                ) ?: throw IllegalStateException("图片解码失败")
                bgDir.listFiles()?.forEach { it.delete() }
                val dest = File(bgDir, "bg_${System.currentTimeMillis()}.jpg")
                dest.outputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                bmp.recycle()
                dest.absolutePath
            } finally {
                tmpFile.delete()
            }
        }
    }

    suspend fun importCustomFontFile(uri: Uri): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri) ?: "custom_font.ttf"
            val lower = displayName.lowercase(Locale.ROOT)
            if (!lower.endsWith(".ttf") && !lower.endsWith(".otf") && !lower.endsWith(".ttc")) {
                throw IllegalStateException("请选择 .ttf / .otf / .ttc 格式的字体文件")
            }
            val fontsDir = File(context.filesDir, "dengye_fonts").apply { mkdirs() }
            val ext = lower.substringAfterLast('.', "ttf")
            val dest = File.createTempFile("custom_", ".$ext", fontsDir)
            try {
                copyUriToFile(uri, dest)
                check(android.graphics.Typeface.Builder(dest).build() != null) { "无法加载该字体文件" }
                dest.absolutePath to displayName.substringBeforeLast('.').ifBlank { "自定义" }
            } catch (error: Exception) {
                dest.delete()
                throw error
            }
        }
    }

    suspend fun deleteImportedFont(path: String) = withContext(Dispatchers.IO) {
        val file = File(path)
        val dir = File(context.filesDir, "dengye_fonts")
        if (file.parentFile == dir && file.name.startsWith("custom_")) {
            com.readingtogether.reader.reader.engine.ReaderTypefaceProvider.forgetCustomFont(path)
            if (file.isFile) file.delete()
        }
    }

    fun formatNowLabel(): String {
        val sdf = SimpleDateFormat("今天 HH:mm", Locale.CHINA)
        return sdf.format(Date())
    }

    suspend fun deleteLocalBookFiles(bookId: String) = withContext(Dispatchers.IO) {
        val dir = File(rootDir, bookId)
        if (dir.exists()) dir.deleteRecursively()
        val coverDir = File(context.cacheDir, "dengye_covers")
        if (coverDir.exists()) {
            coverDir.listFiles()?.filter { it.name.startsWith(bookId) }?.forEach { it.delete() }
        }
    }

    /**
     * 将刚上传成功的本地书籍目录迁移到服务端正式 ID（彻底避免 local-* 与 bk_* 并存双份）
     */
    suspend fun migrateLocalBookId(oldId: String, newId: String): Pair<String?, String?> =
        withContext(Dispatchers.IO) {
            if (oldId == newId) return@withContext null to null
            val safeNew = newId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val oldDir = File(rootDir, oldId)
            val newDir = File(rootDir, safeNew)
            if (!oldDir.exists()) return@withContext null to null
            if (newDir.exists()) {
                oldDir.listFiles()?.forEach { f ->
                    val target = File(newDir, f.name)
                    if (!target.exists()) f.copyTo(target, overwrite = true)
                }
                oldDir.deleteRecursively()
            } else {
                if (!oldDir.renameTo(newDir)) {
                    oldDir.copyRecursively(newDir, overwrite = true)
                    oldDir.deleteRecursively()
                }
            }
            val bookFile = BookFormat.ALL_EXTENSIONS.map { File(newDir, "book.$it") }.firstOrNull { it.exists() }
            val coverFile = newDir.listFiles()?.firstOrNull { it.name.startsWith("cover_") && it.isFile }
            bookFile?.absolutePath to coverFile?.absolutePath
        }

    private fun copyUriToFile(uri: Uri, dest: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法打开所选文件")
        input.use { src ->
            dest.outputStream().use { dst ->
                src.copyTo(dst, bufferSize = 32 * 1024)
            }
        }
    }

    suspend fun fileLabel(uri: Uri): String = withContext(Dispatchers.IO) {
        queryDisplayName(uri)?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "未命名文件"
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun detectBookFormat(displayName: String, uri: Uri): BookFormat {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        return BookFormatRegistry.detectFormat(displayName, mime)
    }
}
