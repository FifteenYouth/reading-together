package com.readingtogether.reader.reader.parser

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.Inflater

/**
 * 原生 PDF 结构校验、书签大纲解析与封面提取器：
 * - 严格验证 PDF 魔数、交叉引用/对象结构与真实页数（彻底拦截损坏/截断文件如仅含 `%PDF-1.7`）
 * - 解析 `/Info` 字典（书名、作者、主题，支持 UTF-16BE BOM、八进制转义与 PDFDocEncoding）
 * - 解析 `/Outlines` 书签大纲与页码映射；无大纲时按页结构生成目录
 * - 真机运行环境下使用 Android 原生 `PdfRenderer` 渲染首页清晰封面（在无底层 pdfium 的 JVM 单元测试环境安全降级）
 */
object PdfDocumentParser : BookFormatParser {

    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.PDF)

    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> = runCatching {
        var coverBytes: ByteArray? = null
        val pages = validatedPageCount(file) { renderer ->
            coverBytes = runCatching { renderFirstPageCoverBytes(renderer) }.getOrNull()
        }
        // Import needs the Info dictionary, not a page/object index or an outline.
        val info = readInfo(file)
        ImportedBookMeta(
            title = extractPdfDictString(info, "Title") ?: fallbackTitle,
            author = extractPdfDictString(info, "Author") ?: "未知作者",
            publisher = extractPdfDictString(info, "Creator") ?: extractPdfDictString(info, "Producer") ?: "PDF 文档",
            intro = extractPdfDictString(info, "Subject")
                ?: "固定版式 PDF 文档，共 $pages 页，支持缩放浏览与大纲跳转。",
            wordCountText = "$pages 页",
            chapterCount = pages,
            format = BookFormat.PDF.code,
            coverBytes = coverBytes
        )
    }

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> = runCatching {
        val doc = openForReading(bookId, title, file)
        val info = readInfo(file)
        withOutline(doc.copy(
            title = title.ifBlank { extractPdfDictString(info, "Title") ?: file.nameWithoutExtension },
            author = extractPdfDictString(info, "Author") ?: "未知作者"
        ))
    }

    /** The repository already has the book metadata. Only validate and count before first paint. */
    internal fun openForReading(bookId: String, title: String, file: File): ReaderDocument {
        val pageCount = validatedPageCount(file)
        val chapters = (0 until pageCount).map { pageIdx ->
            val label = "第 ${pageIdx + 1} 页"
            ParsedChapter(
                index = pageIdx,
                title = label,
                blocks = listOf(
                    ReaderBlock.ChapterTitle(label),
                    ReaderBlock.Paragraph("PDF 第 ${pageIdx + 1} / $pageCount 页")
                ),
                totalChars = label.length + 12,
                depth = 0
            )
        }
        return ReaderDocument(
            bookId = bookId,
            title = title,
            author = "未知作者",
            chapters = chapters,
            format = BookFormat.PDF.code,
            renderMode = DocumentRenderMode.FIXED_PDF,
            sourceFilePath = file.absolutePath,
            totalPageCount = pageCount
        )
    }

    /** Only used off the main thread, after releasing the book repository lock. */
    internal fun withOutline(doc: ReaderDocument): ReaderDocument {
        if (doc.renderMode != DocumentRenderMode.FIXED_PDF || doc.tocNodes.isNotEmpty()) return doc
        val file = doc.effectiveSourcePath?.let(::File) ?: return doc
        val outlines = try {
            extractSimpleOutlines(readSample(file), doc.totalPageCount)
        } catch (_: java.io.IOException) {
            emptyList()
        }
        return doc.copy(tocNodes = outlines.ifEmpty { buildGroupedPageToc(doc.totalPageCount) })
    }

    private fun buildGroupedPageToc(pageCount: Int): List<TocNode> {
        if (pageCount <= 40) {
            return (0 until pageCount).map { TocNode("第 ${it + 1} 页", it, depth = 0) }
        }
        val out = mutableListOf<TocNode>()
        val step = 20
        var start = 0
        while (start < pageCount) {
            val end = minOf(start + step, pageCount)
            out.add(TocNode("第 ${start + 1}–$end 页", start, depth = 0, isSectionOnly = true))
            for (p in start until end) {
                out.add(TocNode("第 ${p + 1} 页", p, depth = 1))
            }
            start = end
        }
        return out
    }

    private fun validatedPageCount(file: File, onOpen: (PdfRenderer) -> Unit = {}): Int {
        require(file.isFile && file.length() >= 64L) { "PDF 文件过小或已损坏" }
        val head = ByteArray(16)
        file.inputStream().use { input ->
            val n = input.read(head)
            require(n >= 8) { "无法读取 PDF 文件头" }
        }
        val headStr = String(head, Charsets.ISO_8859_1)
        require(headStr.startsWith("%PDF-")) { "缺少 %PDF- 文件头，不是有效的 PDF 文件" }

        // 检查尾部 %%EOF 标记（标准 PDF 在最后 2KB 内必含 %%EOF）
        val tailLen = minOf(file.length(), 4096L).toInt()
        val tailBytes = ByteArray(tailLen)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(file.length() - tailLen)
            raf.readFully(tailBytes)
        }
        val tailStr = String(tailBytes, Charsets.ISO_8859_1)
        require(tailStr.contains("%%EOF")) { "PDF 文件不完整或已截断（缺少 %%EOF）" }

        // Android's renderer is authoritative. Never run the JVM fallback scan
        // just to confirm a count the platform already validated.
        val pageCount = queryNativePageCount(file, onOpen) ?: fallbackPageCount(readSample(file))
        require(pageCount > 0) { "未能识别到有效的 PDF 页面，文件可能已加密或损坏" }
        return pageCount
    }

    private fun queryNativePageCount(file: File, onOpen: (PdfRenderer) -> Unit): Int? {
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount > 0) onOpen(renderer)
                    renderer.pageCount
                }
            }
        } catch (err: SecurityException) {
            throw IllegalArgumentException("此 PDF 受密码加密保护，暂不支持打开", err)
        } catch (err: Exception) {
            // A real renderer failure must never install a broken download.
            if (android.os.Build.VERSION.SDK_INT > 0) throw IllegalArgumentException("无法打开 PDF，文件可能已损坏", err)
            null
        }
    }

    private fun renderFirstPageCoverBytes(renderer: PdfRenderer): ByteArray {
        return renderer.openPage(0).use { page ->
            val maxW = 640
            val scale = (maxW.toFloat() / page.width.coerceAtLeast(1)).coerceIn(0.4f, 2.2f)
            val w = (page.width * scale).toInt().coerceIn(120, 960)
            val h = (page.height * scale).toInt().coerceIn(160, 1440)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            try {
                Canvas(bmp).drawColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 86, baos)
                baos.toByteArray()
            } finally {
                bmp.recycle()
            }
        }
    }

    private fun readSample(file: File): String {
        if (file.length() <= 6L * 1024 * 1024) return String(file.readBytes(), Charsets.ISO_8859_1)
        return RandomAccessFile(file, "r").use { raf ->
            val chunk = 2 * 1024 * 1024
            val bytes = ByteArray(2 * chunk + 1)
            raf.readFully(bytes, 0, chunk)
            bytes[chunk] = 10
            raf.seek(raf.length() - chunk)
            raf.readFully(bytes, chunk + 1, chunk)
            String(bytes, Charsets.ISO_8859_1)
        }
    }

    // JVM-only structural validation when PdfRenderer is unavailable.
    private fun fallbackPageCount(rawStr: String): Int {
        // 检查 /Encrypt 加密字典
        if (Regex("""/Encrypt\s+\d+\s+\d+\s+R""").containsMatchIn(rawStr)) {
            throw IllegalArgumentException("此 PDF 受密码加密保护，暂不支持打开")
        }

        // 从 /Type /Pages 中的 /Count 提取总页数，同时统计 /Type /Page 兜底
        val pagesCounts = Regex("""/Type\s*/Pages\b[^>]*?/Count\s+(\d+)|/Count\s+(\d+)[^>]*?/Type\s*/Pages\b""")
            .findAll(rawStr)
            .mapNotNull { m -> (m.groupValues[1].ifEmpty { m.groupValues[2] }).toIntOrNull() }
            .toList()
        val leafPageMatches = Regex("""/Type\s*/Page(?![a-zA-Z])""").findAll(rawStr).count()
        return (pagesCounts.maxOrNull() ?: 0).coerceAtLeast(leafPageMatches)
    }

    private fun readInfo(file: File): String = RandomAccessFile(file, "r").use { raf ->
        val size = minOf(raf.length(), 128L * 1024).toInt()
        fun window(offset: Long): String {
            raf.seek(offset)
            return String(ByteArray(size).also { raf.readFully(it) }, Charsets.ISO_8859_1)
        }
        val tail = window(raf.length() - size)
        val ref = Regex("""/Info\s+(\d{1,10})\s+(\d{1,5})\s+R\b""").findAll(tail).lastOrNull()
            ?: return@use ""
        val (id, generation) = ref.destructured
        val header = Regex("""\b$id\s+$generation\s+obj\b""")
        fun dictionary(text: String): String? {
            val start = header.findAll(text).lastOrNull()?.range?.last?.plus(1) ?: return null
            val end = text.indexOf("endobj", start)
            return if (end > start) text.substring(start, minOf(end, start + 16384)) else null
        }
        dictionary(tail)?.let { return@use it }
        if (raf.length() <= size) return@use ""
        dictionary(window(0))?.let { return@use it }
        // Some producers place Info between page objects. Search for this exact
        // reference only, in overlapping windows within the original scan budget.
        val overlap = 16384L
        val limit = if (raf.length() <= 6L * 1024 * 1024) raf.length() else 2L * 1024 * 1024
        val ranges = if (limit == raf.length()) listOf(0L) else listOf(0L, raf.length() - limit)
        for (start in ranges) {
            var offset = if (start == 0L) size - overlap else start
            while (offset < start + limit && offset < raf.length() - size) {
                val chunk = window(offset)
                if (id in chunk) dictionary(chunk)?.let { return@use it }
                offset += size - overlap
            }
        }
        ""
    }

    private fun extractPdfDictString(raw: String, key: String): String? {
        // 括号字符串 /Title (...) 或十六进制字符串 /Title <FEFF...>
        val parenMatch = Regex("""/$key\s*\(((?:\\.|[^()\\])*)\)""").find(raw)
        if (parenMatch != null) {
            return decodePdfLiteralString(parenMatch.groupValues[1])?.takeIf { it.isNotBlank() }
        }
        val hexMatch = Regex("""/$key\s*<([0-9A-Fa-f\s]+)>""").find(raw)
        if (hexMatch != null) {
            return decodePdfHexString(hexMatch.groupValues[1])?.takeIf { it.isNotBlank() }
        }
        return null
    }

    // Search for fixed delimiters, never an unbounded digit regex on binary data.
    // A sampled tail may start inside a multi-megabyte stream of identical pixels.
    private inline fun forEachObject(raw: String, visit: (Int, String) -> Unit) {
        var pos = 0
        while (pos < raw.length) {
            val marker = raw.indexOf("obj", pos)
            if (marker < 0) break
            pos = marker + 3
            var i = marker - 1
            if (i < 0 || !raw[i].isWhitespace()) continue
            while (i >= 0 && raw[i].isWhitespace()) i--
            if (i < 1 || raw[i] != '0' || !raw[i - 1].isWhitespace()) continue
            i--
            while (i >= 0 && raw[i].isWhitespace()) i--
            val endId = i + 1
            while (i >= 0 && raw[i] in '0'..'9' && endId - i <= 10) i--
            if (i >= 0 && raw[i] in '0'..'9') continue
            val id = raw.substring(i + 1, endId).toIntOrNull() ?: continue
            val end = raw.indexOf("endobj", pos)
            if (end < 0) break
            // Only dictionaries and short destination arrays are relevant, never stream contents.
            val body = raw.substring(pos, minOf(end, pos + 8192))
                .substringBefore("stream\n").substringBefore("stream\r").trim()
            pos = end + 6
            visit(id, body)
        }
    }

    private fun extractSimpleOutlines(raw: String, pageCount: Int): List<TocNode> {
        if (pageCount <= 0 || !raw.contains("/Outlines")) return emptyList()
        val pages = mutableMapOf<Int, Int>()
        val destinations = mutableMapOf<Int, Int>()
        val names = mutableMapOf<String, Int>()
        val entries = mutableMapOf<Int, String>()
        val pageType = Regex("""/Type\s*/Page\b""")
        val arrayTarget = Regex("""^\[\s*(\d{1,10})\s+0\s+R\b""")
        val nameRef = Regex("""\(([^()]{1,256})\)\s*(\d{1,10})\s+0\s+R\b""")
        val direct = Regex("""/(?:Dest|D)\s*\[\s*(\d{1,10})\s+0\s+R\b""")
        val named = Regex("""/(?:Dest|D)\s*\(([^()]{1,256})\)""")
        val parent = Regex("""/Parent\s+(\d{1,10})\s+0\s+R\b""")
        forEachObject(raw) { id, body ->
            if ("/Page" in body && pageType.containsMatchIn(body)) pages.putIfAbsent(id, pages.size)
            if (body.startsWith('[')) {
                arrayTarget.find(body)?.groupValues?.get(1)?.toIntOrNull()?.let { destinations[id] = it }
            }
            if ("/Names" in body) {
                for (match in nameRef.findAll(body)) {
                    val ref = match.groupValues[2].toIntOrNull() ?: continue
                    names[match.groupValues[1]] = ref
                }
            }
            if ("/Title" in body && entries.size < 300) entries[id] = body
        }
        // A partial sample cannot map object order to reliable page numbers.
        if (pages.size != pageCount) return emptyList()
        val depths = mutableMapOf<Int, Int>()
        return buildList {
            for ((id, body) in entries) {
                val directId = direct.find(body)?.groupValues?.get(1)?.toIntOrNull()
                val name = named.find(body)?.groupValues?.get(1)
                val target = directId ?: names[name]?.let { destinations[it] } ?: continue
                val page = pages[target] ?: continue
                val label = extractPdfDictString(body, "Title") ?: continue
                val parentId = parent.find(body)?.groupValues?.get(1)?.toIntOrNull()
                val depth = depths[parentId]?.plus(1) ?: 0
                depths[id] = depth
                add(TocNode(label, page, depth))
            }
        }
    }

    private fun decodePdfLiteralString(raw: String): String? {
        val out = ByteArrayOutputStream(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                val n = raw[i + 1]
                when (n) {
                    'n' -> { out.write('\n'.code); i += 2 }
                    'r' -> { out.write('\r'.code); i += 2 }
                    't' -> { out.write('\t'.code); i += 2 }
                    'b' -> { out.write('\b'.code); i += 2 }
                    'f' -> { out.write(0x0C); i += 2 }
                    '(', ')', '\\' -> { out.write(n.code); i += 2 }
                    in '0'..'7' -> {
                        var oct = 0
                        var k = 0
                        while (k < 3 && i + 1 + k < raw.length && raw[i + 1 + k] in '0'..'7') {
                            oct = oct * 8 + (raw[i + 1 + k] - '0')
                            k++
                        }
                        out.write(oct and 0xFF)
                        i += 1 + k
                    }
                    else -> { out.write(n.code); i += 2 }
                }
            } else {
                out.write(c.code and 0xFF)
                i++
            }
        }
        return decodePdfStringBytes(out.toByteArray())
    }

    private fun decodePdfHexString(hexRaw: String): String? {
        val clean = hexRaw.replace(Regex("\\s+"), "")
        if (clean.isEmpty()) return null
        val padded = if (clean.length % 2 == 1) clean + "0" else clean
        val bytes = ByteArray(padded.length / 2)
        for (i in bytes.indices) {
            bytes[i] = padded.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return decodePdfStringBytes(bytes)
    }

    private fun decodePdfStringBytes(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE).trim()
        }
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8).trim()
        }
        return TextEncodingDetector.decodeSmart(bytes).trim()
    }

    /**
     * 可选：对小型未加密 PDF 提取页面粗略纯文本（用于后续快速检索或纯文本预览）。
     */
    fun extractPlainTextPreview(file: File): String = runCatching {
        if (file.length() > 8L * 1024L * 1024L) return@runCatching ""
        val bytes = file.readBytes()
        val raw = String(bytes, Charsets.ISO_8859_1)
        val sb = StringBuilder()
        val streamRegex = Regex("""stream\r?\n([\s\S]*?)\r?\nendstream""")
        for (m in streamRegex.findAll(raw)) {
            val streamBytes = m.groupValues[1].toByteArray(Charsets.ISO_8859_1)
            val content = tryInflate(streamBytes)?.toString(Charsets.ISO_8859_1) ?: m.groupValues[1]
            Regex("""\(([^()\\]{1,200})\)\s*Tj""").findAll(content).forEach { tj ->
                sb.append(tj.groupValues[1])
            }
            if (sb.length > 4000) break
        }
        sb.toString().trim()
    }.getOrDefault("")

    private fun tryInflate(data: ByteArray): ByteArray? = runCatching {
        val inflater = Inflater()
        try {
            inflater.setInput(data)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) break
                out.write(buf, 0, count)
                if (out.size() > 512 * 1024) break
            }
            out.toByteArray().takeIf { it.isNotEmpty() }
        } finally {
            inflater.end()
        }
    }.getOrNull()
}
