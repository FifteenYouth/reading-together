package com.readingtogether.reader.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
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
    motionEnabled: Boolean,
    enabled: Boolean = true
): Boolean = enabled && !restored && !externalOpen && !hasCrashReceipt && motionEnabled

private val foldEase = CubicBezierEasing(.20f, .77f, .18f, 1f)
private val pageEase = CubicBezierEasing(.34f, 0f, .2f, 1f)
private fun stage(value: Float, start: Float, end: Float) =
    foldEase.transform(((value - start) / (end - start)).coerceIn(0f, 1f))

/** The ink planes and the translucent fold use the launcher artwork's 192-unit grid.
 * Only draw/layer phases read the clock. The shelf keeps loading underneath. */
@Composable
internal fun VersoBrandFrame(fraction: Float, isDark: Boolean, modifier: Modifier = Modifier) =
    VersoBrandFrame({ fraction }, isDark, modifier)

@Composable
private fun VersoBrandFrame(fraction: () -> Float, isDark: Boolean, modifier: Modifier) {
    val c = LocalDengyeColors.current
    val ink = if (isDark) Color(0xFFF2EEE4) else Color(0xFF171719)
    val graphite = if (isDark) Color(0xFFB5B1A8) else Color(0xFF363637)
    val seam = if (isDark) Color(0xFF26272A) else Color(0xFFFFFEFA)
    Box(modifier.fillMaxSize().vresoPaperGround(), contentAlignment = Alignment.Center) {
        Column(Modifier.offset(y = (-28).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.size(176.dp).drawWithCache {
                val u = size.width / 192f
                fun plane(x: Float, y: Float, width: Float, height: Float) = Path().apply {
                    val rise = width * .466f
                    moveTo(x, y)
                    lineTo(x + width, y - rise)
                    lineTo(x + width, y - rise + height)
                    lineTo(x, y + height)
                    close()
                }
                val back = plane(59f, 47f, 35f, 92f)
                val vellum = plane(78f, 69f, 55f, 87f)
                val front = plane(109f, 80f, 24f, 82f)
                val backInk = Brush.linearGradient(listOf(graphite, ink, graphite),
                    Offset(59f, 47f), Offset(104f, 125f))
                val frontInk = Brush.linearGradient(listOf(graphite, ink),
                    Offset(133f, 70f), Offset(109f, 162f))
                val glass = Brush.horizontalGradient(
                    0f to graphite.copy(alpha = .68f), .23f to seam.copy(alpha = .42f),
                    .30f to seam, .38f to ink.copy(alpha = .36f),
                    .68f to graphite.copy(alpha = .26f), 1f to ink.copy(alpha = .08f),
                    startX = 78f, endX = 133f
                )
                val cast = Brush.radialGradient(listOf(Color.Black.copy(.21f), Color.Transparent),
                    Offset(87f, 139f), 56f)
                val hairline = Stroke(.9f)
                val glint = Brush.horizontalGradient(listOf(Color.Transparent, seam, Color.Transparent),
                    -10f, 10f)
                onDrawBehind {
                    val t = fraction().coerceIn(0f, 1f)
                    val left = stage(t, 0f, .46f)
                    val middle = stage(t, .105f, .58f)
                    val right = stage(t, .205f, .64f)
                    val light = ((t - .23f) / .48f).coerceIn(0f, 1f)
                    scale(u, u, Offset.Zero) {
                        scale(1f, .41f, Offset(87f, 139f)) {
                            drawCircle(cast, 56f, Offset(87f, 139f), alpha = middle)
                        }
                        // Project each leaf from its bound edge, then let the
                        // narrow reflection travel through the translucent sheet.
                        translate(top = -18f * (1f - left)) {
                            scale(.038f + .962f * sin(left * 1.5708f), 1f, Offset(94f, 77f)) {
                                drawPath(back, backInk)
                            }
                        }
                        if (middle > 0f) translate(top = 23f * (1f - middle)) {
                            scale(.02f + .98f * sin(middle * 1.5708f), 1f, Offset(94f, 96f)) {
                                drawPath(vellum, glass, alpha = middle)
                                drawPath(vellum, ink.copy(.17f), alpha = middle, style = hairline)
                                drawLine(seam, Offset(94f, 62f), Offset(94f, 148f), 1.45f, alpha = middle)
                                if (light > 0f && light < 1f) clipPath(vellum) {
                                    translate(left = 67f + 77f * light) {
                                        drawRect(glint, Offset(-10f, 38f), androidx.compose.ui.geometry.Size(20f, 122f),
                                            alpha = .68f * sin(light * 3.14159f))
                                    }
                                }
                            }
                        }
                        if (right > 0f) translate(left = 13f * (1f - right), top = -12f * (1f - right)) {
                            scale(.02f + .98f * sin(right * 1.5708f), 1f, Offset(109f, 121f)) {
                                drawPath(front, frontInk, alpha = right)
                            }
                        }
                    }
                }
            })
            Text(androidx.compose.ui.res.stringResource(com.readingtogether.reader.R.string.app_name),
                modifier = Modifier.graphicsLayer {
                    val reveal = stage(fraction(), .37f, .70f)
                    alpha = reveal
                    translationY = (1f - reveal) * 10.dp.toPx()
                }, color = c.text, fontFamily = VresoSans, fontWeight = FontWeight.Medium,
                fontSize = 32.sp, lineHeight = 42.sp, letterSpacing = (-.8).sp)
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
    // redraw during the final fade.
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
            timeline.animateTo(1f, tween(durationMillis = 1120, easing = LinearEasing)) {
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
        VersoBrandFrame({ brandFraction.value }, isDark, Modifier.fillMaxSize().graphicsLayer {
            val exit = exitFraction.value
            alpha = 1f - exit
            translationY = -12.dp.toPx() * exit
        })
    }
}
