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
        val rightAlignClasses: Set<String> = emptySet(),
        val artwork: Map<String, Map<String, EpubPlate>> = emptyMap(),
        val bleedClasses: Set<String> = emptySet()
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
    private val NOTE_MARKER = Regex("^〔\\d+〕$|^\\[?\\d+\\]?$|^[①②③④⑤⑥⑦⑧⑨⑩*†‡]+$")
    private val ATTR_PREFIX_REGEX = Regex("^\\s*(?:——|──|—{1,2}|--)")

    private val BLOCK_CONTAINER_TAGS = setOf(
        "nav", "div", "section", "article", "main", "blockquote", "aside", "body", "ul", "ol", "header", "footer"
    )

    private val LEAF_BLOCK_TAGS = setOf("p", "h1", "h2", "h3", "h4", "h5", "h6", "li")

    fun inspectMeta(file: File, fallbackTitle: String = file.nameWithoutExtension): Result<ImportedBookMeta> = runCatching {
        ZipFile(file).use { zip ->
            val pkg = parsePackage(zip)
            val parsed = parseChaptersFromPackage(zip, pkg)
            val chapters = parsed.chapters
            require(chapters.isNotEmpty()) { "未找到可阅读的 EPUB 正文" }
            val coverBytes = pkg.coverPath?.let { readCoverBytes(zip, it) }
            val totalChars = chapters.sumOf { it.totalChars }
            val wordText = formatWordCount(totalChars)
            ImportedBookMeta(
                title = pkg.title.ifBlank { fallbackTitle },
                author = pkg.author.ifBlank { "未知作者" },
                publisher = pkg.publisher.ifBlank { "未提供" },
                intro = pkg.description.ifBlank { "从本地导入的 EPUB 电子书，共 ${chapters.size} 章。" },
                wordCountText = wordText,
                chapterCount = chapters.size.coerceAtLeast(1),
                format = "EPUB",
                coverBytes = coverBytes,
                translator = pkg.translator
            )
        }
    }

    fun parseDocument(bookId: String, file: File): Result<ReaderDocument> = runCatching {
        ZipFile(file).use { zip ->
            val pkg = parsePackage(zip)
            val parsed = parseChaptersFromPackage(zip, pkg)
            require(parsed.chapters.isNotEmpty()) { "未能从 EPUB 提取正文，文件可能已损坏或加密" }
            val safeChapters = parsed.chapters
            val safeToc = parsed.tocNodes.ifEmpty {
                safeChapters.map { TocNode(title = it.title, chapterIndex = it.index, depth = it.depth) }
            }
            ReaderDocument(
                bookId = bookId,
                title = pkg.title.ifBlank { file.nameWithoutExtension },
                author = pkg.author.ifBlank { "佚名" },
                chapters = safeChapters,
                epubFilePath = file.absolutePath,
                tocNodes = safeToc, originalContents = parsed.originalContents
            )
        }
    }

    private data class ParsedEpubBody(
        val chapters: List<ParsedChapter>,
        val tocNodes: List<TocNode>,
        val originalContents: List<TocNode>
    )

    private data class TocEntry(
        val title: String,
        val pathKey: String,
        val fragment: String?,
        val depth: Int,
        val isSectionOnly: Boolean = false
    )

    private data class EpubPackage(
        val title: String,
        val author: String,
        val translator: String,
        val publisher: String,
        val description: String,
        val opfDir: String,
        val manifest: Map<String, ManifestItem>,
        val spine: List<ManifestItem>,
        val tocEntries: List<TocEntry>,
        val navPathKey: String?,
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
        // EPUB 2 puts MARC roles on creators/contributors; EPUB 3 refines a contributor's id.
        val refinedRoles = opfDoc.select("metadata meta[property=role][refines]").groupBy(
            { it.attr("refines").removePrefix("#") }, { it.text().trim().lowercase(Locale.ROOT) })
        fun roles(person: Element): Set<String> =
            (listOf(person.attr("opf:role"), person.attr("role")).map { it.trim().lowercase(Locale.ROOT) } +
                refinedRoles[person.id()].orEmpty()).filter { it.isNotEmpty() }.toSet()
        fun isTranslator(person: Element) = roles(person).any { it == "trl" || it == "translator" }
        val people = opfDoc.select("dc|creator, creator, dc|contributor, contributor")
        fun names(group: List<Element>) = group.map { it.text().trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" / ")
        val author = names(people.filter { person ->
            !isTranslator(person) && (person.tagName().substringAfterLast(':').equals("creator", true) || "aut" in roles(person))
        })
        val translator = names(people.filter(::isTranslator))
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
            }?.let { it.copy(properties = it.properties + " " + ref.attr("properties")) }
        }

        // Cover
        val coverIdMeta = opfDoc.select("meta[name=cover]").firstOrNull()?.attr("content")?.trim()
        val guideCover = opfDoc.select("guide > reference").firstOrNull { it.attr("type").equals("cover", true) }
            ?.attr("href")?.takeIf { it.isNotBlank() }?.let { resolveZipPath(opfDir, it) }
        val coverPath = manifest.values.firstOrNull { it.properties.contains("cover-image", true) }?.resolvedPath
            ?: coverIdMeta?.let { manifest[it]?.resolvedPath }
            ?: guideCover
            ?: manifest.values.firstOrNull {
                it.mediaType.startsWith("image/") &&
                    (it.id.contains("cover", true) || it.resolvedPath.contains("cover", true))
            }?.resolvedPath

        // TOC：优先选取层级更完整（maxDepth > 0）或条目更丰富的目录来源（nav.xhtml / toc.ncx）
        val navItem = manifest.values.firstOrNull { it.properties.contains("nav", true) }
        val navEntries = if (navItem != null) parseNavToc(zip, navItem.resolvedPath) else emptyList()
        val ncxId = opfDoc.selectFirst("spine")?.attr("toc")?.trim()
        val ncxItem = ncxId?.let { manifest[it] }
            ?: manifest.values.firstOrNull { it.mediaType.contains("dtbncx", true) || it.resolvedPath.endsWith(".ncx", true) }
        val navMaxDepth = navEntries.maxOfOrNull { it.depth } ?: 0
        val ncxEntries = if (ncxItem != null && (navEntries.size < 2 || navMaxDepth == 0)) {
            parseNcxToc(zip, ncxItem.resolvedPath)
        } else {
            emptyList()
        }
        val ncxMaxDepth = ncxEntries.maxOfOrNull { it.depth } ?: 0
        val tocEntries = when {
            navEntries.isEmpty() -> ncxEntries
            ncxEntries.isEmpty() -> navEntries
            ncxMaxDepth > navMaxDepth && ncxEntries.size >= (navEntries.size * 0.7f).toInt() -> ncxEntries
            navMaxDepth > ncxMaxDepth -> navEntries
            navEntries.size >= ncxEntries.size -> navEntries
            else -> ncxEntries
        }

        // Parse CSS files for KaiTi / italic / right-align class signals
        val cssSignals = collectCssSignals(zip, manifest.values.filter {
            it.mediaType.contains("css", true) || it.resolvedPath.endsWith(".css", true)
        })

        return EpubPackage(
            title = title,
            author = author,
            translator = translator,
            publisher = publisher,
            description = description,
            opfDir = opfDir,
            manifest = manifest,
            spine = spine,
            tocEntries = tocEntries,
            navPathKey = navItem?.resolvedPath?.let { normalizeKey(it) },
            coverPath = coverPath,
            cssSignals = cssSignals
        )
    }

    private fun parseNavToc(zip: ZipFile, navPath: String): List<TocEntry> {
        val html = readEntryText(zip, navPath) ?: return emptyList()
        val baseDir = navPath.substringBeforeLast('/', "")
        val doc = Jsoup.parse(html, "", Parser.htmlParser())
        val navs = doc.select("nav")
        val navEl = navs.firstOrNull { el ->
            el.attr("epub:type").contains("toc", true) ||
                el.attr("role").equals("doc-toc", true) ||
                el.id().contains("toc", true) ||
                el.className().contains("toc", true)
        } ?: navs.firstOrNull() ?: return emptyList()

        val out = mutableListOf<TocEntry>()
        val seen = mutableSetOf<String>()

        fun walkList(container: Element, depth: Int) {
            for (child in container.children()) {
                val tag = child.tagName().lowercase(Locale.ROOT)
                if (tag == "ol" || tag == "ul") {
                    walkList(child, depth)
                } else if (tag == "li") {
                    val nestedLists = child.children().filter {
                        it.tagName().equals("ol", true) || it.tagName().equals("ul", true)
                    }
                    // 只查找直接挂在当前 li 下（且不在子 ol/ul 内）的 <a>，防止误抓子项链接覆盖父级
                    val directAnchor = child.children().firstOrNull { it.tagName().equals("a", true) }
                        ?: child.children()
                            .filterNot { it.tagName().equals("ol", true) || it.tagName().equals("ul", true) }
                            .firstNotNullOfOrNull { it.selectFirst("a[href]") }

                    var emitted = false
                    if (directAnchor != null) {
                        val label = directAnchor.text().replace(Regex("\\s+"), " ").trim()
                        val rawHref = directAnchor.attr("href").trim()
                        val pathPart = rawHref.substringBefore('#').substringBefore('?').trim()
                            .ifBlank { if (rawHref.startsWith("#")) navPath.substringAfterLast('/') else "" }
                        val fragPart = rawHref.substringAfter('#', "").trim()
                            .let { runCatching { URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.getOrDefault(it) }
                            .takeIf { it.isNotEmpty() }
                        if (label.isNotEmpty() && pathPart.isNotEmpty()) {
                            val pathKey = normalizeKey(resolveZipPath(baseDir, pathPart))
                            val dedupKey = "$pathKey#${fragPart.orEmpty()}"
                            if (seen.add(dedupKey)) {
                                out.add(TocEntry(label, pathKey, fragPart, depth, isSectionOnly = false))
                                emitted = true
                            }
                        }
                    }

                    // 兼容 EPUB3 <span>/<div> 分卷父节点（自身无链接，仅包着子 ol/ul）
                    if (!emitted && nestedLists.isNotEmpty()) {
                        val headerText = child.children()
                            .filterNot { it.tagName().equals("ol", true) || it.tagName().equals("ul", true) }
                            .joinToString(" ") { it.text() }
                            .ifBlank { child.ownText() }
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        if (headerText.isNotEmpty()) {
                            out.add(TocEntry(headerText, pathKey = "", fragment = null, depth = depth, isSectionOnly = true))
                            emitted = true
                        }
                    }

                    val nextDepth = if (emitted || directAnchor != null) depth + 1 else depth
                    nestedLists.forEach { walkList(it, nextDepth) }
                }
            }
        }

        val topList = navEl.children().firstOrNull { it.tagName().equals("ol", true) || it.tagName().equals("ul", true) }
        if (topList != null) {
            walkList(topList, 0)
        } else {
            navEl.select("a[href]").forEach { a ->
                val label = a.text().replace(Regex("\\s+"), " ").trim()
                val rawHref = a.attr("href").trim()
                val pathPart = rawHref.substringBefore('#').substringBefore('?').trim()
                    .ifBlank { if (rawHref.startsWith("#")) navPath.substringAfterLast('/') else "" }
                val fragPart = rawHref.substringAfter('#', "").trim()
                    .let { runCatching { URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.getOrDefault(it) }
                    .takeIf { it.isNotEmpty() }
                if (label.isNotEmpty() && pathPart.isNotEmpty()) {
                    val pathKey = normalizeKey(resolveZipPath(baseDir, pathPart))
                    val dedupKey = "$pathKey#${fragPart.orEmpty()}"
                    if (seen.add(dedupKey)) {
                        out.add(TocEntry(label, pathKey, fragPart, 0))
                    }
                }
            }
        }
        return out
    }

    private fun parseNcxToc(zip: ZipFile, ncxPath: String): List<TocEntry> {
        val xml = readEntryText(zip, ncxPath) ?: return emptyList()
        val baseDir = ncxPath.substringBeforeLast('/', "")
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val out = mutableListOf<TocEntry>()
        val seen = mutableSetOf<String>()

        fun walkNavPoints(container: Element, depth: Int) {
            for (child in container.children()) {
                if (!child.tagName().equals("navPoint", true)) continue
                val label = child.children().firstOrNull { it.tagName().equals("navLabel", true) }
                    ?.selectFirst("text")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                val rawSrc = child.children().firstOrNull { it.tagName().equals("content", true) }
                    ?.attr("src")?.trim().orEmpty()
                val pathPart = rawSrc.substringBefore('#').substringBefore('?').trim()
                val fragPart = rawSrc.substringAfter('#', "").trim()
                    .let { runCatching { URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.getOrDefault(it) }
                    .takeIf { it.isNotEmpty() }
                if (label.isNotEmpty() && pathPart.isNotEmpty()) {
                    val pathKey = normalizeKey(resolveZipPath(baseDir, pathPart))
                    val dedupKey = "$pathKey#${fragPart.orEmpty()}"
                    if (seen.add(dedupKey)) {
                        out.add(TocEntry(label, pathKey, fragPart, depth))
                    }
                }
                walkNavPoints(child, depth + 1)
            }
        }

        val navMap = doc.selectFirst("navMap")
        if (navMap != null) {
            walkNavPoints(navMap, 0)
        } else {
            doc.select("navPoint").forEach { np ->
                val label = np.selectFirst("navLabel > text")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                val rawSrc = np.selectFirst("content")?.attr("src")?.trim().orEmpty()
                val pathPart = rawSrc.substringBefore('#').substringBefore('?').trim()
                val fragPart = rawSrc.substringAfter('#', "").trim()
                    .let { runCatching { URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.getOrDefault(it) }
                    .takeIf { it.isNotEmpty() }
                if (label.isNotEmpty() && pathPart.isNotEmpty()) {
                    val pathKey = normalizeKey(resolveZipPath(baseDir, pathPart))
                    val dedupKey = "$pathKey#${fragPart.orEmpty()}"
                    if (seen.add(dedupKey)) {
                        out.add(TocEntry(label, pathKey, fragPart, 0))
                    }
                }
            }
        }
        return out
    }

    private fun collectCssSignals(zip: ZipFile, cssItems: List<ManifestItem>): CssSignals {
        val kaiClasses = mutableSetOf<String>()
        val rightClasses = mutableSetOf<String>()
        val artwork = mutableMapOf<String, Map<String, EpubPlate>>()
        val bleed = mutableSetOf<String>()
        for (item in cssItems) {
            val css = readEntryText(zip, item.resolvedPath) ?: continue
            scanCssText(css, kaiClasses, rightClasses)
            artwork[item.resolvedPath] = scanPageArt(css, item.resolvedPath.substringBeforeLast('/', ""), bleed)
        }
        return CssSignals(kaiClasses, rightClasses, artwork, bleed)
    }

    private fun scanPageArt(css: String, base: String, bleed: MutableSet<String>): Map<String, EpubPlate> {
        val rules = mutableMapOf<String, EpubPlate>()
        val clean = css.replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        val background = Regex("""(?i)background(?:-image)?\s*:[^;{}]*?url\(\s*['"]?([^'")]+)""")
        for (rule in clean.split('}')) {
            val selectors = rule.substringBefore('{').split(',').map { it.trim() }
            val props = rule.substringAfter('{', "")
            if (Regex("duokan-bleed\\s*:\\s*lefttopright", RegexOption.IGNORE_CASE).containsMatchIn(props)) {
                selectors.map { it.substringAfterLast('.', "") }.filter { it.isNotBlank() }.forEach { bleed.add(it) }
            }
            val src = background.find(props)?.groupValues?.get(1)?.trim() ?: continue
            if (':' in src || src.startsWith("//")) continue
            val pos = Regex("""(?i)background-position\s*:\s*([^;]+)""").find(props)?.groupValues?.get(1).orEmpty()
            val plate = EpubPlate(resolveZipPath(base, src),
                fit = Regex("""(?i)background-size\s*:\s*contain""").containsMatchIn(props),
                alignY = when {
                    pos.contains("bottom", true) -> 1f
                    pos.contains("top", true) -> 0f
                    else -> .5f
                })
            selectors.filter { it == "body" || it.startsWith("body.") || it.startsWith(".") }
                .forEach { rules[it] = plate }
        }
        return rules
    }

    private fun pageArt(doc: Document, base: String, css: CssSignals, zip: ZipFile): EpubPlate? {
        val body = doc.body()
        val keys = listOf("body") + body.classNames().map { ".$it" } + body.classNames().map { "body.$it" }
        var art: EpubPlate? = null
        fun applyRules(rules: Map<String, EpubPlate>) {
            for (key in keys) rules[key]?.let { art = it }
        }
        doc.select("link[href]").forEach { link ->
            css.artwork[resolveZipPath(base, link.attr("href"))]?.let(::applyRules)
        }
        doc.select("style").forEach { applyRules(scanPageArt(it.data(), base, mutableSetOf())) }
        if (body.hasAttr("style")) applyRules(scanPageArt("body{" + body.attr("style") + "}", base, mutableSetOf()))
        val image = art ?: return null
        if (zip.getEntry(image.path) == null) return null
        // Only replace illustration-only bodies. Never discard a prose paragraph.
        val content = body.clone()
        content.select("[style]").filter { it.attr("style").contains(Regex("display\\s*:\\s*none", RegexOption.IGNORE_CASE)) }
            .forEach { it.remove() }
        val columns = content.select("table.vol-title td").map { it.text().filterNot(Char::isWhitespace) }
        if (columns.size in 1..3 && columns.all { it.length <= 16 }) content.select("table.vol-title").remove()
        if (content.text().isNotBlank() || content.select("img,svg").isNotEmpty()) return null
        return image.copy(columns = columns)
    }

    private fun pngRatio(zip: ZipFile, path: String): Float? {
        val entry = zip.getEntry(path) ?: return null
        if (entry.size < 24) return null
        return zip.getInputStream(entry).use { input ->
            val data = java.io.DataInputStream(input)
            if (data.readInt() != 0x89504e47.toInt()) return@use null
            data.readInt(); data.readInt(); data.readInt()
            val width = data.readInt()
            val height = data.readInt()
            if (width > 0 && height > 0) (height.toFloat() / width).coerceIn(.05f, 2f) else null
        }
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

    private fun parseChaptersFromPackage(zip: ZipFile, pkg: EpubPackage): ParsedEpubBody {
        // 先收集跨文件注释定义（如独立的 notes.xhtml / footnotes.xhtml），键为 `normalizedPath#id`
        val crossFileFootnotes = linkedMapOf<String, String>()
        val linkedEndnotes = mutableSetOf<String>()
        // A large novel used to retain every chapter's Jsoup DOM at once. Make two bounded
        // passes instead: gather cross-file footnotes, then retain only parsed reader blocks.
        for (item in pkg.spine) {
            val html = readEntryText(zip, item.resolvedPath) ?: continue
            val doc = Jsoup.parse(html, "", Parser.htmlParser())
            val path = normalizeKey(item.resolvedPath)
            // Explicit two-way endnotes stay readable at their source. Ordinary
            // short footnotes retain the existing popup and placeholder offsets.
            for (note in doc.select("[id]")) {
                if (note.attr("epub:type") !in setOf("endnote", "rearnote") && note.attr("role") != "doc-endnote") continue
                if (note.select("a[href]").any { '#' in it.attr("href") }) linkedEndnotes.add("$path#${note.id()}")
            }
            extractFootnoteDefinitions(doc, path, crossFileFootnotes)
        }

        val tocByPath = pkg.tocEntries.filter { !it.isSectionOnly && it.pathKey.isNotEmpty() }.groupBy { it.pathKey }
        val navigation = EpubNavigation()
        pkg.navPathKey?.let { navigation.directories.add(it) }
        val chapters = mutableListOf<ParsedChapter>()
        val banners = mutableMapOf<String, Float>()
        var frontCover: EpubPlate? = null
        for (item in pkg.spine) {
            val html = readEntryText(zip, item.resolvedPath) ?: continue
            val doc = Jsoup.parse(html, "", Parser.htmlParser())
            val chapterPath = item.resolvedPath
            val chapterKey = normalizeKey(chapterPath)
            val baseDir = chapterPath.substringBeforeLast('/', "")

            val bodyEl = doc.body()
            val allLinks = bodyEl.select("a[href]")
            val linkTextLen = allLinks.sumOf { it.text().trim().length }
            val bodyTextLen = bodyEl.text().trim().length
            // Keep directory documents outside the chapter numbering of existing libraries.
            val navDocument = chapterKey == pkg.navPathKey || item.properties.contains("nav", true)
            val containsBody = (navDocument || allLinks.size >= 5) && allLinks.any { link ->
                val href = link.attr("href")
                if ('#' !in href) return@any false
                val key = internalKey(chapterKey, href) ?: return@any false
                if (key.substringBefore('#') != chapterKey) return@any false
                val target = doc.getElementById(key.substringAfter('#')) ?: return@any false
                target.closest("nav") == null
            }
            if (!containsBody && (navDocument || allLinks.size >= 5 && bodyTextLen > 0 && linkTextLen.toFloat() / bodyTextLen > 0.72f &&
                (chapterPath.contains("toc", true) || chapterPath.contains("nav", true) || chapterPath.contains("content", true) ||
                    bodyEl.select("h1, h2").any { it.text().contains("目录") || it.text().equals("contents", true) })
            )) {
                navigation.directories.add(chapterKey)
                val directoryLinks = if (chapterKey == pkg.navPathKey) {
                    val nav = bodyEl.select("nav").firstOrNull { it.attr("epub:type") == "toc" } ?: bodyEl
                    nav.select("a[href]")
                } else allLinks
                for (a in directoryLinks) {
                    val key = internalKey(chapterKey, a.attr("href")) ?: continue
                    val label = a.text().trim().ifBlank { a.selectFirst("img")?.attr("alt").orEmpty() }
                    if (label.isNotBlank()) navigation.original.add(label to key)
                }
                continue
            }

            navigation.directories.remove(chapterKey)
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
                if (looksLikeFootnoteAnchor(a, chapterKey, localFootnotes, crossFileFootnotes, linkedEndnotes)) {
                    val href = a.attr("href").trim()
                    val hash = href.substringAfter('#', "")
                    val beforeHash = href.substringBefore('#', "")
                    if (hash.isNotEmpty() && beforeHash.isEmpty()) {
                        referencedIds.add(hash)
                    }
                }
            }
            definitionNodes.forEach { el ->
                if ("$chapterKey#${el.id()}" !in linkedEndnotes &&
                    el.select("[id]").none { "$chapterKey#${it.id()}" in linkedEndnotes }) el.remove()
            }
            referencedIds.forEach { id ->
                doc.getElementById(id)?.let { target ->
                    val content = cleanFootnoteText(target.text())
                    if (content.isNotEmpty() && target.text().length < 800 && target.select("p").size <= 4) {
                        localFootnotes.putIfAbsent(id, content)
                        target.remove()
                    }
                }
            }

            val rawBlocks = mutableListOf<ReaderBlock>()
            val anchorBlockIndex = linkedMapOf<String, Int>()
            val ctx = ParseContext(
                baseDir = baseDir,
                chapterKey = chapterKey,
                localFootnotes = localFootnotes,
                crossFileFootnotes = crossFileFootnotes,
                linkedEndnotes = linkedEndnotes,
                css = signals,
                inQuote = false,
                anchorBlockIndex = anchorBlockIndex
            )
            walkContainer(bodyEl, ctx, rawBlocks)
            val plate = pageArt(doc, baseDir, pkg.cssSignals, zip)
            if (plate != null && rawBlocks.isEmpty()) rawBlocks.add(ReaderBlock.ImageBlock(plate.path))
            val firstImage = rawBlocks.firstOrNull() as? ReaderBlock.ImageBlock
            if (firstImage != null && bodyEl.children().firstOrNull()?.classNames()?.any { it in pkg.cssSignals.bleedClasses } == true) {
                val ratio = banners.getOrPut(firstImage.zipEntryPath) { pngRatio(zip, firstImage.zipEntryPath) ?: .62f }
                rawBlocks[0] = firstImage.copy(bleedRatio = ratio, caption = "")
            }

            fun bind(ch: ParsedChapter, first: Int, count: Int, merged: Boolean = false) {
                navigation.bind(chapterKey, ch, first, count, merged, anchorBlockIndex, ctx.inlineOffsets, ctx.links)
            }
            val fileTocEntries = tocByPath[chapterKey].orEmpty()
            val fragMatches = fileTocEntries.mapNotNull { entry ->
                val frag = entry.fragment ?: return@mapNotNull null
                val blockIdx = anchorBlockIndex[frag] ?: anchorBlockIndex[frag.lowercase(Locale.ROOT)] ?: return@mapNotNull null
                entry to blockIdx
            }.distinctBy { it.second }.sortedBy { it.second }

            // 若单个 HTML 文件命中多个 #fragment 目录锚点，按锚点精确切分为多个独立章节，并保留层级深度
            if (fragMatches.size >= 2 || (fragMatches.size == 1 && fragMatches[0].second > 0 && fileTocEntries.any { it.fragment == null })) {
                data class FragCut(val title: String, val blockIdx: Int, val depth: Int)
                val cuts = mutableListOf<FragCut>()
                val firstFragPos = fragMatches.first().second
                if (firstFragPos > 0) {
                    val leadBlocks = rawBlocks.subList(0, firstFragPos)
                    if (blocksTotalChars(leadBlocks) >= 8) {
                        val leadEntry = fileTocEntries.firstOrNull { it.fragment == null }
                        val leadTitle = leadEntry?.title
                            ?: pickFallbackTitle(leadBlocks, doc.title(), pkg.title, chapterPath, chapters.size + 1)
                        cuts.add(
                            FragCut(
                                title = leadTitle,
                                blockIdx = 0,
                                depth = leadEntry?.depth ?: 0
                            )
                        )
                    }
                }
                fragMatches.forEach { (entry, idx) ->
                    cuts.add(
                        FragCut(
                            title = entry.title,
                            blockIdx = idx,
                            depth = entry.depth
                        )
                    )
                }

                for (i in cuts.indices) {
                    val cut = cuts[i]
                    // Preserve short preambles, e.g. a title or an image before the first anchor.
                    val startIdx = if (i == 0) 0 else cut.blockIdx
                    val endIdx = if (i + 1 < cuts.size) cuts[i + 1].blockIdx else rawBlocks.size
                    if (startIdx >= endIdx || startIdx >= rawBlocks.size) continue
                    val slice = rawBlocks.subList(startIdx, endIdx.coerceAtMost(rawBlocks.size))
                    val finalSlice = applyEpigraphHeuristics(slice, cut.title)
                    val secChars = blocksTotalChars(finalSlice)
                    if (secChars == 0 && finalSlice.none { it is ReaderBlock.ImageBlock }) continue
                    val newIdx = chapters.size
                    chapters.add(
                        ParsedChapter(
                            index = newIdx,
                            title = cut.title,
                            blocks = finalSlice,
                            totalChars = secChars,
                            depth = cut.depth
                        )
                    )
                    bind(chapters.last(), startIdx, slice.size)
                }
                continue
            }

            val totalRawChars = blocksTotalChars(rawBlocks)
            val hasMeaningfulContent = totalRawChars > 0 || rawBlocks.any { it is ReaderBlock.ImageBlock }
            if (!hasMeaningfulContent) continue

            // 跳过单独一张全屏封面页（无文本且仅 1 张 cover 图片）
            if (chapters.isEmpty() && totalRawChars <= 2 &&
                rawBlocks.count { it is ReaderBlock.ImageBlock } == 1 &&
                (chapterPath.contains("cover", true) ||
                    (rawBlocks.firstOrNull { it is ReaderBlock.ImageBlock } as? ReaderBlock.ImageBlock)
                        ?.zipEntryPath?.contains("cover", true) == true)
            ) {
                if ("duokan-page-fullscreen" in item.properties && firstImage != null) {
                    val original = firstImage.zipEntryPath
                    val slim = original.substringBeforeLast('.') + "~slim." + original.substringAfterLast('.')
                    val portrait = pkg.manifest.values.firstOrNull {
                        it.resolvedPath == slim && it.mediaType.startsWith("image/") && zip.getEntry(slim) != null
                    }
                    frontCover = EpubPlate(portrait?.resolvedPath ?: original, fit = portrait == null)
                }
                continue
            }

            // Calibre 拆分续页合并：书有完整 TOC、本文件未命中任何 TOC、且无明确独立主标题时，合并到上一章
            val headingTitle = rawBlocks.filterIsInstance<ReaderBlock.ChapterTitle>().firstOrNull()?.title
            val hasExplicitHeading = !headingTitle.isNullOrBlank() && headingTitle != pkg.title && headingTitle.length <= 48
            if (pkg.tocEntries.isNotEmpty() && fileTocEntries.isEmpty() && chapters.isNotEmpty() && !hasExplicitHeading && plate == null && chapters.last().plates.isEmpty()) {
                val prev = chapters.removeAt(chapters.lastIndex)
                val mergedBlocks = prev.blocks + rawBlocks
                chapters.add(
                    prev.copy(
                        blocks = mergedBlocks,
                        totalChars = blocksTotalChars(mergedBlocks)
                    )
                )
                bind(chapters.last(), 0, rawBlocks.size, merged = true)
                continue
            }

            val primaryEntry = fileTocEntries.firstOrNull()
            val resolvedTitle = primaryEntry?.title?.takeIf { it.isNotBlank() }
                ?: pickFallbackTitle(rawBlocks, doc.title(), pkg.title, chapterPath, chapters.size + 1)
            val resolvedDepth = primaryEntry?.depth ?: 0

            val finalBlocks = applyEpigraphHeuristics(rawBlocks, resolvedTitle)
            val newIdx = chapters.size
            chapters.add(
                ParsedChapter(
                    index = newIdx,
                    title = resolvedTitle,
                    blocks = finalBlocks,
                    totalChars = blocksTotalChars(finalBlocks),
                    depth = resolvedDepth,
                    // Pair the formerly skipped cover with the first plate so existing
                    // chapter indices, highlights and reading positions remain valid.
                    plates = if (plate == null) emptyList() else listOfNotNull(frontCover?.takeIf { newIdx == 0 }, plate)
                )
            )
            bind(chapters.last(), 0, rawBlocks.size)
        }

        val rawTocHasHierarchy = pkg.tocEntries.any { it.depth > 0 }
        val normalizedChapters = if (!rawTocHasHierarchy && chapters.size >= 2) {
            val inferred = normalizeTocDepths(inferSemanticHeadingDepths(chapters.map { it.title }))
            chapters.mapIndexed { idx, ch -> ch.copy(depth = inferred[idx]) }
        } else {
            val norm = normalizeTocDepths(chapters.map { it.depth })
            chapters.mapIndexed { idx, ch -> ch.copy(depth = norm[idx]) }
        }

        val rawNodes = if (pkg.tocEntries.isNotEmpty() && (rawTocHasHierarchy ||
            pkg.tocEntries.any { it.fragment != null })) {
            val mapped = mutableListOf<TocNode>()
            val entries = pkg.tocEntries
            for (i in entries.indices) {
                val e = entries[i]
                if (e.isSectionOnly) {
                    var targetIdx: Int? = null
                    for (j in (i + 1) until entries.size) {
                        val cand = entries[j]
                        if (cand.depth <= e.depth) break
                        if (!cand.isSectionOnly) {
                            val k = "${cand.pathKey}#${cand.fragment.orEmpty()}"
                            targetIdx = navigation.resolve(k)?.chapterIndex
                            if (targetIdx != null) break
                        }
                    }
                    if (targetIdx != null) {
                        mapped.add(TocNode(title = e.title, chapterIndex = targetIdx, depth = e.depth, isSectionOnly = true))
                    }
                } else {
                    val k = "${e.pathKey}#${e.fragment.orEmpty()}"
                    val target = navigation.resolve(k)
                    if (target != null) {
                        val depth = if (rawTocHasHierarchy) e.depth else normalizedChapters[target.chapterIndex].depth
                        mapped.add(TocNode(e.title, target.chapterIndex, depth, charOffset = target.charOffset))
                    }
                }
            }
            val normNodeDepths = normalizeTocDepths(mapped.map { it.depth })
            mapped.mapIndexed { idx, node -> node.copy(depth = normNodeDepths[idx]) }
        } else {
            normalizedChapters.map { ch ->
                TocNode(title = ch.title, chapterIndex = ch.index, depth = ch.depth, isSectionOnly = false)
            }
        }

        val finalTocNodes = if (rawNodes.isNotEmpty()) rawNodes else {
            normalizedChapters.map { TocNode(it.title, it.index, it.depth) }
        }
        val original = navigation.contents().distinct()
        val toc = if (pkg.tocEntries.isNotEmpty()) finalTocNodes else {
            // Recover nested headings and numbered sections without renumbering existing books.
            val numbered = Regex("""^(?:第[零〇一二三四五六七八九十百千万两0-9]+[卷章节回部篇]|Chapter\s+[0-9IVXLCDM]+)(?:[、：:．.\s].*)?$""",
                RegexOption.IGNORE_CASE)
            normalizedChapters.flatMap { chapter ->
                buildList {
                    add(TocNode(chapter.title, chapter.index, chapter.depth))
                    var offset = 0
                    for (block in chapter.blocks) {
                        val label = when (block) {
                            is ReaderBlock.ChapterTitle -> block.title
                            is ReaderBlock.Paragraph -> block.text.takeIf { it.length <= 48 && numbered.matches(it) }
                            else -> null
                        }
                        if (label != null && label != chapter.title && offset > 0) {
                            add(TocNode(label, chapter.index, chapter.depth + 1, charOffset = offset))
                        }
                        offset += blockCharCount(block)
                    }
                }
            }
        }
        return ParsedEpubBody(normalizedChapters.map(navigation::finish), toc, original)

    }

    internal fun normalizeTocDepths(rawDepths: List<Int>): List<Int> {
        if (rawDepths.isEmpty()) return emptyList()
        val minD = rawDepths.minOrNull() ?: 0
        val out = MutableList(rawDepths.size) { 0 }
        var prev = 0
        for (i in rawDepths.indices) {
            val shifted = (rawDepths[i] - minD).coerceAtLeast(0)
            val clamped = if (i == 0) 0 else shifted.coerceAtMost(prev + 1).coerceAtMost(4)
            out[i] = clamped
            prev = clamped
        }
        return out
    }

    internal fun inferSemanticHeadingDepths(titles: List<String>): List<Int> {
        if (titles.isEmpty()) return emptyList()
        val partRegex = Regex("^\\s*(?:第[零一二三四五六七八九十百千万两0-9]{1,8}[卷部篇集辑幕]|(?:Part|Book|Volume)\\s+[0-9IVXLCDM]+|(?:上|中|下)[篇卷部编])(?:\\s|[:：·、]|$)", RegexOption.IGNORE_CASE)
        val chapterRegex = Regex("^\\s*(?:第[零一二三四五六七八九十百千万两0-9]{1,8}[章回]|Chapter\\s+[0-9IVXLCDM]+)(?:\\s|[:：·、]|$)", RegexOption.IGNORE_CASE)
        val sectionRegex = Regex("^\\s*(?:第[零一二三四五六七八九十百千万两0-9]{1,8}节|Section\\s+[0-9IVXLCDM]+|\\d+\\.\\d+(?:\\.\\d+)?(?:\\s|[:：·、]|$))", RegexOption.IGNORE_CASE)
        val subNumberRegex = Regex("^\\s*(?:[一二三四五六七八九十百]{1,3}[、.．]|\\d{1,3}[、.．])\\s*\\S")
        val frontBackRegex = Regex("^\\s*(?:序[言章幕]?|前言|导读|导言|引子|楔子|尾声|后记|译后记|致谢|附录|番外|注释|版权|作者简介).*$")

        val hasPart = titles.any { partRegex.containsMatchIn(it) }
        val hasChapter = titles.any { chapterRegex.containsMatchIn(it) }
        if (!hasPart && !hasChapter) return List(titles.size) { 0 }

        var inPart = false
        var inChapter = false
        return titles.map { t ->
            when {
                partRegex.containsMatchIn(t) -> { inPart = true; inChapter = false; 0 }
                frontBackRegex.containsMatchIn(t) -> { inChapter = false; 0 }
                chapterRegex.containsMatchIn(t) -> { inChapter = true; if (hasPart && inPart) 1 else 0 }
                sectionRegex.containsMatchIn(t) -> when {
                    hasPart && hasChapter && inPart && inChapter -> 2
                    (hasPart && inPart) || (hasChapter && inChapter) -> 1
                    else -> 0
                }
                subNumberRegex.containsMatchIn(t) && (inChapter || inPart) -> {
                    if (hasPart && hasChapter && inPart && inChapter) 2 else 1
                }
                else -> 0
            }
        }
    }

    private fun blocksTotalChars(blocks: List<ReaderBlock>): Int = blocksCharCount(blocks)

    private fun pickFallbackTitle(
        blocks: List<ReaderBlock>,
        docTitle: String,
        bookTitle: String,
        chapterPath: String,
        fallbackNumber: Int
    ): String {
        val heading = blocks.filterIsInstance<ReaderBlock.ChapterTitle>().firstOrNull()?.title?.trim()
        if (!heading.isNullOrBlank()) return heading
        val firstPara = blocks.filterIsInstance<ReaderBlock.Paragraph>().firstOrNull()?.text?.trim().orEmpty()
        if (firstPara.length in 2..34 &&
            Regex("^(第[零一二三四五六七八九十百千万0-9]+[章节回卷部篇集]|Chapter\\s+[0-9IVXLCDM]+|序[言章幕]?|前言|引子|楔子|尾声|后记|译后记|附录)", RegexOption.IGNORE_CASE)
                .containsMatchIn(firstPara)
        ) {
            return firstPara
        }
        val cleanedDocTitle = docTitle.trim()
        val isJunkTitle = cleanedDocTitle.isBlank() ||
            cleanedDocTitle.equals(bookTitle.trim(), ignoreCase = true) ||
            cleanedDocTitle.equals("unknown", ignoreCase = true) ||
            cleanedDocTitle.equals("无标题", ignoreCase = true) ||
            cleanedDocTitle.startsWith("index_split", ignoreCase = true) ||
            cleanedDocTitle.startsWith("part", ignoreCase = true) && cleanedDocTitle.drop(4).all { it.isDigit() || it == '_' }
        if (!isJunkTitle) return cleanedDocTitle
        val fileBase = chapterPath.substringAfterLast('/').substringBeforeLast('.')
        return if (fileBase.length in 2..20 && !fileBase.startsWith("index_split", true) && !fileBase.startsWith("ch", true)) {
            "第 $fallbackNumber 节"
        } else {
            "第 $fallbackNumber 节"
        }
    }

    private data class ParseContext(
        val baseDir: String,
        val chapterKey: String,
        val localFootnotes: Map<String, String>,
        val crossFileFootnotes: Map<String, String>,
        val linkedEndnotes: Set<String>,
        val css: CssSignals,
        val inQuote: Boolean,
        val anchorBlockIndex: MutableMap<String, Int>,
        val inlineOffsets: MutableMap<String, Int> = mutableMapOf(),
        val links: MutableList<BlockLink> = mutableListOf()
    )

    private fun extractFootnoteDefinitions(
        doc: Document,
        pathPrefixKey: String?,
        out: MutableMap<String, String>
    ): List<Element> {
        val toRemove = mutableListOf<Element>()
        fun put(id: String, text: String, hasMarker: Boolean = true) {
            if (id.isBlank() || text.isBlank()) return
            val cleaned = if (hasMarker) cleanFootnoteText(text) else text.trim()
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

        // A numbered backlink can own the fragment while the actual note is
        // its sibling text. Only consume a leading marker in a note paragraph.
        doc.select("p > a[id][href]").forEach { link ->
            val row = link.parent() ?: return@forEach
            val marker = link.text().trim()
            if (row.children().firstOrNull() != link || !NOTE_MARKER.matches(marker) ||
                !row.text().startsWith(marker) || link.closest("sup") != null) return@forEach
            val target = link.attr("href").substringAfter('#', "")
            val reciprocal = target.isNotBlank() && doc.getElementById(target)?.let { ref ->
                ref.closest("sup") != null && ref.attr("href").substringAfter('#', "") == link.id()
            } == true
            if (!reciprocal && !(row.classNames().any { it.matches(Regex("(?i)note[0-9]*")) } &&
                    link.id().startsWith("zhushi", ignoreCase = true))) return@forEach
            val content = row.text().removePrefix(marker).trim()
            if (content.isBlank()) return@forEach
            put(link.id(), content, hasMarker = false)
            toRemove.add(row)
            row.previousElementSibling()?.takeIf { it.hasClass("note") && it.text().trim() == "注释" }
                ?.let(toRemove::add)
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

    private fun recordPosition(ctx: ParseContext, el: Element, block: Int, offset: Int) {
        fun register(value: String) {
            if (value.isBlank()) return
            val id = value.trim()
            if (ctx.anchorBlockIndex.putIfAbsent(id, block) == null) ctx.inlineOffsets[id] = offset
            val folded = id.lowercase(Locale.ROOT)
            if (folded != id && ctx.anchorBlockIndex.putIfAbsent(folded, block) == null) ctx.inlineOffsets[folded] = offset
        }
        if (el.hasAttr("id")) register(el.id())
        if (el.hasAttr("name")) register(el.attr("name"))
    }

    private fun walkContainer(container: Element, ctx: ParseContext, out: MutableList<ReaderBlock>) {
        fun recordAnchor(el: Element) = recordPosition(ctx, el, out.size, 0)
        recordAnchor(container)

        for (child in container.children()) {
            val tag = child.tagName().lowercase(Locale.ROOT)
            if (tag == "script" || tag == "style" || tag == "head") continue
            recordAnchor(child)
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
                    val text = if (child.selectFirst("a[href], [id], a[name]") != null)
                        extractInlineWithFootnotes(child, ctx, out.size).first else extractPlainTextClean(child)
                    if (text.isNotEmpty()) {
                        out.add(ReaderBlock.ChapterTitle(text))
                    }
                }
                tag == "a" && child.selectFirst("img") != null && child.text().isBlank() -> {
                    child.select("img").forEach { emitImage(it, ctx, out) }
                }
                tag in LEAF_BLOCK_TAGS -> {
                    // 检查段落内是否包含独立大图
                    val nestedImgs = child.select("img").filter { !isTinyFootnoteIcon(it) }
                    val (text, footnotes) = extractInlineWithFootnotes(child, ctx, out.size)
                    val trimmed = text.trim()
                    if (trimmed.isNotEmpty()) {
                        when {
                            footnotes.isEmpty() && childIsRight && trimmed.length <= 80 -> out.add(ReaderBlock.AttributionBlock(trimmed))
                            childIsQuote -> {
                                if (footnotes.isEmpty() && ATTR_PREFIX_REGEX.containsMatchIn(trimmed) && trimmed.length <= 64) {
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
                        val (text, footnotes) = extractInlineWithFootnotes(child, ctx, out.size)
                        val trimmed = text.trim()
                        if (trimmed.isNotEmpty()) {
                            when {
                                footnotes.isEmpty() && childIsRight && trimmed.length <= 80 -> out.add(ReaderBlock.AttributionBlock(trimmed))
                                childIsQuote -> {
                                    if (footnotes.isEmpty() && ATTR_PREFIX_REGEX.containsMatchIn(trimmed) && trimmed.length <= 64) {
                                        out.add(ReaderBlock.AttributionBlock(trimmed))
                                    } else {
                                        out.add(ReaderBlock.QuoteBlock(trimmed, footnotes))
                                    }
                                }
                                else -> out.add(ReaderBlock.Paragraph(trimmed, footnotes))
                            }
                        }
                        child.select("a[href] img").forEach { emitImage(it, ctx, out) }
                    }
                }
                else -> {
                    val text = child.text().trim()
                    if (text.isNotEmpty()) {
                        val (parsedText, fns) = extractInlineWithFootnotes(child, ctx, out.size)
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
        img.closest("a[href]")?.let { a ->
            internalKey(ctx.chapterKey, a.attr("href"))?.let { ctx.links.add(BlockLink(out.size, 0, 1, it)) }
        }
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
        ctx: ParseContext,
        block: Int
    ): Pair<String, List<InlineFootnote>> {
        val sb = StringBuilder()
        val footnotes = mutableListOf<InlineFootnote>()
        val anchors = mutableListOf<Pair<Element, Int>>()
        val links = mutableListOf<BlockLink>()

        fun walk(node: Node) {
            when (node) {
                is TextNode -> {
                    val raw = node.wholeText.replace('\u00A0', ' ').replace(Regex("[\\r\\n\\t]+"), "")
                    if (raw.isNotEmpty()) {
                        sb.append(raw)
                    }
                }
                is Element -> {
                    if (node.hasAttr("id") || node.hasAttr("name")) anchors.add(node to sb.length)
                    val tag = node.tagName().lowercase(Locale.ROOT)
                    if (tag == "br") {
                        if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        return
                    }
                    if (tag == "img") {
                        if (isTinyFootnoteIcon(node)) return
                        return
                    }
                    if (tag == "a" && looksLikeFootnoteAnchor(node, ctx.chapterKey, ctx.localFootnotes, ctx.crossFileFootnotes, ctx.linkedEndnotes)) {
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
                        if (anchor != null && looksLikeFootnoteAnchor(anchor, ctx.chapterKey, ctx.localFootnotes, ctx.crossFileFootnotes, ctx.linkedEndnotes)) {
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
                    val start = sb.length
                    node.childNodes().forEach { walk(it) }
                    if (tag == "a" && node.hasAttr("href") && sb.length > start) {
                        internalKey(ctx.chapterKey, node.attr("href"))?.let { links.add(BlockLink(block, start, sb.length, it)) }
                    }
                }
            }
        }

        walk(root)

        // 归一化首尾空白并同步修正 footnote.charOffset
        val rawStr = sb.toString()
        val leadingTrim = rawStr.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) rawStr.length else it }
        val trimmed = rawStr.trim()
        val adjusted = footnotes.mapNotNull { fn ->
            val newOffset = fn.charOffset - leadingTrim
            if (newOffset in trimmed.indices) fn.copy(charOffset = newOffset) else null
        }
        fun adjustedIndex(i: Int) = (i - leadingTrim).coerceIn(0, trimmed.length)
        for ((node, at) in anchors) recordPosition(ctx, node, block, adjustedIndex(at))
        for (link in links) {
            val start = adjustedIndex(link.start)
            val end = adjustedIndex(link.end)
            if (end > start) ctx.links.add(link.copy(start = start, end = end))
        }
        return trimmed to adjusted
    }

    private fun looksLikeFootnoteAnchor(
        a: Element,
        chapterKey: String,
        localFootnotes: Map<String, String>,
        crossFileFootnotes: Map<String, String>,
        linkedEndnotes: Set<String>
    ): Boolean {
        val epubType = a.attr("epub:type").lowercase(Locale.ROOT)
        val role = a.attr("role").lowercase(Locale.ROOT)
        val cls = a.className().lowercase(Locale.ROOT)
        // Calibre often emits sup > small[id] > a > span. The return link
        // in the definition is a plain a, so it must not remove the small[id].
        val superscript = a.closest("sup") != null || a.selectFirst("sup") != null
        val href = a.attr("href").trim()

        if (role == "doc-backlink" || epubType.contains("backlink") ||
            (linkedEndnotes.isNotEmpty() && internalKey(chapterKey, href) in linkedEndnotes)) return false
        if (a.closest("nav") != null && !epubType.contains("noteref")) return false
        if (epubType.contains("noteref") || epubType.contains("footnote")) return true
        if (role.contains("noteref")) return true
        if (cls.contains("duokan-footnote") || cls.contains("footnote") || cls.contains("noteref")) return true
        if (a.hasAttr("data-footnote") || a.hasAttr("data-note")) return true
        if (a.selectFirst("img") != null && isTinyFootnoteIcon(a.selectFirst("img")!!)) return true

        if (href.contains('#')) {
            val hash = href.substringAfter('#')
            val before = href.substringBefore('#')
            if (before.isEmpty() && localFootnotes.containsKey(hash)) return true
            // An arbitrary paragraph with an id is also a possible TOC target.
            // Require reference semantics, never the mere existence of a fragment.
            if (before.isNotEmpty() && !superscript && a.closest("nav, li") == null &&
                a.text().trim().let { label -> NOTE_MARKER.matches(label) && !label.all(Char::isDigit) }) {
                val target = normalizeKey(resolveZipPath(chapterKey.substringBeforeLast('/', ""), before))
                if ("$target#$hash" in crossFileFootnotes) return true
            }
            val hashLower = hash.lowercase(Locale.ROOT)
            val looksLikeFnId = hashLower.startsWith("fn") || hashLower.contains("note") ||
                hashLower.contains("footnote") || hashLower.contains("zhushi") ||
                hashLower.contains("endnote") || hashLower.startsWith("ftn")
            if (superscript && looksLikeFnId) return true
            val anchorText = a.text().trim()
            if (looksLikeFnId && NOTE_MARKER.matches(anchorText)) return true
            if (superscript && NOTE_MARKER.matches(anchorText)) return true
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
        return null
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
                    (b is ReaderBlock.Paragraph && b.footnotes.isEmpty() && ATTR_PREFIX_REGEX.containsMatchIn(b.text) && b.text.length <= 64)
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

    private fun readCoverBytes(zip: ZipFile, path: String): ByteArray? {
        val bytes = readEntryBytes(zip, path) ?: return null
        if (path.substringAfterLast('.').lowercase(Locale.ROOT) !in setOf("xhtml", "html", "htm", "svg", "xml")) return bytes
        // Many EPUB2 guides point to a title-page wrapper instead of the actual image. Resolve
        // only an embedded resource, never request a network image for a private book.
        val dom = Jsoup.parse(bytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
        val img = dom.selectFirst("img, image") ?: return null
        val href = img.attr("src").ifBlank { img.attr("xlink:href") }.ifBlank { img.attr("href") }.trim()
        if (href.isEmpty() || href.startsWith("//") || Regex("^[A-Za-z][A-Za-z0-9+.-]*:").containsMatchIn(href)) return null
        return readEntryBytes(zip, resolveZipPath(path.substringBeforeLast('/', ""), href))
    }

    private fun readBoundedEntry(zip: ZipFile, entry: java.util.zip.ZipEntry): ByteArray {
        val limit = 32 * 1024 * 1024
        require(entry.size in 0..limit.toLong()) { "EPUB 中的单个资源过大或损坏" }
        val bytes = ByteArray(entry.size.toInt())
        zip.getInputStream(entry).use { input ->
            java.io.DataInputStream(input).readFully(bytes)
            require(input.read() == -1) { "EPUB 资源尺寸与索引不符" }
        }
        return bytes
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
                return readBoundedEntry(zip, entry)
            }
        }
        // 大小写不敏感兜底
        val targetLower = normalizeKey(path)
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            if (!e.isDirectory && normalizeKey(e.name) == targetLower) {
                return readBoundedEntry(zip, e)
            }
        }
        return null
    }

    private fun internalKey(chapterKey: String, raw: String): String? {
        val href = raw.trim()
        if (href.isEmpty() || href.startsWith("//") || ':' in href.substringBefore('#').substringBefore('?')) return null
        val path = href.substringBefore('#').substringBefore('?')
        val file = if (path.isBlank()) chapterKey else normalizeKey(resolveZipPath(chapterKey.substringBeforeLast('/', ""), path))
        val fragment = href.substringAfter('#', "")
        val id = runCatching { URLDecoder.decode(fragment.replace("+", "%2B"), "UTF-8") }.getOrDefault(fragment)
        return "$file#$id"
    }

    private fun resolveZipPath(baseDir: String, relative: String): String {
        val cleanRel = runCatching { URLDecoder.decode(relative.replace("+", "%2B"), "UTF-8") }.getOrDefault(relative)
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
