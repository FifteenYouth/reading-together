package com.readingtogether.reader.reader.parser

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * 纯 Kotlin TXT 智能解析器
 * - 自动识别 UTF-8 / GB18030（兼容 GBK / GB2312）
 * - 自动分章（中文章节正则 + 无章节大文件切片兜底）
 * - 自动识别 `【注：...】`/`〔注：...〕` 行内注释与章首引言+`——`落款（文楷）
 */
object TxtParser {

    private val CHAPTER_HEADING_REGEX = Regex(
        "^\\s*(?:第[零一二三四五六七八九十百千万两0-9]{1,8}[章节回卷部篇集幕](?:\\s+.*|[:：·、].*|$)|(?:Chapter|Part|Section|Book)\\s+[0-9IVXLCDM]+(?:[\\s.:：-].*|$)|(?:Prologue|Epilogue|Preface|Introduction)(?:\\s.*|$)|[一二三四五六七八九十百]{1,4}[、.．\\s]\\s*\\S{1,24}|\\d{1,3}[、.．]\\s*\\S{1,24}|(?:序[言章幕]?|前言|引子|楔子|尾声|后记|译后记|附录|番外).*)$",
        RegexOption.IGNORE_CASE
    )
    private val INLINE_NOTE_REGEX = Regex("[【\\[]\\s*注\\s*[:：]\\s*([^】\\]]{1,400})[】\\]]|〔\\s*注\\s*[:：]\\s*([^〕]{1,400})〕")
    private val ATTR_PREFIX_REGEX = Regex("^\\s*(?:——|──|—{1,2}|--)")

    private const val FALLBACK_CHUNK_CHARS = 7500

    fun inspectMeta(file: File, fallbackTitle: String = file.nameWithoutExtension): Result<ImportedBookMeta> = runCatching {
        val text = decodeSmart(file.readBytes())
        validateText(text)
        val sample = text.take(8192)
        val headings = sample.lineSequence().take(12).map { it.trim() }.toList()
        fun field(regex: Regex): String? = headings.firstNotNullOfOrNull { line ->
            regex.matchEntire(line)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        }
        // Only explicit labeled metadata; never infer an author from a filename or a line of prose.
        val title = field(Regex("""(?:书名|書名|Title)\s*[:：]\s*(.{1,160})""", RegexOption.IGNORE_CASE))
            ?: fallbackTitle
        val author = field(Regex("""(?:作者|Author)\s*[:：]\s*(.{1,120})""", RegexOption.IGNORE_CASE))
        val chapters = splitChapters(text, title)
        val totalChars = chapters.sumOf { it.totalChars }
        val label = Regex("""(?:书名|書名|Title|作者|Author|译者|譯者|Translator|出版社|Publisher|简介|簡介|Description)\s*[:：].*""", RegexOption.IGNORE_CASE)
        val description = field(Regex("""(?:简介|簡介|Description)\s*[:：]\s*(.{1,400})""", RegexOption.IGNORE_CASE))
        val firstPara = chapters.asSequence().flatMap { it.blocks.asSequence() }
            .filterIsInstance<ReaderBlock.Paragraph>().map { it.text }
            .firstOrNull { !label.matches(it) }.orEmpty()
        ImportedBookMeta(
            title = title,
            author = author ?: "未知作者",
            publisher = field(Regex("""(?:出版社|Publisher)\s*[:：]\s*(.{1,160})""", RegexOption.IGNORE_CASE)) ?: "未提供",
            intro = description ?: firstPara.take(96).ifBlank { "从本地导入的纯文本文档，已智能分为 ${chapters.size} 节。" },
            wordCountText = EpubParser.formatWordCount(totalChars),
            chapterCount = chapters.size.coerceAtLeast(1),
            format = "TXT",
            coverBytes = null,
            translator = field(Regex("""(?:译者|譯者|Translator)\s*[:：]\s*(.{1,160})""", RegexOption.IGNORE_CASE)).orEmpty()
        )
    }

    fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> = runCatching {
        val text = decodeSmart(file.readBytes())
        validateText(text)
        val chapters = splitChapters(text, title.ifBlank { file.nameWithoutExtension })
        ReaderDocument(
            bookId = bookId,
            title = title.ifBlank { file.nameWithoutExtension },
            author = "本地文档",
            chapters = chapters,
            epubFilePath = null,
            tocNodes = chapters.map { TocNode(title = it.title, chapterIndex = it.index, depth = it.depth) }
        )
    }

    private fun validateText(text: String) {
        val sample = text.take(8192)
        require(text.isNotBlank()) { "TXT 没有可阅读的文字" }
        require(!sample.startsWith("%PDF-") && !sample.startsWith("PK\u0003\u0004") &&
            sample.none { it == '\u0000' } &&
            sample.count { it.isISOControl() && !it.isWhitespace() } <= sample.length / 100) {
            "所选 TXT 不是可阅读的文本"
        }
    }

    private fun decodeSmart(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        // UTF-8 BOM
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        // UTF-16 BOM
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        // Try strict UTF-8
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            runCatching {
                String(bytes, Charset.forName("GB18030"))
            }.getOrElse {
                String(bytes, Charsets.UTF_8)
            }
        }
    }

    private fun splitChapters(rawText: String, fallbackTitle: String): List<ParsedChapter> {
        val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')

        val rawChapters = mutableListOf<Pair<String, MutableList<String>>>()
        var currentTitle: String? = null
        var currentLines = mutableListOf<String>()

        for (line in lines) {
            val trimmed = line.trim().replace("\u3000", " ").trim()
            if (trimmed.isNotEmpty() && trimmed.length <= 42 && CHAPTER_HEADING_REGEX.matches(trimmed)) {
                if (currentTitle != null || currentLines.any { it.isNotBlank() }) {
                    rawChapters.add((currentTitle ?: "卷首") to currentLines)
                }
                currentTitle = trimmed
                currentLines = mutableListOf()
            } else {
                currentLines.add(line)
            }
        }
        if (currentTitle != null || currentLines.any { it.isNotBlank() }) {
            rawChapters.add((currentTitle ?: fallbackTitle) to currentLines)
        }

        // 若未检测到任何章节标题，按字数均匀切片
        val finalRaw = if (rawChapters.size <= 1 && normalized.length > FALLBACK_CHUNK_CHARS * 1.4) {
            val chunks = mutableListOf<Pair<String, List<String>>>()
            val buf = mutableListOf<String>()
            var acc = 0
            for (line in lines) {
                buf.add(line)
                acc += line.length
                if (acc >= FALLBACK_CHUNK_CHARS && line.isBlank()) {
                    chunks.add("第 ${chunks.size + 1} 节" to buf.toList())
                    buf.clear()
                    acc = 0
                }
            }
            if (buf.isNotEmpty()) {
                chunks.add("第 ${chunks.size + 1} 节" to buf.toList())
            }
            chunks
        } else {
            rawChapters
        }

        val built = finalRaw.map { (title, bodyLines) ->
            val blocks = buildBlocks(title, bodyLines)
            val totalChars = blocks.sumOf { b ->
                when (b) {
                    is ReaderBlock.ChapterTitle -> b.title.length
                    is ReaderBlock.Paragraph -> b.text.length
                    is ReaderBlock.QuoteBlock -> b.text.length
                    is ReaderBlock.AttributionBlock -> b.text.length
                    else -> 0
                }
            }
            Triple(title, blocks, totalChars)
        }.filter { (_, blocks, totalChars) -> totalChars > 0 || blocks.size > 1 }

        val inferredDepths = EpubParser.normalizeTocDepths(
            EpubParser.inferSemanticHeadingDepths(built.map { it.first })
        )
        return built.mapIndexed { idx, (title, blocks, totalChars) ->
            ParsedChapter(
                index = idx,
                title = title,
                blocks = blocks,
                totalChars = totalChars,
                depth = inferredDepths.getOrElse(idx) { 0 }
            )
        }.ifEmpty {
                listOf(
                    ParsedChapter(
                        index = 0,
                        title = fallbackTitle,
                        blocks = listOf(
                            ReaderBlock.ChapterTitle(fallbackTitle),
                            ReaderBlock.Paragraph("文档内容为空。")
                        ),
                        totalChars = 7
                    )
                )
            }
    }

    private fun buildBlocks(title: String, lines: List<String>): List<ReaderBlock> {
        val raw = mutableListOf<ReaderBlock>()
        raw.add(ReaderBlock.ChapterTitle(title))

        var fnCounter = 0
        for (line in lines) {
            val trimmed = line.replace('\u3000', ' ').trim()
            if (trimmed.isEmpty()) continue
            val (text, fns) = extractInlineNotes(trimmed) { fnCounter++ }
            if (text.isNotEmpty()) {
                if (ATTR_PREFIX_REGEX.containsMatchIn(text) && text.length <= 64) {
                    raw.add(ReaderBlock.AttributionBlock(text))
                } else {
                    raw.add(ReaderBlock.Paragraph(text, fns))
                }
            }
        }

        // 章首引言 heuristic：标题后 1~2 短段 + 落款自动升格为文楷 QuoteBlock
        val attrIdx = (1..minOf(raw.lastIndex, 4)).firstOrNull { raw[it] is ReaderBlock.AttributionBlock }
        if (attrIdx != null && attrIdx > 1) {
            val ok = (1 until attrIdx).all {
                val b = raw[it]
                b is ReaderBlock.Paragraph && b.text.length <= 200
            }
            if (ok) {
                for (i in 1 until attrIdx) {
                    val b = raw[i] as ReaderBlock.Paragraph
                    raw[i] = ReaderBlock.QuoteBlock(b.text, b.footnotes)
                }
            }
        }
        return raw
    }

    private fun extractInlineNotes(
        input: String,
        nextId: () -> Int
    ): Pair<String, List<InlineFootnote>> {
        val matches = INLINE_NOTE_REGEX.findAll(input).toList()
        if (matches.isEmpty()) return input to emptyList()
        val sb = StringBuilder()
        val fns = mutableListOf<InlineFootnote>()
        var cursor = 0
        for (m in matches) {
            sb.append(input.substring(cursor, m.range.first))
            val content = m.groupValues[1].ifBlank { m.groupValues[2] }.trim()
            fns.add(
                InlineFootnote(
                    id = "txtfn_${nextId()}",
                    charOffset = sb.length,
                    content = content
                )
            )
            sb.append(FOOTNOTE_PLACEHOLDER_CHAR)
            cursor = m.range.last + 1
        }
        sb.append(input.substring(cursor))
        return sb.toString() to fns
    }
}
