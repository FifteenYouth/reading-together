package com.readingtogether.reader.reader.parser

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.util.Locale

/**
 * 纯 Kotlin RTF (Rich Text Format) 解析器：
 * - 校验 `{\rtf` 头部并解析代码页（`\ansicpg936` GBK/GB18030、`\ansicpg950` Big5、`\ansicpg1252` 等）
 * - 正确解码连续多字节十六进制转义 `\'xx\'yy` 与 Unicode `\uN`（遵循 `\ucN` 替换长度）
 * - 忽略 `fonttbl` / `colortbl` / `stylesheet` / `pict` / `\*` 元数据控制组，提取 `\info` 书名与作者
 * - 复用智能章节切分与引言/落款识别
 */
object RtfParser : BookFormatParser {

    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.RTF)

    private val IGNORED_DESTINATIONS = setOf(
        "fonttbl", "colortbl", "stylesheet", "pict", "object", "header", "footer",
        "headerl", "headerr", "headerf", "footerl", "footerr", "footerf",
        "listtable", "listoverridetable", "revtbl", "rsidtbl", "generator",
        "mmathpr", "themedata", "colorschememapping", "latentstyles", "datastore",
        "xmlnstbl", "bkmkstart", "bkmkend", "xe", "tc", "rxe", "fldinst"
    )

    private data class RtfParsed(
        val title: String?,
        val author: String?,
        val bodyText: String
    )

    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> = runCatching {
        val parsed = parseRtf(file.readBytes())
        require(parsed.bodyText.isNotBlank()) { "RTF 文档没有可阅读的正文" }
        val resolvedTitle = parsed.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val chapters = buildChaptersFromText(parsed.bodyText, resolvedTitle)
        val totalChars = chapters.sumOf { it.totalChars }
        val firstPara = chapters.asSequence()
            .flatMap { it.blocks.asSequence() }
            .filterIsInstance<ReaderBlock.Paragraph>()
            .map { it.text }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        ImportedBookMeta(
            title = resolvedTitle,
            author = parsed.author?.takeIf { it.isNotBlank() } ?: "未知作者",
            publisher = "RTF 文档",
            intro = firstPara.take(120).ifBlank { "RTF 富文本文档，共 ${chapters.size} 节。" },
            wordCountText = EpubParser.formatWordCount(totalChars),
            chapterCount = chapters.size.coerceAtLeast(1),
            format = BookFormat.RTF.code,
            coverBytes = null
        )
    }

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> = runCatching {
        val parsed = parseRtf(file.readBytes())
        require(parsed.bodyText.isNotBlank()) { "RTF 文档没有可阅读的正文" }
        val resolvedTitle = title.ifBlank { parsed.title ?: file.nameWithoutExtension }
        val chapters = buildChaptersFromText(parsed.bodyText, resolvedTitle)
        ReaderDocument(
            bookId = bookId,
            title = resolvedTitle,
            author = parsed.author?.takeIf { it.isNotBlank() } ?: "未知作者",
            chapters = chapters,
            epubFilePath = null,
            tocNodes = chapters.map { TocNode(it.title, it.index, it.depth) },
            format = BookFormat.RTF.code,
            renderMode = DocumentRenderMode.FLOW,
            sourceFilePath = file.absolutePath
        )
    }

    private fun parseRtf(bytes: ByteArray): RtfParsed {
        val headerSample = String(bytes, 0, minOf(bytes.size, 64), Charsets.ISO_8859_1).trimStart()
        require(headerSample.startsWith("{\\rtf", ignoreCase = true)) { "缺少 {\\rtf 标识，不是有效的 RTF 文件" }

        val src = String(bytes, Charsets.ISO_8859_1)
        var charset = Charset.forName("GB18030")
        var defaultUc = 1

        data class GroupState(val uc: Int, val skip: Boolean, val dest: String)
        val stack = ArrayDeque<GroupState>()
        var curUc = defaultUc
        var curSkip = false
        var curDest = "body"

        val bodyOut = StringBuilder(bytes.size / 2)
        val titleOut = StringBuilder()
        val authorOut = StringBuilder()
        val hexBuf = ByteArrayOutputStream()

        fun activeTarget(): StringBuilder? = when {
            curSkip -> null
            curDest == "title" -> titleOut
            curDest == "author" -> authorOut
            curDest == "body" -> bodyOut
            else -> null
        }

        fun flushHex() {
            if (hexBuf.size() == 0) return
            val target = activeTarget()
            if (target != null) {
                target.append(String(hexBuf.toByteArray(), charset))
            }
            hexBuf.reset()
        }

        var i = 0
        val n = src.length
        while (i < n) {
            val ch = src[i]
            when (ch) {
                '{' -> {
                    flushHex()
                    stack.addLast(GroupState(curUc, curSkip, curDest))
                    i++
                }
                '}' -> {
                    flushHex()
                    if (stack.isNotEmpty()) {
                        val prev = stack.removeLast()
                        curUc = prev.uc
                        curSkip = prev.skip
                        curDest = prev.dest
                    }
                    i++
                }
                '\r', '\n' -> i++
                '\\' -> {
                    i++
                    if (i >= n) break
                    val next = src[i]
                    when (next) {
                        '\\', '{', '}' -> {
                            flushHex()
                            activeTarget()?.append(next)
                            i++
                        }
                        '~' -> {
                            flushHex()
                            activeTarget()?.append(' ')
                            i++
                        }
                        '_', '-' -> {
                            flushHex()
                            activeTarget()?.append('-')
                            i++
                        }
                        '*' -> {
                            flushHex()
                            curSkip = true
                            i++
                        }
                        '\'' -> {
                            if (i + 2 < n) {
                                val hex = src.substring(i + 1, i + 3).toIntOrNull(16)
                                if (hex != null) hexBuf.write(hex)
                                i += 3
                            } else {
                                i++
                            }
                        }
                        '\r', '\n' -> {
                            flushHex()
                            activeTarget()?.append('\n')
                            i++
                        }
                        else -> {
                            flushHex()
                            if (next.isLetter()) {
                                val start = i
                                while (i < n && src[i].isLetter()) i++
                                val word = src.substring(start, i).lowercase(Locale.ROOT)
                                var neg = false
                                if (i < n && src[i] == '-') {
                                    neg = true
                                    i++
                                }
                                val numStart = i
                                while (i < n && src[i].isDigit()) i++
                                val param = if (i > numStart) {
                                    val rawNum = src.substring(numStart, i).toIntOrNull()
                                    if (rawNum != null) if (neg) -rawNum else rawNum else null
                                } else null
                                if (i < n && src[i] == ' ') i++

                                when (word) {
                                    "ansicpg" -> if (param != null) charset = codePageToCharset(param)
                                    "uc" -> if (param != null && param >= 0) curUc = param
                                    "info" -> curDest = "info"
                                    "title" -> if (curDest == "info") { curDest = "title"; curSkip = false }
                                    "author" -> if (curDest == "info") { curDest = "author"; curSkip = false }
                                    "par", "line", "page" -> activeTarget()?.append('\n')
                                    "tab" -> activeTarget()?.append("    ")
                                    "emdash" -> activeTarget()?.append('—')
                                    "endash" -> activeTarget()?.append('–')
                                    "lquote" -> activeTarget()?.append('‘')
                                    "rquote" -> activeTarget()?.append('’')
                                    "ldblquote" -> activeTarget()?.append('“')
                                    "rdblquote" -> activeTarget()?.append('”')
                                    "u" -> {
                                        if (param != null) {
                                            val codePoint = if (param < 0) param + 65536 else param
                                            activeTarget()?.append(codePoint.toChar())
                                            // 跳过后续 curUc 个回退字符
                                            var toSkip = curUc
                                            while (toSkip > 0 && i < n) {
                                                if (src[i] == '\\' && i + 3 < n && src[i + 1] == '\'') {
                                                    i += 4
                                                } else if (src[i] == '{' || src[i] == '}') {
                                                    break
                                                } else {
                                                    i++
                                                }
                                                toSkip--
                                            }
                                        }
                                    }
                                    else -> {
                                        if (word in IGNORED_DESTINATIONS) curSkip = true
                                    }
                                }
                            } else {
                                i++
                            }
                        }
                    }
                }
                else -> {
                    flushHex()
                    activeTarget()?.append(ch)
                    i++
                }
            }
        }
        flushHex()
        return RtfParsed(
            title = titleOut.toString().trim().takeIf { it.isNotEmpty() },
            author = authorOut.toString().trim().takeIf { it.isNotEmpty() },
            bodyText = bodyOut.toString().trim()
        )
    }

    private fun codePageToCharset(cp: Int): Charset = runCatching {
        when (cp) {
            936 -> Charset.forName("GB18030")
            950 -> Charset.forName("Big5")
            932 -> Charset.forName("Shift_JIS")
            949 -> Charset.forName("EUC-KR")
            65001 -> Charsets.UTF_8
            else -> Charset.forName("windows-$cp")
        }
    }.getOrElse { Charsets.UTF_8 }

    private fun buildChaptersFromText(rawText: String, fallbackTitle: String): List<ParsedChapter> {
        val tmp = File.createTempFile("rtf_body_", ".txt")
        return try {
            tmp.writeText(rawText, Charsets.UTF_8)
            TxtParser.parseDocument("rtf", fallbackTitle, tmp).getOrThrow().chapters
        } finally {
            tmp.delete()
        }
    }
}
