package com.readingtogether.reader.reader.parser

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

/**
 * 全格式电子书规格定义：
 * 统一管理扩展名、标准 MIME 类型、渲染管线模式与流式/内存大小安全上限。
 */
enum class BookFormat(
    val code: String,
    val extension: String,
    val aliases: Set<String>,
    val primaryMime: String,
    val acceptedMimes: Set<String>,
    val renderMode: DocumentRenderMode,
    val maxBytes: Long
) {
    EPUB(
        code = "EPUB",
        extension = "epub",
        aliases = setOf("epub"),
        primaryMime = "application/epub+zip",
        acceptedMimes = setOf("application/epub+zip", "application/epub"),
        renderMode = DocumentRenderMode.FLOW,
        maxBytes = 512L * 1024 * 1024
    ),
    TXT(
        code = "TXT",
        extension = "txt",
        aliases = setOf("txt"),
        primaryMime = "text/plain",
        acceptedMimes = setOf("text/plain"),
        renderMode = DocumentRenderMode.FLOW,
        maxBytes = 24L * 1024 * 1024
    ),
    MD(
        code = "MD",
        extension = "md",
        aliases = setOf("md", "markdown", "mkd", "mdown"),
        primaryMime = "text/markdown",
        acceptedMimes = setOf("text/markdown", "text/x-markdown"),
        renderMode = DocumentRenderMode.FLOW,
        maxBytes = 24L * 1024 * 1024
    ),
    PDF(
        code = "PDF",
        extension = "pdf",
        aliases = setOf("pdf"),
        primaryMime = "application/pdf",
        acceptedMimes = setOf("application/pdf"),
        renderMode = DocumentRenderMode.FIXED_PDF,
        maxBytes = 512L * 1024 * 1024
    ),
    MOBI(
        code = "MOBI",
        extension = "mobi",
        aliases = setOf("mobi", "prc"),
        primaryMime = "application/x-mobipocket-ebook",
        acceptedMimes = setOf("application/x-mobipocket-ebook", "application/x-mobi8-ebook"),
        renderMode = DocumentRenderMode.FLOW,
        maxBytes = 256L * 1024 * 1024
    ),
    AZW3(
        code = "AZW3",
        extension = "azw3",
        aliases = setOf("azw3", "azw", "kf8"),
        primaryMime = "application/vnd.amazon.ebook",
        acceptedMimes = setOf("application/vnd.amazon.ebook", "application/x-mobi8-ebook", "application/x-kindle-application"),
        renderMode = DocumentRenderMode.FLOW,
        maxBytes = 256L * 1024 * 1024
    ),
    DOCX(
        code = "DOCX",
        extension = "docx",
        aliases = setOf("docx"),
        primaryMime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        acceptedMimes = setOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
        renderMode = DocumentRenderMode.FLOW,
        maxBytes = 256L * 1024 * 1024
    ),
    FB2(
        code = "FB2",
        extension = "fb2",
        aliases = setOf("fb2"),
        primaryMime = "application/x-fictionbook+xml",
        acceptedMimes = setOf("application/x-fictionbook+xml", "application/x-fictionbook", "text/fb2+xml"),
        renderMode = DocumentRenderMode.FLOW,
        maxBytes = 64L * 1024 * 1024
    ),
    HTML(
        code = "HTML",
        extension = "html",
        aliases = setOf("html", "htm", "xhtml"),
        primaryMime = "text/html",
        acceptedMimes = setOf("text/html", "application/xhtml+xml"),
        renderMode = DocumentRenderMode.FLOW,
        maxBytes = 32L * 1024 * 1024
    ),
    RTF(
        code = "RTF",
        extension = "rtf",
        aliases = setOf("rtf"),
        primaryMime = "application/rtf",
        acceptedMimes = setOf("application/rtf", "text/rtf"),
        renderMode = DocumentRenderMode.FLOW,
        maxBytes = 32L * 1024 * 1024
    ),
    CBZ(
        code = "CBZ",
        extension = "cbz",
        aliases = setOf("cbz"),
        primaryMime = "application/vnd.comicbook+zip",
        acceptedMimes = setOf("application/vnd.comicbook+zip", "application/x-cbz"),
        renderMode = DocumentRenderMode.COMIC,
        maxBytes = 512L * 1024 * 1024
    );

    companion object {
        val ALL_EXTENSIONS: List<String> = entries.map { it.extension }

        fun fromCode(formatCode: String?): BookFormat? {
            val clean = formatCode?.trim()?.lowercase(Locale.ROOT) ?: return null
            return entries.firstOrNull {
                it.code.lowercase(Locale.ROOT) == clean || clean in it.aliases
            }
        }

        fun fromFileName(fileName: String?): BookFormat? {
            val lower = fileName?.trim()?.lowercase(Locale.ROOT) ?: return null
            if (lower.endsWith(".fb2.zip")) return FB2
            val dot = lower.lastIndexOf('.')
            if (dot < 0 || dot == lower.lastIndex) return null
            val ext = lower.substring(dot + 1)
            return entries.firstOrNull { ext in it.aliases }
        }

        fun fromMime(mimeType: String?): BookFormat? {
            val clean = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) ?: return null
            if (clean.isEmpty()) return null
            return entries.firstOrNull { clean in it.acceptedMimes }
        }
    }
}

/**
 * 插件化电子书解析器契约：每种格式独立实现元数据校验与正文构建。
 */
interface BookFormatParser {
    val supportedFormats: Set<BookFormat>
    fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta>
    fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument>
}

/**
 * 统一格式注册表与检测器：
 * - 不使用通配符 MIME 冒充支持所有文件，明确列出已知电子书/文档 MIME 类型，并在导入阶段通过扩展名/MIME/内容多重校验。
 */
object BookFormatRegistry {

    const val SUPPORTED_FORMATS_LABEL = "EPUB / TXT / PDF / MD / MOBI / AZW3 / DOCX / FB2 / HTML / RTF / CBZ"

    val PICKER_MIME_TYPES: Array<String> = arrayOf(
        "application/epub+zip",
        "text/plain",
        "text/markdown",
        "text/x-markdown",
        "application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/x-mobipocket-ebook",
        "application/vnd.amazon.ebook",
        "application/x-fictionbook+xml",
        "text/html",
        "application/xhtml+xml",
        "application/rtf",
        "text/rtf",
        "application/vnd.comicbook+zip",
        "application/x-cbz",
        "application/octet-stream"
    )

    private val parsers: Map<BookFormat, BookFormatParser> by lazy {
        val all: List<BookFormatParser> = listOf(
            EpubFormatParserAdapter,
            TxtFormatParserAdapter,
            MarkdownParser,
            HtmlParser,
            DocxParser,
            Fb2Parser,
            MobiAzw3Parser,
            RtfParser,
            PdfDocumentParser,
            ComicArchiveParser
        )
        buildMap {
            for (parser in all) {
                for (fmt in parser.supportedFormats) {
                    put(fmt, parser)
                }
            }
        }
    }

    fun parserFor(format: BookFormat): BookFormatParser =
        parsers[format] ?: throw IllegalArgumentException("暂不支持 ${format.code} 格式")

    fun detectFormat(displayName: String, mimeType: String?): BookFormat {
        BookFormat.fromFileName(displayName)?.let { return it }
        BookFormat.fromMime(mimeType)?.let { return it }
        throw IllegalArgumentException("暂不支持该文件格式，目前支持 $SUPPORTED_FORMATS_LABEL")
    }

    fun resolveBookFormat(formatCode: String?, filePath: String?): BookFormat {
        BookFormat.fromCode(formatCode)?.let { return it }
        BookFormat.fromFileName(filePath)?.let { return it }
        return BookFormat.EPUB
    }

    fun inspectMeta(format: BookFormat, file: File, fallbackTitle: String): Result<ImportedBookMeta> =
        parserFor(format).inspectMeta(file, fallbackTitle)

    fun parseDocument(format: BookFormat, bookId: String, title: String, file: File): Result<ReaderDocument> =
        parserFor(format).parseDocument(bookId, title, file)
}

private object EpubFormatParserAdapter : BookFormatParser {
    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.EPUB)
    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> =
        EpubParser.inspectMeta(file, fallbackTitle)

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> =
        EpubParser.parseDocument(bookId, file).map { doc ->
            doc.copy(
                format = BookFormat.EPUB.code,
                renderMode = DocumentRenderMode.FLOW,
                sourceFilePath = file.absolutePath
            )
        }
}

private object TxtFormatParserAdapter : BookFormatParser {
    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.TXT)
    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> =
        TxtParser.inspectMeta(file, fallbackTitle)

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> =
        TxtParser.parseDocument(bookId, title, file).map { doc ->
            doc.copy(
                format = BookFormat.TXT.code,
                renderMode = DocumentRenderMode.FLOW,
                sourceFilePath = file.absolutePath
            )
        }
}

/**
 * 文本编码自动检测与安全校验工具（共享给 TXT / MD / HTML / FB2 等纯文本类解析器）。
 */
object TextEncodingDetector {

    fun decodeSmart(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            runCatching { String(bytes, Charset.forName("GB18030")) }
                .getOrElse { String(bytes, Charsets.UTF_8) }
        }
    }

    fun requireReadableText(text: String, formatLabel: String) {
        val sample = text.take(8192)
        require(text.isNotBlank()) { "$formatLabel 没有可阅读的文字" }
        require(
            !sample.startsWith("%PDF-") &&
                !sample.startsWith("PK\u0003\u0004") &&
                sample.none { it == '\u0000' } &&
                sample.count { it.isISOControl() && !it.isWhitespace() } <= sample.length / 100
        ) {
            "所选 $formatLabel 不是可阅读的文本文件"
        }
    }
}
