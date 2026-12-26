package com.readingtogether.reader.reader.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.File
import java.util.Locale

/**
 * 纯 Kotlin HTML / XHTML 电子书与离线网页解析器：
 * - 提取 <title>、<meta name="author|description|publisher">
 * - 智能按 <h1>/<h2>/<mbp:pagebreak> 切分章节并构建多级目录
 * - 支持 blockquote/引言、落款、列表、代码块、表格、脚注与 data:image Base64 内嵌图
 * - 同样作为 MobiAzw3Parser 的 HTML 正文转换管线复用
 */
object HtmlParser : BookFormatParser {

    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.HTML)

    private val ATTR_PREFIX_REGEX = Regex("""^\s*(?:——|──|—{1,2}|--)""")

    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> = runCatching {
        val raw = TextEncodingDetector.decodeSmart(file.readBytes())
        TextEncodingDetector.requireReadableText(raw, "HTML")
        val doc = Jsoup.parse(raw, "", Parser.htmlParser())
        val parsed = parseHtmlDocument(
            bookId = "inspect",
            doc = doc,
            fallbackTitle = fallbackTitle,
            sourceFilePath = file.absolutePath,
            formatCode = BookFormat.HTML.code
        )
        val totalChars = parsed.chapters.sumOf { it.totalChars }
        val desc = doc.selectFirst("meta[name=description], meta[property=og:description]")
            ?.attr("content")?.trim().orEmpty()
        val publisher = doc.selectFirst("meta[name=publisher], meta[name=DC.publisher]")
            ?.attr("content")?.trim().orEmpty()
        val firstPara = parsed.chapters.asSequence()
            .flatMap { it.blocks.asSequence() }
            .filterIsInstance<ReaderBlock.Paragraph>()
            .map { it.text }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        ImportedBookMeta(
            title = parsed.title,
            author = parsed.author,
            publisher = publisher.ifBlank { "HTML 文档" },
            intro = desc.ifBlank { firstPara.take(120).ifBlank { "HTML 文档，共 ${parsed.chapters.size} 节。" } },
            wordCountText = EpubParser.formatWordCount(totalChars),
            chapterCount = parsed.chapters.size.coerceAtLeast(1),
            format = BookFormat.HTML.code,
            coverBytes = null
        )
    }

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> = runCatching {
        val raw = TextEncodingDetector.decodeSmart(file.readBytes())
        TextEncodingDetector.requireReadableText(raw, "HTML")
        val doc = Jsoup.parse(raw, "", Parser.htmlParser())
        parseHtmlDocument(
            bookId = bookId,
            doc = doc,
            fallbackTitle = title.ifBlank { file.nameWithoutExtension },
            sourceFilePath = file.absolutePath,
            formatCode = BookFormat.HTML.code
        )
    }

    internal fun parseHtmlDocument(
        bookId: String,
        doc: Document,
        fallbackTitle: String,
        sourceFilePath: String?,
        formatCode: String,
        explicitAuthor: String? = null,
        imageResolver: ((Element) -> ReaderBlock.ImageBlock?)? = null
    ): ReaderDocument {
        val metaTitle = doc.title().trim().takeIf { it.isNotEmpty() && !it.equals("unknown", true) }
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallbackTitle
        val metaAuthor = explicitAuthor?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=author], meta[name=DC.creator]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }
            ?: "未知作者"

        val body = doc.body()
        // 移除脚本、样式和明显非正文的装饰节点
        body.select("script, style, noscript, iframe, form, button, nav[role=navigation]").remove()

        // 收集页内脚注定义
        val footnotes = linkedMapOf<String, String>()
        body.select("[epub\\:type=footnote], [epub\\:type=endnote], [role=doc-footnote], [class*=footnote-item], aside[id*=fn], li[id*=fn]")
            .forEach { el ->
                val id = el.id().trim()
                val text = el.text().replace(Regex("\\s+"), " ").trim()
                if (id.isNotEmpty() && text.length in 1..900) {
                    footnotes.putIfAbsent(id, text)
                    el.remove()
                }
            }

        val sections = mutableListOf<Triple<String, Int, MutableList<ReaderBlock>>>()
        var curTitle = metaTitle
        var curDepth = 0
        var curBlocks = mutableListOf<ReaderBlock>()
        var fnSeq = 0

        fun flushSection() {
            if (curBlocks.isEmpty()) return
            val hasTitle = curBlocks.any { it is ReaderBlock.ChapterTitle }
            if (!hasTitle) curBlocks.add(0, ReaderBlock.ChapterTitle(curTitle))
            sections.add(Triple(curTitle, curDepth, curBlocks))
            curBlocks = mutableListOf()
        }

        fun extractInline(el: Element): Pair<String, List<InlineFootnote>> {
            val sb = StringBuilder()
            val fns = mutableListOf<InlineFootnote>()
            fun walkNode(node: Node) {
                when (node) {
                    is TextNode -> {
                        val t = node.wholeText.replace('\u00A0', ' ').replace(Regex("[\\r\\n\\t]+"), " ")
                        if (t.isNotEmpty()) sb.append(t)
                    }
                    is Element -> {
                        val tag = node.tagName().lowercase(Locale.ROOT)
                        if (tag == "br") {
                            if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                            return
                        }
                        if (tag == "a" || tag == "sup") {
                            val a = if (tag == "a") node else node.selectFirst("a[href]")
                            val href = a?.attr("href")?.trim().orEmpty()
                            if (href.startsWith("#")) {
                                val id = href.removePrefix("#")
                                val note = footnotes[id]
                                if (!note.isNullOrBlank()) {
                                    fns.add(InlineFootnote("htmlfn_${id}_${fnSeq++}", sb.length, note))
                                    sb.append(FOOTNOTE_PLACEHOLDER_CHAR)
                                    return
                                }
                            }
                        }
                        node.childNodes().forEach { walkNode(it) }
                    }
                }
            }
            el.childNodes().forEach { walkNode(it) }
            val rawStr = sb.toString()
            val leading = rawStr.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) rawStr.length else it }
            val trimmed = rawStr.trim()
            val adjusted = fns.mapNotNull { fn ->
                val p = fn.charOffset - leading
                if (p in trimmed.indices) fn.copy(charOffset = p) else null
            }
            return trimmed to adjusted
        }

        fun handleImage(img: Element) {
            val custom = imageResolver?.invoke(img)
            if (custom != null) {
                curBlocks.add(custom)
                return
            }
            val src = img.attr("src").trim()
            if (src.startsWith("data:image/", ignoreCase = true)) {
                curBlocks.add(ReaderBlock.ImageBlock(zipEntryPath = src, caption = img.attr("alt").trim()))
            }
        }

        val h1Count = body.select("h1").size
        val h2Count = body.select("h2").size
        val splitTags = when {
            h1Count >= 2 || h2Count >= 1 -> setOf("h1", "h2")
            else -> setOf("h1")
        }

        fun walk(container: Element, inQuote: Boolean) {
            for (child in container.children()) {
                val tag = child.tagName().lowercase(Locale.ROOT)
                when {
                    tag == "mbp:pagebreak" -> {
                        if (blocksCharCount(curBlocks) >= 80) {
                            flushSection()
                            curTitle = "第 ${sections.size + 1} 节"
                            curDepth = 0
                        }
                    }
                    tag == "hr" -> curBlocks.add(ReaderBlock.Divider)
                    tag == "img" -> handleImage(child)
                    tag in splitTags -> {
                        val heading = child.text().replace(Regex("\\s+"), " ").trim()
                        if (heading.isNotEmpty()) {
                            if (curBlocks.isNotEmpty()) flushSection()
                            curTitle = heading
                            curDepth = if (tag == "h1") 0 else 1
                            curBlocks.add(ReaderBlock.ChapterTitle(heading))
                        }
                    }
                    tag in setOf("h2", "h3", "h4", "h5", "h6") -> {
                        val heading = child.text().replace(Regex("\\s+"), " ").trim()
                        if (heading.isNotEmpty()) {
                            val level = tag.drop(1).toIntOrNull() ?: 3
                            curBlocks.add(ReaderBlock.SubHeading(heading, level))
                        }
                    }
                    tag == "pre" -> {
                        val code = child.wholeText().trimEnd()
                        if (code.isNotBlank()) curBlocks.add(ReaderBlock.CodeBlock(code))
                    }
                    tag == "table" -> {
                        val rows = child.select("tr").mapNotNull { tr ->
                            val cells = tr.select("th, td").map { it.text().replace(Regex("\\s+"), " ").trim() }
                            if (cells.all { it.isEmpty() }) null else cells.joinToString(" ｜ ")
                        }
                        if (rows.isNotEmpty()) {
                            curBlocks.add(ReaderBlock.CodeBlock(rows.joinToString("\n"), language = "table"))
                        }
                    }
                    tag == "ul" || tag == "ol" -> {
                        child.children().filter { it.tagName().equals("li", true) }.forEachIndexed { liIdx, li ->
                            val (text, fns) = extractInline(li)
                            if (text.isNotEmpty()) {
                                val marker = if (tag == "ol") "${liIdx + 1}." else "•"
                                curBlocks.add(ReaderBlock.ListItem(marker, text, 0, fns))
                            }
                        }
                    }
                    tag == "blockquote" -> walk(child, inQuote = true)
                    tag == "p" || tag == "dd" || tag == "dt" -> {
                        val nestedImgs = child.select("img")
                        val (text, fns) = extractInline(child)
                        if (text.isNotEmpty()) {
                            val isRight = child.attr("style").contains("right", true) ||
                                child.attr("align").equals("right", true)
                            when {
                                isRight && text.length <= 80 -> curBlocks.add(ReaderBlock.AttributionBlock(text))
                                inQuote -> {
                                    if (ATTR_PREFIX_REGEX.containsMatchIn(text) && text.length <= 64) {
                                        curBlocks.add(ReaderBlock.AttributionBlock(text))
                                    } else {
                                        curBlocks.add(ReaderBlock.QuoteBlock(text, fns))
                                    }
                                }
                                else -> curBlocks.add(ReaderBlock.Paragraph(text, fns))
                            }
                        }
                        nestedImgs.forEach { handleImage(it) }
                    }
                    tag in setOf("div", "section", "article", "main", "body", "aside", "center", "figure", "figcaption", "dl") -> {
                        val hasBlockChildren = child.children().any { c ->
                            c.tagName().lowercase(Locale.ROOT) in setOf(
                                "p", "div", "section", "article", "h1", "h2", "h3", "h4", "h5", "h6",
                                "blockquote", "ul", "ol", "pre", "table", "hr", "img", "mbp:pagebreak"
                            )
                        }
                        if (hasBlockChildren) {
                            walk(child, inQuote)
                        } else {
                            val (text, fns) = extractInline(child)
                            if (text.isNotEmpty()) {
                                curBlocks.add(
                                    if (inQuote) ReaderBlock.QuoteBlock(text, fns)
                                    else ReaderBlock.Paragraph(text, fns)
                                )
                            }
                        }
                    }
                    else -> {
                        val (text, fns) = extractInline(child)
                        if (text.isNotEmpty()) {
                            curBlocks.add(
                                if (inQuote) ReaderBlock.QuoteBlock(text, fns)
                                else ReaderBlock.Paragraph(text, fns)
                            )
                        }
                    }
                }
            }
        }

        walk(body, inQuote = false)
        flushSection()

        // 若整个 HTML 完全没有按标题分章且非常长，自动按正文中文章节标题或字数切分
        val finalChapters = if (sections.size == 1 && blocksCharCount(sections[0].third) > 12_000) {
            splitOversizedSection(sections[0].third, metaTitle)
        } else {
            val rawDepths = if (sections.any { it.second > 0 }) {
                EpubParser.normalizeTocDepths(sections.map { it.second })
            } else {
                EpubParser.normalizeTocDepths(EpubParser.inferSemanticHeadingDepths(sections.map { it.first }))
            }
            sections.mapIndexed { idx, (t, _, blocks) ->
                ParsedChapter(
                    index = idx,
                    title = t,
                    blocks = blocks,
                    totalChars = blocksCharCount(blocks),
                    depth = rawDepths.getOrElse(idx) { 0 }
                )
            }
        }.filter { it.totalChars > 0 || it.blocks.any { b -> b is ReaderBlock.ImageBlock } }
            .mapIndexed { idx, ch -> ch.copy(index = idx) }

        require(finalChapters.isNotEmpty()) { "未能在 $formatCode 文件中找到可阅读的正文" }

        return ReaderDocument(
            bookId = bookId,
            title = metaTitle,
            author = metaAuthor,
            chapters = finalChapters,
            epubFilePath = null,
            tocNodes = finalChapters.map { TocNode(it.title, it.index, it.depth) },
            format = formatCode,
            renderMode = DocumentRenderMode.FLOW,
            sourceFilePath = sourceFilePath
        )
    }

    private fun splitOversizedSection(blocks: List<ReaderBlock>, fallbackTitle: String): List<ParsedChapter> {
        val headingRegex = Regex(
            "^\\s*(?:第[零一二三四五六七八九十百千万两0-9]{1,8}[章节回卷部篇集幕](?:\\s+.*|[:：·、].*|$)|(?:Chapter|Part|Book)\\s+[0-9IVXLCDM]+(?:[\\s.:：-].*|$)|(?:序[言章幕]?|前言|引子|楔子|尾声|后记|附录|番外).*)$",
            RegexOption.IGNORE_CASE
        )
        val out = mutableListOf<Pair<String, MutableList<ReaderBlock>>>()
        var curTitle = fallbackTitle
        var cur = mutableListOf<ReaderBlock>()
        var accChars = 0

        for (b in blocks) {
            val paraText = (b as? ReaderBlock.Paragraph)?.text?.trim()
            if (paraText != null && paraText.length in 2..42 && headingRegex.matches(paraText)) {
                if (cur.isNotEmpty()) out.add(curTitle to cur)
                curTitle = paraText
                cur = mutableListOf(ReaderBlock.ChapterTitle(paraText))
                accChars = paraText.length
                continue
            }
            cur.add(b)
            accChars += blocksCharCount(listOf(b))
            if (out.isEmpty() && accChars >= 9000 && b is ReaderBlock.Paragraph) {
                // 等待看后面有没有语义标题；如果全文都没有，下面再兜底切
            }
        }
        if (cur.isNotEmpty()) out.add(curTitle to cur)

        val chunks = if (out.size <= 1 && blocksCharCount(blocks) > 12_000) {
            val sliced = mutableListOf<Pair<String, List<ReaderBlock>>>()
            val buf = mutableListOf<ReaderBlock>()
            var count = 0
            for (b in blocks) {
                buf.add(b)
                count += blocksCharCount(listOf(b))
                if (count >= 7500) {
                    val label = "第 ${sliced.size + 1} 节"
                    val withTitle = if (buf.firstOrNull() is ReaderBlock.ChapterTitle) buf.toList()
                    else listOf(ReaderBlock.ChapterTitle(label)) + buf
                    sliced.add(label to withTitle)
                    buf.clear()
                    count = 0
                }
            }
            if (buf.isNotEmpty()) {
                val label = "第 ${sliced.size + 1} 节"
                val withTitle = if (buf.firstOrNull() is ReaderBlock.ChapterTitle) buf.toList()
                else listOf(ReaderBlock.ChapterTitle(label)) + buf
                sliced.add(label to withTitle)
            }
            sliced
        } else {
            out
        }

        val depths = EpubParser.normalizeTocDepths(EpubParser.inferSemanticHeadingDepths(chunks.map { it.first }))
        return chunks.mapIndexed { idx, (t, b) ->
            ParsedChapter(idx, t, b, blocksCharCount(b), depths.getOrElse(idx) { 0 })
        }
    }
}
