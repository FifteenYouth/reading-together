package com.readingtogether.reader.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 与新 Icon 100% 同源的 4 拍丝滑开屏动画：
 * 1. 点灯（0–340ms）：水滴灯焰点亮，暖琥珀光晕轻盈舒展
 * 2. 展页（200–760ms）：灯火下方一道纸光平滑向两侧舒展为立体双页宣纸书，灯焰轻盈上浮
 * 3. 落款（520–920ms）：衬线字「灯 页」与斜体副标温柔浮现
 * 4. 溶散（1080–1420ms）：整幕微放大淡出，底层书架从 0.972 -> 1.0 同步呼吸显现
 */
@Composable
fun DengyeSplashOverlay(
    onProgressChanged: (exitProgress: Float) -> Unit,
    onFinished: () -> Unit
) {
    val easeApple = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }

    val flameAppear = remember { Animatable(0f) }
    val glowSpread = remember { Animatable(0f) }
    val bookOpen = remember { Animatable(0f) }
    val wordmark = remember { Animatable(0f) }
    val exitFade = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            // 第 1 拍：点灯与光晕舒展
            launch {
                flameAppear.animateTo(1f, tween(340, easing = easeApple))
            }
            launch {
                glowSpread.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
            }
            // 第 2 拍：纸光舒展成双页宣纸书
            launch {
                delay(180)
                bookOpen.animateTo(1f, tween(580, easing = easeApple))
            }
            // 第 3 拍：落款温柔浮现
            launch {
                delay(500)
                wordmark.animateTo(1f, tween(420, easing = easeApple))
            }
        }
        // 停留一拍欣赏定格图标
        delay(240)
        // 第 4 拍：丝滑溶散入场
        exitFade.animateTo(1f, tween(360, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))) {
            onProgressChanged(value)
        }
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = 1f - exitFade.value
                val s = 1f + 0.055f * exitFade.value
                scaleX = s
                scaleY = s
            }
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF252A36), Color(0xFF151820), Color(0xFF0E1015)),
                    radius = 1200f
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onProgressChanged(1f)
                onFinished()
            },
        contentAlignment = Alignment.Center
    ) {
        // 大幅环境暖琥珀光晕（随点灯舒展）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val g = glowSpread.value
            if (g > 0.001f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x52EBBE74).copy(alpha = 0.28f * g),
                            Color(0x28E0745A).copy(alpha = 0.14f * g),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.44f),
                        radius = size.width * (0.28f + 0.50f * g)
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.44f),
                    radius = size.width * (0.28f + 0.50f * g)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 与桌面 Icon 100% 同源的动态徽标画布
            Canvas(modifier = Modifier.size(168.dp)) {
                val u = size.width / 108f
                val open = bookOpen.value
                val fa = flameAppear.value

                // ---- 1. 宣纸双页（从书脊中心向两侧丝滑展开）----
                if (open > 0.01f) {
                    val wing = 23.5f * open
                    val lift = 5.5f * open
                    val topY = 49.5f - (1f - open) * 2.5f
                    val spineTopY = 51.2f + (1f - open) * 1.5f
                    val botY = 73.2f
                    val outerTopY = spineTopY - 3.7f * open
                    val outerBotY = botY - 2.8f * open

                    // 底部柔和暗影
                    val shadowPath = Path().apply {
                        moveTo((54f - wing - 1.2f) * u, (outerBotY + 3.2f) * u)
                        cubicTo(
                            (54f - wing * 0.58f) * u, (outerBotY - 1.2f) * u,
                            (54f - wing * 0.28f) * u, (botY - 0.5f) * u,
                            54f * u, (botY + 4.8f) * u
                        )
                        cubicTo(
                            (54f + wing * 0.28f) * u, (botY - 0.5f) * u,
                            (54f + wing * 0.58f) * u, (outerBotY - 1.2f) * u,
                            (54f + wing + 1.2f) * u, (outerBotY + 3.2f) * u
                        )
                        lineTo((54f + wing - 0.4f) * u, (outerBotY + 5.8f) * u)
                        cubicTo(
                            (54f + wing * 0.52f) * u, (outerBotY + 2.0f) * u,
                            (54f + wing * 0.24f) * u, (botY + 2.8f) * u,
                            54f * u, (botY + 7.2f) * u
                        )
                        cubicTo(
                            (54f - wing * 0.24f) * u, (botY + 2.8f) * u,
                            (54f - wing * 0.52f) * u, (outerBotY + 2.0f) * u,
                            (54f - wing + 0.4f) * u, (outerBotY + 5.8f) * u
                        )
                        close()
                    }
                    drawPath(shadowPath, Color(0x4D06070A).copy(alpha = 0.35f * open))

                    // 底层叠页厚度
                    val stackWing = wing + 1.5f * open
                    val stackPath = Path().apply {
                        moveTo((54f - stackWing) * u, (outerTopY + 2.4f) * u)
                        cubicTo(
                            (54f - stackWing * 0.62f) * u, (outerTopY - 2.4f) * u,
                            (54f - stackWing * 0.28f) * u, (topY - 0.6f) * u,
                            54f * u, (spineTopY + 2.0f) * u
                        )
                        cubicTo(
                            (54f + stackWing * 0.28f) * u, (topY - 0.6f) * u,
                            (54f + stackWing * 0.62f) * u, (outerTopY - 2.4f) * u,
                            (54f + stackWing) * u, (outerTopY + 2.4f) * u
                        )
                        lineTo((54f + stackWing) * u, (outerBotY + 2.8f) * u)
                        cubicTo(
                            (54f + stackWing * 0.62f) * u, (outerBotY - 1.8f) * u,
                            (54f + stackWing * 0.28f) * u, (botY - 0.6f) * u,
                            54f * u, (botY + 2.2f) * u
                        )
                        cubicTo(
                            (54f - stackWing * 0.28f) * u, (botY - 0.6f) * u,
                            (54f - stackWing * 0.62f) * u, (outerBotY - 1.8f) * u,
                            (54f - stackWing) * u, (outerBotY + 2.8f) * u
                        )
                        close()
                    }
                    drawPath(stackPath, Color(0xFF9A8F7D).copy(alpha = 0.52f * open))

                    // 左页宣纸（受灯火照耀内侧暖亮）
                    val leftPage = Path().apply {
                        moveTo((54f - wing) * u, outerTopY * u)
                        cubicTo(
                            (54f - wing * 0.62f) * u, (outerTopY - lift * 0.78f) * u,
                            (54f - wing * 0.28f) * u, (spineTopY - lift * 0.92f) * u,
                            54f * u, spineTopY * u
                        )
                        lineTo(54f * u, botY * u)
                        cubicTo(
                            (54f - wing * 0.28f) * u, (botY - lift * 0.96f) * u,
                            (54f - wing * 0.62f) * u, (outerBotY - lift * 0.75f) * u,
                            (54f - wing) * u, outerBotY * u
                        )
                        close()
                    }
                    drawPath(
                        path = leftPage,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFDCD0BB), Color(0xFFEDE3D1), Color(0xFFFFF8EA)),
                            start = Offset((54f - wing) * u, 64f * u),
                            end = Offset(54f * u, 52f * u)
                        ),
                        alpha = open
                    )

                    // 右页宣纸（镜像渐变）
                    val rightPage = Path().apply {
                        moveTo((54f + wing) * u, outerTopY * u)
                        cubicTo(
                            (54f + wing * 0.62f) * u, (outerTopY - lift * 0.78f) * u,
                            (54f + wing * 0.28f) * u, (spineTopY - lift * 0.92f) * u,
                            54f * u, spineTopY * u
                        )
                        lineTo(54f * u, botY * u)
                        cubicTo(
                            (54f + wing * 0.28f) * u, (botY - lift * 0.96f) * u,
                            (54f + wing * 0.62f) * u, (outerBotY - lift * 0.75f) * u,
                            (54f + wing) * u, outerBotY * u
                        )
                        close()
                    }
                    drawPath(
                        path = rightPage,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFD2C5AE), Color(0xFFE8DCCA), Color(0xFFFFF6E6)),
                            start = Offset((54f + wing) * u, 64f * u),
                            end = Offset(54f * u, 52f * u)
                        ),
                        alpha = open
                    )

                    // 顶部受光高光线 + 中缝折影
                    val rimPath = Path().apply {
                        moveTo((54f - wing) * u, outerTopY * u)
                        cubicTo(
                            (54f - wing * 0.62f) * u, (outerTopY - lift * 0.78f) * u,
                            (54f - wing * 0.28f) * u, (spineTopY - lift * 0.92f) * u,
                            54f * u, spineTopY * u
                        )
                        cubicTo(
                            (54f + wing * 0.28f) * u, (spineTopY - lift * 0.92f) * u,
                            (54f + wing * 0.62f) * u, (outerTopY - lift * 0.78f) * u,
                            (54f + wing) * u, outerTopY * u
                        )
                    }
                    drawPath(
                        rimPath,
                        Color(0xBFFFFFF6).copy(alpha = 0.75f * open),
                        style = Stroke(width = 0.9f * u, cap = StrokeCap.Round)
                    )
                    drawLine(
                        color = Color(0x4D5F4E3A).copy(alpha = 0.35f * open),
                        start = Offset(54f * u, spineTopY * u),
                        end = Offset(54f * u, botY * u),
                        strokeWidth = 1.0f * u,
                        cap = StrokeCap.Round
                    )

                    // 纸面极细文字刻痕（展页过半时温柔浮现）
                    val inkAlpha = ((open - 0.45f) / 0.55f).coerceIn(0f, 1f) * 0.26f
                    if (inkAlpha > 0.01f) {
                        val inkColor = Color(0xFF6B5A45).copy(alpha = inkAlpha)
                        val inkStroke = Stroke(width = 0.85f * u, cap = StrokeCap.Round)
                        val lines = Path().apply {
                            moveTo(36f * u, 53.5f * u)
                            quadraticTo(42.5f * u, 51.6f * u, 49.5f * u, 54.4f * u)
                            moveTo(36f * u, 58.8f * u)
                            quadraticTo(42.5f * u, 56.9f * u, 49.5f * u, 59.7f * u)
                            moveTo(36f * u, 64.1f * u)
                            quadraticTo(41.2f * u, 62.6f * u, 46.2f * u, 64.2f * u)

                            moveTo(58.5f * u, 54.4f * u)
                            quadraticTo(65.5f * u, 51.6f * u, 72f * u, 53.5f * u)
                            moveTo(58.5f * u, 59.7f * u)
                            quadraticTo(65.5f * u, 56.9f * u, 72f * u, 58.8f * u)
                            moveTo(58.5f * u, 64.8f * u)
                            quadraticTo(63.8f * u, 62.8f * u, 69.2f * u, 63.6f * u)
                        }
                        drawPath(lines, inkColor, style = inkStroke)
                    }
                }

                // ---- 2. 水滴灯焰（随展页轻盈上浮至黄金比例位置）----
                if (fa > 0.01f) {
                    val flameCenterOffsetY = (1f - open) * 9.5f
                    val flameScale = 0.55f + 0.45f * fa
                    val cx = 54f
                    val cy = 38.5f + flameCenterOffsetY

                    // 灯焰贴身暖光晕
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0x73F8D892).copy(alpha = 0.52f * fa),
                                Color(0x2BE0745A).copy(alpha = 0.22f * fa),
                                Color.Transparent
                            ),
                            center = Offset(cx * u, cy * u),
                            radius = (14.5f + 4.5f * glowSpread.value) * u
                        ),
                        center = Offset(cx * u, cy * u),
                        radius = (14.5f + 4.5f * glowSpread.value) * u
                    )

                    val fTop = cy - 11.3f * flameScale
                    val fBot = cy + 7.1f * flameScale
                    val fHalfW = 6.4f * flameScale
                    val fMidY = cy + 0.7f * flameScale

                    val flamePath = Path().apply {
                        moveTo(cx * u, fTop * u)
                        cubicTo(cx * u, fTop * u, (cx + fHalfW) * u, (fMidY - 4.4f * flameScale) * u, (cx + fHalfW) * u, fMidY * u)
                        cubicTo((cx + fHalfW) * u, (fMidY + 3.6f * flameScale) * u, (cx + fHalfW * 0.44f) * u, fBot * u, cx * u, fBot * u)
                        cubicTo((cx - fHalfW * 0.44f) * u, fBot * u, (cx - fHalfW) * u, (fMidY + 3.6f * flameScale) * u, (cx - fHalfW) * u, fMidY * u)
                        cubicTo((cx - fHalfW) * u, (fMidY - 4.4f * flameScale) * u, cx * u, fTop * u, cx * u, fTop * u)
                        close()
                    }
                    drawPath(
                        path = flamePath,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFBE4A6), Color(0xFFEBBE74), Color(0xFFE06D52)),
                            start = Offset(cx * u, fTop * u),
                            end = Offset(cx * u, fBot * u)
                        ),
                        alpha = fa
                    )

                    // 焰心微光
                    val cTop = cy - 4.3f * flameScale
                    val cBot = cy + 4.0f * flameScale
                    val cHalfW = 2.6f * flameScale
                    val cMidY = cy + 1.3f * flameScale
                    val corePath = Path().apply {
                        moveTo(cx * u, cTop * u)
                        cubicTo(cx * u, cTop * u, (cx + cHalfW) * u, (cMidY - 2f * flameScale) * u, (cx + cHalfW) * u, cMidY * u)
                        cubicTo((cx + cHalfW) * u, (cMidY + 1.5f * flameScale) * u, (cx + cHalfW * 0.45f) * u, cBot * u, cx * u, cBot * u)
                        cubicTo((cx - cHalfW * 0.45f) * u, cBot * u, (cx - cHalfW) * u, (cMidY + 1.5f * flameScale) * u, (cx - cHalfW) * u, cMidY * u)
                        cubicTo((cx - cHalfW) * u, (cMidY - 2f * flameScale) * u, cx * u, cTop * u, cx * u, cTop * u)
                        close()
                    }
                    drawPath(corePath, Color(0xE6FFFDF6).copy(alpha = 0.90f * fa))
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 第 3 拍：落款「灯 页」+ 副标
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    val w = wordmark.value
                    alpha = w
                    translationY = (1f - w) * 14.dp.toPx()
                }
            ) {
                Text(
                    text = "灯 页",
                    color = Color(0xFFF3EBDC),
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    letterSpacing = 7.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Dengye · 同一页纸，两处灯火",
                    color = Color(0x9EF3EBDC),
                    fontSize = 12.5.sp,
                    fontStyle = FontStyle.Italic,
                    fontFamily = FontFamily.Serif,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}
