package com.readingtogether.reader.ui.components

import com.readingtogether.reader.ui.theme.VresoSans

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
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
import com.readingtogether.reader.ui.theme.LocalDengyeAvatarAuth
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.dengyeGlassHazeStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/**
 * 现代主义极简中性环境底景（克制斜向切面 + 极淡漫射，保留超通透毛玻璃观感）
 */
@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier) {
    val colors = LocalDengyeColors.current
    val bg by animateColorAsState(colors.bg, tween(340), label = "ambientBg")

    Box(modifier = modifier.fillMaxSize().background(bg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.orb1, Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.08f),
                    radius = size.width * 0.85f
                ),
                center = Offset(size.width * 0.16f, size.height * 0.08f),
                radius = size.width * 0.85f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.orb2, Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.30f),
                    radius = size.width * 0.90f
                ),
                center = Offset(size.width * 0.88f, size.height * 0.30f),
                radius = size.width * 0.90f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.orb3, Color.Transparent),
                    center = Offset(size.width * 0.45f, size.height * 0.90f),
                    radius = size.width * 0.85f
                ),
                center = Offset(size.width * 0.45f, size.height * 0.90f),
                radius = size.width * 0.85f
            )
            // 柔润液态底光补色，增强毛玻璃透视景深
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.orb1.copy(alpha = colors.orb1.alpha * 0.65f), Color.Transparent),
                    center = Offset(size.width * 0.82f, size.height * 0.76f),
                    radius = size.width * 0.78f
                ),
                center = Offset(size.width * 0.82f, size.height * 0.76f),
                radius = size.width * 0.78f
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
    shape: Shape = RoundedCornerShape(24.dp),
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
            .border(0.85.dp, rimBrush, shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.glassHighlight.copy(alpha = if (colors.isDark) 0.16f else 0.46f),
                        colors.glassHighlight.copy(alpha = if (colors.isDark) 0.03f else 0.08f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = 48f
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
                .width(258.dp)
                .height(60.dp)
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
                            AppTab.SHELF -> ShelfIcon(tint = tint, size = 19.dp)
                            AppTab.LIBRARY -> LibraryIcon(tint = tint, size = 19.dp)
                            AppTab.PROFILE -> ProfileIcon(tint = tint, size = 19.dp)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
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
            .height(36.dp)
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
 * 现代主义出版物艺术封面（Fitzcarraldo / Suhrkamp / Swiss International Typographic Style）
 * - 移除古典内细框、山水弯月与拱门纹样
 * - 极细 2dp 建筑书角、6 种分解几何构图、Monospace 索引副标 + 大留白 Serif 书名 + 细线分隔 Sans 作者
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
    val ink = if (book.lightInk) Color(0xFF141518) else Color(0xFFF4F3EE)
    val ruleColor = if (book.lightInk) Color(0x28141518) else Color(0x2EFFFFFF)
    val coverShape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp)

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
                elevation = 8.dp,
                shape = coverShape,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.24f)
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.20f),
                            0.04f to Color.White.copy(alpha = 0.08f),
                            0.07f to Color.Black.copy(alpha = 0.08f),
                            0.12f to Color.Transparent
                        )
                    )
            )
            return@Box
        }

        // 现代主义分解几何构成 + 书脊光影
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val geoFill = ink.copy(alpha = 0.13f)
            val geoStrong = ink.copy(alpha = 0.22f)
            val geoLine = ink.copy(alpha = 0.26f)
            val stroke = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Square)

            when (book.motif) {
                CoverMotif.RIVER -> {
                    // 水平错位色带（Deconstructed bands）
                    drawRect(geoFill, Offset(0f, h * 0.68f), Size(w * 0.66f, h * 0.065f))
                    drawRect(geoStrong, Offset(w * 0.34f, h * 0.76f), Size(w * 0.66f, h * 0.045f))
                    drawRect(book.aura.copy(alpha = 0.55f), Offset(0f, h * 0.83f), Size(w * 0.28f, h * 0.025f))
                }
                CoverMotif.ARCH -> {
                    // 包豪斯四分之一圆弧 + 十字网格线
                    drawLine(geoLine, Offset(w * 0.54f, 0f), Offset(w * 0.54f, h), strokeWidth = stroke.width * 0.7f)
                    drawArc(
                        color = geoFill,
                        startAngle = 180f,
                        sweepAngle = 90f,
                        useCenter = true,
                        topLeft = Offset(w * 0.14f, h * 0.48f),
                        size = Size(w * 0.82f, w * 0.82f)
                    )
                    drawRect(book.aura.copy(alpha = 0.50f), Offset(w * 0.54f, h * 0.62f), Size(w * 0.12f, h * 0.12f))
                }
                CoverMotif.SUN -> {
                    // 切半几何圆盘（Split disc）
                    drawArc(
                        color = geoStrong,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(w * 0.28f, h * 0.52f),
                        size = Size(w * 0.56f, w * 0.56f)
                    )
                    drawArc(
                        color = geoLine,
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(w * 0.36f, h * 0.55f),
                        size = Size(w * 0.56f, w * 0.56f),
                        style = stroke
                    )
                }
                CoverMotif.WINDOW -> {
                    // 瑞士非对称网格块
                    drawLine(geoLine, Offset(0f, h * 0.66f), Offset(w, h * 0.66f), strokeWidth = stroke.width * 0.7f)
                    drawRect(geoFill, Offset(w * 0.08f, h * 0.66f), Size(w * 0.36f, h * 0.14f))
                    drawRect(geoStrong, Offset(w * 0.52f, h * 0.66f), Size(w * 0.40f, h * 0.07f))
                    drawRect(book.aura.copy(alpha = 0.55f), Offset(w * 0.52f, h * 0.76f), Size(w * 0.14f, h * 0.04f))
                }
                CoverMotif.ORBIT -> {
                    // 精准技术同心圆 + 斜轴
                    drawCircle(geoLine, radius = w * 0.27f, center = Offset(w * 0.68f, h * 0.66f), style = stroke)
                    drawCircle(geoFill, radius = w * 0.14f, center = Offset(w * 0.68f, h * 0.66f))
                    drawLine(geoLine, Offset(w * 0.12f, h * 0.84f), Offset(w * 0.94f, h * 0.48f), strokeWidth = stroke.width)
                }
                CoverMotif.MOON -> {
                    // 斜向双色断层切面
                    val diag = Path().apply {
                        moveTo(0f, h * 0.82f)
                        lineTo(w, h * 0.56f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(diag, color = geoFill)
                    drawLine(book.aura.copy(alpha = 0.62f), Offset(0f, h * 0.82f), Offset(w, h * 0.56f), strokeWidth = 1.6.dp.toPx())
                }
            }

            // 克制的书脊压痕光影
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.22f),
                    0.04f to Color.White.copy(alpha = 0.09f),
                    0.07f to Color.Black.copy(alpha = 0.09f),
                    0.12f to Color.Transparent
                ),
                size = size
            )
        }

        // 排印层：Monospace 副标 / 高对比 Serif 书名 / 细线分隔 Sans 作者
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = paddingHorizontal, vertical = paddingVertical),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (showKicker) {
                Text(
                    text = book.kicker,
                    color = ink.copy(alpha = 0.68f),
                    fontSize = 6.5.sp,
                    lineHeight = 8.5.sp,
                    letterSpacing = 1.1.sp,
                    fontFamily = VresoSans,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                )
            } else {
                Spacer(modifier = Modifier.height(2.dp))
            }

            Text(
                text = book.displayTitle,
                color = ink,
                fontSize = titleSize,
                lineHeight = titleSize * 1.28f,
                fontWeight = FontWeight.SemiBold,
                fontFamily = VresoSans,
                letterSpacing = 0.4.sp
            )

            if (showAuthor) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(ruleColor))
                    Text(
                        text = book.author,
                        color = ink.copy(alpha = 0.80f),
                        fontSize = 11.sp,
                        lineHeight = 11.5.sp,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
            val shape = RoundedCornerShape(28.dp)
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
                        fontFamily = VresoSans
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
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 统一圆形用户头像（支持本地文件路径、云端 avatarUrl 自动磁盘缓存拉取、以及首字母柔和徽章兜底）
 */
@Composable
fun DengyeUserAvatar(
    initial: String,
    fallbackColor: Color,
    localPath: String? = null,
    avatarUrl: String? = null,
    size: Dp = 32.dp,
    borderColor: Color? = null,
    borderWidth: Dp = 1.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val auth = LocalDengyeAvatarAuth.current
    val colors = LocalDengyeColors.current
    val effectiveBorder = borderColor ?: Color.White.copy(alpha = if (colors.isDark) 0.24f else 0.72f)

    var resolvedFilePath by remember(localPath, avatarUrl) {
        mutableStateOf(localPath?.takeIf { it.isNotBlank() && File(it).exists() })
    }

    LaunchedEffect(localPath, avatarUrl, auth.serverBaseUrl, auth.authToken) {
        if (!localPath.isNullOrBlank() && File(localPath).exists()) {
            resolvedFilePath = localPath
            return@LaunchedEffect
        }
        if (avatarUrl.isNullOrBlank() || auth.serverBaseUrl.isBlank()) {
            resolvedFilePath = null
            return@LaunchedEffect
        }
        val path = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.filesDir, "dengye_avatar").apply { mkdirs() }
                val safeName = "cloud_" + avatarUrl.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val cached = File(dir, safeName)
                if (cached.exists() && cached.length() > 0L) return@runCatching cached.absolutePath

                val fullUrl = if (avatarUrl.startsWith("http://") || avatarUrl.startsWith("https://")) {
                    avatarUrl
                } else {
                    auth.serverBaseUrl.trimEnd('/') + if (avatarUrl.startsWith("/")) avatarUrl else "/$avatarUrl"
                }
                val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    if (auth.authToken.isNotBlank()) {
                        setRequestProperty("Authorization", "Bearer ${auth.authToken}")
                    }
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val bytes = conn.inputStream.use { it.readBytes() }
                        if (bytes.isNotEmpty()) {
                            cached.writeBytes(bytes)
                            cached.absolutePath
                        } else null
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
        if (path != null) resolvedFilePath = path
    }

    val bitmap = remember(resolvedFilePath) {
        resolvedFilePath?.let { p ->
            runCatching {
                val f = File(p)
                if (f.exists() && f.length() > 0L) BitmapFactory.decodeFile(p)?.asImageBitmap() else null
            }.getOrNull()
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(fallbackColor, fallbackColor.copy(alpha = 0.80f))
                )
            )
            .border(borderWidth, effectiveBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = initial,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initial.ifBlank { "灯" }.take(1),
                color = Color(0xFFFFFDF9),
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = VresoSans
            )
        }
    }
}
