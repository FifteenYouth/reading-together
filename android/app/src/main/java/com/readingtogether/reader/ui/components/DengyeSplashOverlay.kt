package com.readingtogether.reader.ui.components

import com.readingtogether.reader.ui.theme.VresoSans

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Vreso「三层等距折光」双模式开屏动画（与新 App 图标 1:1 几何同源）：
 * 1. 0–340ms：中央透光狭缝自棉纸暗场中点亮，柔和散射光晕浮现
 * 2. 100–680ms：中间磨砂玻璃立面升起展开，边缘凝出锐利高光切边
 * 3. 180–820ms：后层哑光墨纸背板向左上退入景深，前层墨纸面板向右下错位滑出并投下斜影
 * 4. 440–980ms：一道微光沿磨砂玻璃折射缝轻扫；底部遮罩揭示「Vreso」与等宽副标
 * 5. 1180–1560ms：整幕呼吸抬升溶散，平滑切入主界面
 */
@Composable
fun DengyeSplashOverlay(
    isDark: Boolean,
    onProgressChanged: (exitProgress: Float) -> Unit,
    onFinished: () -> Unit
) {
    val easeSilk = remember { CubicBezierEasing(0.16f, 1.0f, 0.28f, 1.0f) }
    val easeExit = remember { CubicBezierEasing(0.42f, 0.0f, 0.2f, 1.0f) }

    val lightSlit = remember { Animatable(0f) }
    val glassRise = remember { Animatable(0f) }
    val platesOpen = remember { Animatable(0f) }
    val shimmer = remember { Animatable(0f) }
    val wordmark = remember { Animatable(0f) }
    val exitLift = remember { Animatable(0f) }

    // 轻量确定性纸纤维微粒（一次生成，120Hz 零额外分配）
    val paperGrains = remember {
        val rng = Random(20261225)
        List(220) {
            Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat())
        }
    }

    // 双模式画廊配色：浅色精确锚定新图标棉纸底 #F0EFED
    val bgTop = if (isDark) Color(0xFF141518) else Color(0xFFF3F2F0)
    val bgMid = if (isDark) Color(0xFF101114) else Color(0xFFF0EFED)
    val bgBot = if (isDark) Color(0xFF0C0D10) else Color(0xFFE9E7E4)
    val grainDark = if (isDark) Color(0x10FFFFFF) else Color(0x1222201E)
    val grainLight = if (isDark) Color(0x06FFFFFF) else Color(0x18FFFFFF)

    val plateDarkA = if (isDark) Color(0xFFEAE8E3) else Color(0xFF28282A)
    val plateDarkB = if (isDark) Color(0xFFCFCBC2) else Color(0xFF1B1B1D)
    val frontPlateA = if (isDark) Color(0xFF34363C) else Color(0xFF2B2B2D)
    val frontPlateB = if (isDark) Color(0xFF202227) else Color(0xFF19191B)
    val shadowColor = if (isDark) Color(0x55000000) else Color(0x1E1A1815)
    val glassBase = if (isDark) Color(0x66D5D9E0) else Color(0xB8C6C8CC)
    val glassDeep = if (isDark) Color(0x387B808A) else Color(0x9E9EA1A6)
    val glassEdge = if (isDark) Color(0xD9FFFFFF) else Color(0xE6FFFFFF)
    val slitGlow = if (isDark) Color(0xFFF4F6FA) else Color(0xFFFFFFFF)
    val titleColor = if (isDark) Color(0xFFF2F1ED) else Color(0xFF1A1A1C)
    val subColor = if (isDark) Color(0x88F2F1ED) else Color(0x781A1A1C)
    val ruleColor = if (isDark) Color(0x55F2F1ED) else Color(0x451A1A1C)

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { lightSlit.animateTo(1f, tween(340, easing = easeSilk)) }
            launch {
                delay(90)
                glassRise.animateTo(1f, tween(580, easing = easeSilk))
            }
            launch {
                delay(170)
                platesOpen.animateTo(1f, tween(650, easing = easeSilk))
            }
            launch {
                delay(420)
                shimmer.animateTo(1f, tween(620, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f)))
            }
            launch {
                delay(480)
                wordmark.animateTo(1f, tween(460, easing = easeSilk))
            }
        }
        delay(230)
        exitLift.animateTo(1f, tween(360, easing = easeExit)) {
            onProgressChanged(value)
        }
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val ex = exitLift.value
                alpha = 1f - ex
                translationY = -ex * 20.dp.toPx()
                scaleX = 1f + ex * 0.025f
                scaleY = 1f + ex * 0.025f
            }
            .background(Brush.verticalGradient(listOf(bgTop, bgMid, bgBot)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onProgressChanged(1f)
                onFinished()
            },
        contentAlignment = Alignment.Center
    ) {
        // 棉纸肌理 + 柔和中心散射光晕
        Canvas(modifier = Modifier.fillMaxSize()) {
            val glow = lightSlit.value
            if (glow > 0.01f) {
                val center = Offset(size.width * 0.5f, size.height * 0.44f)
                val radius = size.minDimension * (0.34f + 0.22f * glow)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            slitGlow.copy(alpha = (if (isDark) 0.10f else 0.46f) * glow),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
            paperGrains.forEachIndexed { idx, (fx, fy, fs) ->
                drawCircle(
                    color = if (idx % 3 == 0) grainLight else grainDark,
                    radius = (0.55f + fs * 1.1f).dp.toPx(),
                    center = Offset(fx * size.width, fy * size.height)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 与新图标 1:1 对应的三层等距折光雕塑
            Canvas(modifier = Modifier.size(216.dp)) {
                // 基于源图 1024x1024 实测坐标归一化，并居中放大至画布
                val s = size.width / 820f
                val ox = (size.width - 1024f * s) * 0.5f - 8f * s
                val oy = (size.height - 1024f * s) * 0.5f + 16f * s
                fun pt(x: Float, y: Float) = Offset(ox + x * s, oy + y * s)

                val open = platesOpen.value
                val rise = glassRise.value
                val slit = lightSlit.value
                val sweep = shimmer.value

                // ===== 1. 地面柔和投影（等距斜向左下） =====
                if (open > 0.02f) {
                    val backShadow = Path().apply {
                        moveTo(pt(307f - open * 16f, 728f).x, pt(307f, 728f + 10f).y)
                        lineTo(pt(500f, 636f + 12f).x, pt(500f, 636f + 12f).y)
                        lineTo(pt(455f, 765f).x, pt(455f, 765f).y)
                        lineTo(pt(246f, 812f).x, pt(246f, 812f).y)
                        close()
                    }
                    drawPath(
                        path = backShadow,
                        brush = Brush.linearGradient(
                            colors = listOf(shadowColor.copy(alpha = shadowColor.alpha * open), Color.Transparent),
                            start = pt(410f, 690f),
                            end = pt(270f, 795f)
                        )
                    )
                }
                if (rise > 0.02f) {
                    val midShadow = Path().apply {
                        moveTo(pt(412f, 822f + 4f).x, pt(412f, 822f + 4f).y)
                        lineTo(pt(583f, 744f + 4f).x, pt(583f, 744f + 4f).y)
                        lineTo(pt(532f, 872f).x, pt(532f, 872f).y)
                        lineTo(pt(354f, 902f).x, pt(354f, 902f).y)
                        close()
                    }
                    drawPath(
                        path = midShadow,
                        brush = Brush.linearGradient(
                            colors = listOf(shadowColor.copy(alpha = shadowColor.alpha * 0.55f * rise), Color.Transparent),
                            start = pt(485f, 795f),
                            end = pt(390f, 888f)
                        )
                    )
                }
                if (open > 0.02f) {
                    val frontShadow = Path().apply {
                        moveTo(pt(583f, 853f + 4f).x, pt(583f, 853f + 4f).y)
                        lineTo(pt(714f, 791f + 4f).x, pt(714f, 791f + 4f).y)
                        lineTo(pt(654f, 912f).x, pt(654f, 912f).y)
                        lineTo(pt(520f, 938f).x, pt(520f, 938f).y)
                        close()
                    }
                    drawPath(
                        path = frontShadow,
                        brush = Brush.linearGradient(
                            colors = listOf(shadowColor.copy(alpha = shadowColor.alpha * open), Color.Transparent),
                            start = pt(625f, 835f),
                            end = pt(545f, 922f)
                        )
                    )
                }

                // ===== 2. 后层哑光墨纸背板（向左上退入景深） =====
                if (open > 0.005f) {
                    val dx = -74f * (1f - open)
                    val dy = 38f * (1f - open)
                    val backPath = Path().apply {
                        val p1 = pt(307f - dx, 226f + dy)
                        val p2 = pt(500f - dx, 134f + dy)
                        val p3 = pt(500f - dx, 636f + dy)
                        val p4 = pt(307f - dx, 728f + dy)
                        moveTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        lineTo(p3.x, p3.y)
                        lineTo(p4.x, p4.y)
                        close()
                    }
                    drawPath(
                        path = backPath,
                        brush = Brush.linearGradient(
                            colors = listOf(plateDarkA.copy(alpha = open), plateDarkB.copy(alpha = open)),
                            start = pt(320f - dx, 210f + dy),
                            end = pt(495f - dx, 670f + dy)
                        )
                    )
                    drawPlateFiber(backPath, if (isDark) Color(0x14000000) else Color(0x14FFFFFF), pt(307f - dx, 134f + dy), pt(500f - dx, 728f + dy), open)
                }

                // ===== 3. 中层磨砂玻璃立面（核心折射与竖向光缝） =====
                if (rise > 0.005f || slit > 0.005f) {
                    val gAlpha = rise.coerceIn(0f, 1f)
                    val gyShift = (1f - rise) * 42f
                    val gLeftX = 412f + (1f - rise) * 76f
                    val gRightX = 714f - (1f - rise) * 140f
                    val slope = -0.468f
                    val gLeftTopY = 340f + (gLeftX - 412f) * slope + gyShift
                    val gRightTopY = 340f + (gRightX - 412f) * slope + gyShift
                    val gHeight = 482f * (0.62f + 0.38f * rise)

                    val glassPath = Path().apply {
                        val p1 = pt(gLeftX, gLeftTopY)
                        val p2 = pt(gRightX, gRightTopY)
                        val p3 = pt(gRightX, gRightTopY + gHeight)
                        val p4 = pt(gLeftX, gLeftTopY + gHeight)
                        moveTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        lineTo(p3.x, p3.y)
                        lineTo(p4.x, p4.y)
                        close()
                    }

                    if (gAlpha > 0.01f) {
                        // 半透磨砂底
                        drawPath(
                            path = glassPath,
                            brush = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.00f to glassDeep.copy(alpha = (if (isDark) 0.42f else 0.72f) * gAlpha),
                                    0.22f to glassBase.copy(alpha = (if (isDark) 0.56f else 0.80f) * gAlpha),
                                    0.35f to slitGlow.copy(alpha = (if (isDark) 0.92f else 0.96f) * gAlpha),
                                    0.50f to glassBase.copy(alpha = (if (isDark) 0.48f else 0.76f) * gAlpha),
                                    1.00f to glassDeep.copy(alpha = (if (isDark) 0.36f else 0.68f) * gAlpha)
                                ),
                                startX = pt(gLeftX, 0f).x,
                                endX = pt(gRightX, 0f).x
                            )
                        )

                        // 玻璃内部柔光扫掠
                        if (sweep in 0.01f..0.99f) {
                            clipPath(glassPath) {
                                val sx = gLeftX + (gRightX - gLeftX) * sweep
                                val bandW = 58f * s
                                val waveAlpha = sin(sweep * PI).toFloat() * (if (isDark) 0.45f else 0.55f)
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.White.copy(alpha = waveAlpha), Color.Transparent),
                                        startX = pt(sx, 0f).x - bandW,
                                        endX = pt(sx, 0f).x + bandW
                                    ),
                                    topLeft = Offset(pt(sx, 0f).x - bandW, pt(0f, 160f).y),
                                    size = androidx.compose.ui.geometry.Size(bandW * 2f, 700f * s)
                                )
                            }
                        }

                        // 垂直高光切边（标志性玻璃厚度质感）
                        drawLine(
                            color = glassEdge.copy(alpha = gAlpha),
                            start = pt(gLeftX, gLeftTopY),
                            end = pt(gLeftX, gLeftTopY + gHeight),
                            strokeWidth = 1.6.dp.toPx()
                        )
                        drawPath(
                            path = glassPath,
                            color = glassEdge.copy(alpha = 0.55f * gAlpha),
                            style = Stroke(width = 0.75.dp.toPx())
                        )
                    }

                    // 标志性中央竖向光缝（0ms 最先点亮）
                    val slitTop = pt(514f, 290f + gyShift * 0.5f)
                    val slitBot = pt(514f, 760f + gyShift * 0.35f)
                    val beamW = (14f + 16f * slit) * s
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                slitGlow.copy(alpha = 0.88f * slit),
                                Color.Transparent
                            ),
                            startX = slitTop.x - beamW,
                            endX = slitTop.x + beamW
                        ),
                        topLeft = Offset(slitTop.x - beamW, slitTop.y),
                        size = androidx.compose.ui.geometry.Size(beamW * 2f, slitBot.y - slitTop.y)
                    )
                }

                // ===== 4. 前层哑光墨纸面板（向右下推进锁位） =====
                if (open > 0.005f) {
                    val dx = 66f * (1f - open)
                    val dy = -34f * (1f - open)
                    val frontPath = Path().apply {
                        val p1 = pt(583f - dx, 401f + dy)
                        val p2 = pt(714f - dx, 341f + dy)
                        val p3 = pt(714f - dx, 791f + dy)
                        val p4 = pt(583f - dx, 853f + dy)
                        moveTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        lineTo(p3.x, p3.y)
                        lineTo(p4.x, p4.y)
                        close()
                    }
                    // 面板投影落在玻璃上，增强景深
                    drawLine(
                        color = Color(0x38000000).copy(alpha = open * 0.25f),
                        start = pt(581f - dx, 403f + dy),
                        end = pt(581f - dx, 853f + dy),
                        strokeWidth = 3.5.dp.toPx()
                    )
                    drawPath(
                        path = frontPath,
                        brush = Brush.linearGradient(
                            colors = listOf(frontPlateA.copy(alpha = open), frontPlateB.copy(alpha = open)),
                            start = pt(583f - dx, 341f + dy),
                            end = pt(714f - dx, 853f + dy)
                        )
                    )
                    drawPlateFiber(frontPath, Color(0x12FFFFFF), pt(583f - dx, 341f + dy), pt(714f - dx, 853f + dy), open)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 遮罩上浮揭示：Vreso 衬线字标
            Box(modifier = Modifier.clipToBounds()) {
                Text(
                    text = "Vreso",
                    color = titleColor,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = VresoSans,
                    letterSpacing = 5.5.sp,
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
                    .width(34.dp * wordmark.value)
                    .height(0.85.dp)
                    .background(ruleColor)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "READING TOGETHER",
                color = subColor,
                fontSize = 11.sp,
                fontFamily = VresoSans,
                letterSpacing = 3.2.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmark.value
                    translationY = (1f - wordmark.value) * 8.dp.toPx()
                }
            )
        }
    }
}

private fun DrawScope.drawPlateFiber(
    clip: Path,
    color: Color,
    topLeft: Offset,
    bottomRight: Offset,
    alpha: Float
) {
    if (alpha <= 0.05f) return
    clipPath(clip) {
        val w = bottomRight.x - topLeft.x
        val h = bottomRight.y - topLeft.y
        val rng = Random(42)
        repeat(36) {
            val px = topLeft.x + rng.nextFloat() * w
            val py = topLeft.y + rng.nextFloat() * h
            drawLine(
                color = color.copy(alpha = color.alpha * alpha * (0.4f + rng.nextFloat() * 0.6f)),
                start = Offset(px, py),
                end = Offset(px + rng.nextFloat() * 6.dp.toPx(), py - rng.nextFloat() * 2.dp.toPx()),
                strokeWidth = 0.6.dp.toPx()
            )
        }
    }
}
