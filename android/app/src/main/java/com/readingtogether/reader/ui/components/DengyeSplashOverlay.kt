package com.readingtogether.reader.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.R
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import kotlinx.coroutines.delay

internal fun shouldPlayBrandLaunch(
    restored: Boolean,
    externalOpen: Boolean,
    hasCrashReceipt: Boolean,
    motionEnabled: Boolean
): Boolean = !restored && !externalOpen && !hasCrashReceipt && motionEnabled

/**
 * A short, dismissible continuation of Android's system launch screen using the existing
 * brand sculpture. All library IO continues underneath; no invented extra intro page,
 * black frame or extra renderer/backdrop allocation on launch.
 */
@Composable
fun DengyeSplashOverlay(
    isDark: Boolean,
    onProgressChanged: (exitProgress: Float) -> Unit,
    onFinished: () -> Unit
) {
    val colors = LocalDengyeColors.current
    val motion = ValueAnimator.areAnimatorsEnabled()
    val finish by rememberUpdatedState(onFinished)
    val progress by rememberUpdatedState(onProgressChanged)
    val unfold = remember { Animatable(0f) }
    val dissolve = remember { Animatable(0f) }
    var finished by remember { mutableStateOf(false) }
    val ease = remember { CubicBezierEasing(.16f, .9f, .24f, 1f) }
    fun complete() {
        if (finished) return
        finished = true
        progress(1f)
        finish()
    }
    LaunchedEffect(motion) {
        if (!motion) {
            complete()
        } else {
            unfold.animateTo(1f, tween(durationMillis = 460, easing = ease))
            delay(65)
            dissolve.animateTo(1f, tween(durationMillis = 235)) { progress(value) }
            complete()
        }
    }
    if (!motion || finished) return

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - dissolve.value }
        .background(colors.bg)
        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() },
            role = Role.Button, onClickLabel = "跳过开场动画", onClick = ::complete),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val p = unfold.value
            val center = Offset(size.width * .5f, size.height * .43f)
            drawCircle(
                Brush.radialGradient(
                    listOf(colors.accent.copy(alpha = if (isDark) .065f else .04f), Color.Transparent),
                    center = center, radius = size.minDimension * .53f
                ),
                radius = size.minDimension * .53f, center = center
            )
            drawLine(
                Brush.verticalGradient(listOf(Color.Transparent, colors.accent.copy(alpha = .17f * p), Color.Transparent),
                    startY = size.height * .18f, endY = size.height * .78f),
                start = Offset(center.x, size.height * .18f),
                end = Offset(center.x, size.height * .78f), strokeWidth = .65.dp.toPx()
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                val p = unfold.value
                translationY = (1f - p) * 7.dp.toPx() - dissolve.value * 9.dp.toPx()
            }) {
            val iconShape = RoundedCornerShape(34.dp)
            Box(Modifier.size(138.dp)
                .graphicsLayer {
                    val scale = .92f + .08f * unfold.value
                    scaleX = scale; scaleY = scale
                }
                .shadow(18.dp, iconShape, clip = false)
                .clip(iconShape)
                .background(Color(0xFFF0EFED))
                .border(.65.dp, Color.White.copy(alpha = .8f), iconShape),
                contentAlignment = Alignment.Center) {
                // The shared launcher foreground contains the original document/glass motif.
                Image(painter = painterResource(R.drawable.ic_launcher_foreground_img),
                    contentDescription = null, modifier = Modifier.requiredSize(202.dp))
                Canvas(Modifier.fillMaxSize()) {
                    val x = (-.45f + 1.9f * unfold.value) * size.width
                    drawRect(Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = .20f), Color.Transparent),
                        start = Offset(x - size.width * .24f, 0f), end = Offset(x + size.width * .24f, size.height * .30f)
                    ))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("Vreso", color = colors.text, fontFamily = VresoSans, fontWeight = FontWeight.Medium,
                fontSize = 29.sp, lineHeight = 36.sp, letterSpacing = (-.35).sp,
                modifier = Modifier.graphicsLayer { alpha = .7f + .3f * unfold.value })
            Spacer(Modifier.height(7.dp))
            Box(Modifier.width(28.dp).height(2.dp).background(colors.accent, RoundedCornerShape(1.dp)))
        }
    }
}
