package com.readingtogether.reader.reader.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.File
import java.net.URLDecoder
import java.util.Locale
import java.util.zip.ZipFile

/**
 * 纯 Kotlin EPUB 解析器（ZipFile + Jsoup）
 * 核心特性：
 * 1. 复刻微信读书式行内「注」徽标：自动识别 EPUB 3 noteref/aside、多看 duokan-footnote（含 img 图标）、经典 HTML sup+anchor（含跨文件尾注）
 * 2. 复刻微信读书式引言/信件/诗歌楷体排版：解析 CSS font-family（楷/仿宋/italic）+ 语义类名 + 章节开篇题词与落款 heuristic
 */
object EpubParser {

    private data class ManifestItem(
        val id: String,
        val href: String,
        val resolvedPath: String,
        val mediaType: String,
        val properties: String
    )

    private data class CssSignals(
        val kaiClasses: Set<String> = emptySet(),
        val rightAlignClasses: Set<String> = emptySet()
    )

    private val QUOTE_KEYWORDS = listOf(
        "quote", "blockquote", "epigraph", "letter", "poem", "verse", "poetry",
        "kt", "kaiti", "fangsong", "fs", "yinwen", "xinjian", "shige",
        "dedication", "diary", "inscription", "tiji", "yinyan", "excerpt",
        "note-box", "cite-body", "fanti", "mingyan"
    )

    private val RIGHT_ALIGN_KEYWORDS = listOf(
        "right", "author", "signature", "sign", "luokuan", "chuchu",
        "attribution", "source", "epigraph-author", "quote-author", "date-right"
    )

    private val KAI_FONT_REGEX = Regex(
        "(kai|kaiti|stkaiti|dfkai|fangsong|stfangsong|wenkai|楷|仿宋|cursive|italic)",
        RegexOption.IGNORE_CASE
    )

    private val CSS_RULE_REGEX = Regex("([^{}]+)\\{([^{}]+)\\}")
    private val CSS_CLASS_TOKEN_REGEX = Regex("\\.([a-zA-Z0-9_-]+)")
    private val FOOTNOTE_PREFIX_CLEAN = Regex("^\\s*(?:\\[\\s*\\d+\\s*]|\\(\\s*\\d+\\s*\\)|\\d+[.、)）]|[①②③④⑤⑥⑦⑧⑨⑩⑪⑫⑬⑭⑮⑯⑰⑱⑲⑳*†‡]+|注\\s*[:：]?)\\s*")
    private val BACK_LINK_CLEAN = Regex("[↩↑▲⤴]|\\[(?:返回|回正文|back)]|返回正文", RegexOption.IGNORE_CASE)
    private val ATTR_PREFIX_REGEX = Regex("^\\s*(?:——|──|—{1,2}|--)")

    private val BLOCK_CONTAINER_TAGS = setOf(
        "div", "section", "article", "main", "blockquote", "aside", "body", "ul", "ol", "header", "footer"
    )

    private val LEAF_BLOCK_TAGS = setOf("p", "h1", "h2", "h3", "h4", "h5", "h6", "li")

    fun inspectMeta(file: File): Result<ImportedBookMeta> = runCatching {
        ZipFile(file).use { zip ->
            val pkg = parsePackage(zip)
            val coverBytes = pkg.coverPath?.let { readEntryBytes(zip, it) }
            val chapters = parseChaptersFromPackage(zip, pkg)
            val totalChars = chapters.sumOf { it.totalChars }
            val wordText = formatWordCount(totalChars)
            ImportedBookMeta(
                title = pkg.title.ifBlank { file.nameWithoutExtension },
                author = pkg.author.ifBlank { "佚名" },
                publisher = pkg.publisher.ifBlank { "本地导入" },
                intro = pkg.description.ifBlank { "从本地导入的 EPUB 电子书，共 ${chapters.size} 章。" },
                wordCountText = wordText,
                chapterCount = chapters.size.coerceAtLeast(1),
                format = "EPUB",
                coverBytes = coverBytes
            )
        }
    }

    fun parseDocument(bookId: String, file: File): Result<ReaderDocument> = runCatching {
        ZipFile(file).use { zip ->
            val pkg = parsePackage(zip)
            val chapters = parseChaptersFromPackage(zip, pkg)
            val safeChapters = if (chapters.isEmpty()) {
                listOf(
                    ParsedChapter(
                        index = 0,
                        title = pkg.title.ifBlank { file.nameWithoutExtension },
                        blocks = listOf(ReaderBlock.Paragraph("未能从此 EPUB 文件中提取到正文内容，可能使用了 DRM 加密或特殊图片排版格式。")),
                        totalChars = 38
                    )
                )
            } else {
                chapters
            }
            ReaderDocument(
                bookId = bookId,
                title = pkg.title.ifBlank { file.nameWithoutExtension },
                author = pkg.author.ifBlank { "佚名" },
                chapters = safeChapters,
                epubFilePath = file.absolutePath
            )
        }
    }

    private data class EpubPackage(
        val title: String,
        val author: String,
        val publisher: String,
        val description: String,
        val opfDir: String,
        val manifest: Map<String, ManifestItem>,
        val spine: List<ManifestItem>,
        val tocTitlesByPath: Map<String, String>,
        val coverPath: String?,
        val cssSignals: CssSignals
    )

    private fun parsePackage(zip: ZipFile): EpubPackage {
        val containerXml = readEntryText(zip, "META-INF/container.xml")
            ?: throw IllegalArgumentException("缺少 META-INF/container.xml，不是有效的 EPUB 文件")
        val containerDoc = Jsoup.parse(containerXml, "", Parser.xmlParser())
        val opfPath = containerDoc.selectFirst("rootfile")?.attr("full-path")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: findFallbackOpfPath(zip)
            ?: throw IllegalArgumentException("无法定位 content.opf")

        val opfXml = readEntryText(zip, opfPath)
            ?: throw IllegalArgumentException("无法读取 $opfPath")
        val opfDir = opfPath.substringBeforeLast('/', "")
        val opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser())

        val title = opfDoc.selectFirst("dc|title, title")?.text()?.trim().orEmpty()
        val author = opfDoc.select("dc|creator, creator")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" / ")
        val publisher = opfDoc.selectFirst("dc|publisher, publisher")?.text()?.trim().orEmpty()
        val rawDesc = opfDoc.selectFirst("dc|description, description")?.text()?.trim().orEmpty()
        val description = Jsoup.parse(rawDesc).text().trim()

        val manifest = linkedMapOf<String, ManifestItem>()
        opfDoc.select("manifest > item").forEach { item ->
            val id = item.attr("id").trim()
            val href = item.attr("href").trim()
            val mediaType = item.attr("media-type").trim()
            val props = item.attr("properties").trim()
            if (id.isNotEmpty() && href.isNotEmpty()) {
                val resolved = resolveZipPath(opfDir, href)
                manifest[id] = ManifestItem(id, href, resolved, mediaType, props)
            }
        }

        val spine = opfDoc.select("spine > itemref").mapNotNull { ref ->
            val idRef = ref.attr("idref").trim()
            manifest[idRef]?.takeIf {
                it.mediaType.contains("html", ignoreCase = true) ||
                    it.mediaType.contains("xml", ignoreCase = true) ||
                    it.resolvedPath.endsWith(".xhtml", true) ||
                    it.resolvedPath.endsWith(".html", true) ||
                    it.resolvedPath.endsWith(".htm", true)
            }
        }

        // Cover
        val coverIdMeta = opfDoc.select("meta[name=cover]").firstOrNull()?.attr("content")?.trim()
        val coverItem = manifest.values.firstOrNull { it.properties.contains("cover-image", true) }
            ?: coverIdMeta?.let { manifest[it] }
            ?: manifest.values.firstOrNull {
                it.mediaType.startsWith("image/") &&
                    (it.id.contains("cover", true) || it.resolvedPath.contains("cover", true))
            }

        // TOC (EPUB3 nav > EPUB2 NCX)
        val tocMap = linkedMapOf<String, String>()
        val navItem = manifest.values.firstOrNull { it.properties.contains("nav", true) }
        if (navItem != null) {
            parseNavToc(zip, navItem.resolvedPath, tocMap)
        }
        val ncxId = opfDoc.selectFirst("spine")?.attr("toc")?.trim()
        val ncxItem = ncxId?.let { manifest[it] }
            ?: manifest.values.firstOrNull { it.mediaType.contains("dtbncx", true) || it.resolvedPath.endsWith(".ncx", true) }
        if (tocMap.isEmpty() && ncxItem != null) {
            parseNcxToc(zip, ncxItem.resolvedPath, tocMap)
        }

        // Parse CSS files for KaiTi / italic / right-align class signals
        val cssSignals = collectCssSignals(zip, manifest.values.filter {
            it.mediaType.contains("css", true) || it.resolvedPath.endsWith(".css", true)
        })

        return EpubPackage(
            title = title,
            author = author,
            publisher = publisher,
            description = description,
            opfDir = opfDir,
            manifest = manifest,
            spine = spine,
            tocTitlesByPath = tocMap,
            coverPath = coverItem?.resolvedPath,
            cssSignals = cssSignals
        )
    }

    private fun parseNavToc(zip: ZipFile, navPath: String, out: MutableMap<String, String>) {
        val html = readEntryText(zip, navPath) ?: return
        val baseDir = navPath.substringBeforeLast('/', "")
        val doc = Jsoup.parse(html, "", Parser.htmlParser())
        val navEl = doc.select("nav[epub|type=toc], nav[role=doc-toc], nav").firstOrNull() ?: return
        navEl.select("a[href]").forEach { a ->
            val label = a.text().trim()
            val href = a.attr("href").substringBefore('#').trim()
            if (label.isNotEmpty() && href.isNotEmpty()) {
                val resolved = normalizeKey(resolveZipPath(baseDir, href))
                out.putIfAbsent(resolved, label)
            }
        }
    }

    private fun parseNcxToc(zip: ZipFile, ncxPath: String, out: MutableMap<String, String>) {
        val xml = readEntryText(zip, ncxPath) ?: return
        val baseDir = ncxPath.substringBeforeLast('/', "")
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        doc.select("navPoint").forEach { np ->
            val label = np.selectFirst("navLabel > text")?.text()?.trim().orEmpty()
            val src = np.selectFirst("content")?.attr("src")?.substringBefore('#')?.trim().orEmpty()
            if (label.isNotEmpty() && src.isNotEmpty()) {
                val resolved = normalizeKey(resolveZipPath(baseDir, src))
                out.putIfAbsent(resolved, label)
            }
        }
    }

    private fun collectCssSignals(zip: ZipFile, cssItems: List<ManifestItem>): CssSignals {
        val kaiClasses = mutableSetOf<String>()
        val rightClasses = mutableSetOf<String>()
        for (item in cssItems) {
            val css = readEntryText(zip, item.resolvedPath) ?: continue
            scanCssText(css, kaiClasses, rightClasses)
        }
        return CssSignals(kaiClasses, rightClasses)
    }

    private fun scanCssText(
        css: String,
        kaiClasses: MutableSet<String>,
        rightClasses: MutableSet<String>
    ) {
        val cleaned = css.replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        CSS_RULE_REGEX.findAll(cleaned).forEach { match ->
            val selector = match.groupValues[1]
            val body = match.groupValues[2].lowercase(Locale.ROOT)
            val isKai = (body.contains("font-family") && KAI_FONT_REGEX.containsMatchIn(body)) ||
                (body.contains("font-style") && body.contains("italic"))
            val isRight = Regex("text-align\\s*:\\s*right").containsMatchIn(body)
            if (isKai || isRight) {
                CSS_CLASS_TOKEN_REGEX.findAll(selector).forEach { cls ->
                    val name = cls.groupValues[1].lowercase(Locale.ROOT)
                    if (isKai) kaiClasses.add(name)
                    if (isRight) rightClasses.add(name)
                }
            }
        }
    }

    private fun parseChaptersFromPackage(zip: ZipFile, pkg: EpubPackage): List<ParsedChapter> {
        // 先收集跨文件注释定义（如独立的 notes.xhtml / footnotes.xhtml），键为 `normalizedPath#id`
        val crossFileFootnotes = linkedMapOf<String, String>()
        val spineDocs = pkg.spine.mapNotNull { item ->
            val html = readEntryText(zip, item.resolvedPath) ?: return@mapNotNull null
            val doc = Jsoup.parse(html, "", Parser.htmlParser())
            extractFootnoteDefinitions(doc, normalizeKey(item.resolvedPath), crossFileFootnotes)
            item to doc
        }

        val chapters = mutableListOf<ParsedChapter>()
        for ((item, doc) in spineDocs) {
            val chapterPath = item.resolvedPath
            val chapterKey = normalizeKey(chapterPath)
            val baseDir = chapterPath.substringBeforeLast('/', "")

            // 合并章节内 <style> 中的楷体 / 右对齐类
            val localKai = pkg.cssSignals.kaiClasses.toMutableSet()
            val localRight = pkg.cssSignals.rightAlignClasses.toMutableSet()
            doc.select("style").forEach { styleEl ->
                scanCssText(styleEl.data(), localKai, localRight)
            }
            val signals = CssSignals(localKai, localRight)

            // 收集本文件内的注释定义（兼容无 href 跨文件的同文件脚注），并收集待移除的定义节点
            val localFootnotes = linkedMapOf<String, String>()
            val definitionNodes = extractFootnoteDefinitions(doc, null, localFootnotes)

            // 标记被引用的注释目标元素，解析时跳过，避免章末重复出现
            val referencedIds = mutableSetOf<String>()
            doc.select("a[href]").forEach { a ->
                if (looksLikeFootnoteAnchor(a, chapterKey, localFootnotes, crossFileFootnotes)) {
                    val href = a.attr("href").trim()
                    val hash = href.substringAfter('#', "")
                    val beforeHash = href.substringBefore('#', "")
                    if (hash.isNotEmpty() && beforeHash.isEmpty()) {
                        referencedIds.add(hash)
                    }
                }
            }
            definitionNodes.forEach { it.remove() }
            referencedIds.forEach { id ->
                doc.getElementById(id)?.let { target ->
                    if (target.text().length < 800 && target.select("p").size <= 4) {
                        localFootnotes.putIfAbsent(id, cleanFootnoteText(target.text()))
                        target.remove()
                    }
                }
            }

            // 如果是纯注释页（大部分内容已提取且剩余极少），跳过避免成为空章节
            val bodyEl = doc.body()
            val rawBlocks = mutableListOf<ReaderBlock>()
            val ctx = ParseContext(
                baseDir = baseDir,
                chapterKey = chapterKey,
                localFootnotes = localFootnotes,
                crossFileFootnotes = crossFileFootnotes,
                css = signals,
                inQuote = false
            )
            walkContainer(bodyEl, ctx, rawBlocks)

            val tocTitle = pkg.tocTitlesByPath[chapterKey]
            val headingTitle = rawBlocks.filterIsInstance<ReaderBlock.ChapterTitle>().firstOrNull()?.title
            val resolvedTitle = tocTitle?.takeIf { it.isNotBlank() }
                ?: headingTitle?.takeIf { it.isNotBlank() }
                ?: doc.title().trim().takeIf { it.isNotBlank() }
                ?: "第 ${chapters.size + 1} 节"

            // 若 TOC 有标题且正文首个块不是标题，则自动补一个优雅的 ChapterTitle
            val finalBlocks = applyEpigraphHeuristics(rawBlocks, resolvedTitle)

            val totalChars = finalBlocks.sumOf { block ->
                when (block) {
                    is ReaderBlock.ChapterTitle -> block.title.length
                    is ReaderBlock.Paragraph -> block.text.length
                    is ReaderBlock.QuoteBlock -> block.text.length
                    is ReaderBlock.AttributionBlock -> block.text.length
                    is ReaderBlock.ImageBlock -> 1
                    ReaderBlock.Divider -> 0
                }
            }
            val hasMeaningfulContent = totalChars > 0 || finalBlocks.any { it is ReaderBlock.ImageBlock }
            if (!hasMeaningfulContent) continue

            // 跳过单独一张全屏封面页（无文本且仅 1 张 cover 图片）
            if (chapters.isEmpty() && totalChars <= 2 &&
                finalBlocks.count { it is ReaderBlock.ImageBlock } == 1 &&
                (chapterPath.contains("cover", true) ||
                    (finalBlocks.firstOrNull { it is ReaderBlock.ImageBlock } as? ReaderBlock.ImageBlock)
                        ?.zipEntryPath?.contains("cover", true) == true)
            ) {
                continue
            }

            chapters.add(
                ParsedChapter(
                    index = chapters.size,
                    title = resolvedTitle,
                    blocks = finalBlocks,
                    totalChars = totalChars
                )
            )
        }
        return chapters
    }

    private data class ParseContext(
        val baseDir: String,
        val chapterKey: String,
        val localFootnotes: Map<String, String>,
        val crossFileFootnotes: Map<String, String>,
        val css: CssSignals,
        val inQuote: Boolean
    )

    private fun extractFootnoteDefinitions(
        doc: Document,
        pathPrefixKey: String?,
        out: MutableMap<String, String>
    ): List<Element> {
        val toRemove = mutableListOf<Element>()
        fun put(id: String, text: String) {
            if (id.isBlank() || text.isBlank()) return
            val cleaned = cleanFootnoteText(text)
            if (cleaned.isBlank()) return
            val key = if (pathPrefixKey != null) "$pathPrefixKey#$id" else id
            out.putIfAbsent(key, cleaned)
        }

        // 1. EPUB 3: aside/li[epub:type=footnote|rearnote|endnote]
        doc.select("[epub\\:type=footnote], [epub\\:type=rearnote], [epub\\:type=endnote], [role=doc-footnote], [role=doc-endnote]")
            .forEach { el ->
                val id = el.id()
                if (id.isNotEmpty()) {
                    put(id, el.text())
                    toRemove.add(el)
                }
            }

        // 2. 多看 / 中文精排 EPUB: ol.duokan-footnote-content > li
        doc.select("ol.duokan-footnote-content, div.duokan-footnote-content, ul.duokan-footnote-content").forEach { ol ->
            ol.select("li[id], div[id], p[id]").forEach { item ->
                put(item.id(), item.text())
            }
            toRemove.add(ol)
        }

        // 3. 其他语义类名注释项
        doc.select("[class*=footnote-content], [class*=footnote-item], [class*=duokan-footnote-item], [class*=note-content], [class*=endnote]")
            .forEach { el ->
                if (el.tagName().equals("a", true)) return@forEach
                val id = el.id()
                if (id.isNotEmpty() && el.text().length < 900) {
                    put(id, el.text())
                    toRemove.add(el)
                }
                el.select("[id]").forEach { child ->
                    if (child.text().length < 900) put(child.id(), child.text())
                }
            }

        // 4. 经典 HTML 尾注兜底：收集所有 id 较短的 p/li/div 供跨文件匹配
        if (pathPrefixKey != null) {
            doc.select("p[id], li[id], div[id], aside[id], dd[id]").forEach { el ->
                val id = el.id()
                if (id.isNotEmpty() && el.childrenSize() <= 4 && el.text().length in 2..900) {
                    put(id, el.text())
                }
            }
        }
        return toRemove
    }

    private fun walkContainer(container: Element, ctx: ParseContext, out: MutableList<ReaderBlock>) {
        for (child in container.children()) {
            val tag = child.tagName().lowercase(Locale.ROOT)
            if (tag == "script" || tag == "style" || tag == "head") continue

            val childIsQuote = ctx.inQuote || isQuoteElement(child, ctx.css)
            val childIsRight = isRightAlignElement(child, ctx.css)

            when {
                tag == "hr" -> out.add(ReaderBlock.Divider)
                tag == "img" -> emitImage(child, ctx, out)
                tag == "svg" -> {
                    val img = child.selectFirst("image")
                    if (img != null) {
                        val href = img.attr("xlink:href").ifBlank { img.attr("href") }
                        if (href.isNotBlank()) {
                            out.add(ReaderBlock.ImageBlock(resolveZipPath(ctx.baseDir, href)))
                        }
                    }
                }
                tag in setOf("h1", "h2", "h3") -> {
                    val text = extractPlainTextClean(child)
                    if (text.isNotEmpty()) {
                        out.add(ReaderBlock.ChapterTitle(text))
                    }
                }
                tag in LEAF_BLOCK_TAGS -> {
                    // 检查段落内是否包含独立大图
                    val nestedImgs = child.select("img").filter { !isTinyFootnoteIcon(it) }
                    val (text, footnotes) = extractInlineWithFootnotes(child, ctx)
                    val trimmed = text.trim()
                    if (trimmed.isNotEmpty()) {
                        when {
                            childIsRight && trimmed.length <= 80 -> out.add(ReaderBlock.AttributionBlock(trimmed))
                            childIsQuote -> {
                                if (ATTR_PREFIX_REGEX.containsMatchIn(trimmed) && trimmed.length <= 64) {
                                    out.add(ReaderBlock.AttributionBlock(trimmed))
                                } else {
                                    out.add(ReaderBlock.QuoteBlock(trimmed, footnotes))
                                }
                            }
                            else -> out.add(ReaderBlock.Paragraph(trimmed, footnotes))
                        }
                    }
                    nestedImgs.forEach { emitImage(it, ctx, out) }
                }
                tag in BLOCK_CONTAINER_TAGS -> {
                    val hasBlockChild = child.children().any {
                        val t = it.tagName().lowercase(Locale.ROOT)
                        t in BLOCK_CONTAINER_TAGS || t in LEAF_BLOCK_TAGS || t == "hr" || t == "img" || t == "svg"
                    }
                    if (hasBlockChild) {
                        walkContainer(child, ctx.copy(inQuote = childIsQuote), out)
                    } else {
                        val (text, footnotes) = extractInlineWithFootnotes(child, ctx)
                        val trimmed = text.trim()
                        if (trimmed.isNotEmpty()) {
                            when {
                                childIsRight && trimmed.length <= 80 -> out.add(ReaderBlock.AttributionBlock(trimmed))
                                childIsQuote -> {
                                    if (ATTR_PREFIX_REGEX.containsMatchIn(trimmed) && trimmed.length <= 64) {
                                        out.add(ReaderBlock.AttributionBlock(trimmed))
                                    } else {
                                        out.add(ReaderBlock.QuoteBlock(trimmed, footnotes))
                                    }
                                }
                                else -> out.add(ReaderBlock.Paragraph(trimmed, footnotes))
                            }
                        }
                    }
                }
                else -> {
                    val text = child.text().trim()
                    if (text.isNotEmpty()) {
                        val (parsedText, fns) = extractInlineWithFootnotes(child, ctx)
                        if (parsedText.isNotBlank()) {
                            out.add(
                                if (childIsQuote) ReaderBlock.QuoteBlock(parsedText.trim(), fns)
                                else ReaderBlock.Paragraph(parsedText.trim(), fns)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun emitImage(img: Element, ctx: ParseContext, out: MutableList<ReaderBlock>) {
        if (isTinyFootnoteIcon(img)) return
        val src = img.attr("src").trim()
        if (src.isEmpty() || src.startsWith("data:")) return
        val resolved = resolveZipPath(ctx.baseDir, src)
        val caption = img.attr("alt").trim()
        out.add(ReaderBlock.ImageBlock(resolved, caption = caption))
    }

    private fun isTinyFootnoteIcon(img: Element): Boolean {
        val cls = img.className().lowercase(Locale.ROOT)
        val src = img.attr("src").lowercase(Locale.ROOT)
        val parentCls = img.parent()?.className()?.lowercase(Locale.ROOT).orEmpty()
        return cls.contains("duokan-footnote") || cls.contains("note-icon") ||
            parentCls.contains("duokan-footnote") || parentCls.contains("noteref") ||
            src.contains("note.png") || src.contains("footnote") || src.contains("zhushi")
    }

    private fun extractInlineWithFootnotes(
        root: Element,
        ctx: ParseContext
    ): Pair<String, List<InlineFootnote>> {
        val sb = StringBuilder()
        val footnotes = mutableListOf<InlineFootnote>()

        fun walk(node: Node) {
            when (node) {
                is TextNode -> {
                    val raw = node.wholeText.replace('\u00A0', ' ').replace(Regex("[\\r\\n\\t]+"), "")
                    if (raw.isNotEmpty()) {
                        sb.append(raw)
                    }
                }
                is Element -> {
                    val tag = node.tagName().lowercase(Locale.ROOT)
                    if (tag == "br") {
                        if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        return
                    }
                    if (tag == "img") {
                        if (isTinyFootnoteIcon(node)) return
                        return
                    }
                    if (tag == "a" && looksLikeFootnoteAnchor(node, ctx.chapterKey, ctx.localFootnotes, ctx.crossFileFootnotes)) {
                        val content = resolveFootnoteContent(node, ctx)
                        if (content != null) {
                            val id = node.attr("href").substringAfter('#', node.id().ifBlank { "fn-${footnotes.size}" })
                            // 去掉紧贴在注释前可能残留的空白
                            while (sb.isNotEmpty() && sb.last() == ' ') {
                                sb.deleteCharAt(sb.length - 1)
                            }
                            footnotes.add(
                                InlineFootnote(
                                    id = "${id}_${footnotes.size}",
                                    charOffset = sb.length,
                                    content = content
                                )
                            )
                            sb.append(FOOTNOTE_PLACEHOLDER_CHAR)
                            return
                        }
                    }
                    if (tag == "sup") {
                        val anchor = node.selectFirst("a[href]")
                        if (anchor != null && looksLikeFootnoteAnchor(anchor, ctx.chapterKey, ctx.localFootnotes, ctx.crossFileFootnotes)) {
                            val content = resolveFootnoteContent(anchor, ctx)
                            if (content != null) {
                                val id = anchor.attr("href").substringAfter('#', "supfn-${footnotes.size}")
                                while (sb.isNotEmpty() && sb.last() == ' ') {
                                    sb.deleteCharAt(sb.length - 1)
                                }
                                footnotes.add(
                                    InlineFootnote(
                                        id = "${id}_${footnotes.size}",
                                        charOffset = sb.length,
                                        content = content
                                    )
                                )
                                sb.append(FOOTNOTE_PLACEHOLDER_CHAR)
                                return
                            }
                        }
                    }
                    node.childNodes().forEach { walk(it) }
                }
            }
        }

        root.childNodes().forEach { walk(it) }

        // 归一化首尾空白并同步修正 footnote.charOffset
        val rawStr = sb.toString()
        val leadingTrim = rawStr.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) rawStr.length else it }
        val trimmed = rawStr.trim()
        val adjusted = footnotes.mapNotNull { fn ->
            val newOffset = fn.charOffset - leadingTrim
            if (newOffset in trimmed.indices) fn.copy(charOffset = newOffset) else null
        }
        return trimmed to adjusted
    }

    private fun looksLikeFootnoteAnchor(
        a: Element,
        chapterKey: String,
        localFootnotes: Map<String, String>,
        crossFileFootnotes: Map<String, String>
    ): Boolean {
        val epubType = a.attr("epub:type").lowercase(Locale.ROOT)
        val role = a.attr("role").lowercase(Locale.ROOT)
        val cls = a.className().lowercase(Locale.ROOT)
        val parentTag = a.parent()?.tagName()?.lowercase(Locale.ROOT).orEmpty()
        val href = a.attr("href").trim()

        if (epubType.contains("noteref") || epubType.contains("footnote")) return true
        if (role.contains("noteref")) return true
        if (cls.contains("duokan-footnote") || cls.contains("footnote") || cls.contains("noteref")) return true
        if (a.hasAttr("data-footnote") || a.hasAttr("data-note")) return true
        if (a.selectFirst("img") != null && isTinyFootnoteIcon(a.selectFirst("img")!!)) return true

        if (href.contains('#')) {
            val hash = href.substringAfter('#')
            val before = href.substringBefore('#')
            if (before.isEmpty() && localFootnotes.containsKey(hash)) return true
            if (before.isNotEmpty() && crossFileFootnotes.keys.any { it.endsWith("#$hash") }) return true
            val hashLower = hash.lowercase(Locale.ROOT)
            val looksLikeFnId = hashLower.startsWith("fn") || hashLower.contains("note") ||
                hashLower.contains("footnote") || hashLower.contains("zhushi") ||
                hashLower.contains("endnote") || hashLower.startsWith("ftn")
            if (parentTag == "sup" && looksLikeFnId) return true
            val anchorText = a.text().trim()
            if (looksLikeFnId && anchorText.length <= 6) return true
            if (parentTag == "sup" && Regex("^\\[?\\d+\\]?$|^[①②③④⑤⑥⑦⑧⑨⑩*†‡]+$").matches(anchorText)) return true
        }
        return false
    }

    private fun resolveFootnoteContent(a: Element, ctx: ParseContext): String? {
        val inlineData = a.attr("data-footnote").ifBlank { a.attr("data-note") }.ifBlank { a.attr("title") }.trim()
        if (inlineData.length >= 2) return cleanFootnoteText(inlineData)

        val href = a.attr("href").trim()
        if (!href.contains('#')) return null
        val beforeHash = href.substringBefore('#')
        val hash = href.substringAfter('#')
        if (beforeHash.isEmpty()) {
            ctx.localFootnotes[hash]?.let { return it }
            ctx.crossFileFootnotes["${ctx.chapterKey}#$hash"]?.let { return it }
        } else {
            val targetPath = normalizeKey(resolveZipPath(ctx.baseDir, beforeHash))
            ctx.crossFileFootnotes["$targetPath#$hash"]?.let { return it }
        }
        // 兜底：匹配任意后缀为 #$hash 的定义
        return ctx.crossFileFootnotes.entries.firstOrNull { it.key.endsWith("#$hash") }?.value
    }

    private fun isQuoteElement(el: Element, css: CssSignals): Boolean {
        val tag = el.tagName().lowercase(Locale.ROOT)
        if (tag == "blockquote" || tag == "cite") return true
        val classes = el.classNames().map { it.lowercase(Locale.ROOT) }
        if (classes.any { c -> c in css.kaiClasses || QUOTE_KEYWORDS.any { kw -> c.contains(kw) } }) {
            return true
        }
        val inlineStyle = el.attr("style").lowercase(Locale.ROOT)
        if ((inlineStyle.contains("font-family") && KAI_FONT_REGEX.containsMatchIn(inlineStyle)) ||
            (inlineStyle.contains("font-style") && inlineStyle.contains("italic"))
        ) {
            return true
        }
        return false
    }

    private fun isRightAlignElement(el: Element, css: CssSignals): Boolean {
        val classes = el.classNames().map { it.lowercase(Locale.ROOT) }
        if (classes.any { c -> c in css.rightAlignClasses || RIGHT_ALIGN_KEYWORDS.any { kw -> c.contains(kw) } }) {
            return true
        }
        val inlineStyle = el.attr("style").lowercase(Locale.ROOT)
        return Regex("text-align\\s*:\\s*right").containsMatchIn(inlineStyle)
    }

    /**
     * 章首题词智能识别：
     * 如果本章在标题之后出现 1~2 段短文字 + 一行 `——xxx` 落款，
     * 自动升格为 QuoteBlock（文楷）+ AttributionBlock（文楷右对齐），
     * 即使原书没有写 CSS 类名，也能复刻微信读书的精致开章排版！
     */
    private fun applyEpigraphHeuristics(
        rawBlocks: List<ReaderBlock>,
        chapterTitle: String
    ): List<ReaderBlock> {
        val result = rawBlocks.toMutableList()
        val firstNonEmptyIdx = result.indexOfFirst { it !is ReaderBlock.Divider }
        if (firstNonEmptyIdx < 0 || result[firstNonEmptyIdx] !is ReaderBlock.ChapterTitle) {
            result.add(0, ReaderBlock.ChapterTitle(chapterTitle))
        }

        val titleIdx = result.indexOfFirst { it is ReaderBlock.ChapterTitle }
        if (titleIdx >= 0) {
            val attrIdx = ((titleIdx + 1)..minOf(result.lastIndex, titleIdx + 4)).firstOrNull { idx ->
                val b = result[idx]
                (b is ReaderBlock.AttributionBlock) ||
                    (b is ReaderBlock.Paragraph && ATTR_PREFIX_REGEX.containsMatchIn(b.text) && b.text.length <= 64)
            }
            if (attrIdx != null && attrIdx > titleIdx + 1) {
                val candidates = result.subList(titleIdx + 1, attrIdx)
                val allShortText = candidates.all {
                    (it is ReaderBlock.Paragraph && it.text.length <= 200) || it is ReaderBlock.QuoteBlock
                }
                if (allShortText) {
                    for (i in (titleIdx + 1) until attrIdx) {
                        val b = result[i]
                        if (b is ReaderBlock.Paragraph) {
                            result[i] = ReaderBlock.QuoteBlock(b.text, b.footnotes)
                        }
                    }
                    val ab = result[attrIdx]
                    if (ab is ReaderBlock.Paragraph) {
                        result[attrIdx] = ReaderBlock.AttributionBlock(ab.text)
                    }
                }
            }
        }
        return result
    }

    private fun extractPlainTextClean(el: Element): String {
        return el.text().replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()
    }

    private fun cleanFootnoteText(raw: String): String {
        var text = raw.replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()
        text = text.replace(BACK_LINK_CLEAN, "").trim()
        text = text.replace(FOOTNOTE_PREFIX_CLEAN, "").trim()
        return text
    }

    private fun findFallbackOpfPath(zip: ZipFile): String? {
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val name = entries.nextElement().name
            if (name.endsWith(".opf", ignoreCase = true)) return name
        }
        return null
    }

    private fun readEntryText(zip: ZipFile, path: String): String? {
        val bytes = readEntryBytes(zip, path) ?: return null
        return bytes.toString(Charsets.UTF_8)
    }

    fun readEntryBytes(zip: ZipFile, path: String): ByteArray? {
        val candidates = listOf(
            path,
            path.removePrefix("/"),
            runCatching { URLDecoder.decode(path, "UTF-8") }.getOrDefault(path),
            runCatching { URLDecoder.decode(path.removePrefix("/"), "UTF-8") }.getOrDefault(path)
        ).distinct()
        for (c in candidates) {
            val entry = zip.getEntry(c)
            if (entry != null && !entry.isDirectory) {
                return zip.getInputStream(entry).use { it.readBytes() }
            }
        }
        // 大小写不敏感兜底
        val targetLower = normalizeKey(path)
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            if (!e.isDirectory && normalizeKey(e.name) == targetLower) {
                return zip.getInputStream(e).use { it.readBytes() }
            }
        }
        return null
    }

    private fun resolveZipPath(baseDir: String, relative: String): String {
        val cleanRel = runCatching { URLDecoder.decode(relative, "UTF-8") }.getOrDefault(relative)
            .substringBefore('#')
            .substringBefore('?')
            .trim()
        if (cleanRel.startsWith("/")) return collapsePath(cleanRel.removePrefix("/"))
        val joined = if (baseDir.isBlank()) cleanRel else "$baseDir/$cleanRel"
        return collapsePath(joined)
    }

    private fun collapsePath(path: String): String {
        val parts = path.replace('\\', '/').split('/')
        val stack = ArrayDeque<String>()
        for (p in parts) {
            when {
                p.isEmpty() || p == "." -> Unit
                p == ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(p)
            }
        }
        return stack.joinToString("/")
    }

    private fun normalizeKey(path: String): String = collapsePath(path).lowercase(Locale.ROOT)

    fun formatWordCount(chars: Int): String {
        return if (chars >= 10_000) {
            String.format(Locale.US, "%.1f 万字", chars / 10_000f)
        } else {
            "${chars.coerceAtLeast(1)} 字"
        }
    }
}
