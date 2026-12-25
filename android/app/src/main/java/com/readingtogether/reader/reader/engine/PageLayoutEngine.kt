package com.readingtogether.reader.reader.engine

import android.content.Context
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.util.LruCache
import com.readingtogether.reader.reader.parser.FOOTNOTE_PLACEHOLDER_CHAR
import com.readingtogether.reader.reader.parser.InlineFootnote
import com.readingtogether.reader.reader.parser.ParsedChapter
import com.readingtogether.reader.reader.parser.ReaderBlock
import com.readingtogether.reader.reader.parser.canonicalPlainText
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class LineKind {
    CHAPTER_TITLE,
    SUB_HEADING,
    BODY,
    QUOTE,
    ATTRIBUTION,
    LIST_ITEM,
    CODE
}

data class LaidOutCodeBox(
    val rect: RectF,
    val language: String = ""
)

data class InlineBadgeRun(
    val id: String,
    val content: String,
    val centerX: Float,
    val centerY: Float,
    val radius: Float,
    val hitRect: RectF
)

data class LaidOutLine(
    val kind: LineKind,
    val text: String,
    val charXs: FloatArray,
    val charAdvances: FloatArray,
    val baselineY: Float,
    val topY: Float,
    val bottomY: Float,
    val fontSizePx: Float,
    val badges: List<InlineBadgeRun> = emptyList(),
    val showTitleAccentBar: Boolean = false,
    val accentBarRect: RectF? = null,
    val charStartOffset: Int = 0,
    val charEndOffset: Int = 0
)

data class LaidOutImage(
    val zipEntryPath: String,
    val localFilePath: String?,
    val destRect: RectF,
    val caption: String
)

data class LaidOutDivider(
    val y: Float,
    val startX: Float,
    val endX: Float
)

data class LaidOutPage(
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageIndexInChapter: Int,
    val totalPagesInChapter: Int,
    val startCharOffset: Int,
    val endCharOffset: Int,
    val lines: List<LaidOutLine>,
    val images: List<LaidOutImage>,
    val dividers: List<LaidOutDivider>,
    val footnotes: List<InlineBadgeRun>,
    val usedHeightPx: Float,
    val codeBoxes: List<LaidOutCodeBox> = emptyList()
)

data class HitCharResult(
    val charOffset: Int,
    val lineIndex: Int,
    val charIndex: Int,
    val rect: RectF
)

data class SelectionLineRect(
    val rect: RectF,
    val baselineY: Float,
    val lineTop: Float,
    val lineBottom: Float,
    val fontSizePx: Float,
    val isRangeEnd: Boolean
)

private data class PageCacheKey(
    val bookId: String,
    val chapterIndex: Int,
    val widthPx: Int,
    val heightPx: Int,
    val fontSizeTenths: Int,
    val lineHeightHundredths: Int,
    val paraSpacingTenths: Int,
    val fontKey: String,
    val quoteFontKey: String,
    val customFontHash: Int
)

private data class GlyphMetric(
    val advance: Float,
    val visualLeft: Float,
    val visualWidth: Float
)

/**
 * 自研原生 Canvas 文学排版与分页引擎：
 * - 中文标点光学对齐与连续标点挤压
 * - 统一 `Locale.SIMPLIFIED_CHINESE` 与独立逐字测量
 * - 精确逐字槽位记录（支持长按选字、水滴游标拖选、多色划线、波浪线与想法微气泡）
 * - 中文避头尾禁则 / 中西文微距 / 两端对齐 / 正楷与朱雀仿宋独立引言 / LRU 分页缓存
 */
object PageLayoutEngine {

    private const val NO_START_CHARS = "，。、；：？！》」』】）〕〉…—·.,;:?!)]}%\uFFFC’”"
    private const val NO_END_CHARS = "《「『【（〔〈([{\"'“‘"
    private const val OPEN_PUNCT = "“‘《「『（【〔〈"
    private const val CLOSE_PUNCT = "，。、；：？！’”》」』）】〕〉"
    private const val SENTENCE_BOUNDARY = "，。！？；：\n「」『』“”（）《》、"

    // The cache contains glyph-coordinate arrays and copied line strings, not just a page
    // count. Bound both retained bytes and number of chapters, and don't retain a huge chapter
    // after the reader moves on. The displayed chapter is separately owned by ReaderScreen.
    private const val MAX_CACHE_BYTES = 8 * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 4 * 1024 * 1024
    private const val MAX_CACHE_CHAPTERS = 8
    private data class CachedLayout(val pages: List<LaidOutPage>, val bytes: Int)
    private val cacheLock = Any()
    private var cacheGeneration = 0L
    private val pageCache = object : LruCache<PageCacheKey, CachedLayout>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: PageCacheKey, value: CachedLayout): Int = value.bytes
    }

    internal fun retainedLayoutBytes(pages: List<LaidOutPage>): Long {
        var bytes = 64L + pages.size * 8L
        fun textSize(s: String?): Long = if (s == null) 0L else 48L + s.length * 2L
        fun badgeSize(b: InlineBadgeRun): Long = 104L + textSize(b.id) + textSize(b.content)
        for (p in pages) {
            bytes += 192L + textSize(p.chapterTitle) + p.dividers.size * 48L
            for (line in p.lines) {
                bytes += 224L + textSize(line.text) + 4L * line.charXs.size + 4L * line.charAdvances.size
                // Shared badge references may be counted twice deliberately; overestimate memory.
                for (badge in line.badges) bytes += badgeSize(badge)
            }
            for (image in p.images) bytes += 152L + textSize(image.zipEntryPath) + textSize(image.localFilePath) + textSize(image.caption)
            for (badge in p.footnotes) bytes += badgeSize(badge)
        }
        return bytes
    }

    fun clearCache() {
        synchronized(cacheLock) {
            cacheGeneration++
            pageCache.evictAll()
        }
    }

    fun getCachedPages(
        bookId: String,
        chapterIndex: Int,
        contentWidthPx: Float,
        contentHeightPx: Float,
        config: ReaderTypographyConfig
    ): List<LaidOutPage>? {
        val key = PageCacheKey(
            bookId = bookId,
            chapterIndex = chapterIndex,
            widthPx = contentWidthPx.coerceAtLeast(140f).roundToInt(),
            heightPx = contentHeightPx.coerceAtLeast(200f).roundToInt(),
            fontSizeTenths = (config.fontSizeSp * 10).roundToInt(),
            lineHeightHundredths = (config.lineHeightMultiplier * 100).roundToInt(),
            paraSpacingTenths = (config.paragraphSpacingDp * 10).roundToInt(),
            fontKey = config.font.key,
            quoteFontKey = config.quoteFont.key,
            customFontHash = config.customFontPath?.hashCode() ?: 0
        )
        return pageCache.get(key)?.pages
    }

    fun paginateChapter(
        bookId: String,
        chapter: ParsedChapter,
        contentWidthPx: Float,
        contentHeightPx: Float,
        density: Float,
        scaledDensity: Float,
        config: ReaderTypographyConfig,
        context: Context,
        horizontalPaddingPx: Float,
        checkCancelled: () -> Unit = {}
    ): List<LaidOutPage> {
        checkCancelled()
        val safeW = contentWidthPx.coerceAtLeast(140f)
        val safeH = contentHeightPx.coerceAtLeast(200f)
        val key = PageCacheKey(
            bookId = bookId,
            chapterIndex = chapter.index,
            widthPx = safeW.roundToInt(),
            heightPx = safeH.roundToInt(),
            fontSizeTenths = (config.fontSizeSp * 10).roundToInt(),
            lineHeightHundredths = (config.lineHeightMultiplier * 100).roundToInt(),
            paraSpacingTenths = (config.paragraphSpacingDp * 10).roundToInt(),
            fontKey = config.font.key,
            quoteFontKey = config.quoteFont.key,
            customFontHash = config.customFontPath?.hashCode() ?: 0
        )
        val generationAtStart = synchronized(cacheLock) {
            pageCache.get(key)?.let { return it.pages }
            cacheGeneration
        }

        val pages = doPaginate(
            chapter = chapter,
            contentWidthPx = safeW,
            contentHeightPx = safeH,
            density = density,
            scaledDensity = scaledDensity,
            config = config,
            context = context,
            leftEdgePx = horizontalPaddingPx,
            checkCancelled = checkCancelled
        )
        checkCancelled()
        val estimatedBytes = retainedLayoutBytes(pages)
        checkCancelled()
        synchronized(cacheLock) {
            // A canceled old pagination may finish after the reader has been closed.
            if (generationAtStart == cacheGeneration && estimatedBytes <= MAX_ENTRY_BYTES) {
                pageCache.put(key, CachedLayout(pages, estimatedBytes.toInt()))
                var entries = pageCache.snapshot()
                while (entries.size > MAX_CACHE_CHAPTERS) {
                    pageCache.remove(entries.keys.first())
                    entries = pageCache.snapshot()
                }
            }
        }
        return pages
    }

    /**
     * 命中测试：把页面局部坐标 (x, y) 精确映射到最近的可选字符偏移
     */
    fun hitTestChar(page: LaidOutPage, x: Float, y: Float): HitCharResult? {
        if (page.lines.isEmpty()) return null
        var bestLineIdx = -1
        var bestLineDist = Float.MAX_VALUE
        for (i in page.lines.indices) {
            val line = page.lines[i]
            val dist = when {
                y < line.topY -> line.topY - y
                y > line.bottomY -> y - line.bottomY
                else -> 0f
            }
            if (dist < bestLineDist) {
                bestLineDist = dist
                bestLineIdx = i
            }
        }
        if (bestLineIdx < 0) return null
        val line = page.lines[bestLineIdx]
        val lineH = (line.bottomY - line.topY).coerceAtLeast(line.fontSizePx)
        if (bestLineDist > lineH * 1.4f) return null
        if (line.text.isEmpty()) return null

        var bestCharIdx = -1
        var bestCharDist = Float.MAX_VALUE
        for (i in line.text.indices) {
            if (line.text[i] == FOOTNOTE_PLACEHOLDER_CHAR) continue
            val cx = line.charXs[i] + line.charAdvances[i] * 0.5f
            val d = abs(x - cx)
            if (d < bestCharDist) {
                bestCharDist = d
                bestCharIdx = i
            }
        }
        if (bestCharIdx < 0) return null
        val left = line.charXs[bestCharIdx]
        val right = left + line.charAdvances[bestCharIdx]
        val top = line.baselineY - line.fontSizePx * 0.92f
        val bottom = line.baselineY + line.fontSizePx * 0.24f
        return HitCharResult(
            charOffset = line.charStartOffset + bestCharIdx,
            lineIndex = bestLineIdx,
            charIndex = bestCharIdx,
            rect = RectF(left, top, right, bottom)
        )
    }

    /**
     * 长按智能扩选：自动选中当前字符所在的中文分句，避免只选中单字带来的繁琐调整
     */
    fun expandInitialSelection(chapter: ParsedChapter, hitOffset: Int): Pair<Int, Int> {
        val text = chapter.canonicalPlainText()
        if (text.isEmpty()) return 0 to 0
        val idx = hitOffset.coerceIn(0, text.lastIndex)

        var start = idx
        while (start > 0 && text[start - 1] !in SENTENCE_BOUNDARY && text[start - 1] != FOOTNOTE_PLACEHOLDER_CHAR && (idx - start) < 12) {
            start--
        }
        var end = idx + 1
        while (end < text.length && text[end] !in SENTENCE_BOUNDARY && text[end] != FOOTNOTE_PLACEHOLDER_CHAR && (end - start) < 22) {
            end++
        }
        if (end - start < 2) {
            start = idx
            end = (idx + 4).coerceAtMost(text.length)
        }
        return start to end
    }

    /**
     * 计算字符区间 [startOffset, endOffset) 在指定页面上的所有行矩形（用于底纹、直线、波浪线与选区叠加）
     */
    fun computeRangeRects(
        page: LaidOutPage,
        startOffset: Int,
        endOffset: Int
    ): List<SelectionLineRect> {
        if (endOffset <= startOffset) return emptyList()
        val results = mutableListOf<SelectionLineRect>()
        for (line in page.lines) {
            if (line.charEndOffset <= startOffset || line.charStartOffset >= endOffset) continue
            val localStart = (startOffset - line.charStartOffset).coerceIn(0, line.text.length)
            val localEnd = (endOffset - line.charStartOffset).coerceIn(localStart, line.text.length)
            if (localEnd <= localStart) continue

            val firstIdx = localStart.coerceIn(0, line.charXs.lastIndex)
            val lastIdx = (localEnd - 1).coerceIn(firstIdx, line.charXs.lastIndex)
            val left = line.charXs[firstIdx]
            val right = line.charXs[lastIdx] + line.charAdvances[lastIdx]
            val top = line.baselineY - line.fontSizePx * 0.90f
            val bottom = line.baselineY + line.fontSizePx * 0.24f
            results.add(
                SelectionLineRect(
                    rect = RectF(left, top, right, bottom),
                    baselineY = line.baselineY,
                    lineTop = line.topY,
                    lineBottom = line.bottomY,
                    fontSizePx = line.fontSizePx,
                    isRangeEnd = line.charEndOffset >= endOffset
                )
            )
        }
        return results
    }

    /**
     * 计算选区左右水滴游标的精确锚点 (x, bottomY)
     */
    fun computeHandleAnchor(
        page: LaidOutPage,
        charOffset: Int,
        isEnd: Boolean
    ): Pair<Float, Float>? {
        val target = if (isEnd) (charOffset - 1).coerceAtLeast(0) else charOffset
        for (line in page.lines) {
            if (target in line.charStartOffset until line.charEndOffset) {
                val localIdx = (target - line.charStartOffset).coerceIn(0, line.charXs.lastIndex)
                val x = if (isEnd) {
                    line.charXs[localIdx] + line.charAdvances[localIdx]
                } else {
                    line.charXs[localIdx]
                }
                val bottom = line.baselineY + line.fontSizePx * 0.24f
                return x to bottom
            }
        }
        return null
    }

    private fun doPaginate(
        chapter: ParsedChapter,
        contentWidthPx: Float,
        contentHeightPx: Float,
        density: Float,
        scaledDensity: Float,
        config: ReaderTypographyConfig,
        context: Context,
        leftEdgePx: Float,
        checkCancelled: () -> Unit
    ): List<LaidOutPage> {
        val bodySizePx = config.fontSizeSp * scaledDensity
        val titleSizePx = bodySizePx * 1.32f
        val subHeadingSizePx = bodySizePx * 1.12f
        val quoteSizePx = bodySizePx * 0.96f
        val attrSizePx = bodySizePx * 0.93f
        val codeSizePx = (bodySizePx * 0.84f).coerceAtLeast(11f * scaledDensity)

        val bodyTypeface = ReaderTypefaceProvider.bodyTypeface(context, config)
        val quoteTypeface by lazy(LazyThreadSafetyMode.NONE) { ReaderTypefaceProvider.quoteTypeface(context, config) }
        val serifBold = Typeface.create(ReaderTypefaceProvider.serifTypeface(), Typeface.BOLD)
        val monoTypeface by lazy(LazyThreadSafetyMode.NONE) { ReaderTypefaceProvider.monoTypeface() }

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = bodySizePx
            typeface = bodyTypeface
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = titleSizePx
            typeface = serifBold
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
        val subHeadingPaint by lazy(LazyThreadSafetyMode.NONE) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = subHeadingSizePx
                typeface = serifBold
                textLocale = Locale.SIMPLIFIED_CHINESE
            }
        }
        val quotePaint by lazy(LazyThreadSafetyMode.NONE) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = quoteSizePx
                typeface = quoteTypeface
                textLocale = Locale.SIMPLIFIED_CHINESE
            }
        }
        val attrPaint by lazy(LazyThreadSafetyMode.NONE) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = attrSizePx
                typeface = quoteTypeface
                textLocale = Locale.SIMPLIFIED_CHINESE
            }
        }
        val codePaint by lazy(LazyThreadSafetyMode.NONE) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = codeSizePx
                typeface = monoTypeface
                textLocale = Locale.SIMPLIFIED_CHINESE
            }
        }

        val bodyMetricCache = HashMap<Char, GlyphMetric>(256)
        val titleMetricCache = HashMap<Char, GlyphMetric>(64)
        val subHeadingMetricCache = HashMap<Char, GlyphMetric>(64)
        val quoteMetricCache = HashMap<Char, GlyphMetric>(128)
        val attrMetricCache = HashMap<Char, GlyphMetric>(64)
        val codeMetricCache = HashMap<Char, GlyphMetric>(128)

        val bodyLineHeight = bodySizePx * config.lineHeightMultiplier
        val titleLineHeight = titleSizePx * 1.48f
        val subHeadingLineHeight = subHeadingSizePx * 1.52f
        val quoteLineHeight = quoteSizePx * (config.lineHeightMultiplier * 0.96f).coerceAtLeast(1.62f)
        val attrLineHeight = attrSizePx * 1.62f
        val codeLineHeight = codeSizePx * 1.52f

        val paraGap = (config.paragraphSpacingDp * density).coerceAtLeast(0f)
        val quoteGap = (config.paragraphSpacingDp * density * 0.72f).coerceAtLeast(2f * density)
        val quoteInsetLeft = 6f * density
        val quoteInsetRight = 4f * density
        val titleBarW = 3.5f * density
        val titleBarGap = 10f * density
        val rightEdgePx = leftEdgePx + contentWidthPx

        val pages = mutableListOf<LaidOutPage>()
        var curLines = mutableListOf<LaidOutLine>()
        var curImages = mutableListOf<LaidOutImage>()
        var curDividers = mutableListOf<LaidOutDivider>()
        var curFootnotes = mutableListOf<InlineBadgeRun>()
        var curCodeBoxes = mutableListOf<LaidOutCodeBox>()
        var curY = 0f
        var pageStartOffset = 0
        var pageEndOffset = 0
        var runningCharOffset = 0

        fun flushPage() {
            checkCancelled()
            if (curLines.isEmpty() && curImages.isEmpty() && curDividers.isEmpty()) return
            pages.add(
                LaidOutPage(
                    chapterIndex = chapter.index,
                    chapterTitle = chapter.title,
                    pageIndexInChapter = pages.size,
                    totalPagesInChapter = 0,
                    startCharOffset = pageStartOffset,
                    endCharOffset = pageEndOffset.coerceAtLeast(pageStartOffset),
                    lines = curLines,
                    images = curImages,
                    dividers = curDividers,
                    footnotes = curFootnotes,
                    usedHeightPx = curY,
                    codeBoxes = curCodeBoxes
                )
            )
            curLines = mutableListOf()
            curImages = mutableListOf()
            curDividers = mutableListOf()
            curFootnotes = mutableListOf()
            curCodeBoxes = mutableListOf()
            curY = 0f
            pageStartOffset = runningCharOffset
            pageEndOffset = runningCharOffset
        }

        fun ensureSpace(neededHeight: Float) {
            if (curY > 0f && curY + neededHeight > contentHeightPx) {
                flushPage()
            }
        }

        var prevBlockWasQuote = false

        for (block in chapter.blocks) {
            checkCancelled()
            when (block) {
                is ReaderBlock.ChapterTitle -> {
                    val topPad = if (curY == 0f) 18f * density else 24f * density
                    curY += topPad
                    val textStartX = leftEdgePx + titleBarW + titleBarGap
                    val maxW = (contentWidthPx - titleBarW - titleBarGap).coerceAtLeast(100f)
                    val fm = titlePaint.fontMetrics
                    val wrapped = wrapTextToLines(
                        text = block.title,
                        paint = titlePaint,
                        metricCache = titleMetricCache,
                        maxWidthFirstLine = maxW,
                        maxWidthNextLine = maxW,
                        checkCancelled = checkCancelled
                    )
                    wrapped.forEachIndexed { idx, wLine ->
                        ensureSpace(titleLineHeight)
                        val baseline = curY + titleLineHeight / 2f - (fm.ascent + fm.descent) / 2f
                        val charXs = buildCharXs(wLine, titlePaint, textStartX, maxW, justify = false)
                        val showBar = idx == 0
                        val barRect = if (showBar) {
                            val barH = titleSizePx * 1.08f
                            val barCenterY = baseline - titleSizePx * 0.34f
                            RectF(leftEdgePx, barCenterY - barH / 2f, leftEdgePx + titleBarW, barCenterY + barH / 2f)
                        } else null
                        val lineStart = runningCharOffset + wLine.startIdx
                        val lineEnd = runningCharOffset + wLine.endIdx
                        curLines.add(
                            LaidOutLine(
                                kind = LineKind.CHAPTER_TITLE,
                                text = wLine.text,
                                charXs = charXs,
                                charAdvances = wLine.widths,
                                baselineY = baseline,
                                topY = curY,
                                bottomY = curY + titleLineHeight,
                                fontSizePx = titleSizePx,
                                showTitleAccentBar = showBar,
                                accentBarRect = barRect,
                                charStartOffset = lineStart,
                                charEndOffset = lineEnd
                            )
                        )
                        pageEndOffset = lineEnd
                        curY += titleLineHeight
                    }
                    curY += 16f * density
                    runningCharOffset += block.title.length
                    prevBlockWasQuote = false
                }

                is ReaderBlock.Paragraph -> {
                    if (prevBlockWasQuote) {
                        curY += 8f * density
                    }
                    val firstIndent = bodySizePx * 2f
                    val fm = bodyPaint.fontMetrics
                    val subParas = block.text.split('\n')
                    var localBase = 0
                    for (sub in subParas) {
                        val trimmed = sub.trimEnd()
                        if (trimmed.isEmpty()) {
                            localBase += sub.length + 1
                            continue
                        }
                        val subFns = shiftFootnotes(block.footnotes, localBase, trimmed.length)
                        val wrapped = wrapTextToLines(
                            text = trimmed,
                            paint = bodyPaint,
                            metricCache = bodyMetricCache,
                            maxWidthFirstLine = (contentWidthPx - firstIndent).coerceAtLeast(80f),
                            maxWidthNextLine = contentWidthPx,
                            footnotes = subFns,
                            checkCancelled = checkCancelled
                        )
                        for ((idx, wLine) in wrapped.withIndex()) {
                            ensureSpace(bodyLineHeight)
                            val lineStartX = if (idx == 0) leftEdgePx + firstIndent else leftEdgePx
                            val lineMaxW = if (idx == 0) contentWidthPx - firstIndent else contentWidthPx
                            val baseline = curY + bodyLineHeight / 2f - (fm.ascent + fm.descent) / 2f
                            val isLast = idx == wrapped.lastIndex
                            val charXs = buildCharXs(
                                line = wLine,
                                paint = bodyPaint,
                                startX = lineStartX,
                                maxWidth = lineMaxW,
                                justify = !isLast && wLine.text.length >= 6
                            )
                            val badges = buildBadges(wLine, charXs, baseline, bodySizePx, density)
                            curFootnotes.addAll(badges)
                            val lineStart = runningCharOffset + localBase + wLine.startIdx
                            val lineEnd = runningCharOffset + localBase + wLine.endIdx
                            curLines.add(
                                LaidOutLine(
                                    kind = LineKind.BODY,
                                    text = wLine.text,
                                    charXs = charXs,
                                    charAdvances = wLine.widths,
                                    baselineY = baseline,
                                    topY = curY,
                                    bottomY = curY + bodyLineHeight,
                                    fontSizePx = bodySizePx,
                                    badges = badges,
                                    charStartOffset = lineStart,
                                    charEndOffset = lineEnd
                                )
                            )
                            pageEndOffset = lineEnd
                            curY += bodyLineHeight
                        }
                        curY += paraGap * 0.72f
                        localBase += sub.length + 1
                    }
                    curY += paraGap * 0.28f
                    runningCharOffset += block.text.length
                    prevBlockWasQuote = false
                }

                is ReaderBlock.QuoteBlock -> {
                    if (!prevBlockWasQuote && curY > 0f) {
                        curY += 6f * density
                    }
                    val fm = quotePaint.fontMetrics
                    val qLeft = leftEdgePx + quoteInsetLeft
                    val qWidth = (contentWidthPx - quoteInsetLeft - quoteInsetRight).coerceAtLeast(100f)
                    val subParas = block.text.split('\n')
                    var localBase = 0
                    for (sub in subParas) {
                        val leadShift = sub.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                        val trimmed = sub.trim()
                        if (trimmed.isEmpty()) {
                            localBase += sub.length + 1
                            continue
                        }
                        val useIndent = trimmed.length > 18
                        val firstIndent = if (useIndent) quoteSizePx * 2f else 0f
                        val subFns = shiftFootnotes(block.footnotes, localBase + leadShift, trimmed.length)
                        val wrapped = wrapTextToLines(
                            text = trimmed,
                            paint = quotePaint,
                            metricCache = quoteMetricCache,
                            maxWidthFirstLine = (qWidth - firstIndent).coerceAtLeast(80f),
                            maxWidthNextLine = qWidth,
                            footnotes = subFns,
                            checkCancelled = checkCancelled
                        )
                        for ((idx, wLine) in wrapped.withIndex()) {
                            ensureSpace(quoteLineHeight)
                            val lineStartX = if (idx == 0) qLeft + firstIndent else qLeft
                            val lineMaxW = if (idx == 0) qWidth - firstIndent else qWidth
                            val baseline = curY + quoteLineHeight / 2f - (fm.ascent + fm.descent) / 2f
                            val isLast = idx == wrapped.lastIndex
                            val charXs = buildCharXs(
                                line = wLine,
                                paint = quotePaint,
                                startX = lineStartX,
                                maxWidth = lineMaxW,
                                justify = !isLast && wLine.text.length >= 6
                            )
                            val badges = buildBadges(wLine, charXs, baseline, quoteSizePx, density)
                            curFootnotes.addAll(badges)
                            val lineStart = runningCharOffset + localBase + leadShift + wLine.startIdx
                            val lineEnd = runningCharOffset + localBase + leadShift + wLine.endIdx
                            curLines.add(
                                LaidOutLine(
                                    kind = LineKind.QUOTE,
                                    text = wLine.text,
                                    charXs = charXs,
                                    charAdvances = wLine.widths,
                                    baselineY = baseline,
                                    topY = curY,
                                    bottomY = curY + quoteLineHeight,
                                    fontSizePx = quoteSizePx,
                                    badges = badges,
                                    charStartOffset = lineStart,
                                    charEndOffset = lineEnd
                                )
                            )
                            pageEndOffset = lineEnd
                            curY += quoteLineHeight
                        }
                        curY += quoteGap
                        localBase += sub.length + 1
                    }
                    runningCharOffset += block.text.length
                    prevBlockWasQuote = true
                }

                is ReaderBlock.AttributionBlock -> {
                    val fm = attrPaint.fontMetrics
                    val qWidth = (contentWidthPx - quoteInsetLeft - quoteInsetRight).coerceAtLeast(100f)
                    val rightLimit = rightEdgePx - quoteInsetRight
                    val wrapped = wrapTextToLines(
                        text = block.text,
                        paint = attrPaint,
                        metricCache = attrMetricCache,
                        maxWidthFirstLine = qWidth,
                        maxWidthNextLine = qWidth,
                        checkCancelled = checkCancelled
                    )
                    for (wLine in wrapped) {
                        ensureSpace(attrLineHeight)
                        val totalLineW = wLine.totalWidth
                        val lineStartX = (rightLimit - totalLineW).coerceAtLeast(leftEdgePx + quoteInsetLeft)
                        val baseline = curY + attrLineHeight / 2f - (fm.ascent + fm.descent) / 2f
                        val charXs = buildCharXs(wLine, attrPaint, lineStartX, qWidth, justify = false)
                        val lineStart = runningCharOffset + wLine.startIdx
                        val lineEnd = runningCharOffset + wLine.endIdx
                        curLines.add(
                            LaidOutLine(
                                kind = LineKind.ATTRIBUTION,
                                text = wLine.text,
                                charXs = charXs,
                                charAdvances = wLine.widths,
                                baselineY = baseline,
                                topY = curY,
                                bottomY = curY + attrLineHeight,
                                fontSizePx = attrSizePx,
                                charStartOffset = lineStart,
                                charEndOffset = lineEnd
                            )
                        )
                        pageEndOffset = lineEnd
                        curY += attrLineHeight
                    }
                    curY += 16f * density
                    runningCharOffset += block.text.length
                    prevBlockWasQuote = false
                }

                is ReaderBlock.SubHeading -> {
                    val topGap = if (curY == 0f) 10f * density else 16f * density
                    ensureSpace(topGap + subHeadingLineHeight)
                    curY += if (curY == 0f) 6f * density else topGap
                    val fm = subHeadingPaint.fontMetrics
                    val wrapped = wrapTextToLines(
                        text = block.text,
                        paint = subHeadingPaint,
                        metricCache = subHeadingMetricCache,
                        maxWidthFirstLine = contentWidthPx,
                        maxWidthNextLine = contentWidthPx,
                        checkCancelled = checkCancelled
                    )
                    for (wLine in wrapped) {
                        ensureSpace(subHeadingLineHeight)
                        val baseline = curY + subHeadingLineHeight / 2f - (fm.ascent + fm.descent) / 2f
                        val charXs = buildCharXs(wLine, subHeadingPaint, leftEdgePx, contentWidthPx, justify = false)
                        val lineStart = runningCharOffset + wLine.startIdx
                        val lineEnd = runningCharOffset + wLine.endIdx
                        curLines.add(
                            LaidOutLine(
                                kind = LineKind.SUB_HEADING,
                                text = wLine.text,
                                charXs = charXs,
                                charAdvances = wLine.widths,
                                baselineY = baseline,
                                topY = curY,
                                bottomY = curY + subHeadingLineHeight,
                                fontSizePx = subHeadingSizePx,
                                charStartOffset = lineStart,
                                charEndOffset = lineEnd
                            )
                        )
                        pageEndOffset = lineEnd
                        curY += subHeadingLineHeight
                    }
                    curY += 8f * density
                    runningCharOffset += block.text.length
                    prevBlockWasQuote = false
                }

                is ReaderBlock.ListItem -> {
                    val fm = bodyPaint.fontMetrics
                    val fullItemText = "${block.marker} ${block.text}"
                    val baseIndentPx = (10f + block.indentLevel * 14f) * density
                    val markerPrefixShift = block.marker.length + 1
                    val shiftedFns = block.footnotes.associate { fn ->
                        (fn.charOffset + markerPrefixShift) to fn
                    }
                    val itemLeft = leftEdgePx + baseIndentPx
                    val itemWidth = (contentWidthPx - baseIndentPx).coerceAtLeast(100f)
                    val hangIndent = (bodySizePx * 1.15f).coerceAtMost(itemWidth * 0.25f)
                    val wrapped = wrapTextToLines(
                        text = fullItemText,
                        paint = bodyPaint,
                        metricCache = bodyMetricCache,
                        maxWidthFirstLine = itemWidth,
                        maxWidthNextLine = (itemWidth - hangIndent).coerceAtLeast(80f),
                        footnotes = shiftedFns,
                        checkCancelled = checkCancelled
                    )
                    for ((idx, wLine) in wrapped.withIndex()) {
                        ensureSpace(bodyLineHeight)
                        val lx = if (idx == 0) itemLeft else itemLeft + hangIndent
                        val lw = if (idx == 0) itemWidth else (itemWidth - hangIndent).coerceAtLeast(80f)
                        val baseline = curY + bodyLineHeight / 2f - (fm.ascent + fm.descent) / 2f
                        val isLast = idx == wrapped.lastIndex
                        val charXs = buildCharXs(wLine, bodyPaint, lx, lw, justify = !isLast && wLine.text.length >= 6)
                        val badges = buildBadges(wLine, charXs, baseline, bodySizePx, density)
                        curFootnotes.addAll(badges)
                        val lineStart = runningCharOffset + wLine.startIdx
                        val lineEnd = runningCharOffset + wLine.endIdx
                        curLines.add(
                            LaidOutLine(
                                kind = LineKind.LIST_ITEM,
                                text = wLine.text,
                                charXs = charXs,
                                charAdvances = wLine.widths,
                                baselineY = baseline,
                                topY = curY,
                                bottomY = curY + bodyLineHeight,
                                fontSizePx = bodySizePx,
                                badges = badges,
                                charStartOffset = lineStart,
                                charEndOffset = lineEnd
                            )
                        )
                        pageEndOffset = lineEnd
                        curY += bodyLineHeight
                    }
                    curY += paraGap * 0.45f
                    runningCharOffset += fullItemText.length
                    prevBlockWasQuote = false
                }

                is ReaderBlock.CodeBlock -> {
                    val fm = codePaint.fontMetrics
                    val padH = 10f * density
                    val padV = 8f * density
                    val innerLeft = leftEdgePx + padH
                    val innerWidth = (contentWidthPx - padH * 2f).coerceAtLeast(100f)
                    if (curY > 0f) curY += 6f * density
                    ensureSpace(codeLineHeight + padV * 2f)

                    val rawCodeLines = block.code.split('\n')
                    var localBase = 0
                    var boxTopY = curY
                    curY += padV
                    var boxHasLines = false

                    fun sealCodeBox() {
                        if (boxHasLines) {
                            curCodeBoxes.add(
                                LaidOutCodeBox(
                                    rect = RectF(leftEdgePx, boxTopY, rightEdgePx, curY + padV),
                                    language = block.language
                                )
                            )
                            curY += padV
                            boxHasLines = false
                        }
                    }

                    for (codeLine in rawCodeLines) {
                        val safeLine = if (codeLine.isEmpty()) " " else codeLine
                        val wrapped = wrapTextToLines(
                            text = safeLine,
                            paint = codePaint,
                            metricCache = codeMetricCache,
                            maxWidthFirstLine = innerWidth,
                            maxWidthNextLine = innerWidth,
                            checkCancelled = checkCancelled
                        )
                        for (wLine in wrapped) {
                            if (curY > 0f && curY + codeLineHeight + padV > contentHeightPx) {
                                sealCodeBox()
                                flushPage()
                                boxTopY = curY
                                curY += padV
                            }
                            val baseline = curY + codeLineHeight / 2f - (fm.ascent + fm.descent) / 2f
                            val charXs = buildCharXs(wLine, codePaint, innerLeft, innerWidth, justify = false)
                            val lineStart = runningCharOffset + localBase + wLine.startIdx
                            val lineEnd = (runningCharOffset + localBase + wLine.endIdx)
                                .coerceAtMost(runningCharOffset + block.code.length)
                            curLines.add(
                                LaidOutLine(
                                    kind = LineKind.CODE,
                                    text = wLine.text,
                                    charXs = charXs,
                                    charAdvances = wLine.widths,
                                    baselineY = baseline,
                                    topY = curY,
                                    bottomY = curY + codeLineHeight,
                                    fontSizePx = codeSizePx,
                                    charStartOffset = lineStart,
                                    charEndOffset = lineEnd
                                )
                            )
                            pageEndOffset = maxOf(pageEndOffset, lineEnd)
                            curY += codeLineHeight
                            boxHasLines = true
                        }
                        localBase += codeLine.length + 1
                    }
                    sealCodeBox()
                    curY += paraGap * 0.7f
                    runningCharOffset += block.code.length
                    prevBlockWasQuote = false
                }

                is ReaderBlock.ImageBlock -> {
                    val targetH = (contentWidthPx * 0.62f).coerceAtMost(contentHeightPx * 0.60f)
                    ensureSpace(targetH + 20f * density)
                    val rect = RectF(leftEdgePx, curY + 8f * density, rightEdgePx, curY + 8f * density + targetH)
                    curImages.add(LaidOutImage(block.zipEntryPath, block.localFilePath, rect, block.caption))
                    curY += targetH + 20f * density
                    runningCharOffset += 1
                    pageEndOffset = runningCharOffset
                    prevBlockWasQuote = false
                }

                ReaderBlock.Divider -> {
                    ensureSpace(28f * density)
                    val midY = curY + 14f * density
                    val inset = contentWidthPx * 0.28f
                    curDividers.add(LaidOutDivider(midY, leftEdgePx + inset, rightEdgePx - inset))
                    curY += 28f * density
                    prevBlockWasQuote = false
                }
            }
        }

        flushPage()

        if (pages.isEmpty()) {
            pages.add(
                LaidOutPage(
                    chapterIndex = chapter.index,
                    chapterTitle = chapter.title,
                    pageIndexInChapter = 0,
                    totalPagesInChapter = 1,
                    startCharOffset = 0,
                    endCharOffset = 0,
                    lines = emptyList(),
                    images = emptyList(),
                    dividers = emptyList(),
                    footnotes = emptyList(),
                    usedHeightPx = 0f
                )
            )
        }

        val total = pages.size
        return pages.mapIndexed { idx, p -> p.copy(pageIndexInChapter = idx, totalPagesInChapter = total) }
    }

    private data class WrappedLine(
        val text: String,
        val widths: FloatArray,
        val drawOffsets: FloatArray,
        val totalWidth: Float,
        val startIdx: Int,
        val endIdx: Int,
        val badgesByLocalIdx: Map<Int, InlineFootnote>
    )

    private fun shiftFootnotes(
        footnotes: List<InlineFootnote>,
        subStart: Int,
        subLen: Int
    ): Map<Int, InlineFootnote> {
        if (footnotes.isEmpty()) return emptyMap()
        val map = mutableMapOf<Int, InlineFootnote>()
        for (fn in footnotes) {
            val local = fn.charOffset - subStart
            if (local in 0 until subLen) {
                map[local] = fn
            }
        }
        return map
    }

    private fun measureGlyph(
        ch: Char,
        paint: TextPaint,
        cache: HashMap<Char, GlyphMetric>,
        boundsRect: Rect
    ): GlyphMetric {
        cache[ch]?.let { return it }
        val s = ch.toString()
        val adv = paint.measureText(s)
        paint.getTextBounds(s, 0, 1, boundsRect)
        val metric = GlyphMetric(
            advance = adv,
            visualLeft = boundsRect.left.toFloat(),
            visualWidth = boundsRect.width().toFloat().coerceAtLeast(paint.textSize * 0.14f)
        )
        cache[ch] = metric
        return metric
    }

    private fun wrapTextToLines(
        text: String,
        paint: TextPaint,
        metricCache: HashMap<Char, GlyphMetric>,
        maxWidthFirstLine: Float,
        maxWidthNextLine: Float,
        footnotes: Map<Int, InlineFootnote> = emptyMap(),
        checkCancelled: () -> Unit
    ): List<WrappedLine> {
        if (text.isEmpty()) return emptyList()

        val n = text.length
        val fontSize = paint.textSize
        val badgeSlotWidth = fontSize * 1.12f
        val cjkLatinGap = fontSize * 0.14f
        val boundsRect = Rect()

        val advances = FloatArray(n)
        val drawOffsets = FloatArray(n)

        for (i in 0 until n) {
            // Rapid type/spacing changes cancel the obsolete native glyph workload,
            // rather than leaving multiple canceled paragraphs saturating the CPU.
            if ((i and 255) == 0) checkCancelled()
            val ch = text[i]
            val next = if (i < n - 1) text[i + 1] else '\u0000'

            if (ch == FOOTNOTE_PLACEHOLDER_CHAR) {
                advances[i] = badgeSlotWidth
                drawOffsets[i] = 0f
                continue
            }

            val m = measureGlyph(ch, paint, metricCache, boundsRect)
            var slotW: Float
            var offsetX: Float

            when {
                ch in OPEN_PUNCT -> {
                    slotW = (fontSize * 0.58f).coerceAtLeast(m.visualWidth + fontSize * 0.22f)
                    offsetX = slotW - fontSize * 0.08f - (m.visualLeft + m.visualWidth)
                }
                ch in CLOSE_PUNCT -> {
                    val nextIsPunct = next != '\u0000' && (next in OPEN_PUNCT || next in CLOSE_PUNCT)
                    slotW = if (nextIsPunct) {
                        (fontSize * 0.54f).coerceAtLeast(m.visualWidth + fontSize * 0.24f)
                    } else {
                        (fontSize * 0.86f).coerceAtLeast(m.visualWidth + fontSize * 0.30f)
                    }
                    offsetX = fontSize * 0.11f - m.visualLeft
                }
                else -> {
                    slotW = m.advance
                    offsetX = 0f
                    if (next != '\u0000' && ((isCjk(ch) && isLatinOrDigit(next)) || (isLatinOrDigit(ch) && isCjk(next)))) {
                        slotW += cjkLatinGap
                    }
                }
            }
            advances[i] = slotW
            drawOffsets[i] = offsetX
        }

        val lines = mutableListOf<WrappedLine>()
        var start = 0
        while (start < n) {
            checkCancelled()
            val maxW = if (lines.isEmpty()) maxWidthFirstLine else maxWidthNextLine
            var w = 0f
            var end = start
            while (end < n && w + advances[end] <= maxW) {
                w += advances[end]
                end++
            }
            if (end == start) {
                end = (start + 1).coerceAtMost(n)
                w = advances[start]
            } else if (end < n) {
                if (isLatinOrDigit(text[end - 1]) && isLatinOrDigit(text[end])) {
                    var wordStart = end - 1
                    while (wordStart > start && isLatinOrDigit(text[wordStart - 1])) {
                        wordStart--
                    }
                    if (wordStart > start && (end - wordStart) <= 14) {
                        end = wordStart
                    }
                }
                if (end < n && text[end] in NO_START_CHARS && end - start > 2) {
                    val nextCh = text[end]
                    val slack = maxW - w
                    if ((nextCh == '，' || nextCh == '。' || nextCh == '、') && slack >= -fontSize * 0.25f) {
                        end++
                    } else {
                        end--
                    }
                }
                while (end - start > 2 && text[end - 1] in NO_END_CHARS) {
                    end--
                }
            }

            val sliceLen = end - start
            val sliceText = text.substring(start, end)
            val sliceWidths = FloatArray(sliceLen)
            val sliceOffsets = FloatArray(sliceLen)
            var total = 0f
            val lineBadges = mutableMapOf<Int, InlineFootnote>()
            for (k in 0 until sliceLen) {
                val adv = advances[start + k]
                sliceWidths[k] = adv
                sliceOffsets[k] = drawOffsets[start + k]
                total += adv
                footnotes[start + k]?.let { lineBadges[k] = it }
            }
            lines.add(
                WrappedLine(
                    text = sliceText,
                    widths = sliceWidths,
                    drawOffsets = sliceOffsets,
                    totalWidth = total,
                    startIdx = start,
                    endIdx = end,
                    badgesByLocalIdx = lineBadges
                )
            )
            start = end
        }
        return lines
    }

    private fun buildCharXs(
        line: WrappedLine,
        paint: TextPaint,
        startX: Float,
        maxWidth: Float,
        justify: Boolean
    ): FloatArray {
        val len = line.text.length
        val xs = FloatArray(len)
        val slack = maxWidth - line.totalWidth
        val extraPerGap = if (justify && len > 1 && slack > 0f && slack < paint.textSize * 3.8f) {
            slack / (len - 1)
        } else {
            0f
        }
        var x = startX
        for (i in 0 until len) {
            xs[i] = x + line.drawOffsets[i]
            x += line.widths[i] + extraPerGap
        }
        return xs
    }

    private fun buildBadges(
        line: WrappedLine,
        charXs: FloatArray,
        baselineY: Float,
        fontSizePx: Float,
        density: Float
    ): List<InlineBadgeRun> {
        if (line.badgesByLocalIdx.isEmpty()) return emptyList()
        val radius = fontSizePx * 0.43f
        val hitPad = 14f * density
        val centerY = baselineY - fontSizePx * 0.34f
        return line.badgesByLocalIdx.mapNotNull { (localIdx, fn) ->
            if (localIdx !in charXs.indices) return@mapNotNull null
            val cx = charXs[localIdx] + line.widths[localIdx] / 2f
            InlineBadgeRun(
                id = fn.id,
                content = fn.content,
                centerX = cx,
                centerY = centerY,
                radius = radius,
                hitRect = RectF(cx - radius - hitPad, centerY - radius - hitPad, cx + radius + hitPad, centerY + radius + hitPad)
            )
        }
    }

    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF ||
            code in 0x3400..0x4DBF ||
            code in 0x3000..0x303F ||
            code in 0xFF00..0xFFEF
    }

    private fun isLatinOrDigit(ch: Char): Boolean {
        return (ch in 'a'..'z') || (ch in 'A'..'Z') || (ch in '0'..'9')
    }
}
