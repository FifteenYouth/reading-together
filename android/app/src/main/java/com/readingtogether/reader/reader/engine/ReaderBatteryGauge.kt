package com.readingtogether.reader.reader.engine

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint

/** Native battery metadata, shared by vector pages, static snapshots and settled curl overlays. */
internal object ReaderBatteryGauge {
    internal data class Metrics(
        val width: Float,
        val scale: Float,
        val body: RectF,
        val terminal: RectF,
        val fill: RectF,
        val stroke: Float,
        val textX: Float,
        val text: String
    )

    /** Local coordinates are relative to the group's leading edge and text baseline. */
    fun measure(percent: Int?, paint: TextPaint, maxWidth: Float): Metrics? {
        if (percent == null || percent !in 0..100 || maxWidth <= 0f || !maxWidth.isFinite()) return null
        val em = paint.textSize
        if (em <= 0f || !em.isFinite()) return null
        val fm = paint.fontMetrics
        val centerY = (fm.ascent + fm.descent) * .5f
        val stroke = maxOf(.8f, em * .075f)
        val halfStroke = stroke / 2f
        val body = RectF(halfStroke, centerY - em * .37f, em * 1.46f - halfStroke, centerY + em * .37f)
        val terminal = RectF(body.right + halfStroke + em * .075f, centerY - em * .16f,
            body.right + halfStroke + em * .19f, centerY + em * .16f)
        val inset = halfStroke + em * .085f
        val fullInnerRight = (body.right - inset).coerceAtLeast(body.left + inset)
        val fillLeft = body.left + inset
        val fill = RectF(fillLeft, body.top + inset,
            fillLeft + (fullInnerRight - fillLeft) * (percent / 100f), body.bottom - inset)
        val text = "$percent%"
        val textX = terminal.right + em * .30f
        val naturalWidth = textX + paint.measureText(text)
        val scale = (maxWidth / naturalWidth).coerceAtMost(1f)
        return Metrics(naturalWidth * scale, scale, body, terminal, fill, stroke, textX, text)
    }

    /** The anchor refers to the entire glyph + numeric caption, not the text alone. */
    fun draw(canvas: Canvas, percent: Int?, x: Float, baseline: Float, paint: TextPaint, maxWidth: Float) {
        val metrics = measure(percent, paint, maxWidth) ?: return
        val left = when (paint.textAlign) {
            Paint.Align.CENTER -> x - metrics.width / 2f
            Paint.Align.RIGHT -> x - metrics.width
            else -> x
        }
        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = paint.color
            strokeWidth = metrics.stroke
            style = Paint.Style.STROKE
        }
        val captionPaint = TextPaint(paint).apply { textAlign = Paint.Align.LEFT }
        canvas.save()
        try {
            canvas.translate(left, baseline)
            canvas.scale(metrics.scale, metrics.scale)
            val shellRadius = metrics.body.height() * .27f
            canvas.drawRoundRect(metrics.body, shellRadius, shellRadius, iconPaint)
            iconPaint.style = Paint.Style.FILL
            val terminalRadius = metrics.terminal.width() * .5f
            canvas.drawRoundRect(metrics.terminal, terminalRadius, terminalRadius, iconPaint)
            if (metrics.fill.width() > 0f && metrics.fill.height() > 0f) {
                val fillRadius = minOf(metrics.fill.height() * .22f, metrics.fill.width() * .5f)
                canvas.drawRoundRect(metrics.fill, fillRadius, fillRadius, iconPaint)
            }
            canvas.drawText(metrics.text, metrics.textX, 0f, captionPaint)
        } finally { canvas.restore() }
    }
}
