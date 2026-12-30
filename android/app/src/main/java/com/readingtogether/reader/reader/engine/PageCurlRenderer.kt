package com.readingtogether.reader.reader.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.HighlightStyle
import com.readingtogether.reader.data.rangesOverlap
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 共享划线与想法微气泡绘制器（同时驱动真 3D 仿真位图与覆盖/平移/滚动矢量画布）：
 * - MARKER（底纹）：柔和圆角荧光笔色块（绘于文字下层）
 * - UNDERLINE（直线）：利落圆端下划线（绘于文字下层/下沿）
 * - WAVE（波浪）：连续二次贝塞尔波浪线（绘于文字下沿）
 * - 有想法时在末字右上/行尾绘制一枚小巧圆润的「思」微气泡
 */
object AnnotationCanvasDrawer {

    fun drawHighlightsBackground(
        canvas: Canvas,
        page: LaidOutPage,
        chapterAnnotations: List<BookAnnotation>,
        paper: PaperTheme,
        density: Float,
        chapterCoReadAnnotations: List<CoReadAnnotation> = emptyList(),
        coReadEnabled: Boolean = false
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val r = 4f * density

        // 1) 共读双人重合「心有灵犀」琥珀金底晕
        if (coReadEnabled && chapterCoReadAnnotations.isNotEmpty() && chapterAnnotations.isNotEmpty()) {
            val overlapColor = if (paper.isDark) Color.argb(58, 229, 164, 77) else Color.argb(44, 196, 134, 24)
            paint.color = overlapColor
            for (cr in chapterCoReadAnnotations) {
                if (!cr.isAnchored) continue
                val isOverlap = chapterAnnotations.any { my ->
                    rangesOverlap(cr.startOffset, cr.endOffset, my.startOffset, my.endOffset)
                }
                if (!isOverlap) continue
                val rects = PageLayoutEngine.computeRangeRects(page, cr.startOffset, cr.endOffset)
                for (lr in rects) {
                    val padded = RectF(
                        lr.rect.left - 2f * density,
                        lr.rect.top + 0.5f * density,
                        lr.rect.right + 2f * density,
                        lr.rect.bottom + 2f * density
                    )
                    canvas.drawRoundRect(padded, r, r, paint)
                }
            }
        }

        // 2) 本人底纹荧光笔
        if (chapterAnnotations.isEmpty()) return
        for (ann in chapterAnnotations) {
            if (ann.style != HighlightStyle.MARKER) continue
            val rects = PageLayoutEngine.computeRangeRects(page, ann.startOffset, ann.endOffset)
            if (rects.isEmpty()) continue
            val baseColor = ann.color.color(paper.isDark)
            paint.color = baseColor.copy(alpha = if (paper.isDark) 0.30f else 0.22f).toArgb()
            for (lr in rects) {
                val padded = RectF(
                    lr.rect.left - 1.5f * density,
                    lr.rect.top + 1f * density,
                    lr.rect.right + 1.5f * density,
                    lr.rect.bottom + 1.5f * density
                )
                canvas.drawRoundRect(padded, r, r, paint)
            }
        }
    }

    fun drawHighlightsForeground(
        canvas: Canvas,
        page: LaidOutPage,
        chapterAnnotations: List<BookAnnotation>,
        paper: PaperTheme,
        density: Float,
        chapterCoReadAnnotations: List<CoReadAnnotation> = emptyList(),
        coReadEnabled: Boolean = false
    ) {
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val wavePath = Path()
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val dotTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = if (paper.isDark) Color.rgb(20, 18, 16) else Color.WHITE
        }

        // 记录本人「思」气泡位置，避免与书友气泡重叠
        val personalBubbleCenters = mutableListOf<Pair<Float, Float>>()

        for (ann in chapterAnnotations) {
            val rects = PageLayoutEngine.computeRangeRects(page, ann.startOffset, ann.endOffset)
            if (rects.isEmpty()) continue
            val baseColor = ann.color.color(paper.isDark)
            strokePaint.pathEffect = null
            strokePaint.color = baseColor.copy(alpha = if (paper.isDark) 0.90f else 0.85f).toArgb()

            when (ann.style) {
                HighlightStyle.UNDERLINE -> {
                    strokePaint.strokeWidth = 1.9f * density
                    for (lr in rects) {
                        val y = lr.baselineY + 4.5f * density
                        canvas.drawLine(lr.rect.left, y, lr.rect.right, y, strokePaint)
                    }
                }
                HighlightStyle.WAVE -> {
                    strokePaint.strokeWidth = 1.65f * density
                    val step = 4.5f * density
                    val amp = 1.65f * density
                    for (lr in rects) {
                        val y = lr.baselineY + 5f * density
                        wavePath.reset()
                        var x = lr.rect.left
                        val endX = lr.rect.right
                        wavePath.moveTo(x, y)
                        var dir = -1f
                        while (x < endX) {
                            val nextX = (x + step).coerceAtMost(endX)
                            val midX = (x + nextX) * 0.5f
                            wavePath.quadTo(midX, y + dir * amp, nextX, y)
                            x = nextX
                            dir = -dir
                        }
                        canvas.drawPath(wavePath, strokePaint)
                    }
                }
                HighlightStyle.MARKER -> Unit
            }

            if (ann.noteText.isNotBlank()) {
                val anchorRect = rects.firstOrNull { it.isRangeEnd } ?: rects.last()
                val rad = 7.2f * density
                val cx = (anchorRect.rect.right + rad * 0.95f)
                    .coerceAtMost(canvas.width.toFloat() - rad - 4f * density)
                val cy = anchorRect.baselineY - anchorRect.fontSizePx * 0.62f
                personalBubbleCenters.add(cx to cy)
                dotPaint.color = baseColor.toArgb()
                canvas.drawCircle(cx, cy, rad, dotPaint)
                dotTextPaint.textSize = rad * 1.15f
                val fm = dotTextPaint.fontMetrics
                canvas.drawText("思", cx, cy - (fm.ascent + fm.descent) * 0.5f, dotTextPaint)
            }
        }

        // ===== 共读层：书友虚线下划线 + 双人重合琥珀金线 + 精致圆微气泡 =====
        if (coReadEnabled && chapterCoReadAnnotations.isNotEmpty()) {
            val dashEffect = DashPathEffect(floatArrayOf(5f * density, 3.5f * density), 0f)
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.85f * density
            }
            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }

            for (cr in chapterCoReadAnnotations) {
                if (!cr.isAnchored) continue
                val rects = PageLayoutEngine.computeRangeRects(page, cr.startOffset, cr.endOffset)
                if (rects.isEmpty()) continue
                val isOverlap = chapterAnnotations.any { my ->
                    rangesOverlap(cr.startOffset, cr.endOffset, my.startOffset, my.endOffset)
                }

                val friendColorInt = cr.authorColorArgb.toInt()
                val goldColorInt = if (paper.isDark) Color.rgb(229, 164, 77) else Color.rgb(196, 134, 24)
                val lineColorInt = if (isOverlap) {
                    Color.argb(230, Color.red(goldColorInt), Color.green(goldColorInt), Color.blue(goldColorInt))
                } else {
                    Color.argb(if (paper.isDark) 205 else 190, Color.red(friendColorInt), Color.green(friendColorInt), Color.blue(friendColorInt))
                }

                strokePaint.color = lineColorInt
                strokePaint.strokeWidth = if (isOverlap) 1.9f * density else 1.55f * density
                strokePaint.pathEffect = if (isOverlap) null else dashEffect
                for (lr in rects) {
                    val y = lr.baselineY + (if (isOverlap) 6.5f else 5.8f) * density
                    canvas.drawLine(lr.rect.left, y, lr.rect.right, y, strokePaint)
                }

                // 书友/重合微气泡（若与本人「思」气泡接近则自动水平错位）
                val anchorRect = rects.firstOrNull { it.isRangeEnd } ?: rects.last()
                val rad = 7.2f * density
                var cx = (anchorRect.rect.right + rad * 0.95f)
                    .coerceAtMost(canvas.width.toFloat() - rad - 4f * density)
                var cy = anchorRect.baselineY - anchorRect.fontSizePx * 0.62f
                val collides = personalBubbleCenters.any { (px, py) -> hypot(cx - px, cy - py) < rad * 2.2f }
                if (collides) {
                    if (cx + rad * 2.15f <= canvas.width.toFloat() - rad - 2f * density) {
                        cx += rad * 2.15f
                    } else {
                        cy += rad * 2.0f
                    }
                }
                personalBubbleCenters.add(cx to cy)

                val bgAlpha = if (paper.isDark) 78 else 42
                val tintRgb = if (isOverlap) goldColorInt else friendColorInt
                dotPaint.color = Color.argb(bgAlpha, Color.red(tintRgb), Color.green(tintRgb), Color.blue(tintRgb))
                canvas.drawCircle(cx, cy, rad, dotPaint)
                ringPaint.color = Color.argb(if (paper.isDark) 190 else 160, Color.red(tintRgb), Color.green(tintRgb), Color.blue(tintRgb))
                canvas.drawCircle(cx, cy, rad, ringPaint)

                labelPaint.color = if (isOverlap && !paper.isDark) {
                    Color.rgb(154, 103, 8)
                } else {
                    tintRgb
                }
                labelPaint.textSize = rad * 1.12f
                val fm = labelPaint.fontMetrics
                val glyph = if (isOverlap) "合" else cr.authorInitial.take(1).ifBlank { "友" }
                canvas.drawText(glyph, cx, cy - (fm.ascent + fm.descent) * 0.5f, labelPaint)
            }
            strokePaint.pathEffect = null
        }
    }
}

/**
 * 共享阅读器背景渲染器（纹理 / 山影 / 星夜 / 相册自定义背景图）：
 * 同时服务 3D 仿真位图渲染器（PageSheetRenderer）与矢量画布（覆盖/平移/滚动），确保 4 种翻页模式质感完全一致。
 */
object ReaderBackgroundDrawer {
    fun drawBackground(
        canvas: Canvas,
        widthPx: Float,
        heightPx: Float,
        config: ReaderTypographyConfig,
        customBgBitmap: Bitmap?,
        density: Float
    ) {
        val paper = config.effectivePaper
        if (config.customBgImagePath != null && customBgBitmap != null) {
            val bw = customBgBitmap.width.toFloat().coerceAtLeast(1f)
            val bh = customBgBitmap.height.toFloat().coerceAtLeast(1f)
            val scale = maxOf(widthPx / bw, heightPx / bh)
            val sw = bw * scale
            val sh = bh * scale
            val left = (widthPx - sw) * 0.5f
            val top = (heightPx - sh) * 0.5f
            canvas.drawBitmap(
                customBgBitmap,
                null,
                RectF(left, top, left + sw, top + sh),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            val scrimColor = if (config.effectiveIsDark) {
                Color.argb((config.effectiveCustomBgScrimAlpha * 255).toInt(), 12, 15, 22)
            } else {
                Color.argb((config.effectiveCustomBgScrimAlpha * 255).toInt(), 248, 243, 234)
            }
            canvas.drawColor(scrimColor)
            return
        }

        canvas.drawColor(paper.bgColor.toArgb())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        when (paper.textureStyle) {
            PaperTextureStyle.NONE -> Unit

            PaperTextureStyle.PARCHMENT_GRAIN -> {
                // 柔和顶部受光与纸纤维微粒
                p.shader = LinearGradient(
                    0f, 0f, 0f, heightPx,
                    Color.argb(18, 255, 252, 244),
                    Color.argb(20, 120, 96, 66),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, widthPx, heightPx, p)
                p.shader = null
                p.color = Color.argb(10, 110, 88, 60)
                val step = (28f * density).coerceAtLeast(24f)
                var seed = 17
                var y = 0f
                while (y < heightPx) {
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    val x = (seed % widthPx.toInt().coerceAtLeast(1)).toFloat()
                    canvas.drawCircle(x, y, 0.9f * density, p)
                    y += step
                }
            }

            PaperTextureStyle.VINTAGE_VIGNETTE -> {
                p.shader = android.graphics.RadialGradient(
                    widthPx * 0.5f, heightPx * 0.45f,
                    maxOf(widthPx, heightPx) * 0.72f,
                    intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(38, 108, 76, 40)),
                    floatArrayOf(0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, widthPx, heightPx, p)
                p.shader = null
            }

            PaperTextureStyle.SILK_WAVE -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.0f * density
                p.color = Color.argb(16, 42, 92, 68)
                val wave = Path()
                for (row in 0..3) {
                    val baseY = heightPx * (0.78f + row * 0.055f)
                    wave.reset()
                    wave.moveTo(-10f, baseY)
                    wave.cubicTo(
                        widthPx * 0.28f, baseY - 22f * density,
                        widthPx * 0.68f, baseY + 20f * density,
                        widthPx + 10f, baseY - 8f * density
                    )
                    canvas.drawPath(wave, p)
                }
                p.style = Paint.Style.FILL
            }

            PaperTextureStyle.MIST_MOUNTAIN -> {
                // 现代主义极简水平色阶切层（去除古典水墨山峦）
                p.shader = LinearGradient(
                    0f, 0f, 0f, heightPx,
                    Color.argb(18, 30, 77, 216),
                    Color.argb(4, 233, 238, 243),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, widthPx, heightPx, p)
                p.shader = null
                p.color = Color.argb(14, 24, 32, 43)
                canvas.drawRect(0f, heightPx * 0.84f, widthPx, heightPx * 0.90f, p)
                p.color = Color.argb(20, 24, 32, 43)
                canvas.drawRect(0f, heightPx * 0.90f, widthPx, heightPx, p)
                p.color = Color.argb(28, 30, 77, 216)
                canvas.drawRect(widthPx * 0.08f, heightPx * 0.84f, widthPx * 0.34f, heightPx * 0.84f + 1.5f * density, p)
            }

            PaperTextureStyle.STARRY_PEAK -> {
                // 暗房极简建筑网格与冷星微点（去除山脊剪影）
                p.shader = LinearGradient(
                    0f, 0f, 0f, heightPx,
                    Color.rgb(11, 14, 20),
                    Color.rgb(16, 21, 30),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, widthPx, heightPx, p)
                p.shader = null
                p.color = Color.argb(12, 224, 226, 230)
                val gridStep = 56f * density
                var gx = gridStep
                while (gx < widthPx) {
                    canvas.drawLine(gx, 0f, gx, heightPx, p.apply { strokeWidth = 0.6f * density })
                    gx += gridStep
                }
                var gy = gridStep
                while (gy < heightPx) {
                    canvas.drawLine(0f, gy, widthPx, gy, p)
                    gy += gridStep
                }
                var seed = 202612
                for (i in 0..18) {
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    val sx = (seed % widthPx.toInt().coerceAtLeast(1)).toFloat()
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    val sy = (seed % heightPx.toInt().coerceAtLeast(1)).toFloat()
                    p.color = Color.argb(30 + (i * 11) % 60, 220, 226, 240)
                    canvas.drawCircle(sx, sy, (0.6f + (i % 2) * 0.4f) * density, p)
                }
            }
        }
    }
}

/**
 * 整页离屏位图渲染器：
 * 将背景纸色/纹理/相册背景图 + 自定义页眉 + 正文/标题/引言/「注」徽标/插图 + 自定义页脚
 * 一次性绘制到 Bitmap 中，让 120Hz 真 3D 贝塞尔仿真卷页动画零文本重绘、满帧丝滑。
 */
object PageSheetRenderer {
    fun drawLinks(canvas: Canvas, page: LaidOutPage, color: Int, density: Float) {
        if (page.linkRegions.isEmpty()) return
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = density
        }
        for (region in page.linkRegions) if (region.underline) {
            val r = region.rect
            canvas.drawLine(r.left, r.bottom, r.right, r.bottom, ink)
        }
    }

    /** Shared by the native page, scroll and page-curl paths. */
    fun drawPlate(canvas: Canvas, width: Float, height: Float, page: LaidOutPage,
                  images: Map<String, Bitmap>, titleType: Typeface) {
        val plate = page.plate ?: return
        val image = images[plate.path]
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (image == null) {
            paint.color = android.graphics.Color.GRAY
            paint.textSize = width / 22f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(page.chapterTitle, width / 2, height / 2, paint)
            return
        }
        val sx = width / image.width
        val sy = height / image.height
        // Embedded text on a tall plate must remain visible on tablets and in landscape.
        val fit = plate.fit || maxOf(sx, sy) > minOf(sx, sy) * 1.04f
        val scale = if (fit) minOf(sx, sy) else maxOf(sx, sy)
        val left = (width - image.width * scale) / 2f
        val top = (height - image.height * scale) * plate.alignY
        canvas.save()
        canvas.clipRect(0f, 0f, width, height)
        canvas.drawBitmap(image, null, RectF(left, top, left + image.width * scale, top + image.height * scale), paint)
        paint.typeface = titleType
        paint.textAlign = Paint.Align.CENTER
        val unit = minOf(width / 21f, height / 25f)
        val start = maxOf(0f, top) + minOf(image.width * scale * .65f, image.height * scale * .42f)
        plate.columns.forEachIndexed { i, column ->
            val end = minOf(height, top + image.height * scale)
            paint.textSize = minOf(unit * (if (i == 0) 1.4f else .9f), (end - start) / (column.length + 1) / 1.25f)
            paint.color = if (i == 0) 0xff19140e.toInt() else 0xffb50a02.toInt()
            paint.setShadowLayer(unit * .12f, 0f, 0f, 0xbbffffff.toInt())
            val x = minOf(width, left + image.width * scale) - unit * (1.4f + (plate.columns.lastIndex - i) * 1.6f)
            column.forEachIndexed { j, char ->
                val y = start + (j + 1) * paint.textSize * 1.25f
                val ink = paint.color
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = paint.textSize * .075f
                paint.color = 0xddffffff.toInt()
                canvas.drawText(char.toString(), x, y, paint)
                paint.style = Paint.Style.FILL
                paint.color = ink
                canvas.drawText(char.toString(), x, y, paint)
            }
        }
        canvas.restore()
    }


    fun renderPageToBitmap(
        widthPx: Int,
        heightPx: Int,
        topMetaPx: Float,
        bottomMetaPx: Float,
        topStagePadPx: Float,
        horizontalPaddingPx: Float,
        page: LaidOutPage,
        bookTitle: String,
        progressPercent: Float,
        pageLabel: String,
        clockText: String,
        typography: ReaderTypographyConfig,
        imageCache: Map<String, Bitmap>,
        context: Context,
        density: Float,
        scaledDensity: Float,
        chapterAnnotations: List<BookAnnotation> = emptyList(),
        chapterCoReadAnnotations: List<CoReadAnnotation> = emptyList(),
        coReadEnabled: Boolean = false,
        customBgBitmap: Bitmap? = null,
        liveMetadataOverlay: Boolean = false,
        batteryPercent: Int? = null
    ): Bitmap {
        val safeW = widthPx.coerceAtLeast(16)
        val safeH = heightPx.coerceAtLeast(16)
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawPageSheet(
            canvas = canvas,
            widthPx = safeW.toFloat(),
            heightPx = safeH.toFloat(),
            topMetaPx = topMetaPx,
            bottomMetaPx = bottomMetaPx,
            topStagePadPx = topStagePadPx,
            horizontalPaddingPx = horizontalPaddingPx,
            page = page,
            bookTitle = bookTitle,
            progressPercent = progressPercent,
            pageLabel = pageLabel,
            clockText = clockText,
            batteryPercent = batteryPercent,
            liveMetadataOverlay = liveMetadataOverlay,
            typography = typography,
            imageCache = imageCache,
            context = context,
            density = density,
            scaledDensity = scaledDensity,
            chapterAnnotations = chapterAnnotations,
            chapterCoReadAnnotations = chapterCoReadAnnotations,
            coReadEnabled = coReadEnabled,
            customBgBitmap = customBgBitmap
        )
        return bmp
    }

    private fun drawPageSheet(
        canvas: Canvas,
        widthPx: Float,
        heightPx: Float,
        topMetaPx: Float,
        bottomMetaPx: Float,
        topStagePadPx: Float,
        horizontalPaddingPx: Float,
        page: LaidOutPage,
        bookTitle: String,
        progressPercent: Float,
        pageLabel: String,
        clockText: String,
        batteryPercent: Int?,
        liveMetadataOverlay: Boolean,
        typography: ReaderTypographyConfig,
        imageCache: Map<String, Bitmap>,
        context: Context,
        density: Float,
        scaledDensity: Float,
        chapterAnnotations: List<BookAnnotation>,
        chapterCoReadAnnotations: List<CoReadAnnotation>,
        coReadEnabled: Boolean,
        customBgBitmap: Bitmap?
    ) {
        val paper = typography.effectivePaper
        ReaderBackgroundDrawer.drawBackground(canvas, widthPx, heightPx, typography, customBgBitmap, density)

        val titleType = ReaderTypefaceProvider.titleTypeface(context, typography)
        if (page.plate != null) {
            drawPlate(canvas, widthPx, heightPx, page, imageCache, titleType)
            return
        }
        val bodyType = ReaderTypefaceProvider.bodyTypeface(context, typography)
        val quoteType by lazy(LazyThreadSafetyMode.NONE) { ReaderTypefaceProvider.quoteTypeface(context, typography) }

        // 自定义页眉，矢量与仿真页面共用同一原生元数据绘制器。
        drawHeaderMetadata(canvas, widthPx, topMetaPx, horizontalPaddingPx,
            page.chapterTitle, bookTitle, clockText, batteryPercent, typography, density, scaledDensity,
            includeStatic = true, includeLive = !liveMetadataOverlay)

        // 正文区
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = typography.fontSizeSp * scaledDensity
            typeface = bodyType
            color = typography.effectiveTextColor.toArgb()
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = typography.fontSizeSp * 1.32f * scaledDensity
            typeface = titleType
            color = paper.titleAccentColor.toArgb()
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
        val subHeadingPaint by lazy(LazyThreadSafetyMode.NONE) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = typography.fontSizeSp * 1.12f * scaledDensity
                typeface = titleType
                color = typography.effectiveTextColor.toArgb()
                textLocale = Locale.SIMPLIFIED_CHINESE
            }
        }
        val codePaint by lazy(LazyThreadSafetyMode.NONE) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = (typography.fontSizeSp * 0.84f * scaledDensity).coerceAtLeast(11f * scaledDensity)
                typeface = ReaderTypefaceProvider.monoTypeface()
                color = typography.effectiveTextColor.copy(alpha = 0.90f).toArgb()
                textLocale = Locale.SIMPLIFIED_CHINESE
            }
        }
        val codeBoxBgPaint by lazy(LazyThreadSafetyMode.NONE) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = paper.dividerColor.copy(alpha = if (paper.isDark) 0.45f else 0.36f).toArgb()
            }
        }
        val quotePaint by lazy(LazyThreadSafetyMode.NONE) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = typography.fontSizeSp * 0.96f * scaledDensity
                typeface = quoteType
                color = typography.effectiveQuoteColor.toArgb()
                textLocale = Locale.SIMPLIFIED_CHINESE
            }
        }
        val attrPaint by lazy(LazyThreadSafetyMode.NONE) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = typography.fontSizeSp * 0.93f * scaledDensity
                typeface = quoteType
                color = typography.effectiveQuoteColor.toArgb()
                textLocale = Locale.SIMPLIFIED_CHINESE
            }
        }
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = paper.footnoteBgColor.toArgb()
        }
        val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = paper.footnoteTextColor.toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = paper.titleAccentColor.copy(alpha = 0.72f).toArgb()
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
            color = paper.dividerColor.toArgb()
        }

        canvas.save()
        canvas.translate(0f, topMetaPx + topStagePadPx)

        AnnotationCanvasDrawer.drawHighlightsBackground(
            canvas, page, chapterAnnotations, paper, density, chapterCoReadAnnotations, coReadEnabled
        )

        for (box in page.codeBoxes) {
            val r = 8f * density
            canvas.drawRoundRect(box.rect, r, r, codeBoxBgPaint)
        }

        for (div in page.dividers) {
            canvas.drawLine(div.startX, div.y, div.endX, div.y, dividerPaint)
        }

        for (img in page.images) {
            val bmp = imageCache[img.zipEntryPath] ?: continue
            val scale = minOf(
                img.destRect.width() / bmp.width.toFloat(),
                img.destRect.height() / bmp.height.toFloat()
            )
            val dw = bmp.width * scale
            val dh = bmp.height * scale
            val left = img.destRect.left + (img.destRect.width() - dw) / 2f
            val top = img.destRect.top + (img.destRect.height() - dh) / 2f
            canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))
        }

        for (line in page.lines) {
            if (line.showTitleAccentBar && line.accentBarRect != null) {
                val r = 2f * density
                canvas.drawRoundRect(line.accentBarRect, r, r, barPaint)
            }
            val paint = when (line.kind) {
                LineKind.CHAPTER_TITLE -> titlePaint
                LineKind.SUB_HEADING -> subHeadingPaint
                LineKind.BODY, LineKind.LIST_ITEM -> bodyPaint
                LineKind.QUOTE -> quotePaint
                LineKind.ATTRIBUTION -> attrPaint
                LineKind.CODE -> codePaint
            }
            val txt = line.text
            for (i in txt.indices) {
                val end = line.glyphEndAt(i)
                if (txt[i] == '\uFFFC' || end <= i) continue
                canvas.drawText(txt, i, end, line.charXs[i], line.baselineY, paint)
            }
            for (badge in line.badges) {
                canvas.drawCircle(badge.centerX, badge.centerY, badge.radius, badgeBgPaint)
                badgeTextPaint.textSize = badge.radius * 1.18f
                val fm = badgeTextPaint.fontMetrics
                val ty = badge.centerY - (fm.ascent + fm.descent) / 2f
                canvas.drawText("注", badge.centerX, ty, badgeTextPaint)
            }
        }

        drawLinks(canvas, page, paper.titleAccentColor.copy(alpha = .60f).toArgb(), density)
        AnnotationCanvasDrawer.drawHighlightsForeground(
            canvas, page, chapterAnnotations, paper, density, chapterCoReadAnnotations, coReadEnabled
        )
        canvas.restore()

        // 自定义页脚
        drawFooterMetadata(canvas, widthPx, heightPx, bottomMetaPx, horizontalPaddingPx,
            page.chapterTitle, progressPercent, pageLabel, clockText, batteryPercent, typography, density, scaledDensity,
            includeStatic = true, includeLive = !liveMetadataOverlay)
    }

    /** Native header baseline and slot widths are identical for vector pages and snapshots. */
    internal fun drawHeaderMetadata(
        canvas: Canvas, widthPx: Float, topMetaPx: Float, horizontalPaddingPx: Float,
        chapterTitle: String, bookTitle: String, clockText: String, batteryPercent: Int?,
        typography: ReaderTypographyConfig, density: Float, scaledDensity: Float,
        includeStatic: Boolean = true, includeLive: Boolean = true
    ) {
        if (!typography.showHeader) return
        if (!includeStatic && (!includeLive ||
            (typography.headerLeft != HeaderSlot.TIME && typography.headerLeft != HeaderSlot.BATTERY &&
                typography.headerRight != HeaderSlot.TIME && typography.headerRight != HeaderSlot.BATTERY))) return
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11.5f * scaledDensity
            typeface = Typeface.SANS_SERIF
            color = typography.effectiveMutedColor.toArgb()
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
        val baseline = (topMetaPx - 5f * density + typography.headerOffsetDp * density)
            .coerceAtLeast(-paint.ascent() + density)
            .coerceAtMost(topMetaPx + 5f * density - paint.descent())
        val span = (widthPx - horizontalPaddingPx * 2f).coerceAtLeast(1f)
        fun drawSlot(slot: HeaderSlot, x: Float, maxWidth: Float) {
            if (slot == HeaderSlot.BATTERY) {
                if (includeLive) ReaderBatteryGauge.draw(canvas, batteryPercent, x, baseline, paint, maxWidth)
                return
            }
            val text = when (slot) {
                HeaderSlot.CHAPTER -> chapterTitle.takeIf { includeStatic }
                HeaderSlot.BOOK -> bookTitle.takeIf { includeStatic }
                HeaderSlot.TIME -> clockText.takeIf { includeLive }
                else -> null
            }
            if (!text.isNullOrEmpty()) canvas.drawText(ellipsizeText(text, paint, maxWidth), x, baseline, paint)
        }
        drawSlot(typography.headerLeft, horizontalPaddingPx, span * .64f)
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = 11f * scaledDensity
        drawSlot(typography.headerRight, widthPx - horizontalPaddingPx, span * .32f)
    }

    /** Each complete icon + number group is anchored left, exactly centered, or right. */
    internal fun drawFooterMetadata(
        canvas: Canvas, widthPx: Float, heightPx: Float, bottomMetaPx: Float, horizontalPaddingPx: Float,
        chapterTitle: String, progressPercent: Float, pageLabel: String, clockText: String, batteryPercent: Int?,
        typography: ReaderTypographyConfig, density: Float, scaledDensity: Float,
        includeStatic: Boolean = true, includeLive: Boolean = true
    ) {
        if (!typography.showFooter) return
        fun isLive(slot: FooterSlot) = slot == FooterSlot.TIME || slot == FooterSlot.BATTERY
        if (!includeStatic && (!includeLive ||
            (!isLive(typography.footerLeft) && !isLive(typography.footerCenter) && !isLive(typography.footerRight)))) return
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11f * scaledDensity
            typeface = Typeface.SANS_SERIF
            color = typography.effectiveMutedColor.toArgb()
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
        val fm = paint.fontMetrics
        val baseline = (heightPx - bottomMetaPx / 2f - (fm.ascent + fm.descent) / 2f +
            typography.footerOffsetDp * density)
            .coerceAtLeast(heightPx - bottomMetaPx - 5f * density - fm.ascent)
            .coerceAtMost(heightPx - fm.descent - density)
        val span = (widthPx - horizontalPaddingPx * 2f).coerceAtLeast(1f)
        fun drawSlot(slot: FooterSlot, x: Float, alignment: Paint.Align) {
            paint.textAlign = alignment
            if (slot == FooterSlot.BATTERY) {
                if (includeLive) ReaderBatteryGauge.draw(canvas, batteryPercent, x, baseline, paint, span * .32f)
                return
            }
            val text = when (slot) {
                FooterSlot.PERCENT -> if (includeStatic) String.format(Locale.US, "%.1f%%", progressPercent) else null
                FooterSlot.PAGE -> pageLabel.takeIf { includeStatic }
                FooterSlot.TIME -> clockText.takeIf { includeLive }
                FooterSlot.CHAPTER -> chapterTitle.takeIf { includeStatic }
                else -> null
            }
            // Keep each metadata item in its own slot; a long chapter name must
            // not overrun the neighboring battery icon or its numeric caption.
            if (!text.isNullOrEmpty()) canvas.drawText(ellipsizeText(text, paint, span * .32f), x, baseline, paint)
        }
        drawSlot(typography.footerLeft, horizontalPaddingPx, Paint.Align.LEFT)
        drawSlot(typography.footerCenter, widthPx / 2f, Paint.Align.CENTER)
        drawSlot(typography.footerRight, widthPx - horizontalPaddingPx, Paint.Align.RIGHT)
    }

    /** Clock/battery are drawn as a small live overlay on a settled curl page.
     * Neither a battery broadcast nor a minute tick regenerates full page textures. */
    fun drawLiveMetadata(
        canvas: Canvas, widthPx: Float, heightPx: Float, topMetaPx: Float, bottomMetaPx: Float,
        horizontalPaddingPx: Float, clockText: String, batteryPercent: Int?,
        typography: ReaderTypographyConfig, density: Float, scaledDensity: Float
    ) {
        drawHeaderMetadata(canvas, widthPx, topMetaPx, horizontalPaddingPx, "", "", clockText,
            batteryPercent, typography, density, scaledDensity, includeStatic = false)
        drawFooterMetadata(canvas, widthPx, heightPx, bottomMetaPx, horizontalPaddingPx,
            "", 0f, "", clockText, batteryPercent, typography, density, scaledDensity, includeStatic = false)
    }

    private fun ellipsizeText(text: String, paint: TextPaint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var end = text.length
        while (end > 1 && paint.measureText(text, 0, end) + paint.measureText("…") > maxW) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}

enum class CurlDirection {
    NONE,
    NEXT,
    PREV
}

private data class CurlGeometry(
    val aX: Float, val aY: Float,
    val fX: Float, val fY: Float,
    val eX: Float, val eY: Float,
    val hX: Float, val hY: Float,
    val cX: Float, val cY: Float,
    val jX: Float, val jY: Float,
    val bX: Float, val bY: Float,
    val kX: Float, val kY: Float,
    val dX: Float, val dY: Float,
    val iX: Float, val iY: Float,
    val m2X: Float, val m2Y: Float,
    val n2X: Float, val n2Y: Float
)

/**
 * 真 3D 双贝塞尔仿真翻页几何与绘制器：
 * - 书脊锚点防扯断（cX >= 0f 自动等比回收 A）
 * - 三层严丝合缝裁剪（平面当前页 A / 露出下一页 B + 动态投影 / 卷起背面 C）
 * - 背面文字镜像反射透印矩阵（沿折痕轴 E→H 对称翻转，模拟真实薄纸微透）
 * - 圆柱面折痕高光与渐变阴影（模拟纸张弯曲受光）
 */
/**
 * The fold's two lighting ramps keep exactly the original normalized stops and
 * orientation. Only the affine draw transform and opacity change per frame.
 * Keeping the shaders immutable avoids rebuilding native gradients and short-lived
 * color/stop arrays during every drag sample or settling frame.
 */
internal class CurlLightingGradient {
    private val transform = Matrix()
    private val inverse = Matrix()
    private val matrixValues = FloatArray(9)
    private val bounds = RectF()

    private fun lightingPaint(colors: IntArray, positions: FloatArray) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 1f, 0f, colors, positions, Shader.TileMode.CLAMP)
    }

    private val cast = lightingPaint(
        intArrayOf(Color.BLACK, Color.argb(107, 0, 0, 0), Color.TRANSPARENT),
        floatArrayOf(0f, .36f, 1f)
    )
    private val lightSheen = lightingPaint(
        intArrayOf(Color.argb(51, 0, 0, 0), Color.argb(112, 255, 252, 246),
            Color.TRANSPARENT, Color.argb(26, 0, 0, 0)),
        floatArrayOf(0f, .18f, .56f, 1f)
    )
    private val darkSheen = lightingPaint(
        intArrayOf(Color.argb(107, 0, 0, 0), Color.argb(36, 255, 252, 246),
            Color.TRANSPARENT, Color.argb(56, 0, 0, 0)),
        floatArrayOf(0f, .18f, .56f, 1f)
    )

    fun drawCast(canvas: Canvas, width: Float, height: Float,
                 startX: Float, startY: Float, endX: Float, endY: Float, alpha: Int) {
        draw(canvas, width, height, startX, startY, endX, endY, cast, alpha)
    }

    fun drawSheen(canvas: Canvas, width: Float, height: Float,
                  startX: Float, startY: Float, endX: Float, endY: Float,
                  dark: Boolean, shadowFade: Float) {
        draw(canvas, width, height, startX, startY, endX, endY,
            if (dark) darkSheen else lightSheen, (shadowFade * 255f).roundToInt().coerceIn(0, 255))
    }

    private fun draw(canvas: Canvas, width: Float, height: Float,
                     x0: Float, y0: Float, x1: Float, y1: Float, paint: Paint, alpha: Int) {
        if (alpha == 0) return
        val dx = x1 - x0
        val dy = y1 - y0
        // A unit gradient originally points along +X; this matrix maps that axis
        // directly onto the original start→end segment, and its Y axis perpendicular.
        matrixValues[0] = dx; matrixValues[1] = -dy; matrixValues[2] = x0
        matrixValues[3] = dy; matrixValues[4] = dx; matrixValues[5] = y0
        matrixValues[6] = 0f; matrixValues[7] = 0f; matrixValues[8] = 1f
        transform.setValues(matrixValues)
        if (!transform.invert(inverse)) return
        bounds.set(0f, 0f, width, height)
        inverse.mapRect(bounds)
        paint.alpha = alpha
        // Clip in the original page coordinates before changing the draw matrix.
        // The inverse rectangle is the bounding box of the whole page in gradient
        // coordinates, so it fully covers the existing fold/path clip.
        val save = canvas.save()
        try {
            canvas.clipRect(0f, 0f, width, height)
            canvas.concat(transform)
            canvas.drawRect(bounds, paint)
        } finally {
            canvas.restoreToCount(save)
        }
    }
}

class PageCurlRenderer {
    private val pathFoldAndNext = Path()
    private val pathBackFace = Path()
    private val pathLipShadow = Path()
    private val reflectMatrix = Matrix()
    private val reflectValues = FloatArray(9)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val bleedPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val backFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lighting = CurlLightingGradient()
    private val lipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun drawCurledPage(
        canvas: Canvas,
        width: Float,
        height: Float,
        touchX: Float,
        touchY: Float,
        cornerY: Float,
        topBitmap: Bitmap,
        bottomBitmap: Bitmap,
        paper: PaperTheme,
        density: Float,
        clampSpine: Boolean = true
    ) {
        // 折痕越过左侧书脊（约 -0.82W ~ -0.94W）后直接画 bottomBitmap，消除死区与闪烁
        if (touchX <= -width * 0.94f) {
            canvas.drawBitmap(bottomBitmap, 0f, 0f, bmpPaint)
            return
        }
        if (touchX >= width - 2f) {
            canvas.drawBitmap(topBitmap, 0f, 0f, bmpPaint)
            return
        }

        val geom = computeGeometry(touchX, touchY, width, height, cornerY, clampSpine) ?: run {
            canvas.drawBitmap(topBitmap, 0f, 0f, bmpPaint)
            return
        }

        // 折角深度（用于动态阴影宽度与两端平滑淡出，消除首尾跳变）
        val foldDist = hypot(geom.fX - geom.aX, geom.fY - geom.aY)
        val diag = hypot(width, height).coerceAtLeast(1f)
        val edgeFadeRight = ((width - touchX) / (width * 0.08f)).coerceIn(0f, 1f)
        val edgeFadeLeft = ((touchX + width * 0.94f) / (width * 0.16f)).coerceIn(0f, 1f)
        val shadowFade = minOf(edgeFadeRight, edgeFadeLeft) *
            (foldDist / (diag * 0.06f)).coerceIn(0f, 1f)

        // 构建两条核心裁剪路径
        pathFoldAndNext.reset()
        pathFoldAndNext.moveTo(geom.cX, geom.cY)
        pathFoldAndNext.quadTo(geom.eX, geom.eY, geom.bX, geom.bY)
        pathFoldAndNext.lineTo(geom.aX, geom.aY)
        pathFoldAndNext.lineTo(geom.kX, geom.kY)
        pathFoldAndNext.quadTo(geom.hX, geom.hY, geom.jX, geom.jY)
        pathFoldAndNext.lineTo(geom.fX, geom.fY)
        pathFoldAndNext.close()

        pathBackFace.reset()
        pathBackFace.moveTo(geom.aX, geom.aY)
        pathBackFace.lineTo(geom.bX, geom.bY)
        pathBackFace.quadTo(geom.m2X, geom.m2Y, geom.dX, geom.dY)
        pathBackFace.lineTo(geom.iX, geom.iY)
        pathBackFace.quadTo(geom.n2X, geom.n2Y, geom.kX, geom.kY)
        pathBackFace.close()

        // 折痕方向向量（用于投影与圆柱面高光法线）
        val dirX = geom.iX - geom.dX
        val dirY = geom.iY - geom.dY
        val dirLen = hypot(dirX, dirY).coerceAtLeast(1f)
        var nx = -dirY / dirLen
        var ny = dirX / dirLen
        val midDIX = (geom.dX + geom.iX) * 0.5f
        val midDIY = (geom.dY + geom.iY) * 0.5f
        // 确保法向量指向角 F（即投影落向下一页 B）
        if ((geom.fX - midDIX) * nx + (geom.fY - midDIY) * ny < 0f) {
            nx = -nx
            ny = -ny
        }

        // ===== Layer 1: 平面未翻起当前页（Region A）=====
        canvas.save()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            canvas.clipOutPath(pathFoldAndNext)
        }
        canvas.drawBitmap(topBitmap, 0f, 0f, bmpPaint)
        canvas.restore()

        // ===== Layer 2: 露出的下一页（Region B）+ 动态折痕投影 =====
        canvas.save()
        canvas.clipPath(pathFoldAndNext)
        canvas.drawBitmap(bottomBitmap, 0f, 0f, bmpPaint)

        // 下一页投射阴影（紧贴折痕 D-I 向角 F 渐变衰减）
        val castW = (foldDist * 0.16f).coerceIn(18f * density, 62f * density)
        val castAlpha = ((if (paper.isDark) 0.56f else 0.28f) * shadowFade * 255f).roundToInt().coerceIn(0, 200)
        if (castAlpha > 2) {
            lighting.drawCast(canvas, width, height,
                midDIX - nx * 4f * density, midDIY - ny * 4f * density,
                midDIX + nx * castW, midDIY + ny * castW, castAlpha)
        }

        // ===== Layer 3: 卷起书页背面（Region C）+ 镜像文字透印 + 圆柱面高光 =====
        canvas.save()
        canvas.clipPath(pathBackFace)

        backFillPaint.color = paper.backFaceColor.toArgb()
        canvas.drawRect(0f, 0f, width, height, backFillPaint)

        // 精确沿折痕轴 E -> H 构造 2D 镜像反射矩阵，把 topBitmap 淡淡透印到纸背
        val axisDx = geom.hX - geom.eX
        val axisDy = geom.hY - geom.eY
        val axisLen = hypot(axisDx, axisDy)
        if (axisLen > 2f) {
            val ux = axisDx / axisLen
            val uy = axisDy / axisLen
            val m00 = ux * ux - uy * uy
            val m01 = 2f * ux * uy
            val m11 = uy * uy - ux * ux
            reflectValues[0] = m00
            reflectValues[1] = m01
            reflectValues[2] = geom.eX * (1f - m00) - geom.eY * m01
            reflectValues[3] = m01
            reflectValues[4] = m11
            reflectValues[5] = geom.eY * (1f - m11) - geom.eX * m01
            reflectValues[6] = 0f
            reflectValues[7] = 0f
            reflectValues[8] = 1f
            reflectMatrix.setValues(reflectValues)

            bleedPaint.alpha = if (paper.isDark) 28 else 38
            canvas.drawBitmap(topBitmap, reflectMatrix, bleedPaint)
        }

        // 圆柱面高光与折痕阴影（从折痕 D-I 向卷角尖端 A 渐变）
        val tipDist = ((geom.aX - midDIX) * (-nx) + (geom.aY - midDIY) * (-ny))
            .coerceAtLeast(24f * density)
        lighting.drawSheen(canvas, width, height, midDIX, midDIY,
            midDIX - nx * tipDist, midDIY - ny * tipDist, paper.isDark, shadowFade)

        canvas.restore() // 结束 Region C
        canvas.restore() // 结束 Region B

        // ===== Layer 4: 当前页翻起边缘的极细立体投影 =====
        val lipAlpha = ((if (paper.isDark) 0.36f else 0.14f) * shadowFade * 255f).roundToInt().coerceIn(0, 140)
        if (lipAlpha > 2) {
            pathLipShadow.reset()
            pathLipShadow.moveTo(geom.cX, geom.cY)
            pathLipShadow.quadTo(geom.eX, geom.eY, geom.bX, geom.bY)
            pathLipShadow.moveTo(geom.jX, geom.jY)
            pathLipShadow.quadTo(geom.hX, geom.hY, geom.kX, geom.kY)
            lipPaint.strokeWidth = 3.5f * density
            lipPaint.color = Color.argb(lipAlpha, 0, 0, 0)
            canvas.drawPath(pathLipShadow, lipPaint)
        }
    }

    private fun computeGeometry(
        rawTouchX: Float,
        rawTouchY: Float,
        width: Float,
        height: Float,
        cornerY: Float,
        clampSpine: Boolean
    ): CurlGeometry? {
        val fX = width
        val fY = cornerY
        var aX = rawTouchX.coerceIn(-width * 1.35f, width - 1f)
        var aY = if (fY > height * 0.5f) {
            rawTouchY.coerceIn(1f, height - 10f)
        } else {
            rawTouchY.coerceIn(10f, height - 1f)
        }

        if (hypot(fX - aX, fY - aY) < 4f) return null

        fun calcFromA(ax: Float, ay: Float): Pair<FloatArray, Boolean> {
            val gx = (ax + fX) * 0.5f
            val gy = (ay + fY) * 0.5f
            val fgX = (fX - gx).let { if (abs(it) < 0.5f) 0.5f else it }
            val fgY = (fY - gy).let { if (abs(it) < 0.5f) 0.5f else it }
            val ex = gx - (fgY * fgY) / fgX
            val ey = fY
            val hx = fX
            val hy = gy - (fgX * fgX) / fgY
            val cx = ex - (fX - ex) * 0.5f
            val cy = fY
            val jx = fX
            val jy = hy - (fY - hy) * 0.5f
            return floatArrayOf(ex, ey, hx, hy, cx, cy, jx, jy) to (cx < 0f)
        }

        var (pts, spineClipped) = calcFromA(aX, aY)

        // 仅在手指实时拖拽时启用书脊锚点约束；松手离场动画允许顺畅滚出屏幕左侧，彻底杜绝收尾回弹闪烁
        if (clampSpine && spineClipped) {
            var lo = 0f
            var hi = 1f
            val origDx = aX - fX
            val origDy = aY - fY
            repeat(12) {
                val mid = (lo + hi) * 0.5f
                val testX = fX + origDx * mid
                val testY = (fY + origDy * mid).let {
                    if (fY > height * 0.5f) it.coerceAtMost(fY - 6f) else it.coerceAtLeast(fY + 6f)
                }
                val (testPts, clipped) = calcFromA(testX, testY)
                if (clipped) {
                    hi = mid
                } else {
                    lo = mid
                    aX = testX
                    aY = testY
                    pts = testPts
                }
            }
        }

        val eX = pts[0]
        val eY = pts[1]
        val hX = pts[2]
        val hY = pts[3]
        val cX = pts[4]
        val cY = pts[5]
        val jX = pts[6]
        val jY = pts[7]

        val b = intersect(aX, aY, eX, eY, cX, cY, jX, jY)
        val k = intersect(aX, aY, hX, hY, cX, cY, jX, jY)

        val dX = ((cX + b.first) * 0.5f + eX) * 0.5f
        val dY = ((cY + b.second) * 0.5f + eY) * 0.5f
        val iX = ((jX + k.first) * 0.5f + hX) * 0.5f
        val iY = ((jY + k.second) * 0.5f + hY) * 0.5f
        val m2X = (eX + b.first) * 0.5f
        val m2Y = (eY + b.second) * 0.5f
        val n2X = (hX + k.first) * 0.5f
        val n2Y = (hY + k.second) * 0.5f

        // 防止 NaN / Infinity
        val all = floatArrayOf(aX, aY, eX, eY, hX, hY, cX, cY, jX, jY, b.first, b.second, k.first, k.second, dX, dY, iX, iY)
        if (all.any { !it.isFinite() }) return null

        return CurlGeometry(
            aX = aX, aY = aY,
            fX = fX, fY = fY,
            eX = eX, eY = eY,
            hX = hX, hY = hY,
            cX = cX, cY = cY,
            jX = jX, jY = jY,
            bX = b.first, bY = b.second,
            kX = k.first, kY = k.second,
            dX = dX, dY = dY,
            iX = iX, iY = iY,
            m2X = m2X, m2Y = m2Y,
            n2X = n2X, n2Y = n2Y
        )
    }

    private fun intersect(
        x1: Float, y1: Float, x2: Float, y2: Float,
        x3: Float, y3: Float, x4: Float, y4: Float
    ): Pair<Float, Float> {
        val denom = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4)
        if (abs(denom) < 1e-4f) {
            return (x2 + x3) * 0.5f to (y2 + y3) * 0.5f
        }
        val t1 = x1 * y2 - y1 * x2
        val t2 = x3 * y4 - y3 * x4
        val px = (t1 * (x3 - x4) - (x1 - x2) * t2) / denom
        val py = (t1 * (y3 - y4) - (y1 - y2) * t2) / denom
        return px to py
    }
}
