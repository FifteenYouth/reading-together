package com.readingtogether.reader.reader.parser

import java.io.File
import java.util.Locale

/**
 * 纯 Kotlin Markdown (CommonMark / GFM) 解析器：
 * - 支持 YAML Frontmatter 元数据（title / author / translator / publisher / description）
 * - 支持多级 ATX / Setext 标题自动构建多级目录树（TocNode）
 * - 支持围栏代码块、引用块（含 —— 落款识别）、有序/无序/任务列表、GFM 表格、分隔线
 * - 支持 GFM 脚注 `[^id]` 自动转换为行内圆形「注」徽标
 * - 支持 `![caption](data:image/...)` 或本地相对路径图片
 */
object MarkdownParser : BookFormatParser {

    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.MD)

    private val ATX_HEADING_REGEX = Regex("""^(#{1,6})\s+(.+?)\s*#*\s*$""")
    private val FENCE_REGEX = Regex("""^(`{3,}|~{3,})\s*([A-Za-z0-9_+#.-]*)\s*$""")
    private val HR_REGEX = Regex("""^\s*(?:[-*_]\s*){3,}$""")
    private val UNORDERED_LIST_REGEX = Regex("""^(\s*)[-*+]\s+(.*)$""")
    private val TASK_LIST_REGEX = Regex("""^(\s*)[-*+]\s+\[([ xX])]\s+(.*)$""")
    private val ORDERED_LIST_REGEX = Regex("""^(\s*)(\d+[.)])\s+(.*)$""")
    private val FOOTNOTE_DEF_REGEX = Regex("""^\[\^([^\]\s]+)]:\s*(.*)$""")
    private val FOOTNOTE_REF_REGEX = Regex("""\[\^([^\]\s]+)]""")
    private val IMAGE_LINE_REGEX = Regex("""^!\[([^]]*)]\(([^)\s]+)(?:\s+"[^"]*")?\)\s*$""")
    private val TABLE_SEP_REGEX = Regex("""^\|?[\s:]*-{3,}[\s:]*(?:\|[\s:]*-{3,}[\s:]*)+\|?$""")
    private val ATTR_PREFIX_REGEX = Regex("""^\s*(?:——|──|—{1,2}|--)""")

    private data class FrontMatter(
        val title: String? = null,
        val author: String? = null,
        val translator: String? = null,
        val publisher: String? = null,
        val description: String? = null,
        val bodyStartLine: Int = 0
    )

    private data class RawSection(
        val title: String,
        val depth: Int,
        val blocks: MutableList<ReaderBlock>
    )

    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> = runCatching {
        val raw = TextEncodingDetector.decodeSmart(file.readBytes())
        TextEncodingDetector.requireReadableText(raw, "Markdown")
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')
        val fm = parseFrontMatter(lines)
        val parsed = parseSections(lines.drop(fm.bodyStartLine), fm.title ?: fallbackTitle, file.parentFile)
        val totalChars = parsed.sumOf { it.totalChars }
        val derivedTitle = fm.title?.takeIf { it.isNotBlank() }
            ?: firstH1Title(lines.drop(fm.bodyStartLine))
            ?: fallbackTitle
        val firstPara = parsed.asSequence()
            .flatMap { it.blocks.asSequence() }
            .filterIsInstance<ReaderBlock.Paragraph>()
            .map { it.text }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        ImportedBookMeta(
            title = derivedTitle,
            author = fm.author?.takeIf { it.isNotBlank() } ?: "未知作者",
            publisher = fm.publisher?.takeIf { it.isNotBlank() } ?: "Markdown 文档",
            intro = fm.description?.takeIf { it.isNotBlank() }
                ?: firstPara.take(120).ifBlank { "Markdown 文档，共 ${parsed.size} 节。" },
            wordCountText = EpubParser.formatWordCount(totalChars),
            chapterCount = parsed.size.coerceAtLeast(1),
            format = BookFormat.MD.code,
            coverBytes = null,
            translator = fm.translator.orEmpty()
        )
    }

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> = runCatching {
        val raw = TextEncodingDetector.decodeSmart(file.readBytes())
        TextEncodingDetector.requireReadableText(raw, "Markdown")
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')
        val fm = parseFrontMatter(lines)
        val resolvedTitle = title.ifBlank { fm.title ?: firstH1Title(lines.drop(fm.bodyStartLine)) ?: file.nameWithoutExtension }
        val chapters = parseSections(lines.drop(fm.bodyStartLine), resolvedTitle, file.parentFile)
        require(chapters.isNotEmpty()) { "Markdown 文档没有可阅读的内容" }
        ReaderDocument(
            bookId = bookId,
            title = resolvedTitle,
            author = fm.author?.takeIf { it.isNotBlank() } ?: "未知作者",
            chapters = chapters,
            epubFilePath = null,
            tocNodes = chapters.map { TocNode(title = it.title, chapterIndex = it.index, depth = it.depth) },
            format = BookFormat.MD.code,
            renderMode = DocumentRenderMode.FLOW,
            sourceFilePath = file.absolutePath
        )
    }

    private fun parseFrontMatter(lines: List<String>): FrontMatter {
        if (lines.size < 3 || lines[0].trim() != "---") return FrontMatter()
        val endIdx = (1 until minOf(lines.size, 60)).firstOrNull { lines[it].trim() == "---" || lines[it].trim() == "..." }
            ?: return FrontMatter()
        var title: String? = null
        var author: String? = null
        var translator: String? = null
        var publisher: String? = null
        var description: String? = null
        for (i in 1 until endIdx) {
            val line = lines[i].trim()
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
            val value = line.substring(colon + 1).trim().trim('"', '\'', ' ')
            if (value.isEmpty()) continue
            when (key) {
                "title", "书名" -> title = value
                "author", "creator", "作者" -> author = value
                "translator", "译者" -> translator = value
                "publisher", "出版社" -> publisher = value
                "description", "summary", "intro", "简介" -> description = value
            }
        }
        return FrontMatter(title, author, translator, publisher, description, endIdx + 1)
    }

    private fun firstH1Title(lines: List<String>): String? {
        for (line in lines.take(40)) {
            val m = ATX_HEADING_REGEX.matchEntire(line.trim()) ?: continue
            if (m.groupValues[1].length == 1) {
                return cleanInlineMarkdown(m.groupValues[2]).takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun parseSections(lines: List<String>, fallbackTitle: String, baseDir: File?): List<ParsedChapter> {
        // 先提取脚注定义
        val footnoteDefs = linkedMapOf<String, String>()
        val bodyLines = mutableListOf<String>()
        var inFenceScan = false
        var idx = 0
        while (idx < lines.size) {
            val line = lines[idx]
            val trimmed = line.trim()
            if (FENCE_REGEX.matches(trimmed)) {
                inFenceScan = !inFenceScan
                bodyLines.add(line)
                idx++
                continue
            }
            if (!inFenceScan) {
                val fnMatch = FOOTNOTE_DEF_REGEX.matchEntire(trimmed)
                if (fnMatch != null) {
                    val id = fnMatch.groupValues[1]
                    val sb = StringBuilder(fnMatch.groupValues[2].trim())
                    var j = idx + 1
                    while (j < lines.size && (lines[j].startsWith("    ") || lines[j].startsWith("\t"))) {
                        if (sb.isNotEmpty()) sb.append(' ')
                        sb.append(lines[j].trim())
                        j++
                    }
                    footnoteDefs[id] = cleanInlineMarkdown(sb.toString())
                    idx = j
                    continue
                }
            }
            bodyLines.add(line)
            idx++
        }

        // 确定分章级别：优先按 H1/H2 切分章节，若文档只有 H2/H3 则以最小标题层级为章根
        val headingLevels = mutableSetOf<Int>()
        var fenceCheck = false
        for (l in bodyLines) {
            val t = l.trim()
            if (FENCE_REGEX.matches(t)) {
                fenceCheck = !fenceCheck
                continue
            }
            if (!fenceCheck) {
                ATX_HEADING_REGEX.matchEntire(t)?.let { headingLevels.add(it.groupValues[1].length) }
            }
        }
        val minHeadingLevel = headingLevels.minOrNull() ?: 1
        val chapterSplitMaxLevel = (minHeadingLevel + 1).coerceAtMost(3)

        val sections = mutableListOf<RawSection>()
        var current = RawSection(fallbackTitle, 0, mutableListOf())
        var hasExplicitChapter = false
        var fnSeq = 0

        fun ensureChapterTitle(sec: RawSection) {
            if (sec.blocks.none { it is ReaderBlock.ChapterTitle }) {
                sec.blocks.add(0, ReaderBlock.ChapterTitle(sec.title))
            }
        }

        fun commitCurrentIfNotEmpty() {
            if (current.blocks.isNotEmpty()) {
                ensureChapterTitle(current)
                sections.add(current)
            }
        }

        val paraBuf = mutableListOf<String>()
        fun flushParagraph() {
            if (paraBuf.isEmpty()) return
            val joined = paraBuf.joinToString(" ") { it.trim() }.trim()
            paraBuf.clear()
            if (joined.isEmpty()) return
            val (clean, fns) = processInlineAndFootnotes(joined, footnoteDefs) { fnSeq++ }
            if (clean.isEmpty()) return
            if (ATTR_PREFIX_REGEX.containsMatchIn(clean) && clean.length <= 64) {
                current.blocks.add(ReaderBlock.AttributionBlock(clean))
            } else {
                current.blocks.add(ReaderBlock.Paragraph(clean, fns))
            }
        }

        var i = 0
        while (i < bodyLines.size) {
            val rawLine = bodyLines[i]
            val trimmed = rawLine.trim()

            // 空行结束当前段落
            if (trimmed.isEmpty()) {
                flushParagraph()
                i++
                continue
            }

            // 围栏代码块
            val fence = FENCE_REGEX.matchEntire(trimmed)
            if (fence != null) {
                flushParagraph()
                val markerChar = fence.groupValues[1][0]
                val markerLen = fence.groupValues[1].length
                val lang = fence.groupValues[2].trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < bodyLines.size) {
                    val cl = bodyLines[i]
                    val ct = cl.trim()
                    if (ct.length >= markerLen && ct.all { it == markerChar }) {
                        i++
                        break
                    }
                    codeLines.add(cl)
                    i++
                }
                val codeText = codeLines.joinToString("\n").trimEnd()
                if (codeText.isNotEmpty()) {
                    current.blocks.add(ReaderBlock.CodeBlock(codeText, lang))
                }
                continue
            }

            // 水平分隔线
            if (HR_REGEX.matches(trimmed)) {
                flushParagraph()
                current.blocks.add(ReaderBlock.Divider)
                i++
                continue
            }

            // ATX 标题
            val heading = ATX_HEADING_REGEX.matchEntire(trimmed)
            if (heading != null) {
                flushParagraph()
                val level = heading.groupValues[1].length
                val titleText = cleanInlineMarkdown(heading.groupValues[2]).trim()
                if (titleText.isNotEmpty()) {
                    if (level <= chapterSplitMaxLevel) {
                        val depth = (level - minHeadingLevel).coerceIn(0, 3)
                        if (hasExplicitChapter || current.blocks.isNotEmpty()) {
                            commitCurrentIfNotEmpty()
                            current = RawSection(titleText, depth, mutableListOf(ReaderBlock.ChapterTitle(titleText)))
                        } else {
                            current = RawSection(titleText, depth, mutableListOf(ReaderBlock.ChapterTitle(titleText)))
                        }
                        hasExplicitChapter = true
                    } else {
                        current.blocks.add(ReaderBlock.SubHeading(titleText, level))
                    }
                }
                i++
                continue
            }

            // Setext 标题 (=== / ---)
            if (i + 1 < bodyLines.size && !trimmed.startsWith(">") && !trimmed.startsWith("|")) {
                val nextTrim = bodyLines[i + 1].trim()
                if (nextTrim.length >= 3 && (nextTrim.all { it == '=' } || nextTrim.all { it == '-' })) {
                    flushParagraph()
                    val level = if (nextTrim[0] == '=') 1 else 2
                    val titleText = cleanInlineMarkdown(trimmed)
                    if (titleText.isNotEmpty()) {
                        commitCurrentIfNotEmpty()
                        current = RawSection(titleText, (level - 1).coerceAtLeast(0), mutableListOf(ReaderBlock.ChapterTitle(titleText)))
                        hasExplicitChapter = true
                    }
                    i += 2
                    continue
                }
            }

            // 独立图片行
            val imgMatch = IMAGE_LINE_REGEX.matchEntire(trimmed)
            if (imgMatch != null) {
                flushParagraph()
                val alt = imgMatch.groupValues[1].trim()
                val src = imgMatch.groupValues[2].trim()
                val resolvedLocal = if (src.startsWith("data:image/", ignoreCase = true)) {
                    null
                } else if (baseDir != null && !src.contains("://")) {
                    val root = baseDir.canonicalFile
                    val image = File(root, src).canonicalFile
                    image.takeIf { it.toPath().startsWith(root.toPath()) && it.isFile }?.path
                } else null
                if (src.startsWith("data:image/", ignoreCase = true) || resolvedLocal != null) {
                    current.blocks.add(
                        ReaderBlock.ImageBlock(
                            zipEntryPath = src,
                            localFilePath = resolvedLocal,
                            caption = alt
                        )
                    )
                } else if (alt.isNotEmpty()) {
                    current.blocks.add(ReaderBlock.Paragraph("[图：$alt]"))
                }
                i++
                continue
            }

            // 引用块
            if (trimmed.startsWith(">")) {
                flushParagraph()
                val quoteLines = mutableListOf<String>()
                while (i < bodyLines.size && bodyLines[i].trim().startsWith(">")) {
                    val content = bodyLines[i].trim().removePrefix(">").trim()
                    if (content.isNotEmpty()) quoteLines.add(content)
                    i++
                }
                if (quoteLines.isNotEmpty()) {
                    val lastLine = quoteLines.last()
                    val hasAttr = quoteLines.size >= 2 && ATTR_PREFIX_REGEX.containsMatchIn(lastLine) && lastLine.length <= 64
                    val bodyQuoteLines = if (hasAttr) quoteLines.dropLast(1) else quoteLines
                    val (qClean, qFns) = processInlineAndFootnotes(bodyQuoteLines.joinToString("\n"), footnoteDefs) { fnSeq++ }
                    if (qClean.isNotEmpty()) {
                        current.blocks.add(ReaderBlock.QuoteBlock(qClean, qFns))
                    }
                    if (hasAttr) {
                        current.blocks.add(ReaderBlock.AttributionBlock(cleanInlineMarkdown(lastLine)))
                    }
                }
                continue
            }

            // GFM 表格
            if (trimmed.contains('|') && i + 1 < bodyLines.size && TABLE_SEP_REGEX.matches(bodyLines[i + 1].trim())) {
                flushParagraph()
                val headers = splitTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < bodyLines.size) {
                    val rt = bodyLines[i].trim()
                    if (rt.isEmpty() || !rt.contains('|')) break
                    rows.add(splitTableRow(rt))
                    i++
                }
                val formatted = buildString {
                    if (headers.isNotEmpty()) append(headers.joinToString(" ｜ "))
                    for (row in rows) {
                        if (isNotEmpty()) append('\n')
                        append(row.joinToString(" ｜ "))
                    }
                }
                if (formatted.isNotBlank()) {
                    current.blocks.add(ReaderBlock.CodeBlock(formatted, language = "table"))
                }
                continue
            }

            // 任务列表 / 无序列表 / 有序列表
            val taskMatch = TASK_LIST_REGEX.matchEntire(rawLine)
            if (taskMatch != null) {
                flushParagraph()
                val indent = (taskMatch.groupValues[1].replace("\t", "  ").length / 2).coerceIn(0, 3)
                val checked = taskMatch.groupValues[2].equals("x", ignoreCase = true)
                val (clean, fns) = processInlineAndFootnotes(taskMatch.groupValues[3], footnoteDefs) { fnSeq++ }
                if (clean.isNotEmpty()) {
                    current.blocks.add(ReaderBlock.ListItem(if (checked) "☑" else "☐", clean, indent, fns))
                }
                i++
                continue
            }

            val ulMatch = UNORDERED_LIST_REGEX.matchEntire(rawLine)
            if (ulMatch != null) {
                flushParagraph()
                val indent = (ulMatch.groupValues[1].replace("\t", "  ").length / 2).coerceIn(0, 3)
                val (clean, fns) = processInlineAndFootnotes(ulMatch.groupValues[2], footnoteDefs) { fnSeq++ }
                if (clean.isNotEmpty()) {
                    current.blocks.add(ReaderBlock.ListItem("•", clean, indent, fns))
                }
                i++
                continue
            }

            val olMatch = ORDERED_LIST_REGEX.matchEntire(rawLine)
            if (olMatch != null) {
                flushParagraph()
                val indent = (olMatch.groupValues[1].replace("\t", "  ").length / 2).coerceIn(0, 3)
                val (clean, fns) = processInlineAndFootnotes(olMatch.groupValues[3], footnoteDefs) { fnSeq++ }
                if (clean.isNotEmpty()) {
                    current.blocks.add(ReaderBlock.ListItem(olMatch.groupValues[2], clean, indent, fns))
                }
                i++
                continue
            }

            paraBuf.add(trimmed)
            i++
        }
        flushParagraph()
        commitCurrentIfNotEmpty()

        val rawDepths = EpubParser.normalizeTocDepths(sections.map { it.depth })
        return sections.mapIndexed { sIdx, sec ->
            val count = blocksCharCount(sec.blocks)
            ParsedChapter(
                index = sIdx,
                title = sec.title,
                blocks = sec.blocks,
                totalChars = count,
                depth = rawDepths.getOrElse(sIdx) { 0 }
            )
        }.filter { it.totalChars > 0 || it.blocks.any { b -> b is ReaderBlock.ImageBlock } }
            .mapIndexed { idx, ch -> ch.copy(index = idx) }
    }

    private fun splitTableRow(line: String): List<String> =
        line.trim().trim('|').split('|').map { cleanInlineMarkdown(it.trim()) }

    private fun processInlineAndFootnotes(
        raw: String,
        defs: Map<String, String>,
        nextId: () -> Int
    ): Pair<String, List<InlineFootnote>> {
        val cleaned = cleanInlineMarkdown(raw)
        if (defs.isEmpty() || !cleaned.contains("[^")) return cleaned to emptyList()
        val matches = FOOTNOTE_REF_REGEX.findAll(cleaned).toList()
        if (matches.isEmpty()) return cleaned to emptyList()
        val sb = StringBuilder()
        val fns = mutableListOf<InlineFootnote>()
        var cursor = 0
        for (m in matches) {
            val id = m.groupValues[1]
            val content = defs[id]
            if (content.isNullOrBlank()) continue
            sb.append(cleaned.substring(cursor, m.range.first))
            fns.add(InlineFootnote("mdfn_${id}_${nextId()}", sb.length, content))
            sb.append(FOOTNOTE_PLACEHOLDER_CHAR)
            cursor = m.range.last + 1
        }
        sb.append(cleaned.substring(cursor))
        return sb.toString().trim() to fns
    }

    internal fun cleanInlineMarkdown(input: String): String {
        var text = input
        // 图片内联退化为 alt 文本
        text = text.replace(Regex("""!\[([^]]*)]\([^)]+\)"""), "$1")
        // 链接 [label](url) -> label
        text = text.replace(Regex("""\[([^]]+)]\([^)]+\)"""), "$1")
        // 行内代码
        text = text.replace(Regex("""`([^`]+)`"""), "$1")
        // 加粗 / 斜体 / 删除线
        text = text.replace(Regex("""\*\*\*([^*]+)\*\*\*"""), "$1")
        text = text.replace(Regex("""\*\*([^*]+)\*\*"""), "$1")
        text = text.replace(Regex("""__([^_]+)__"""), "$1")
        text = text.replace(Regex("""~~([^~]+)~~"""), "$1")
        text = text.replace(Regex("""(?<!\*)\*([^*]+)\*(?!\*)"""), "$1")
        // 清理简单 HTML 行内标签
        text = text.replace(Regex("""</?(?:em|strong|b|i|u|span|code|sup|sub|small|mark|del|ins)\b[^>]*>""", RegexOption.IGNORE_CASE), "")
        text = text.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        // 常见转义符
        text = text.replace(Regex("""\\([\\`*_{}\[\]()#+\-.!|>~])"""), "$1")
        return text.replace('\u00A0', ' ').trim()
    }
}
