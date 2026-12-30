package com.readingtogether.reader.reader.parser

/**
 * 行内注释标记：对应正文中一个 `\uFFFC` 占位字符。
 * 排版引擎会在 `charOffset` 处绘制微信读书风格圆形「注」徽标，
 * 并记录精确点击热区用于弹出锚定毛玻璃气泡。
 */
data class InlineFootnote(
    val id: String,
    val charOffset: Int,
    val content: String
)

const val FOOTNOTE_PLACEHOLDER_CHAR: Char = '\uFFFC'

enum class DocumentRenderMode {
    FLOW,
    FIXED_PDF,
    COMIC
}

data class ComicPageRef(
    val pageIndex: Int,
    val zipEntryPath: String,
    val chapterTitle: String = "",
    val widthHint: Int = 0,
    val heightHint: Int = 0
)

sealed interface ReaderBlock {
    data class ChapterTitle(
        val title: String,
        val subtitle: String = ""
    ) : ReaderBlock

    /**
     * 节内小标题（H2–H6）：用于 Markdown / DOCX / HTML / 技术类 EPUB 层次区分。
     */
    data class SubHeading(
        val text: String,
        val level: Int = 2
    ) : ReaderBlock

    data class Paragraph(
        val text: String,
        val footnotes: List<InlineFootnote> = emptyList()
    ) : ReaderBlock

    /**
     * 引言 / 题词 / 信件 / 诗句 / 摘录：
     * 使用引言字体偏好和微缩进排版。
     */
    data class QuoteBlock(
        val text: String,
        val footnotes: List<InlineFootnote> = emptyList()
    ) : ReaderBlock

    /**
     * 引言/信件落款（如 `——托马斯·卡莱尔，《德国文学现状》`）：
     * 使用文楷并右对齐。
     */
    data class AttributionBlock(
        val text: String
    ) : ReaderBlock

    /**
     * 列表项（有序 / 无序 / 任务列表）：悬挂缩进排版。
     */
    data class ListItem(
        val marker: String,
        val text: String,
        val indentLevel: Int = 0,
        val footnotes: List<InlineFootnote> = emptyList()
    ) : ReaderBlock

    /**
     * 代码块（Markdown / HTML / 技术类文档）：等宽字体与淡雅底纹卡。
     */
    data class CodeBlock(
        val code: String,
        val language: String = ""
    ) : ReaderBlock

    data class ImageBlock(
        val zipEntryPath: String,
        val localFilePath: String? = null,
        val caption: String = "",
        val bleedRatio: Float? = null
    ) : ReaderBlock

    data object Divider : ReaderBlock
}

data class TocNode(
    val title: String,
    val chapterIndex: Int,
    val depth: Int = 0,
    val isSectionOnly: Boolean = false,
    val charOffset: Int = 0
)

/** A fixed-layout illustration. Its bitmap stays in the EPUB until the page is near. */
data class EpubPlate(
    val path: String,
    val fit: Boolean = false,
    val alignY: Float = .5f,
    val columns: List<String> = emptyList()
)

data class ParsedChapter(
    val index: Int,
    val title: String,
    val blocks: List<ReaderBlock>,
    val totalChars: Int,
    val depth: Int = 0,
    val plates: List<EpubPlate> = emptyList(),
    val links: List<BookLink> = emptyList()
)

data class ReaderDocument(
    val bookId: String,
    val title: String,
    val author: String,
    val chapters: List<ParsedChapter>,
    val epubFilePath: String? = null,
    val tocNodes: List<TocNode> = emptyList(),
    val format: String = "EPUB",
    val renderMode: DocumentRenderMode = DocumentRenderMode.FLOW,
    val sourceFilePath: String? = epubFilePath,
    val totalPageCount: Int = 0,
    val comicPages: List<ComicPageRef> = emptyList(),
    val originalContents: List<TocNode> = emptyList()
) {
    val effectiveSourcePath: String?
        get() = sourceFilePath ?: epubFilePath

    fun resolvedTocNodes(): List<TocNode> =
        if (tocNodes.isNotEmpty()) tocNodes
        else chapters.map { ch ->
            TocNode(title = ch.title, chapterIndex = ch.index, depth = ch.depth)
        }
}

data class ImportedBookMeta(
    val title: String,
    val author: String,
    val publisher: String,
    val intro: String,
    val wordCountText: String,
    val chapterCount: Int,
    val format: String,
    val coverBytes: ByteArray?,
    val translator: String = ""
)

/**
 * 与 PageLayoutEngine 完全一致的章节字符偏移序列，用于：
 * 1. 长按选字与划线精准提取原文
 * 2. 全书关键词搜索返回精确 charOffset 直达目标页
 */
fun ParsedChapter.canonicalPlainText(): String {
    val sb = StringBuilder(totalChars.coerceAtLeast(16))
    for (block in blocks) {
        when (block) {
            is ReaderBlock.ChapterTitle -> sb.append(block.title)
            is ReaderBlock.SubHeading -> sb.append(block.text)
            is ReaderBlock.Paragraph -> sb.append(block.text)
            is ReaderBlock.QuoteBlock -> sb.append(block.text)
            is ReaderBlock.AttributionBlock -> sb.append(block.text)
            is ReaderBlock.ListItem -> sb.append(block.marker).append(' ').append(block.text)
            is ReaderBlock.CodeBlock -> sb.append(block.code)
            is ReaderBlock.ImageBlock -> sb.append(FOOTNOTE_PLACEHOLDER_CHAR)
            ReaderBlock.Divider -> Unit
        }
    }
    return sb.toString()
}

fun blocksCharCount(blocks: List<ReaderBlock>): Int = blocks.sumOf(::blockCharCount)

internal fun blockCharCount(block: ReaderBlock): Int =
    when (block) {
        is ReaderBlock.ChapterTitle -> block.title.length
        is ReaderBlock.SubHeading -> block.text.length
        is ReaderBlock.Paragraph -> block.text.length
        is ReaderBlock.QuoteBlock -> block.text.length
        is ReaderBlock.AttributionBlock -> block.text.length
        is ReaderBlock.ListItem -> block.marker.length + 1 + block.text.length
        is ReaderBlock.CodeBlock -> block.code.length
        is ReaderBlock.ImageBlock -> 1
        ReaderBlock.Divider -> 0
    }

fun ParsedChapter.extractTextRange(startOffset: Int, endOffset: Int): String {
    val full = canonicalPlainText()
    if (full.isEmpty()) return ""
    val s = startOffset.coerceIn(0, full.length)
    val e = endOffset.coerceIn(s, full.length)
    return full.substring(s, e)
        .replace(FOOTNOTE_PLACEHOLDER_CHAR.toString(), "")
        .trim()
}
