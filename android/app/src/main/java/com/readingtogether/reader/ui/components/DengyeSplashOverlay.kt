package com.readingtogether.reader.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans

internal fun shouldPlayBrandLaunch(
    restored: Boolean,
    externalOpen: Boolean,
    hasCrashReceipt: Boolean,
    motionEnabled: Boolean
): Boolean = !restored && !externalOpen && !hasCrashReceipt && motionEnabled

private val foldEase = CubicBezierEasing(.20f, .77f, .18f, 1f)
private val pageEase = CubicBezierEasing(.34f, 0f, .2f, 1f)
private fun stage(value: Float, start: Float, end: Float) =
    foldEase.transform(((value - start) / (end - start)).coerceIn(0f, 1f))

/**
 * The three-plane motif from the existing launcher, made into a short opening
 * folio: a reflected spine, the rear leaf, translucent middle leaf and final
 * ink leaf unfold independently. The glass plaque and wordmark settle before
 * the page-reveal transition. Draw on a small Canvas, not a full-screen GPU
 * capture; launch animation must never be a prerequisite for the reader.
 */
@Composable
internal fun VresoBrandFrame(fraction: Float, isDark: Boolean, modifier: Modifier = Modifier) =
    VresoBrandFrame({ fraction }, isDark, modifier)

/** Timeline reads occur only in draw/layer phases, not composition or text measurement. */
@Composable
private fun VresoBrandFrame(fraction: () -> Float, isDark: Boolean, modifier: Modifier) {
    val c = LocalDengyeColors.current
    val leafPaths = remember { Array(3) { Path() } }
    val backInk = if (isDark) Color(0xFF989C9F) else Color(0xFF2C3031)
    val frontInk = if (isDark) Color(0xFFEFEEE8) else Color(0xFF1D2123)
    Box(modifier.fillMaxSize().background(c.bg), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().drawWithCache {
            val center = Offset(size.width / 2, size.height * .43f)
            // Modifier detachment/re-measure may transiently provide a zero size.
            // Android's native radial shader requires a strictly positive radius.
            val radius = (size.minDimension * .66f).coerceAtLeast(1f)
            val paperGradient = Brush.verticalGradient(listOf(
                if (isDark) Color(0xFF202125) else Color(0xFFECE7DC), c.bg,
                if (isDark) Color(0xFF111214) else Color(0xFFF6F2E8)))
            val light = Brush.radialGradient(listOf(
                if (isDark) Color(0x255C687A) else Color(0xF0FFFBF1), Color.Transparent), center, radius = radius)
            onDrawBehind { drawRect(paperGradient); drawCircle(light, radius, center) }
        })
        Column(Modifier.offset(y = (-21).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(178.dp)) {
                if (size.width <= 0f || size.height <= 0f) return@Canvas
                val t = fraction().coerceIn(0f, 1f)
                val plaque = stage(t, 0f, .28f)
                val back = stage(t, .045f, .42f)
                val centre = stage(t, .12f, .58f)
                val front = stage(t, .27f, .69f)
                val glint = stage(t, .16f, .70f)
                val u = size.width / 178f
                val origin = Offset(size.width / 2, size.height / 2 - 4f * u)
                // Continuous movement from a shallow secret seam to a tactile rounded tile.
                val halfW = (33f + 43f * plaque) * u
                val halfH = (45f + 31f * plaque) * u
                val corner = (24f + 11f * plaque) * u
                val topLeft = Offset(origin.x - halfW, origin.y - halfH)
                val tileSize = Size(halfW * 2f, halfH * 2f)
                val tileColor = if (isDark) Color(0xFF25272B) else Color(0xFFF5F2E9)
                for (i in 8 downTo 1) {
                    val d = i * .65f * u
                    drawRoundRect(Color.Black.copy(alpha = (.009f + (8 - i) * .0018f) * plaque),
                        topLeft + Offset(-d, d * .48f + 3f * u),
                        Size(tileSize.width + d * 2, tileSize.height + d * 2),
                        CornerRadius(corner + d))
                }
                drawRoundRect(Brush.linearGradient(listOf(
                    if (isDark) Color(0xFF3D4145) else Color(0xFFFFFFFF), tileColor,
                    if (isDark) Color(0xFF191B1E) else Color(0xFFE4DED1)), topLeft,
                    topLeft + Offset(tileSize.width, tileSize.height)), topLeft, tileSize, CornerRadius(corner))
                drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = if (isDark) .31f else .96f),
                    Color.White.copy(alpha = .04f), Color.Black.copy(alpha = if (isDark) .22f else .11f)),
                    topLeft, topLeft + Offset(tileSize.width, tileSize.height)), topLeft, tileSize,
                    CornerRadius(corner), style = Stroke(.85f * u))
                // Each leaf turns from its own hinge. Arc-shaped leading edge and a
                // moving highlight express the bend, instead of simply scaling a logo.
                fun leaf(path: Path, x0: Float, x1: Float, y0: Float, y1: Float, h: Float,
                         hinge: Float, p: Float, stagger: Float): Path {
                    val spread = .035f + .965f * p
                    val bend = sin(p * PI).toFloat() * (if (x0 < hinge) -1 else 1) * 12f
                    fun point(x: Float, y: Float) = Offset(origin.x + (hinge + (x - hinge) * spread) * u,
                        origin.y + (y + (1f - p) * stagger) * u)
                    val a = point(x0, y0); val b = point(x1, y1)
                    val d = point(x0, y0 + h); val e = point(x1, y1 + h)
                    return path.apply {
                        reset()
                        moveTo(a.x, a.y)
                        cubicTo(a.x + (b.x - a.x) * .36f, a.y - bend * u,
                            b.x - (b.x - a.x) * .20f, b.y - bend * .28f * u, b.x, b.y)
                        cubicTo(b.x + bend * .16f * u, b.y + h * .33f * u,
                            e.x + bend * .24f * u, e.y - h * .31f * u, e.x, e.y)
                        cubicTo(e.x - (e.x - d.x) * .28f, e.y + bend * .34f * u,
                            d.x + (e.x - d.x) * .38f, d.y + bend * .75f * u, d.x, d.y)
                        close()
                    }
                }
                fun renderLeaf(path: Path, ink: List<Color>, drawShadow: Boolean) {
                    if (drawShadow) {
                        translate(left = 2.8f * u, top = 4.3f * u) {
                            drawPath(path, Color.Black.copy(alpha = if (isDark) .28f else .14f))
                        }
                    }
                    drawPath(path, Brush.linearGradient(ink,
                        origin + Offset(-49f * u, -45f * u), origin + Offset(49f * u, 56f * u)))
                }
                // Match the recognizable three upright planes in ic_launcher_foreground_img.
                translate(top = -7f * u) { scale(scaleX = .86f, scaleY = .86f, pivot = origin) {
                val seam = (1f - .8f * centre) * stage(t, 0f, .16f)
                drawLine(Brush.verticalGradient(listOf(Color.Transparent,
                    c.accent.copy(alpha = .82f * seam), Color.Transparent),
                    origin.y - 54f * u, origin.y + 63f * u),
                    origin - Offset(0f, 54f * u), origin + Offset(0f, 63f * u), (1.4f + 2f * (1f - back)) * u)
                if (back > .015f) {
                    val path = leaf(leafPaths[0], -40f, -7f, -37f, -54f, 86f, -7f, back, -7f)
                    renderLeaf(path, listOf(backInk.copy(alpha = .85f), backInk, backInk.copy(alpha = .98f)), true)
                }
                if (centre > .015f) {
                    val path = leaf(leafPaths[1], -23f, 39f, -16f, -46f, 83f, -7f, centre, 7f)
                    val light = if (isDark) Color(0xFFB9C4CD) else Color(0xFFF9F8F5)
                    val shade = if (isDark) Color(0xFF59616A) else Color(0xFF90979C)
                    renderLeaf(path, listOf(shade.copy(alpha = .87f), light.copy(alpha = .88f),
                        light.copy(alpha = .53f), shade.copy(alpha = .83f)), true)
                    clipPath(path) {
                        val x = origin.x + (-63f + 113f * glint) * u
                        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .45f),
                            Color.Transparent), startX = x - 10f * u, endX = x + 12f * u),
                            topLeft = Offset(x - 10f * u, origin.y - 58f * u), size = Size(22f * u, 125f * u))
                        drawLine(Color.White.copy(alpha = .68f * centre),
                            Offset(origin.x + (-7f - 16f * centre) * u, origin.y - 16f * u),
                            Offset(origin.x + (-7f - 16f * centre) * u, origin.y + 67f * u), .8f * u)
                    }
                    drawPath(path, Color.White.copy(alpha = if (isDark) .21f else .51f), style = Stroke(.48f * u))
                }
                if (front > .015f) {
                    val path = leaf(leafPaths[2], 16f, 39f, 1f, -10f, 75f, 39f, front, 10f)
                    renderLeaf(path, listOf(frontInk.copy(alpha = .87f), frontInk), true)
                    drawPath(path, Color.White.copy(alpha = if (isDark) .25f else .09f), style = Stroke(.45f * u))
                }
                } }
            }
            Spacer(Modifier.height(12.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    val word = stage(fraction(), .47f, .76f)
                    alpha = word
                    translationY = (1f - word) * 8.dp.toPx()
                }) {
                Text("Vreso", color = c.text, fontFamily = VresoSans, fontWeight = FontWeight.SemiBold,
                    fontSize = 29.sp, lineHeight = 37.sp, letterSpacing = (-.35).sp)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.width(20.dp).height(.7.dp).graphicsLayer {
                        scaleX = .60f + .40f * stage(fraction(), .47f, .76f)
                    }.background(c.accent.copy(alpha = .6f)))
                    Text("灯页", Modifier.padding(horizontal = 8.dp), color = c.text2, fontFamily = VresoSans,
                        fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 3.sp)
                    Box(Modifier.width(20.dp).height(.7.dp).graphicsLayer {
                        scaleX = .60f + .40f * stage(fraction(), .47f, .76f)
                    }.background(c.accent.copy(alpha = .6f)))
                }
            }
        }
    }
}

@Composable
fun DengyeSplashOverlay(
    isDark: Boolean,
    onProgressChanged: (exitProgress: Float) -> Unit,
    onFinished: () -> Unit
) {
    val motion = ValueAnimator.areAnimatorsEnabled()
    val finish by rememberUpdatedState(onFinished)
    val progress by rememberUpdatedState(onProgressChanged)
    val timeline = remember { Animatable(0f) }
    // Once the wordmark has settled, the small icon and static background no longer
    // redraw during the final whole-folio layer translation.
    val brandFraction = remember { derivedStateOf { timeline.value.coerceAtMost(.76f) } }
    val exitFraction = remember {
        derivedStateOf { pageEase.transform(((timeline.value - .78f) / .22f).coerceIn(0f, 1f)) }
    }
    var finished by remember { mutableStateOf(false) }
    val publishedExit = remember { floatArrayOf(0f) }
    fun complete() {
        if (finished) return
        finished = true
        // A user skip can coincide with the last frame of the animation; emit
        // a single terminal progress notification and never re-open the reveal gate.
        if (publishedExit[0] < 1f) {
            publishedExit[0] = 1f
            progress(1f)
        }
        finish()
    }
    LaunchedEffect(motion) {
        if (!motion) complete()
        else {
            timeline.animateTo(1f, tween(durationMillis = 1340, easing = LinearEasing)) {
                val exit = pageEase.transform(((value - .78f) / .22f).coerceIn(0f, 1f))
                if (!finished && exit > publishedExit[0]) {
                    publishedExit[0] = exit
                    progress(exit)
                }
            }
            complete()
        }
    }
    if (!motion || finished) return
    Box(Modifier.fillMaxSize().clipToBounds().testTag("vreso-brand-launch")
        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() },
            role = Role.Button, onClickLabel = "跳过开场动画", onClick = ::complete)) {
        VresoBrandFrame({ brandFraction.value }, isDark, Modifier.fillMaxSize().graphicsLayer {
            val exit = exitFraction.value
            // The folio rolls back toward the edge, exposing the real underlying
            // app as it travels. No second bitmap or full window capture.
            transformOrigin = TransformOrigin(0f, .5f)
            scaleX = 1f - .12f * exit
            scaleY = 1f - .045f * exit
            shape = RoundedCornerShape((32f * exit).dp)
            clip = exit > 0f
            translationX = -size.width * exit
            translationY = -size.height * .012f * exit
        })
    }
}
