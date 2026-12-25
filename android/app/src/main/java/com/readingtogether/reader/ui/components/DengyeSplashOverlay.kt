package com.readingtogether.reader.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 现代主义「断层折页 / Deconstructed Folio」双模式开屏动画（与 App 图标 1:1 同源）：
 * 1. 0–260ms：垂直中轴细线由中心切开，上下角十字对位准星干脆显现
 * 2. 120–620ms：左右分解页块自中轴向外展开并反向错位剪切；国际橙色标落入中缝
 * 3. 420–840ms：遮罩上浮揭示「灯 页」与 Monospace 宽字距副标
 * 4. 1040–1380ms：整幕利落抬升溶散，平滑承接主界面
 */
@Composable
fun DengyeSplashOverlay(
    isDark: Boolean,
    onProgressChanged: (exitProgress: Float) -> Unit,
    onFinished: () -> Unit
) {
    val easeSharp = remember { CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f) }

    val axisCut = remember { Animatable(0f) }
    val folioSplit = remember { Animatable(0f) }
    val markDrop = remember { Animatable(0f) }
    val wordmark = remember { Animatable(0f) }
    val exitLift = remember { Animatable(0f) }

    // 双套现代主义配色：浅色（美术馆素白）/ 深色（黑曜暗房）
    val bgColor = if (isDark) Color(0xFF0B0C0E) else Color(0xFFF4F4F1)
    val gridColor = if (isDark) Color(0x1EFFFFFF) else Color(0x1A111214)
    val tickColor = if (isDark) Color(0x45FFFFFF) else Color(0x3D111214)
    val leftPageTop = if (isDark) Color(0xFFF4F3EE) else Color(0xFF1A1C21)
    val leftPageBot = if (isDark) Color(0xFFE2E0D8) else Color(0xFF0E0F12)
    val rightPageTop = if (isDark) Color(0xFF9EA3AE) else Color(0xFF8C9099)
    val rightPageBot = if (isDark) Color(0xFF727782) else Color(0xFF686C75)
    val foldEdgeColor = if (isDark) Color(0xFF565B66) else Color(0xFF4D5159)
    val accentBar = if (isDark) Color(0xFFF05A40) else Color(0xFFD63E26)
    val titleColor = if (isDark) Color(0xFFF2F1EC) else Color(0xFF111214)
    val subColor = if (isDark) Color(0x88F2F1EC) else Color(0x7A111214)

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { axisCut.animateTo(1f, tween(260, easing = easeSharp)) }
            launch {
                delay(120)
                folioSplit.animateTo(1f, tween(500, easing = easeSharp))
            }
            launch {
                delay(280)
                markDrop.animateTo(1f, tween(340, easing = easeSharp))
            }
            launch {
                delay(420)
                wordmark.animateTo(1f, tween(420, easing = easeSharp))
            }
        }
        delay(200)
        exitLift.animateTo(1f, tween(340, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))) {
            onProgressChanged(value)
        }
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = 1f - exitLift.value
                translationY = -exitLift.value * 24.dp.toPx()
            }
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onProgressChanged(1f)
                onFinished()
            },
        contentAlignment = Alignment.Center
    ) {
        // 建筑对位中轴细线与四角十字准星
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cut = axisCut.value
            if (cut > 0.001f) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val halfH = cy * cut
                drawLine(
                    color = gridColor,
                    start = Offset(cx, cy - halfH),
                    end = Offset(cx, cy + halfH),
                    strokeWidth = 0.75.dp.toPx()
                )

                val tickLen = 9.dp.toPx() * cut
                val padX = 28.dp.toPx()
                val padTop = 58.dp.toPx()
                val padBot = size.height - 58.dp.toPx()
                val tw = 0.8.dp.toPx()
                listOf(
                    Offset(padX, padTop),
                    Offset(size.width - padX, padTop),
                    Offset(padX, padBot),
                    Offset(size.width - padX, padBot)
                ).forEach { pt ->
                    drawLine(tickColor, Offset(pt.x - tickLen, pt.y), Offset(pt.x + tickLen, pt.y), tw)
                    drawLine(tickColor, Offset(pt.x, pt.y - tickLen), Offset(pt.x, pt.y + tickLen), tw)
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 与图标 1:1 对应的断层折页几何标记
            Canvas(modifier = Modifier.size(148.dp)) {
                val u = size.width / 108f
                val split = folioSplit.value
                val mark = markDrop.value

                if (split > 0.005f) {
                    val leftW = 23f * split
                    val rightW = 23f * split
                    val shearY = 5f * split

                    // 左块（从 x=51 向左展开并上移）
                    val leftRight = 51f
                    val leftLeft = leftRight - leftW
                    val leftTop = 29f - shearY
                    val leftBot = leftTop + 50f
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(leftPageTop, leftPageBot),
                            start = Offset(leftLeft * u, leftTop * u),
                            end = Offset(leftRight * u, leftBot * u)
                        ),
                        topLeft = Offset(leftLeft * u, leftTop * u),
                        size = Size((leftRight - leftLeft) * u, (leftBot - leftTop) * u),
                        cornerRadius = CornerRadius(2f * u)
                    )

                    // 右块（从 x=57 向右展开并下移，带斜切折角）
                    val rLeft = 57f
                    val rRight = rLeft + rightW
                    val rTop = 29f + shearY
                    val rBot = rTop + 50f
                    val bevel = 7.5f * split
                    val rightPath = Path().apply {
                        moveTo((rLeft + 2f) * u, rTop * u)
                        lineTo((rRight - bevel) * u, rTop * u)
                        lineTo(rRight * u, (rTop + bevel) * u)
                        lineTo(rRight * u, (rBot - 2f) * u)
                        quadraticTo(rRight * u, rBot * u, (rRight - 2f) * u, rBot * u)
                        lineTo((rLeft + 2f) * u, rBot * u)
                        quadraticTo(rLeft * u, rBot * u, rLeft * u, (rBot - 2f) * u)
                        lineTo(rLeft * u, (rTop + 2f) * u)
                        quadraticTo(rLeft * u, rTop * u, (rLeft + 2f) * u, rTop * u)
                        close()
                    }
                    drawPath(
                        path = rightPath,
                        brush = Brush.linearGradient(
                            colors = listOf(rightPageTop, rightPageBot),
                            start = Offset(rLeft * u, rTop * u),
                            end = Offset(rRight * u, rBot * u)
                        )
                    )

                    if (bevel > 1.2f) {
                        val foldTri = Path().apply {
                            moveTo((rRight - bevel) * u, rTop * u)
                            lineTo((rRight - bevel) * u, (rTop + bevel) * u)
                            lineTo(rRight * u, (rTop + bevel) * u)
                            close()
                        }
                        drawPath(foldTri, color = foldEdgeColor, alpha = split)
                    }
                }

                // 中缝国际橙矩形色标（干脆落位）
                if (mark > 0.005f) {
                    val mTop = 42f - (1f - mark) * 14f
                    val mH = 14f * (0.4f + 0.6f * mark)
                    drawRect(
                        color = accentBar.copy(alpha = mark),
                        topLeft = Offset(51f * u, mTop * u),
                        size = Size(6f * u, mH * u)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 遮罩上浮排印揭示
            Box(modifier = Modifier.clipToBounds()) {
                Text(
                    text = "灯 页",
                    color = titleColor,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    letterSpacing = 9.sp,
                    modifier = Modifier.graphicsLayer {
                        val w = wordmark.value
                        translationY = (1f - w) * 32.dp.toPx()
                        alpha = w
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .width(28.dp * wordmark.value)
                    .height(1.2.dp)
                    .background(accentBar)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "DENGYE  /  MODERN READING",
                color = subColor,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.2.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmark.value
                    translationY = (1f - wordmark.value) * 8.dp.toPx()
                }
            )
        }
    }
}
