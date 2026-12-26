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

/** Three leaves open around one binding. Only the small drawing surface and
 * wordmark layer observe the timeline, leaving the shelf free to load. */
@Composable
internal fun VersoBrandFrame(fraction: Float, isDark: Boolean, modifier: Modifier = Modifier) =
    VersoBrandFrame({ fraction }, isDark, modifier)

@Composable
private fun VersoBrandFrame(fraction: () -> Float, isDark: Boolean, modifier: Modifier) {
    val c = LocalDengyeColors.current
    val page = remember { Path() }
    val ribbon = remember { Path() }
    val paper = if (isDark) Color(0xFFF0EDE3) else Color(0xFF292721)
    val edge = if (isDark) Color(0xFFABA69D) else Color(0xFF68635B)
    Box(modifier.fillMaxSize().vresoPaperGround(), contentAlignment = Alignment.Center) {
        Column(Modifier.offset(y = (-22).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.size(156.dp, 124.dp).drawWithCache {
                val u = (size.width / 156f).coerceAtLeast(.01f)
                val spine = Offset(size.width * .5f, size.height * .5f + 7f * u)
                val left = Brush.horizontalGradient(listOf(paper, edge, paper), -58*u, 0f)
                val right = Brush.horizontalGradient(listOf(paper, edge, paper), 0f, 58*u)
                val leaf = Brush.horizontalGradient(listOf(edge, paper), -36*u, 5*u)
                val trim = Stroke(.85f * u)
                onDrawBehind {
                    val t = fraction().coerceIn(0f, 1f)
                    val open = stage(t, 0f, .48f)
                    val turn = pageEase.transform(((t - .07f) / .53f).coerceIn(0f, 1f))
                    val tip = stage(t, .38f, .65f)
                    translate(spine.x, spine.y) {
                        // A leaf pivots around its inner edge. Its projected width
                        // follows the angle while the free edge bows during the turn.
                        fun drawLeaf(angle: Float, ink: Brush, height: Float, rise: Float) {
                            val x = 56f * u * sin(angle)
                            val bend = kotlin.math.cos(angle) * u
                            val y = -32f * u
                            val outerY = y - rise * u - 8f * bend
                            val h = height * u
                            page.reset()
                            page.moveTo(0f, y)
                            page.cubicTo(.30f*x, y - 10*u, .74f*x, outerY - 4*u, x, outerY)
                            page.lineTo(x, outerY + h)
                            page.cubicTo(.74f*x, outerY + h - 4*u, .30f*x, y + h - 10*u, 0f, y + h)
                            page.close()
                            drawPath(page, ink)
                            drawPath(page, c.bg, style = trim)
                        }
                        val spread = .045f + 1.44f * open
                        drawLeaf(-spread, left, 72f, 13f)
                        drawLeaf(spread, right, 72f, 13f)
                        drawLeaf(1.32f * open - 2.02f * turn, leaf, 71f, 18f)
                        if (tip > 0f) {
                            val x = 34f * u
                            val end = (16f + 26f * tip) * u
                            ribbon.reset()
                            ribbon.moveTo(x, 10*u)
                            ribbon.lineTo(x + 8*u, 9*u)
                            ribbon.lineTo(x + 8*u, end - u)
                            ribbon.lineTo(x + 4*u, end - 4*u)
                            ribbon.lineTo(x, end)
                            ribbon.close()
                            drawPath(ribbon, c.accent, alpha = tip)
                        }
                    }
                }
            })
            Text(androidx.compose.ui.res.stringResource(com.readingtogether.reader.R.string.app_name),
                modifier = Modifier.graphicsLayer {
                    val reveal = stage(fraction(), .27f, .63f)
                    alpha = reveal
                    translationY = (1f - reveal) * 10.dp.toPx()
                }, color = c.text, fontFamily = VresoSans, fontWeight = FontWeight.Medium,
                fontSize = 34.sp, lineHeight = 44.sp, letterSpacing = (-.9).sp)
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
