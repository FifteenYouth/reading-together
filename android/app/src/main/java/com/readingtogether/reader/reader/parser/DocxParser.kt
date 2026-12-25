package com.readingtogether.reader.reader.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

/**
 * 纯 Kotlin DOCX (Office Open XML) 解析器（基于 ZipFile + Jsoup XML，零额外依赖）：
 * - 解析 `docProps/core.xml` 元数据（标题、作者、简介）
 * - 解析 `word/document.xml` 段落、标题样式（Heading 1–6 / 标题 1–6）自动构建多级目录
 * - 解析 `word/footnotes.xml` 脚注并嵌入为行内圆形「注」徽标
 * - 解析表格 `w:tbl`、引用样式与 `word/_rels/document.xml.rels` 内嵌插图
 */
object DocxParser : BookFormatParser {

    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.DOCX)

    private data class DocxMeta(
        val title: String,
        val author: String,
        val publisher: String,
        val description: String
    )

    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> = runCatching {
        ZipFile(file).use { zip ->
            val meta = parseCoreMeta(zip, fallbackTitle)
            val chapters = parseBodyChapters(zip, meta.title)
            require(chapters.isNotEmpty()) { "DOCX 文档没有可阅读的正文" }
            val coverBytes = findFirstEmbeddedImage(zip, chapters)
            val totalChars = chapters.sumOf { it.totalChars }
            val firstPara = chapters.asSequence()
                .flatMap { it.blocks.asSequence() }
                .filterIsInstance<ReaderBlock.Paragraph>()
                .map { it.text }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
            ImportedBookMeta(
                title = meta.title,
                author = meta.author,
                publisher = meta.publisher,
                intro = meta.description.ifBlank { firstPara.take(120).ifBlank { "DOCX 文档，共 ${chapters.size} 节。" } },
                wordCountText = EpubParser.formatWordCount(totalChars),
                chapterCount = chapters.size.coerceAtLeast(1),
                format = BookFormat.DOCX.code,
                coverBytes = coverBytes
            )
        }
    }

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> = runCatching {
        ZipFile(file).use { zip ->
            val meta = parseCoreMeta(zip, title.ifBlank { file.nameWithoutExtension })
            val finalTitle = title.ifBlank { meta.title }
            val chapters = parseBodyChapters(zip, finalTitle)
            require(chapters.isNotEmpty()) { "DOCX 文档没有可阅读的正文" }
            ReaderDocument(
                bookId = bookId,
                title = finalTitle,
                author = meta.author,
                chapters = chapters,
                epubFilePath = file.absolutePath,
                tocNodes = chapters.map { TocNode(it.title, it.index, it.depth) },
                format = BookFormat.DOCX.code,
                renderMode = DocumentRenderMode.FLOW,
                sourceFilePath = file.absolutePath
            )
        }
    }

    private fun parseCoreMeta(zip: ZipFile, fallbackTitle: String): DocxMeta {
        require(zip.getEntry("word/document.xml") != null) { "缺少 word/document.xml，不是有效的 DOCX 文件" }
        val coreText = EpubParser.readEntryBytes(zip, "docProps/core.xml")?.toString(Charsets.UTF_8)
        val appText = EpubParser.readEntryBytes(zip, "docProps/app.xml")?.toString(Charsets.UTF_8)
        var title = ""
        var author = ""
        var description = ""
        var publisher = ""
        if (!coreText.isNullOrBlank()) {
            val doc = Jsoup.parse(coreText, "", Parser.xmlParser())
            title = doc.selectFirst("dc|title, title")?.text()?.trim().orEmpty()
            author = doc.selectFirst("dc|creator, creator")?.text()?.trim().orEmpty()
            description = doc.selectFirst("dc|description, description")?.text()?.trim().orEmpty()
        }
        if (!appText.isNullOrBlank()) {
            val appDoc = Jsoup.parse(appText, "", Parser.xmlParser())
            publisher = appDoc.selectFirst("Company")?.text()?.trim().orEmpty()
        }
        return DocxMeta(
            title = title.ifBlank { fallbackTitle },
            author = author.ifBlank { "未知作者" },
            publisher = publisher.ifBlank { "DOCX 文档" },
            description = description
        )
    }

    private fun parseRelationships(zip: ZipFile): Map<String, String> {
        val relsXml = EpubParser.readEntryBytes(zip, "word/_rels/document.xml.rels")?.toString(Charsets.UTF_8)
            ?: return emptyMap()
        val doc = Jsoup.parse(relsXml, "", Parser.xmlParser())
        val map = mutableMapOf<String, String>()
        doc.select("Relationship").forEach { rel ->
            val id = rel.attr("Id").trim()
            val target = rel.attr("Target").trim()
            val targetMode = rel.attr("TargetMode").trim()
            if (id.isNotEmpty() && target.isNotEmpty() && !targetMode.equals("External", true)) {
                val normalized = if (target.startsWith("/")) target.removePrefix("/") else "word/${target.removePrefix("./")}"
                map[id] = normalized.replace("\\", "/")
            }
        }
        return map
    }

    private fun parseFootnotes(zip: ZipFile): Map<String, String> {
        val fnXml = EpubParser.readEntryBytes(zip, "word/footnotes.xml")?.toString(Charsets.UTF_8)
            ?: return emptyMap()
        val doc = Jsoup.parse(fnXml, "", Parser.xmlParser())
        val map = linkedMapOf<String, String>()
        doc.select("w|footnote, footnote").forEach { fn ->
            val id = fn.attr("w:id").ifBlank { fn.attr("id") }.trim()
            val type = fn.attr("w:type").ifBlank { fn.attr("type") }.trim()
            if (id.isEmpty() || type.equals("separator", true) || type.equals("continuationSeparator", true)) return@forEach
            val text = fn.select("w|t, t").joinToString("") { it.text() }.replace(Regex("\\s+"), " ").trim()
            if (text.isNotEmpty()) map[id] = text
        }
        return map
    }

    private fun parseStyleHeadingMap(zip: ZipFile): Map<String, Int> {
        val stylesXml = EpubParser.readEntryBytes(zip, "word/styles.xml")?.toString(Charsets.UTF_8)
            ?: return emptyMap()
        val doc = Jsoup.parse(stylesXml, "", Parser.xmlParser())
        val map = mutableMapOf<String, Int>()
        doc.select("w|style, style").forEach { st ->
            val styleId = st.attr("w:styleId").ifBlank { st.attr("styleId") }.trim()
            val name = st.selectFirst("w|name, name")?.attr("w:val")?.ifBlank {
                st.selectFirst("w|name, name")?.attr("val")
            }.orEmpty()
            val outlineLvl = st.selectFirst("w|outlineLvl, outlineLvl")?.attr("w:val")?.toIntOrNull()
            val level = when {
                outlineLvl != null && outlineLvl in 0..5 -> outlineLvl + 1
                else -> detectHeadingLevel("$styleId $name")
            }
            if (styleId.isNotEmpty() && level != null) {
                map[styleId.lowercase(Locale.ROOT)] = level
            }
        }
        return map
    }

    private fun detectHeadingLevel(styleText: String): Int? {
        val lower = styleText.lowercase(Locale.ROOT)
        Regex("""(?:heading|标题|toc)\s*([1-6])""").find(lower)?.let { m ->
            return m.groupValues[1].toIntOrNull()
        }
        if (lower.trim() == "title" || lower.contains("文档标题")) return 1
        return null
    }

    private fun parseBodyChapters(zip: ZipFile, fallbackTitle: String): List<ParsedChapter> {
        val xmlBytes = EpubParser.readEntryBytes(zip, "word/document.xml")
            ?: throw IllegalArgumentException("无法读取 word/document.xml")
        val doc = Jsoup.parse(xmlBytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
        val body = doc.selectFirst("w|body, body") ?: throw IllegalArgumentException("DOCX 正文结构缺失")
        val rels = parseRelationships(zip)
        val footnotes = parseFootnotes(zip)
        val styleHeadings = parseStyleHeadingMap(zip)

        val sections = mutableListOf<Triple<String, Int, MutableList<ReaderBlock>>>()
        var curTitle = fallbackTitle
        var curDepth = 0
        var curBlocks = mutableListOf<ReaderBlock>()
        var fnSeq = 0

        fun flushSection() {
            if (curBlocks.isEmpty()) return
            if (curBlocks.none { it is ReaderBlock.ChapterTitle }) {
                curBlocks.add(0, ReaderBlock.ChapterTitle(curTitle))
            }
            sections.add(Triple(curTitle, curDepth, curBlocks))
            curBlocks = mutableListOf()
        }

        for (child in body.children()) {
            val tag = localTagName(child)
            when (tag) {
                "p" -> {
                    val pPr = child.children().firstOrNull { localTagName(it) == "pPr" }
                    val styleVal = pPr?.children()?.firstOrNull { localTagName(it) == "pStyle" }
                        ?.let { it.attr("w:val").ifBlank { it.attr("val") } }.orEmpty()
                    val outlineLvl = pPr?.children()?.firstOrNull { localTagName(it) == "outlineLvl" }
                        ?.let { it.attr("w:val").ifBlank { it.attr("val") } }?.toIntOrNull()
                    val isList = pPr?.children()?.any { localTagName(it) == "numPr" } == true
                    val isRight = pPr?.children()?.firstOrNull { localTagName(it) == "jc" }
                        ?.let { it.attr("w:val").ifBlank { it.attr("val") } }?.equals("right", true) == true
                    val isQuote = styleVal.contains("quote", true) || styleVal.contains("引用") || styleVal.contains("epigraph", true)

                    val headingLevel = when {
                        outlineLvl != null && outlineLvl in 0..5 -> outlineLvl + 1
                        styleVal.isNotEmpty() -> styleHeadings[styleVal.lowercase(Locale.ROOT)] ?: detectHeadingLevel(styleVal)
                        else -> null
                    }

                    val sb = StringBuilder()
                    val inlineFns = mutableListOf<InlineFootnote>()
                    val imagePaths = mutableListOf<String>()

                    for (el in child.allElements) {
                        when (localTagName(el)) {
                            "t" -> sb.append(el.text())
                            "tab" -> sb.append("    ")
                            "br", "cr" -> sb.append('\n')
                            "footnoteReference" -> {
                                val fid = el.attr("w:id").ifBlank { el.attr("id") }.trim()
                                val note = footnotes[fid]
                                if (!note.isNullOrBlank()) {
                                    inlineFns.add(InlineFootnote("docxfn_${fid}_${fnSeq++}", sb.length, note))
                                    sb.append(FOOTNOTE_PLACEHOLDER_CHAR)
                                }
                            }
                            "blip" -> {
                                val rId = el.attr("r:embed").ifBlank { el.attr("embed") }.trim()
                                val target = rels[rId]
                                if (!target.isNullOrBlank() && target.startsWith("word/media/", true)) {
                                    imagePaths.add(target)
                                }
                            }
                        }
                    }

                    val rawStr = sb.toString().replace('\u00A0', ' ')
                    val leading = rawStr.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) rawStr.length else it }
                    val text = rawStr.trim()
                    val adjustedFns = inlineFns.mapNotNull { fn ->
                        val offset = fn.charOffset - leading
                        if (offset in text.indices) fn.copy(charOffset = offset) else null
                    }

                    if (text.isNotEmpty()) {
                        when {
                            headingLevel != null && headingLevel <= 2 -> {
                                if (curBlocks.isNotEmpty()) flushSection()
                                curTitle = text
                                curDepth = (headingLevel - 1).coerceAtLeast(0)
                                curBlocks.add(ReaderBlock.ChapterTitle(text))
                            }
                            headingLevel != null -> curBlocks.add(ReaderBlock.SubHeading(text, headingLevel))
                            isQuote -> curBlocks.add(ReaderBlock.QuoteBlock(text, adjustedFns))
                            isRight && text.length <= 72 -> curBlocks.add(ReaderBlock.AttributionBlock(text))
                            isList -> curBlocks.add(ReaderBlock.ListItem("•", text, 0, adjustedFns))
                            else -> curBlocks.add(ReaderBlock.Paragraph(text, adjustedFns))
                        }
                    }
                    imagePaths.distinct().forEach { entryPath ->
                        curBlocks.add(ReaderBlock.ImageBlock(zipEntryPath = entryPath))
                    }
                }
                "tbl" -> {
                    val rows = child.children().filter { localTagName(it) == "tr" }.mapNotNull { tr ->
                        val cells = tr.children().filter { localTagName(it) == "tc" }.map { tc ->
                            tc.select("w|t, t").joinToString("") { it.text() }.replace(Regex("\\s+"), " ").trim()
                        }
                        if (cells.all { it.isEmpty() }) null else cells.joinToString(" ｜ ")
                    }
                    if (rows.isNotEmpty()) {
                        curBlocks.add(ReaderBlock.CodeBlock(rows.joinToString("\n"), language = "table"))
                    }
                }
            }
        }
        flushSection()

        val depths = if (sections.any { it.second > 0 }) {
            EpubParser.normalizeTocDepths(sections.map { it.second })
        } else {
            EpubParser.normalizeTocDepths(EpubParser.inferSemanticHeadingDepths(sections.map { it.first }))
        }
        return sections.mapIndexed { idx, (t, _, blocks) ->
            ParsedChapter(
                index = idx,
                title = t,
                blocks = blocks,
                totalChars = blocksCharCount(blocks),
                depth = depths.getOrElse(idx) { 0 }
            )
        }.filter { it.totalChars > 0 || it.blocks.any { b -> b is ReaderBlock.ImageBlock } }
            .mapIndexed { idx, ch -> ch.copy(index = idx) }
    }

    private fun findFirstEmbeddedImage(zip: ZipFile, chapters: List<ParsedChapter>): ByteArray? {
        val firstPath = chapters.asSequence()
            .flatMap { it.blocks.asSequence() }
            .filterIsInstance<ReaderBlock.ImageBlock>()
            .firstOrNull()?.zipEntryPath ?: return null
        return EpubParser.readEntryBytes(zip, firstPath)?.takeIf { it.isNotEmpty() }
    }

    private fun localTagName(el: Element): String = el.tagName().substringAfter(':')
}
