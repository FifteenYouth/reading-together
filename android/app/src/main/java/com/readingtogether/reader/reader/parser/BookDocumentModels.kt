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

sealed interface ReaderBlock {
    data class ChapterTitle(
        val title: String,
        val subtitle: String = ""
    ) : ReaderBlock

    data class Paragraph(
        val text: String,
        val footnotes: List<InlineFootnote> = emptyList()
    ) : ReaderBlock

    /**
     * 引言 / 题词 / 信件 / 诗句 / 摘录：
     * 独立于正文字体，始终使用霞鹜文楷（KaiTi）与微缩进排版，复刻微信读书视觉气质。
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

    data class ImageBlock(
        val zipEntryPath: String,
        val localFilePath: String? = null,
        val caption: String = ""
    ) : ReaderBlock

    data object Divider : ReaderBlock
}

data class TocNode(
    val title: String,
    val chapterIndex: Int,
    val depth: Int = 0,
    val isSectionOnly: Boolean = false
)

data class ParsedChapter(
    val index: Int,
    val title: String,
    val blocks: List<ReaderBlock>,
    val totalChars: Int,
    val depth: Int = 0
)

data class ReaderDocument(
    val bookId: String,
    val title: String,
    val author: String,
    val chapters: List<ParsedChapter>,
    val epubFilePath: String? = null,
    val tocNodes: List<TocNode> = emptyList()
) {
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
            is ReaderBlock.Paragraph -> sb.append(block.text)
            is ReaderBlock.QuoteBlock -> sb.append(block.text)
            is ReaderBlock.AttributionBlock -> sb.append(block.text)
            is ReaderBlock.ImageBlock -> sb.append(FOOTNOTE_PLACEHOLDER_CHAR)
            ReaderBlock.Divider -> Unit
        }
    }
    return sb.toString()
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
