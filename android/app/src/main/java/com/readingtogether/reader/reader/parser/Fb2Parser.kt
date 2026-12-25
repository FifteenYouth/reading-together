package com.readingtogether.reader.reader.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.File
import java.util.Base64
import java.util.Locale
import java.util.zip.ZipFile

/**
 * 纯 Kotlin FictionBook 2 (`.fb2` / `.fb2.zip`) 解析器：
 * - 解析 `<description><title-info>` 完整书目信息（书名、作者、译者、出版社、简介、封面 Base64）
 * - 递归展开嵌套 `<section>` 生成多级 TOC 树与章节
 * - 映射 `<epigraph>` / `<poem>` / `<cite>` 为引言块 + `<text-author>` 落款块
 * - 将 `<body name="notes">` 中的注释通过 `<a type="note">` 映射为行内圆形「注」徽标
 * - 内嵌图片使用 `fb2://<binaryId>` 标识，按需解码读取，节省内存
 */
object Fb2Parser : BookFormatParser {

    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.FB2)
    const val BINARY_URI_PREFIX = "fb2://"

    private data class Fb2Meta(
        val title: String,
        val author: String,
        val translator: String,
        val publisher: String,
        val intro: String,
        val coverBinaryId: String?
    )

    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> = runCatching {
        val doc = parseXmlDocument(file)
        val meta = extractMeta(doc, fallbackTitle)
        val chapters = parseChapters(doc, meta.title)
        require(chapters.isNotEmpty()) { "FB2 文件没有可阅读的正文" }
        val coverBytes = meta.coverBinaryId?.let { decodeBinaryById(doc, it) }
        val totalChars = chapters.sumOf { it.totalChars }
        ImportedBookMeta(
            title = meta.title,
            author = meta.author,
            publisher = meta.publisher,
            intro = meta.intro.ifBlank { "FB2 电子书，共 ${chapters.size} 节。" },
            wordCountText = EpubParser.formatWordCount(totalChars),
            chapterCount = chapters.size.coerceAtLeast(1),
            format = BookFormat.FB2.code,
            coverBytes = coverBytes,
            translator = meta.translator
        )
    }

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> = runCatching {
        val doc = parseXmlDocument(file)
        val meta = extractMeta(doc, title.ifBlank { file.nameWithoutExtension })
        val finalTitle = title.ifBlank { meta.title }
        val chapters = parseChapters(doc, finalTitle)
        require(chapters.isNotEmpty()) { "FB2 文件没有可阅读的正文" }
        ReaderDocument(
            bookId = bookId,
            title = finalTitle,
            author = meta.author,
            chapters = chapters,
            epubFilePath = null,
            tocNodes = chapters.map { TocNode(it.title, it.index, it.depth) },
            format = BookFormat.FB2.code,
            renderMode = DocumentRenderMode.FLOW,
            sourceFilePath = file.absolutePath
        )
    }

    fun readEmbeddedBinary(file: File, binaryId: String): ByteArray? = runCatching {
        val cleanId = binaryId.removePrefix(BINARY_URI_PREFIX).removePrefix("#")
        val doc = parseXmlDocument(file)
        decodeBinaryById(doc, cleanId)
    }.getOrNull()

    private fun parseXmlDocument(file: File): Document {
        val bytes = readFb2RawBytes(file)
        val xml = decodeXmlBytes(bytes)
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        require(doc.selectFirst("FictionBook") != null) { "缺少 <FictionBook> 根节点，不是有效的 FB2 文件" }
        return doc
    }

    private fun readFb2RawBytes(file: File): ByteArray {
        val head = ByteArray(4)
        file.inputStream().use { input ->
            if (input.read(head) == 4 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()) {
                ZipFile(file).use { zip ->
                    val entry = zip.entries().asSequence().firstOrNull { !it.isDirectory && it.name.endsWith(".fb2", true) }
                        ?: throw IllegalArgumentException("压缩包中未找到 .fb2 文件")
                    return EpubParser.readEntryBytes(zip, entry.name)
                        ?: throw IllegalArgumentException("无法读取压缩包中的 FB2 内容")
                }
            }
        }
        return file.readBytes()
    }

    private fun decodeXmlBytes(bytes: ByteArray): String {
        val asciiHeader = String(bytes, 0, minOf(bytes.size, 256), Charsets.ISO_8859_1)
        val enc = Regex("""encoding=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(asciiHeader)?.groupValues?.get(1)
        if (!enc.isNullOrBlank()) {
            runCatching { return String(bytes, charset(enc)) }
        }
        return TextEncodingDetector.decodeSmart(bytes)
    }

    private fun extractMeta(doc: Document, fallbackTitle: String): Fb2Meta {
        val titleInfo = doc.selectFirst("description > title-info")
        val title = titleInfo?.selectFirst("book-title")?.text()?.trim().orEmpty().ifBlank { fallbackTitle }
        val authors = titleInfo?.select("author")?.mapNotNull { formatPersonName(it) }.orEmpty()
        val translators = titleInfo?.select("translator")?.mapNotNull { formatPersonName(it) }.orEmpty()
        val publisher = doc.selectFirst("description > publish-info > publisher")?.text()?.trim().orEmpty()
        val annotation = titleInfo?.selectFirst("annotation")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val coverHref = titleInfo?.selectFirst("coverpage > image")
            ?.let { it.attr("l:href").ifBlank { it.attr("xlink:href") }.ifBlank { it.attr("href") } }
            ?.removePrefix("#")?.trim()?.takeIf { it.isNotEmpty() }
        return Fb2Meta(
            title = title,
            author = authors.joinToString(" / ").ifBlank { "未知作者" },
            translator = translators.joinToString(" / "),
            publisher = publisher.ifBlank { "FB2 电子书" },
            intro = annotation,
            coverBinaryId = coverHref
        )
    }

    private fun formatPersonName(el: Element): String? {
        val parts = listOfNotNull(
            el.selectFirst("first-name")?.text()?.trim()?.takeIf { it.isNotEmpty() },
            el.selectFirst("middle-name")?.text()?.trim()?.takeIf { it.isNotEmpty() },
            el.selectFirst("last-name")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        )
        return if (parts.isNotEmpty()) parts.joinToString(" ")
        else el.selectFirst("nickname")?.text()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun decodeBinaryById(doc: Document, id: String): ByteArray? {
        val bin = doc.select("binary").firstOrNull { it.attr("id").equals(id, ignoreCase = true) } ?: return null
        val cleaned = bin.text().replace(Regex("\\s+"), "")
        if (cleaned.isEmpty()) return null
        return runCatching { Base64.getDecoder().decode(cleaned) }.getOrNull()
    }

    private fun parseChapters(doc: Document, fallbackTitle: String): List<ParsedChapter> {
        val bodies = doc.select("FictionBook > body")
        val notesMap = linkedMapOf<String, String>()
        bodies.filter { it.attr("name").equals("notes", true) || it.attr("name").equals("comments", true) }
            .forEach { noteBody ->
                noteBody.select("section[id]").forEach { sec ->
                    val id = sec.attr("id").trim()
                    val txt = sec.select("p").joinToString(" ") { it.text().trim() }
                        .ifBlank { sec.text().trim() }
                    if (id.isNotEmpty() && txt.isNotEmpty()) notesMap[id] = txt
                }
            }

        val mainBodies = bodies.filterNot {
            it.attr("name").equals("notes", true) || it.attr("name").equals("comments", true)
        }
        val sectionsOut = mutableListOf<Triple<String, Int, List<ReaderBlock>>>()
        var fnSeq = 0

        fun extractInline(el: Element): Pair<String, List<InlineFootnote>> {
            val sb = StringBuilder()
            val fns = mutableListOf<InlineFootnote>()
            fun walk(node: Node) {
                when (node) {
                    is TextNode -> sb.append(node.wholeText.replace('\u00A0', ' '))
                    is Element -> {
                        if (node.tagName().equals("a", true)) {
                            val href = node.attr("l:href").ifBlank { node.attr("xlink:href") }.ifBlank { node.attr("href") }
                            val noteId = href.removePrefix("#").trim()
                            val noteContent = notesMap[noteId]
                            if (!noteContent.isNullOrBlank()) {
                                fns.add(InlineFootnote("fb2fn_${noteId}_${fnSeq++}", sb.length, noteContent))
                                sb.append(FOOTNOTE_PLACEHOLDER_CHAR)
                                return
                            }
                        }
                        node.childNodes().forEach { walk(it) }
                    }
                }
            }
            el.childNodes().forEach { walk(it) }
            val raw = sb.toString()
            val leading = raw.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) raw.length else it }
            val trimmed = raw.trim()
            val adjusted = fns.mapNotNull { fn ->
                val p = fn.charOffset - leading
                if (p in trimmed.indices) fn.copy(charOffset = p) else null
            }
            return trimmed to adjusted
        }

        fun extractBlocks(container: Element, blocks: MutableList<ReaderBlock>) {
            for (child in container.children()) {
                when (child.tagName().lowercase(Locale.ROOT)) {
                    "title" -> {
                        val t = child.select("p").joinToString(" ") { it.text().trim() }.ifBlank { child.text().trim() }
                        if (t.isNotEmpty() && blocks.none { it is ReaderBlock.ChapterTitle }) {
                            blocks.add(ReaderBlock.ChapterTitle(t))
                        }
                    }
                    "subtitle" -> {
                        val t = child.text().trim()
                        if (t.isNotEmpty()) blocks.add(ReaderBlock.SubHeading(t, 2))
                    }
                    "p" -> {
                        val (text, fns) = extractInline(child)
                        if (text.isNotEmpty()) blocks.add(ReaderBlock.Paragraph(text, fns))
                    }
                    "epigraph", "cite" -> {
                        for (sub in child.children()) {
                            when (sub.tagName().lowercase(Locale.ROOT)) {
                                "p" -> {
                                    val (text, fns) = extractInline(sub)
                                    if (text.isNotEmpty()) blocks.add(ReaderBlock.QuoteBlock(text, fns))
                                }
                                "text-author" -> {
                                    val authorText = sub.text().trim()
                                    if (authorText.isNotEmpty()) blocks.add(ReaderBlock.AttributionBlock("——$authorText"))
                                }
                            }
                        }
                    }
                    "poem" -> {
                        val lines = child.select("v").map { it.text().trim() }.filter { it.isNotEmpty() }
                        if (lines.isNotEmpty()) {
                            blocks.add(ReaderBlock.QuoteBlock(lines.joinToString("\n")))
                        }
                        child.selectFirst("text-author")?.text()?.trim()?.takeIf { it.isNotEmpty() }?.let {
                            blocks.add(ReaderBlock.AttributionBlock("——$it"))
                        }
                    }
                    "empty-line" -> blocks.add(ReaderBlock.Divider)
                    "image" -> {
                        val href = child.attr("l:href").ifBlank { child.attr("xlink:href") }.ifBlank { child.attr("href") }
                            .removePrefix("#").trim()
                        if (href.isNotEmpty()) {
                            blocks.add(ReaderBlock.ImageBlock(zipEntryPath = "$BINARY_URI_PREFIX$href"))
                        }
                    }
                    "table" -> {
                        val rows = child.select("tr").mapNotNull { tr ->
                            val cells = tr.select("th, td").map { it.text().trim() }
                            if (cells.all { it.isEmpty() }) null else cells.joinToString(" ｜ ")
                        }
                        if (rows.isNotEmpty()) blocks.add(ReaderBlock.CodeBlock(rows.joinToString("\n"), "table"))
                    }
                }
            }
        }

        fun walkSection(sec: Element, depth: Int) {
            val childSections = sec.children().filter { it.tagName().equals("section", true) }
            val secTitle = sec.children().firstOrNull { it.tagName().equals("title", true) }
                ?.let { tEl -> tEl.select("p").joinToString(" ") { it.text().trim() }.ifBlank { tEl.text().trim() } }
                ?.takeIf { it.isNotEmpty() }
                ?: "第 ${sectionsOut.size + 1} 节"

            val ownBlocks = mutableListOf<ReaderBlock>()
            extractBlocks(sec, ownBlocks)
            val hasOwnContent = ownBlocks.any { it !is ReaderBlock.ChapterTitle && it !is ReaderBlock.Divider }
            if (hasOwnContent || childSections.isEmpty()) {
                if (ownBlocks.none { it is ReaderBlock.ChapterTitle }) {
                    ownBlocks.add(0, ReaderBlock.ChapterTitle(secTitle))
                }
                if (blocksCharCount(ownBlocks) > 0 || ownBlocks.any { it is ReaderBlock.ImageBlock }) {
                    sectionsOut.add(Triple(secTitle, depth, ownBlocks))
                }
            }
            childSections.forEach { childSec -> walkSection(childSec, depth + 1) }
        }

        for (body in mainBodies) {
            val topSections = body.children().filter { it.tagName().equals("section", true) }
            if (topSections.isNotEmpty()) {
                topSections.forEach { walkSection(it, 0) }
            } else {
                val blocks = mutableListOf<ReaderBlock>()
                extractBlocks(body, blocks)
                if (blocks.isNotEmpty()) {
                    if (blocks.none { it is ReaderBlock.ChapterTitle }) {
                        blocks.add(0, ReaderBlock.ChapterTitle(fallbackTitle))
                    }
                    sectionsOut.add(Triple(fallbackTitle, 0, blocks))
                }
            }
        }

        val depths = EpubParser.normalizeTocDepths(sectionsOut.map { it.second })
        return sectionsOut.mapIndexed { idx, (t, _, blocks) ->
            ParsedChapter(idx, t, blocks, blocksCharCount(blocks), depths.getOrElse(idx) { 0 })
        }
    }
}
