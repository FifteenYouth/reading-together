package com.readingtogether.reader.ui.components

import android.graphics.BitmapFactory
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.File
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.CoverMotif
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.dengyeGlassHazeStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/**
 * 温润环境漫射光斑底景（纯 RadialGradient，零 RenderEffect 额外 GPU 开销）
 */
@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier) {
    val colors = LocalDengyeColors.current
    val bg by animateColorAsState(colors.bg, tween(340), label = "ambientBg")

    Box(modifier = modifier.fillMaxSize().background(bg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.orb1, colors.orb1.copy(alpha = colors.orb1.alpha * 0.35f), Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.08f),
                    radius = size.width * 0.85f
                ),
                center = Offset(size.width * 0.14f, size.height * 0.08f),
                radius = size.width * 0.85f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.orb2, colors.orb2.copy(alpha = colors.orb2.alpha * 0.35f), Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.26f),
                    radius = size.width * 0.88f
                ),
                center = Offset(size.width * 0.92f, size.height * 0.26f),
                radius = size.width * 0.88f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.orb3, colors.orb3.copy(alpha = colors.orb3.alpha * 0.35f), Color.Transparent),
                    center = Offset(size.width * 0.48f, size.height * 0.88f),
                    radius = size.width * 0.86f
                ),
                center = Offset(size.width * 0.48f, size.height * 0.88f),
                radius = size.width * 0.86f
            )
        }
    }
}

/**
 * 45° 斜向镜面折射渐变边框（还原 macOS / iOS Liquid Glass 玻璃边缘高光）
 */
@Composable
fun rememberGlassRimBrush(): Brush {
    val colors = LocalDengyeColors.current
    return remember(colors.isDark) {
        if (colors.isDark) {
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.34f),
                0.35f to Color.White.copy(alpha = 0.08f),
                0.68f to Color.White.copy(alpha = 0.04f),
                1f to Color.White.copy(alpha = 0.22f)
            )
        } else {
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.90f),
                0.38f to Color.White.copy(alpha = 0.32f),
                0.68f to Color(0xFF221E1A).copy(alpha = 0.06f),
                1f to Color.White.copy(alpha = 0.52f)
            )
        }
    }
}

/**
 * macOS Liquid Glass 质感容器（可选挂载实时 Haze 背景模糊 + 45° 镜面折射边）
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    hazeState: HazeState? = null,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalDengyeColors.current
    val rimBrush = rememberGlassRimBrush()
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.955f else 1f,
        animationSpec = if (pressed) tween(75) else spring(stiffness = 520f, dampingRatio = 0.72f),
        label = "cardScale"
    )
    val pressAlpha by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.86f else 1f,
        animationSpec = tween(75),
        label = "cardAlpha"
    )

    val blurMod = if (hazeState != null) {
        Modifier.hazeEffect(
            state = hazeState,
            style = dengyeGlassHazeStyle(colors, strong = strong)
        )
    } else {
        Modifier.background(if (strong) colors.glassStrong else colors.glass)
    }

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        )
    } else Modifier

    Column(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = pressAlpha }
            .shadow(
                elevation = if (colors.isDark) 8.dp else 4.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.34f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.34f else 0.07f)
            )
            .clip(shape)
            .then(blurMod)
            .border(1.dp, rimBrush, shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(colors.glassHighlight.copy(alpha = if (colors.isDark) 0.14f else 0.38f), Color.Transparent),
                    startY = 0f,
                    endY = 26f
                )
            )
            .then(clickMod),
        content = content
    )
}

/**
 * 悬浮顶部 Liquid Glass 超通透毛玻璃导航条（与底栏平级，0 嵌套模糊）
 */
@Composable
fun FloatingGlassHeader(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val colors = LocalDengyeColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .hazeEffect(state = hazeState, style = dengyeGlassHazeStyle(colors, strong = false))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.bg.copy(alpha = if (colors.isDark) 0.20f else 0.16f),
                        Color.Transparent
                    )
                )
            )
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
        HorizontalDivider(
            modifier = Modifier.align(Alignment.BottomCenter),
            thickness = 0.6.dp,
            color = if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.68f)
        )
    }
}

/**
 * 按压微缩放修饰符（轻快干脆物理反馈）
 */
@Composable
fun Modifier.tapScale(onClick: () -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.945f else 1f,
        animationSpec = if (pressed) tween(70) else spring(stiffness = 520f, dampingRatio = 0.72f),
        label = "tapScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) 0.80f else 1f,
        animationSpec = tween(70),
        label = "tapAlpha"
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
        .clickable(interactionSource = interaction, indication = null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/**
 * 底部悬浮 macOS Liquid Glass 水晶胶囊 Tab Bar
 * - 通过 pagerProgressProvider 在 graphicsLayer 绘制阶段读取进度，滑动期间 0 Compose 重组
 */
@Composable
fun FloatingGlassTabBar(
    settledTab: AppTab,
    pagerProgressProvider: () -> Float,
    hazeState: HazeState,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDengyeColors.current
    val rimBrush = rememberGlassRimBrush()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val tabs = AppTab.entries

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .width(244.dp)
                .height(58.dp)
                .shadow(
                    elevation = if (colors.isDark) 18.dp else 10.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.44f else 0.11f),
                    spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.44f else 0.10f)
                )
                .clip(CircleShape)
                .hazeEffect(state = hazeState, style = dengyeGlassHazeStyle(colors, strong = false))
                .border(1.dp, rimBrush, CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.glassHighlight.copy(alpha = if (colors.isDark) 0.18f else 0.30f), Color.Transparent),
                        startY = 0f,
                        endY = 24f
                    )
                )
                .padding(5.dp)
        ) {
            val slotW = maxWidth / tabs.size
            val slotWPx = with(density) { slotW.toPx() }

            // 纯 GPU 阶段的液态水晶跟手滑块（0 重组 + 中段弹性拉伸）
            Box(
                modifier = Modifier
                    .width(slotW)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val p = pagerProgressProvider().coerceIn(0f, (tabs.size - 1).toFloat())
                        val frac = abs(p - p.toInt())
                        translationX = slotWPx * p
                        scaleX = 1f + 0.14f * sin(frac * PI).toFloat()
                    }
                    .clip(CircleShape)
                    .background(colors.glassActive)
                    .border(
                        width = 0.75.dp,
                        brush = rimBrush,
                        shape = CircleShape
                    )
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEach { tab ->
                    val active = tab == settledTab
                    val tint by animateColorAsState(
                        if (active) colors.text else colors.text3,
                        tween(140),
                        label = "tabTint"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(tab)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        when (tab) {
                            AppTab.SHELF -> ShelfIcon(tint = tint, size = 18.dp)
                            AppTab.LIBRARY -> LibraryIcon(tint = tint, size = 18.dp)
                            AppTab.PROFILE -> ProfileIcon(tint = tint, size = 18.dp)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = tint
                        )
                    }
                }
            }
        }
    }
}

/**
 * macOS 分段滑动控件
 */
@Composable
fun MacSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDengyeColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(colors.chipBg)
            .border(0.8.dp, colors.glassBorder, CircleShape)
            .padding(3.dp)
    ) {
        val segW = maxWidth / options.size
        val segWPx = with(density) { segW.toPx() }
        val thumbProgress by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = spring(stiffness = 380f, dampingRatio = 0.84f),
            label = "segThumb"
        )
        Box(
            modifier = Modifier
                .width(segW)
                .fillMaxHeight()
                .graphicsLayer { translationX = segWPx * thumbProgress }
                .clip(CircleShape)
                .background(colors.glassActive)
        )
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { idx, label ->
                val active = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!active) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        color = if (active) colors.text else colors.text3
                    )
                }
            }
        }
    }
}

/**
 * macOS 质感开关
 */
@Composable
fun MacSwitch(
    checked: Boolean,
    onCheckedChange: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDengyeColors.current
    val haptic = LocalHapticFeedback.current
    val trackColor by animateColorAsState(
        if (checked) colors.accent else colors.track,
        tween(200),
        label = "swTrack"
    )
    val density = LocalDensity.current
    val travelPx = with(density) { 18.dp.toPx() }
    val thumbProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(stiffness = 440f, dampingRatio = 0.80f),
        label = "swThumb"
    )
    Box(
        modifier = modifier
            .width(44.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange()
            }
            .padding(2.5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer { translationX = travelPx * thumbProgress }
                .shadow(2.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.22f))
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/**
 * 精致 CSS 风格转译的原生精装艺术封面（含书脊折痕、内细线框、6 种几何纹样）
 */
@Composable
fun LiteraryBookCover(
    book: BookItem,
    modifier: Modifier = Modifier,
    titleSize: TextUnit = 12.5.sp,
    showKicker: Boolean = true,
    showAuthor: Boolean = true,
    showCoreadBadge: Boolean = false,
    paddingHorizontal: Dp = 9.dp,
    paddingVertical: Dp = 10.dp
) {
    val ink = if (book.lightInk) Color(0xFF26201A) else Color(0xFFF4EDE0)
    val frameColor = if (book.lightInk) Color(0x2E26201A) else Color(0x38FFF8E8)
    val coverShape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 10.dp, bottomEnd = 10.dp)

    val coverBitmap = remember(book.coverImagePath) {
        book.coverImagePath?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
            }.getOrNull()
        }
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = coverShape,
                ambientColor = Color.Black.copy(alpha = 0.26f),
                spotColor = Color.Black.copy(alpha = 0.28f)
            )
            .clip(coverShape)
            .background(Brush.linearGradient(listOf(book.bgTop, book.bgBottom)))
    ) {
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap,
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // 保留淡淡书脊折痕增加实体书质感
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.22f),
                            0.045f to Color.White.copy(alpha = 0.10f),
                            0.075f to Color.Black.copy(alpha = 0.10f),
                            0.14f to Color.Transparent
                        )
                    )
            )
            if (showCoreadBadge && book.coread) {
                val colors = LocalDengyeColors.current
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .clip(CircleShape)
                        .background(Color(0x800F1014))
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(colors.accent))
                    Box(Modifier.size(5.dp).clip(CircleShape).background(colors.friend))
                }
            }
            return@Box
        }

        // 书脊光影 + 艺术几何纹样 + 内细边框
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 左侧书脊压痕渐变
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.24f),
                    0.045f to Color.White.copy(alpha = 0.10f),
                    0.07f to Color.Black.copy(alpha = 0.12f),
                    0.14f to Color.Transparent
                ),
                size = size
            )

            // 几何装饰纹样
            val motifColor = ink.copy(alpha = 0.26f)
            val stroke = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
            when (book.motif) {
                CoverMotif.RIVER -> {
                    val p1 = Path().apply {
                        moveTo(-w * 0.05f, h * 0.78f)
                        cubicTo(w * 0.22f, h * 0.65f, w * 0.50f, h * 0.88f, w * 0.78f, h * 0.74f)
                        cubicTo(w * 0.90f, h * 0.68f, w * 0.98f, h * 0.70f, w * 1.05f, h * 0.72f)
                    }
                    val p2 = Path().apply {
                        moveTo(-w * 0.05f, h * 0.85f)
                        cubicTo(w * 0.24f, h * 0.74f, w * 0.52f, h * 0.94f, w * 0.82f, h * 0.80f)
                        cubicTo(w * 0.92f, h * 0.75f, w * 1.0f, h * 0.78f, w * 1.06f, h * 0.80f)
                    }
                    drawPath(p1, motifColor, style = stroke)
                    drawPath(p2, motifColor.copy(alpha = 0.16f), style = stroke)
                    drawCircle(motifColor, radius = w * 0.055f, center = Offset(w * 0.78f, h * 0.60f), style = stroke)
                }
                CoverMotif.ARCH -> {
                    drawArc(motifColor, 180f, 180f, false, Offset(w * 0.18f, h * 0.66f), Size(w * 0.64f, h * 0.42f), style = stroke)
                    drawLine(motifColor, Offset(w * 0.18f, h * 0.87f), Offset(w * 0.18f, h * 1.02f), strokeWidth = stroke.width)
                    drawLine(motifColor, Offset(w * 0.82f, h * 0.87f), Offset(w * 0.82f, h * 1.02f), strokeWidth = stroke.width)
                    drawCircle(motifColor, radius = w * 0.04f, center = Offset(w * 0.50f, h * 0.76f), style = stroke)
                }
                CoverMotif.SUN -> {
                    drawCircle(motifColor, radius = w * 0.28f, center = Offset(w * 0.72f, h * 0.66f), style = stroke)
                    drawCircle(motifColor.copy(alpha = 0.16f), radius = w * 0.16f, center = Offset(w * 0.72f, h * 0.66f), style = stroke)
                    drawLine(motifColor.copy(alpha = 0.18f), Offset(w * 0.14f, h * 0.84f), Offset(w * 0.90f, h * 0.84f), strokeWidth = stroke.width)
                }
                CoverMotif.WINDOW -> {
                    val left = w * 0.36f
                    val top = h * 0.58f
                    val ww = w * 0.48f
                    val hh = h * 0.28f
                    drawRoundRect(motifColor, Offset(left, top), Size(ww, hh), CornerRadius(2.dp.toPx()), style = stroke)
                    drawLine(motifColor, Offset(left + ww / 2, top), Offset(left + ww / 2, top + hh), strokeWidth = stroke.width)
                    drawLine(motifColor, Offset(left, top + hh / 2), Offset(left + ww, top + hh / 2), strokeWidth = stroke.width)
                }
                CoverMotif.ORBIT -> {
                    drawOval(motifColor, Offset(w * 0.10f, h * 0.56f), Size(w * 0.80f, h * 0.22f), style = stroke)
                    drawCircle(motifColor, radius = w * 0.08f, center = Offset(w * 0.50f, h * 0.67f), style = stroke)
                    drawCircle(motifColor, radius = w * 0.03f, center = Offset(w * 0.78f, h * 0.58f))
                }
                CoverMotif.MOON -> {
                    drawCircle(motifColor, radius = w * 0.20f, center = Offset(w * 0.68f, h * 0.68f), style = stroke)
                    drawCircle(book.bgBottom, radius = w * 0.17f, center = Offset(w * 0.76f, h * 0.64f))
                }
            }

            // 极细内框
            val inset = 6.dp.toPx()
            drawRoundRect(
                color = frameColor,
                topLeft = Offset(inset, inset),
                size = Size(w - inset * 2, h - inset * 2),
                cornerRadius = CornerRadius(4.dp.toPx()),
                style = Stroke(width = 0.6.dp.toPx())
            )
        }

        // 右上角共读双灯微点
        if (showCoreadBadge && book.coread) {
            val colors = LocalDengyeColors.current
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .clip(CircleShape)
                    .background(Color(0x800F1014))
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(colors.accent))
                Box(Modifier.size(5.dp).clip(CircleShape).background(colors.friend))
            }
        }

        // 书名 / 英文副标 / 作者
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = paddingHorizontal, vertical = paddingVertical),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (showKicker) {
                Text(
                    text = book.kicker,
                    color = ink.copy(alpha = 0.72f),
                    fontSize = 7.sp,
                    lineHeight = 9.sp,
                    letterSpacing = 0.9.sp,
                    fontFamily = FontFamily.Serif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (showCoreadBadge && book.coread) Modifier.padding(end = 22.dp) else Modifier
                )
            } else {
                Spacer(modifier = Modifier.height(2.dp))
            }

            Text(
                text = book.displayTitle,
                color = ink,
                fontSize = titleSize,
                lineHeight = titleSize * 1.3f,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Serif,
                letterSpacing = 0.6.sp
            )

            if (showAuthor) {
                Text(
                    text = book.author,
                    color = ink.copy(alpha = 0.80f),
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontFamily = FontFamily.Serif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}

/**
 * macOS 毛玻璃 Bottom Sheet 容器（实时模糊背景）
 */
@Composable
fun GlassOverlaySheet(
    visible: Boolean,
    title: String,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalDengyeColors.current
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                animationSpec = spring(stiffness = 320f, dampingRatio = 0.84f),
                initialOffsetY = { it + 48 }
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = tween(220),
                targetOffsetY = { it + 48 }
            ) + fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            val shape = RoundedCornerShape(30.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 580.dp)
                    .shadow(
                        elevation = 28.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.58f else 0.18f),
                        spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.58f else 0.16f)
                    )
                    .clip(shape)
                    .hazeEffect(state = hazeState, style = dengyeGlassHazeStyle(colors, strong = true))
                    .border(1.dp, rememberGlassRimBrush(), shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.track)
                        .align(Alignment.CenterHorizontally)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = colors.text,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Serif
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .tapScale(onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(tint = colors.text2, size = 18.dp)
                    }
                }
                HorizontalDivider(thickness = 0.7.dp, color = colors.divider)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        }
    }
}

/**
 * 顶部轻量毛玻璃 Toast 提示
 */
@Composable
fun GlassToast(
    message: String?,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    val colors = LocalDengyeColors.current
    AnimatedVisibility(
        visible = message != null,
        enter = slideInVertically(
            animationSpec = spring(stiffness = 380f, dampingRatio = 0.8f),
            initialOffsetY = { -it - 24 }
        ) + fadeIn(tween(160)),
        exit = slideOutVertically(
            animationSpec = tween(180),
            targetOffsetY = { -it - 24 }
        ) + fadeOut(tween(160)),
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 12.dp, start = 20.dp, end = 20.dp)
    ) {
        Box(
            modifier = Modifier
                .shadow(16.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.16f))
                .clip(CircleShape)
                .hazeEffect(state = hazeState, style = dengyeGlassHazeStyle(colors, strong = true))
                .border(0.8.dp, colors.glassBorder, CircleShape)
                .padding(horizontal = 16.dp, vertical = 9.dp)
        ) {
            Text(
                text = message.orEmpty(),
                color = colors.text,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
