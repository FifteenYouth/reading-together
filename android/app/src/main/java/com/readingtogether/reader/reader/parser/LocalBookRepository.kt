package com.readingtogether.reader.reader.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.Color
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.CoverMotif
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile

data class SavedBookProgress(
    val chapterIndex: Int,
    val charOffset: Int,
    val progressPercent: Float,
    val lastReadText: String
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
 * - 支持 Android SAF (content://) 导入 EPUB / TXT 并提取封面
 * - 持久化已导入书目列表与全部书籍的阅读进度（chapterIndex + charOffset + percent）
 * - 提供 EPUB 内嵌插图安全降采样加载
 */
class LocalBookRepository(private val context: Context) {

    private val rootDir = File(context.filesDir, "dengye_books").apply { mkdirs() }
    private val indexFile = File(rootDir, "index.json")

    private val palettes = listOf(
        CoverPalette(Color(0xFF1D40A8), Color(0xFF122668), Color(0xFF1A3894), Color(0xFF4C7BFF), CoverMotif.RIVER),
        CoverPalette(Color(0xFF9C3022), Color(0xFF621B12), Color(0xFF8C2A1E), Color(0xFFE85A3F), CoverMotif.ARCH),
        CoverPalette(Color(0xFF16181E), Color(0xFF0A0B0E), Color(0xFF181B22), Color(0xFF5B87FF), CoverMotif.ORBIT),
        CoverPalette(Color(0xFF1F332C), Color(0xFF111C18), Color(0xFF1E3029), Color(0xFF45A17D), CoverMotif.SUN),
        CoverPalette(Color(0xFF343842), Color(0xFF1E2128), Color(0xFF2D313A), Color(0xFF8C96AA), CoverMotif.MOON),
        CoverPalette(Color(0xFF48443C), Color(0xFF25231E), Color(0xFF3F3B34), Color(0xFFD99A3B), CoverMotif.WINDOW)
    )

    suspend fun loadState(): LoadedRepoState = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) {
            return@withContext LoadedRepoState(emptyList(), emptyMap(), emptyMap())
        }
        runCatching {
            val json = JSONObject(indexFile.readText(Charsets.UTF_8))
            val booksArr = json.optJSONArray("books") ?: JSONArray()
            val books = mutableListOf<BookItem>()
            for (i in 0 until booksArr.length()) {
                val obj = booksArr.getJSONObject(i)
                val filePath = obj.optString("localFilePath").takeIf { it.isNotBlank() }
                if (filePath != null && !File(filePath).exists()) continue
                val palette = palettes[obj.optInt("paletteIdx", i).mod(palettes.size)]
                books.add(
                    BookItem(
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
                        wereadBookId = obj.optString("wereadBookId").takeIf { it.isNotBlank() },
                        wereadChapterTitle = obj.optString("wereadChapterTitle").takeIf { it.isNotBlank() },
                        isRemoteBook = obj.optBoolean("isRemoteBook", false),
                        remoteCoverUrl = obj.optString("remoteCoverUrl").takeIf { it.isNotBlank() },
                        remoteFileUrl = obj.optString("remoteFileUrl").takeIf { it.isNotBlank() }
                    )
                )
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
                    lastReadText = p.optString("lastRead", "刚刚")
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

    suspend fun saveState(
        books: List<BookItem>,
        progressMap: Map<String, SavedBookProgress>,
        metaOverrides: Map<String, BookMetaOverride> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        val localBooks = books.filter { it.localFilePath != null }
        val json = JSONObject()
        val booksArr = JSONArray()
        localBooks.forEachIndexed { idx, b ->
            booksArr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("title", b.title)
                    put("author", b.author)
                    put("translator", b.translator)
                    put("publisher", b.publisher)
                    put("words", b.words)
                    put("category", b.category)
                    put("kicker", b.kicker)
                    put("paletteIdx", kotlin.math.abs(b.id.hashCode() + idx) % palettes.size)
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
                    put("isRemoteBook", b.isRemoteBook)
                    put("remoteCoverUrl", b.remoteCoverUrl ?: "")
                    put("remoteFileUrl", b.remoteFileUrl ?: "")
                }
            )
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
        indexFile.writeText(json.toString(), Charsets.UTF_8)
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
            val displayName = queryDisplayName(uri) ?: "imported_book.epub"
            val ext = detectExtension(displayName, uri)
            val tmpFile = File(context.cacheDir, "inspect_${System.currentTimeMillis()}.$ext")
            try {
                copyUriToFile(uri, tmpFile)
                val meta = if (ext == "txt") {
                    TxtParser.inspectMeta(tmpFile).getOrThrow()
                } else {
                    EpubParser.inspectMeta(tmpFile).getOrThrow()
                }
                val finalTitle = if (meta.title.isBlank() || meta.title.startsWith("inspect_")) {
                    displayName.substringBeforeLast('.')
                } else meta.title
                meta.copy(title = finalTitle) to displayName
            } finally {
                tmpFile.delete()
            }
        }
    }

    suspend fun importFromUri(
        uri: Uri,
        overrideTitle: String? = null,
        overrideAuthor: String? = null,
        overrideTranslator: String? = null,
        overridePublisher: String? = null,
        category: String = "文学",
        overrideIntro: String? = null,
        overrideCoverBytes: ByteArray? = null,
        wereadBookId: String? = null,
        coread: Boolean = false,
        inShelf: Boolean = true
    ): Result<BookItem> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri) ?: "book_${System.currentTimeMillis()}.epub"
            val ext = detectExtension(displayName, uri)
            val id = "local-${UUID.randomUUID().toString().take(8)}"
            val bookDir = File(rootDir, id).apply { mkdirs() }
            val destFile = File(bookDir, "book.$ext")
            copyUriToFile(uri, destFile)

            val meta = if (ext == "txt") {
                TxtParser.inspectMeta(destFile).getOrThrow()
            } else {
                EpubParser.inspectMeta(destFile).getOrThrow()
            }

            val finalCoverBytes = overrideCoverBytes?.takeIf { it.isNotEmpty() }
                ?: meta.coverBytes?.takeIf { it.isNotEmpty() }
            val coverPath = finalCoverBytes?.let { bytes ->
                val cf = File(bookDir, "cover_${System.currentTimeMillis()}.jpg")
                cf.writeBytes(bytes)
                cf.absolutePath
            }

            val fallbackName = displayName.substringBeforeLast('.').ifBlank { "未命名书籍" }
            val finalTitle = overrideTitle?.trim()?.takeIf { it.isNotEmpty() }
                ?: meta.title.takeIf { it.isNotBlank() && it != "book" }
                ?: fallbackName
            val finalAuthor = overrideAuthor?.trim()?.takeIf { it.isNotEmpty() } ?: meta.author
            val finalTranslator = overrideTranslator?.trim().orEmpty()
            val finalPublisher = overridePublisher?.trim()?.takeIf { it.isNotEmpty() } ?: meta.publisher
            val finalIntro = overrideIntro?.trim()?.takeIf { it.isNotEmpty() } ?: meta.intro
            val palette = palettes[kotlin.math.abs(id.hashCode()) % palettes.size]

            BookItem(
                id = id,
                title = finalTitle,
                author = finalAuthor,
                translator = finalTranslator,
                publisher = finalPublisher,
                words = meta.wordCountText,
                category = category,
                kicker = if (ext == "txt") "TXT EDITION" else "EPUB EDITION",
                bgTop = palette.bgTop,
                bgBottom = palette.bgBottom,
                spineBg = palette.spine,
                aura = palette.aura,
                motif = palette.motif,
                inShelf = inShelf,
                progress = 0f,
                lastRead = "尚未翻开",
                currentChapter = 0,
                coread = coread,
                intro = finalIntro,
                localFilePath = destFile.absolutePath,
                coverImagePath = coverPath,
                format = ext.uppercase(Locale.ROOT),
                chapterCount = meta.chapterCount,
                currentCharOffset = 0,
                wereadBookId = wereadBookId
            )
        }
    }

    suspend fun loadDocument(book: BookItem): ReaderDocument = withContext(Dispatchers.IO) {
        val path = book.localFilePath
        if (path != null) {
            val file = File(path)
            if (file.exists()) {
                val res = if (book.format.equals("TXT", ignoreCase = true) || path.endsWith(".txt", true)) {
                    TxtParser.parseDocument(book.id, book.title, file)
                } else {
                    EpubParser.parseDocument(book.id, file)
                }
                if (res.isSuccess) return@withContext res.getOrThrow()
            }
        }
        val missingText = "当前书籍尚未下载到本地，或原文件已被移除。请联网从云端书房重新下载，或通过书架「导入」重新选取 EPUB / TXT 文件。"
        val blocks = listOf<ReaderBlock>(
            ReaderBlock.ChapterTitle("暂无本地正文"),
            ReaderBlock.Paragraph(missingText, emptyList())
        )
        ReaderDocument(
            bookId = book.id,
            title = book.title,
            author = book.author,
            chapters = listOf(ParsedChapter(0, "暂无本地正文", blocks, missingText.length + 6)),
            epubFilePath = null
        )
    }

    suspend fun loadBitmapFromEpub(epubPath: String, entryPath: String, maxWidthPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                ZipFile(File(epubPath)).use { zip ->
                    val bytes = EpubParser.readEntryBytes(zip, entryPath) ?: return@use null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    val targetW = maxWidthPx.coerceAtLeast(320)
                    while (bounds.outWidth / sample > targetW * 1.5f) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                }
            }.getOrNull()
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
            val dest = File(fontsDir, "custom_${System.currentTimeMillis()}.$ext")
            copyUriToFile(uri, dest)
            val verified = runCatching { android.graphics.Typeface.createFromFile(dest) }.getOrNull()
            if (verified == null) {
                dest.delete()
                throw IllegalStateException("无法加载该字体文件")
            }
            fontsDir.listFiles()?.forEach { if (it.absolutePath != dest.absolutePath) it.delete() }
            val cleanName = displayName.substringBeforeLast('.').take(12).ifBlank { "自定义" }
            dest.absolutePath to cleanName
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
            val bookFile = listOf("epub", "txt").map { File(newDir, "book.$it") }.firstOrNull { it.exists() }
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

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun detectExtension(displayName: String, uri: Uri): String {
        val lowerName = displayName.lowercase(Locale.ROOT)
        if (lowerName.endsWith(".txt")) return "txt"
        if (lowerName.endsWith(".epub")) return "epub"
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase(Locale.ROOT)
        return if (mime.contains("text/plain")) "txt" else "epub"
    }
}
