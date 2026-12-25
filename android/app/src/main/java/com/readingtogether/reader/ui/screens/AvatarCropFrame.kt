package com.readingtogether.reader.ui.screens

import kotlin.math.max

/** The preview and the exported 512px image share the same source-to-crop transform. */
internal data class AvatarCropFrame(val diameter: Float, val scale: Float, val dx: Float, val dy: Float) {
    companion object {
        fun fit(width: Int, height: Int, sourceWidth: Int, sourceHeight: Int, zoom: Float, panX: Float, panY: Float): AvatarCropFrame {
            val diameter = (minOf(width, height) * .84f).coerceAtLeast(1f)
            val scale = max(diameter / sourceWidth.coerceAtLeast(1), diameter / sourceHeight.coerceAtLeast(1)) * zoom.coerceIn(1f, 5f)
            val limitX = ((sourceWidth * scale - diameter) / 2).coerceAtLeast(0f)
            val limitY = ((sourceHeight * scale - diameter) / 2).coerceAtLeast(0f)
            return AvatarCropFrame(diameter, scale, panX.coerceIn(-limitX, limitX), panY.coerceIn(-limitY, limitY))
        }
    }
}
