package com.readingtogether.reader.ui.components

import com.readingtogether.reader.ui.theme.VresoSans

import android.graphics.BitmapFactory
import android.graphics.Bitmap as AndroidBitmap
import android.graphics.BitmapShader as AndroidBitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.RadialGradient as AndroidRadialGradient
import android.graphics.Paint as AndroidPaint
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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntSize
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.compositeOver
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
import kotlin.math.roundToInt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.ui.theme.LocalDengyeAvatarAuth
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.dengyeGlassHazeStyle
import dev.chrisbanes.haze.HazeState
import kotlinx.collections.immutable.toImmutableList
import dev.chrisbanes.haze.hazeEffect
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel
import ui.feice.mochi.shape.MochiRoundedRectangle

/** A fixed 128px grain tile: warm fibers and fine alternating flecks. This is
 * cached paper, not a shader recalculating random noise while scrolling. */
private fun paperGrainTile(dark: Boolean): androidx.compose.ui.graphics.ImageBitmap {
    val edge = 128
    val random = kotlin.random.Random(0x225A7)
    val pixels = IntArray(edge * edge) {
        val light = random.nextBoolean()
        val alpha = random.nextInt(0, if (dark) 7 else 8)
        val ink = if (light) 0x00FFF9EE else if (dark) 0x00101418 else 0x006E5B43
        (alpha shl 24) or ink
    }
    // Sparse little irregular paper fibers. Wrapped coordinates prevent tile seams.
    repeat(72) {
        val x = random.nextInt(edge); val y = random.nextInt(edge)
        val length = random.nextInt(2, 6)
        val ink = if (dark) 0x08CBC8BD else 0x09978973
        repeat(length) { n -> pixels[((y + n / 3) % edge) * edge + (x + n) % edge] = ink }
    }
    return android.graphics.Bitmap.createBitmap(pixels, edge, edge,
        android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Bounded normalized paper texture. Its aspect class is stable even while
 * IME insets or pager offsets change; no re-baking at each animated height. */
internal fun paperRasterSize(width: Int, height: Int): IntSize =
    if (width > height) IntSize(1280, 640) else IntSize(640, 1280)

private data class PaperKey(val dark: Boolean, val baseArgb: Int, val landscape: Boolean)
private val paperCache = LinkedHashMap<PaperKey, androidx.compose.ui.graphics.ImageBitmap>(4)

private fun paperGroundRaster(dark: Boolean, baseArgb: Int, dimensions: IntSize): androidx.compose.ui.graphics.ImageBitmap {
    val landscape = dimensions.width > dimensions.height
    val key = PaperKey(dark, baseArgb, landscape)
    synchronized(paperCache) {
        // Refresh insertion order on hit: true bounded LRU.
        paperCache.remove(key)?.let { cached -> paperCache[key] = cached; return cached }
    }
    val w = dimensions.width.toFloat()
    val h = dimensions.height.toFloat()
    val result = AndroidBitmap.createBitmap(dimensions.width, dimensions.height, AndroidBitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(result)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    paint.shader = AndroidLinearGradient(0f, 0f, 0f, h,
        intArrayOf(if (dark) 0xFF202124.toInt() else 0xFFECE7DC.toInt(), baseArgb,
            if (dark) 0xFF161719.toInt() else 0xFFF5F1E8.toInt()), null, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)
    val lx = w * .18f; val ly = h * .12f; val lr = w * .9f
    paint.shader = AndroidRadialGradient(lx, ly, lr,
        intArrayOf(if (dark) 0x1AABB5C7 else 0xD4FFFAEE.toInt(), 0), null, Shader.TileMode.CLAMP)
    canvas.drawCircle(lx, ly, lr, paint)
    val sx = w * .98f; val sy = h * .61f
    paint.shader = AndroidRadialGradient(sx, sy, w,
        intArrayOf(if (dark) 0x103A4C63 else 0x0E9F9788, 0), null, Shader.TileMode.CLAMP)
    canvas.drawCircle(sx, sy, w, paint)
    val grain = paperGrainTile(dark).asAndroidBitmap()
    paint.shader = AndroidBitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = null
    return result.asImageBitmap().also { image ->
        synchronized(paperCache) {
            paperCache[key] = image
            while (paperCache.size > 4) paperCache.remove(paperCache.keys.first())
        }
    }
}

/** The four paper brush layers are baked together once per orientation/theme
 * (one 3.125 MiB raster, max four cache entries), then drawn as a single scaled
 * image. The reader's chosen paper remains independent. */
@Composable
fun Modifier.vresoPaperGround(): Modifier {
    val c = LocalDengyeColors.current
    return this.drawWithCache {
        val width = size.width.roundToInt().coerceAtLeast(1)
        val height = size.height.roundToInt().coerceAtLeast(1)
        val paper = paperGroundRaster(c.isDark, c.bg.toArgb(), paperRasterSize(width, height))
        val destination = IntSize(width, height)
        onDrawBehind {
            drawImage(paper, dstSize = destination, filterQuality = FilterQuality.Low)
        }
    }
}

/** Mid explicitly disables the library's liquid shader; don't allocate a full
 * page recording with no consumer. All supported High/Extra/legacy paths retain
 * their real source and material. */
@Composable
fun Modifier.vresoBackdropCapture(backdrop: MochiBackdrop?): Modifier =
    if (MochiGraphics.level >= MochiGraphicsLevel.High && backdrop != null) mochiBackdropSource(backdrop) else this

@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().vresoPaperGround())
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
                0.68f to Color(0xFF463F34).copy(alpha = 0.09f),
                1f to Color.White.copy(alpha = 0.52f)
            )
        }
    }
}

/**
 * A solid material fallback retains the same continuous-corner geometry, fine
 * rim and shadow. It is deliberately not presented as simulated refraction.
 * Actual high-tier glass already draws its own optical shadow and highlight.
 */
@Composable
fun Modifier.vresoGlassEdge(shape: Shape, fallback: Boolean): Modifier {
    val c = LocalDengyeColors.current
    return if (fallback) this.shadow(2.dp, shape, clip = false,
        ambientColor = Color.Black.copy(alpha = if (c.isDark) .28f else .07f),
        spotColor = Color.Black.copy(alpha = if (c.isDark) .28f else .08f))
        .border(.65.dp, rememberGlassRimBrush(), shape)
    else this
}

/**
 * Rounded, optically sampled surface. Capture the scrolling page in a separate
 * sibling with mochiBackdropSource; never capture a subtree with its own glass.
 * Solid material fallback preserves the same continuous curve and legible ink.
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
    // Legacy Android's solid path must use a platform round-rect outline.
    // Generic continuous-curve clipping on older graphics backends can exclude
    // the hit area of children even when their material is visibly rendered.
    val shape = remember(radius) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) MochiRoundedRectangle(radius)
        else RoundedCornerShape(radius)
    }
    val solid = if (c.isDark) Color(0xFF292A2D) else Color(0xFFFAF7EF)
    val material = remember(c, strong, solid) {
        MochiGlass(
            style = if (strong) MochiGlassStyle.Thick else MochiGlassStyle.Regular,
            adaptive = false,
            tint = c.bgSolid.copy(alpha = if (strong) 0.16f else 0.045f),
            fallback = solid
        )
    }
    val fallback = backdrop == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        MochiGraphics.level == MochiGraphicsLevel.Mid
    val styled = modifier.vresoGlassEdge(shape, fallback)
    if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // The actual library chooses its supported AGSL/GPU path or its material fallback.
        MochiGlassSurface(modifier = styled, material = material, backdrop = backdrop,
            cornerRadius = radius, contentAlignment = Alignment.TopStart) {
            if (fallback) Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                Color.White.copy(alpha = if (c.isDark) .045f else .5f), Color.Transparent,
                Color.Black.copy(alpha = if (c.isDark) .045f else .018f))), shape))
            content()
        }
    } else {
        Box(styled.clip(shape).background(Brush.verticalGradient(listOf(
            c.bgSolid, solid))), contentAlignment = Alignment.TopStart, content = content)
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
    shape: Shape = MochiRoundedRectangle(24.dp),
    hazeState: HazeState? = null,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalDengyeColors.current
    // A grouped paper surface is subtly lit; actual glass is used only above
    // separately captured content rather than sampling the card itself.
    val fill = if (hazeState != null) {
        Modifier.hazeEffect(state = hazeState, style = dengyeGlassHazeStyle(colors, strong))
    } else Modifier.background(Brush.verticalGradient(listOf(colors.bgSolid,
        if (colors.isDark) Color(0xFF242527) else Color(0xFFF8F4EB))))
    Column(modifier.clip(shape).then(fill).border(0.65.dp, colors.divider, shape)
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
 * Compact, actual Mochi segmented control: the visual track is about 34 dp,
 * with a 44 dp reserved interaction row; real drag/gel/haptic behavior comes
 * from the library rather than maintaining a second imitation implementation.
 */
@Composable
fun MacSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val c = LocalDengyeColors.current
    val density = LocalDensity.current
    val visualHeight = (34f + 12f * (density.fontScale - 1f).coerceIn(0f, 2f)).dp
    Box(modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        ui.feice.mochi.basic.MochiSegmentedControl(
            selectedIndex = selectedIndex.coerceIn(options.indices),
            onSelect = onSelect,
            items = remember(options) { options.toImmutableList() },
            modifier = Modifier.fillMaxWidth(),
            colors = ui.feice.mochi.basic.MochiSegmentedDefaults.colors(
                track = c.chipBg.compositeOver(c.bgSolid),
                thumb = c.bgSolid, selectedContent = c.text,
                content = c.text2,
                shadow = c.text.copy(alpha = .035f)
            ),
            behavior = ui.feice.mochi.basic.MochiSegmentedDefaults.behavior(
                height = visualHeight, segmentPadding = 7.dp, gel = .5f,
                trail = .42f, pressScale = 1.08f
            )
        )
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
 * A cover is the publication's actual proportions, not an app-generated binding.
 * Preserve the original artwork aspect and colours; subtle corner/edge finish only. A missing source is explicitly
 * a small typographic placeholder, never invented jacket art.
 */
@Suppress("UNUSED_PARAMETER") // Legacy callers still pass display/kicker/badge preferences.
@Composable
fun LiteraryBookCover(
    book: BookItem,
    modifier: Modifier = Modifier,
    titleSize: TextUnit = 12.5.sp,
    showKicker: Boolean = true,
    showAuthor: Boolean = true,
    showCoreadBadge: Boolean = false,
    paddingHorizontal: Dp = 9.dp,
    paddingVertical: Dp = 10.dp,
    largestEdge: Int = 1000
) {
    val c = LocalDengyeColors.current
    val artwork = rememberBookImage(book.coverImagePath, largestEdge = largestEdge)
    // Keep the shelf's aligned slot, but render the actual jacket at its natural
    // aspect ratio inside it. Very small continuous corners, a restrained print
    // edge and contact shadow improve touch without inventing a spine or artwork.
    val shape = remember { MochiRoundedRectangle(2.dp) }
    val paperEdge = c.text.copy(alpha = if (c.isDark) .11f else .075f)
    val ambient = Color.Black.copy(alpha = if (c.isDark) .24f else .095f)
    val spot = Color.Black.copy(alpha = if (c.isDark) .28f else .12f)
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        if (artwork != null) {
            val ratio = artwork.width.toFloat() / artwork.height.coerceAtLeast(1)
            Image(bitmap = artwork, contentDescription = book.title, contentScale = ContentScale.Fit,
                modifier = Modifier.aspectRatio(ratio)
                    .shadow(1.7.dp, shape, clip = false, ambientColor = ambient, spotColor = spot)
                    .clip(shape).border(.4.dp, paperEdge, shape))
        } else {
            Column(Modifier.fillMaxSize().shadow(1.7.dp, shape, clip = false,
                ambientColor = ambient, spotColor = spot).clip(shape).background(c.bgSolid)
                .border(.5.dp, c.divider, shape)
                .padding(horizontal = paddingHorizontal, vertical = paddingVertical),
                verticalArrangement = Arrangement.SpaceBetween) {
                if (showKicker) {
                    Text("无封面", fontFamily = VresoSans, fontSize = 10.sp, lineHeight = 13.sp,
                        color = c.text3, fontWeight = FontWeight.Normal, maxLines = 1)
                } else Spacer(Modifier.height(2.dp))
                Text(book.displayTitle.ifBlank { book.title }, fontFamily = VresoSans,
                    fontSize = titleSize, lineHeight = titleSize * 1.25f,
                    fontWeight = FontWeight.Medium, color = c.text,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (showAuthor && book.author.isNotBlank()) {
                    Text(book.author, fontFamily = VresoSans, fontSize = 10.sp, lineHeight = 13.sp,
                        color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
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
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState,
    modifier: Modifier = Modifier,
    backdrop: MochiBackdrop? = null
) {
    val colors = LocalDengyeColors.current
    var lastMessage by remember { mutableStateOf(message.orEmpty()) }
    SideEffect { if (message != null) lastMessage = message }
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
        // Reuse the visible collection's backdrop. A toast over an unrelated
        // reader/overlay uses the same legible optical fallback without reviving
        // a second full-window Haze capture for one short-lived message.
        GlassPanel(radius = 26.dp, backdrop = backdrop, strong = true) {
            Text(
                text = message ?: lastMessage,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                color = colors.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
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
