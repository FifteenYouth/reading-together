package com.readingtogether.reader.ui.components

import com.readingtogether.reader.ui.theme.VresoSans

import android.graphics.BitmapFactory
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.WindowManager
import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import java.util.function.Consumer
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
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
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiSwitchDefaults
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.produceState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle

/** A quiet reading ground. Movement and specular highlights belong to floating controls, not the paper. */
@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier) {
    val colors = LocalDengyeColors.current
    Box(modifier.fillMaxSize().background(colors.bg))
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
 * Rounded, optically sampled surface. Capture the scrolling page in a separate
 * sibling with mochiBackdropSource; never capture a subtree with its own glass.
 * The older/platform-disabled path has the same radius and opaque legible ink.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    backdrop: MochiBackdrop? = null,
    strong: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val c = LocalDengyeColors.current
    val shape = RoundedCornerShape(radius)
    val material = remember(c, strong) {
        MochiGlass(
            style = if (strong) MochiGlassStyle.Thick else MochiGlassStyle.Regular,
            adaptive = false,
            tint = c.bgSolid.copy(alpha = if (strong) 0.24f else 0.07f),
            fallback = c.bgSolid
        )
    }
    if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        MochiGlassSurface(modifier = modifier, material = material, backdrop = backdrop,
            cornerRadius = radius, contentAlignment = Alignment.TopStart, content = content)
    } else {
        Box(modifier.clip(shape).background(c.bgSolid).border(.7.dp, rememberGlassRimBrush(), shape),
            contentAlignment = Alignment.TopStart, content = content)
    }
}

/** Enable Android's actual cross-window blur when supported; keep the dialog
 * completely opaque when the compositor disables blur (older devices, battery saver).
 * Material3 continues to own modality, focus, drag, keyboard, and Back.
 */
@Composable
private fun DialogGlassEnvironment(onAvailable: (Boolean) -> Unit) {
    val view = LocalView.current
    val radius = with(LocalDensity.current) { 26.dp.roundToPx() }
    val onChange by rememberUpdatedState(onAvailable)
    val window = remember(view) {
        generateSequence(view) { it.parent as? View }.filterIsInstance<DialogWindowProvider>().firstOrNull()?.window
    }
    DisposableEffect(window, radius) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || window == null) {
            onChange(false)
            onDispose { }
        } else {
            val wm = view.context.getSystemService(WindowManager::class.java)
            if (wm == null) {
                onChange(false)
                onDispose { }
            } else {
                val listener = Consumer<Boolean> { enabled ->
                    if (view.isAttachedToWindow) {
                        try {
                            val params = window.attributes
                            if (enabled) {
                                params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                                params.setBlurBehindRadius(radius)
                            } else {
                                params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                                params.setBlurBehindRadius(0)
                            }
                            window.attributes = params
                            onChange(enabled)
                        } catch (_: RuntimeException) {
                            // Vendor compositor/window failure is an opaque sheet, never an app failure.
                            onChange(false)
                        }
                    }
                }
                val registered = try {
                    wm.addCrossWindowBlurEnabledListener(view.context.mainExecutor, listener)
                    true
                } catch (_: RuntimeException) {
                    onChange(false)
                    false
                }
                onDispose {
                    if (registered) runCatching { wm.removeCrossWindowBlurEnabledListener(listener) }
                    runCatching { window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND) }
                }
            }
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
    // Content is paper; real glass is reserved for a surface above the page.
    val fill = if (hazeState != null) {
        Modifier.hazeEffect(state = hazeState, style = dengyeGlassHazeStyle(colors, strong))
    } else Modifier.background(colors.bgSolid)
    Column(modifier.clip(shape).then(fill).border(0.5.dp, colors.divider, shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), content = content)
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
        .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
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
    if (options.isEmpty()) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = LocalDengyeColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = modifier
            .height((45 + 14 * (density.fontScale - 1f).coerceIn(0f, 2f)).dp)
            .clip(CircleShape)
            .background(colors.chipBg)
            .border(0.8.dp, colors.glassBorder, CircleShape)
            .padding(3.dp)
    ) {
        val segW = maxWidth / options.size
        val segWPx = with(density) { segW.toPx() }
        val thumbProgress by animateFloatAsState(
            targetValue = selectedIndex.coerceIn(options.indices).toFloat(),
            animationSpec = spring(stiffness = 380f, dampingRatio = 0.84f),
            label = "segThumb"
        )
        Box(
            modifier = Modifier
                .width(segW)
                .fillMaxHeight()
                .graphicsLayer { translationX = segWPx * thumbProgress * if (rtl) -1f else 1f }
                .clip(CircleShape)
                .background(colors.glassActive)
        )
        Row(modifier = Modifier.fillMaxSize().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { idx, label ->
                val active = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = active, role = Role.Tab,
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
    MochiSwitch(checked = checked, onCheckedChange = { onCheckedChange() }, modifier = modifier,
        colors = MochiSwitchDefaults.colors(checkedTrack = colors.accent, uncheckedTrack = colors.track))
}

@Composable
private fun rememberBookImage(path: String?, largestEdge: Int): androidx.compose.ui.graphics.ImageBitmap? {
    val result by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, path, largestEdge) {
        value = null
        if (path.isNullOrBlank()) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > largestEdge) sample *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    return result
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

    // Covers can be large. Never decode full-size bitmaps on the composition thread.
    val coverBitmap = rememberBookImage(book.coverImagePath, largestEdge = 1000)
    Box(
        modifier = modifier
            .shadow(
                elevation = 2.dp,
                shape = coverShape,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.24f)
            )
            .clip(coverShape)
            .background(Brush.linearGradient(listOf(book.bgTop, book.bgBottom)))
    ) {
        val artwork = coverBitmap
        if (artwork != null) {
            Image(
                bitmap = artwork,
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
                        fontFamily = VresoSans,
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
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("UNUSED_PARAMETER") // Kept in this shared facade while older call sites still pass their HazeState.
@Composable
fun GlassOverlaySheet(
    visible: Boolean,
    title: String,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    canDismiss: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!visible) return
    val colors = LocalDengyeColors.current
    val dismissEnabled by rememberUpdatedState(canDismiss)
    var hasLiveWindowBlur by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = { if (dismissEnabled) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = {
            it != SheetValue.Hidden || dismissEnabled
        }),
        containerColor = colors.bgSolid.copy(alpha = if (hasLiveWindowBlur) .87f else 1f),
        contentColor = colors.text, scrimColor = colors.scrim,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.track) }
    ) {
        DialogGlassEnvironment { hasLiveWindowBlur = it }
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = colors.text, fontFamily = VresoSans,
                fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 29.sp)
            TextButton(onClick = onDismiss, enabled = canDismiss) { Text("关闭", color = if (canDismiss) colors.accent else colors.text3) }
        }
        HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = colors.divider, thickness = 0.5.dp)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 22.dp, top = 15.dp,
            end = 22.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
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

    var resolvedFilePath by remember(localPath, avatarUrl, auth.serverBaseUrl, auth.accountId) {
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
                val fullUrl = if (avatarUrl.startsWith("http://") || avatarUrl.startsWith("https://")) avatarUrl
                    else auth.serverBaseUrl.trimEnd('/') + "/" + avatarUrl.trimStart('/')
                // Two servers or accounts may use the same relative avatar path.
                val cacheId = java.util.UUID.nameUUIDFromBytes((auth.accountId + "|" + fullUrl).toByteArray())
                val cached = File(dir, "cloud_$cacheId")
                if (cached.isFile && cached.length() > 0L) return@runCatching cached.absolutePath
                val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    if (auth.authToken.isNotBlank() &&
                        com.readingtogether.reader.data.DengyeApiClient.isSameOrigin(auth.serverBaseUrl, fullUrl)) {
                        instanceFollowRedirects = false
                        setRequestProperty("Authorization", "Bearer ${auth.authToken}")
                    }
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val tmp = File.createTempFile("avatar-", ".part", dir)
                        try {
                            conn.inputStream.use { input -> tmp.outputStream().use { output ->
                                val buffer = ByteArray(16 * 1024)
                                var total = 0
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    total += count
                                    check(total <= 8 * 1024 * 1024) { "头像文件过大" }
                                    output.write(buffer, 0, count)
                                }
                            } }
                            if (tmp.length() > 0 && (tmp.renameTo(cached) || cached.isFile)) cached.absolutePath else null
                        } finally { tmp.delete() }
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
        if (path != null) resolvedFilePath = path
    }

    val bitmap = rememberBookImage(resolvedFilePath, largestEdge = 512)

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
