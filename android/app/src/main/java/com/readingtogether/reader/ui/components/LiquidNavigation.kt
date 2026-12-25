package com.readingtogether.reader.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.effect.glass.MochiMorphGlassSurface
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel
import ui.feice.mochi.shape.MochiCapsule
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The indicator follows the same continuous page coordinate for both page swipes and bar scrubbing. */
internal fun lensBounds(width: Float, height: Float, count: Int, page: Float, rtl: Boolean, motion: Boolean): Rect {
    if (width <= 0 || height <= 0 || count <= 0) return Rect.Zero
    val slot = width / count
    val p = page.coerceIn(0f, (count - 1).toFloat())
    val fraction = p - floor(p)
    val traveling = if (motion) sin(fraction * PI).toFloat() else 0f
    val halfWidth = (slot * (0.46f + 0.19f * traveling)).coerceAtMost(width / 2)
    val halfHeight = height * (0.46f - 0.13f * traveling)
    val positioned = if (rtl) count - 1 - p else p
    val center = ((positioned + 0.5f) * slot).coerceIn(halfWidth, width - halfWidth)
    return Rect(center - halfWidth, height / 2 - halfHeight, center + halfWidth, height / 2 + halfHeight)
}

/** Pure selection of the optical coordinate. A pending release is held until
 * the pager actually settles, avoiding a one-frame return to the old detent. */
internal fun resolveLiquidPosition(finger: Float, pending: Int, release: Float, page: Float): Float = when {
    finger.isFinite() -> finger
    pending >= 0 -> release
    else -> page
}

private class LensInteraction(initialPage: Int) {
    var finger by mutableFloatStateOf(Float.NaN)
    var pending by mutableIntStateOf(-1)
    var release by mutableFloatStateOf(initialPage.toFloat())
    var releasing by mutableStateOf(false)
    var detent: Int = initialPage
    var releaseJob: Job? = null
    var generation = 0

    fun cancelRelease() {
        generation++
        releaseJob?.cancel()
        releaseJob = null
        releasing = false
        pending = -1
    }

    fun position(page: Float) = resolveLiquidPosition(finger, pending, release, page)
}

/** Optional native/instrumentation probe; no frame logging or counter when absent. */
internal val LocalLiquidInkCompositionProbe = staticCompositionLocalOf<(() -> Unit)?> { null }

/** A real refracted tray with an independently moving lens (both sample the page, never themselves). */
@Composable
fun FloatingGlassTabBar(
    settledTab: AppTab,
    pagerProgressProvider: () -> Float,
    backdrop: MochiBackdrop,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    pagerIsMoving: () -> Boolean = { false }
) {
    val colors = LocalDengyeColors.current
    val tabs = AppTab.entries
    val haptic = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val motion = ValueAnimator.areAnimatorsEnabled()
    val height = (54 + 10 * (density.fontScale - 1).coerceIn(0f, 1.5f)).dp
    val tray = remember(colors) { MochiGlass(adaptive = false, fallback = colors.bgSolid.copy(alpha = 0.96f)) }
    val lens = remember(colors) {
        MochiGlass(adaptive = false, tint = colors.accent.copy(alpha = if (colors.isDark) 0.10f else 0.055f),
            fallback = colors.accentSoft)
    }
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center) {
        val frame = Modifier.widthIn(max = 278.dp).fillMaxWidth().height(height)
            .vresoGlassEdge(MochiCapsule, MochiGraphics.level == MochiGraphicsLevel.Mid)
        MochiGlassSurface(modifier = frame, material = tray, backdrop = backdrop) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
                val w = constraints.maxWidth.toFloat()
                val h = constraints.maxHeight.toFloat()
                val scope = rememberCoroutineScope()
                val interaction = remember { LensInteraction(settledTab.ordinal) }
                val linkedPage = rememberUpdatedState(pagerProgressProvider)
                val linkedMotion = rememberUpdatedState(pagerIsMoving)
                val latestSettled = rememberUpdatedState(settledTab.ordinal)
                val latestSelect = rememberUpdatedState(onSelect)
                LaunchedEffect(settledTab, interaction.pending, interaction.releasing) {
                    if (!interaction.releasing && interaction.pending == settledTab.ordinal) interaction.pending = -1
                }
                // Only draw/layout observes continuous position and bounds. Composition
                // observes the rounded detent and a motion boolean, never every offset.
                // The pager already animates its offset; springing that moving value a
                // second time creates lag and restarts animation on every frame.
                val boundsState = remember(w, h, rtl, motion, interaction) {
                    derivedStateOf(structuralEqualityPolicy()) {
                        lensBounds(w, h, tabs.size, interaction.position(linkedPage.value()), rtl, motion)
                    }
                }
                val geometry = remember(boundsState) { { boundsState.value } }
                val hold = remember(w, h) { val area = Rect(0f, 0f, w, h); { area } }
                val side = remember(h) { { h } }
                val corner = remember(boundsState) { { boundsState.value.height * 0.5f } }
                val selectedVisual by remember(interaction) {
                    derivedStateOf(structuralEqualityPolicy()) {
                        interaction.position(linkedPage.value()).roundToInt().coerceIn(tabs.indices)
                    }
                }
                val moving by remember(motion, interaction) {
                    derivedStateOf(structuralEqualityPolicy()) {
                        val page = linkedPage.value()
                        motion && (interaction.finger.isFinite() || interaction.releasing || linkedMotion.value() ||
                            abs(page - page.roundToInt()) > .008f)
                    }
                }
                // Bounds are already physical pixels (including RTL mirroring).
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    MochiMorphGlassSurface(
                        bounds = geometry, cornerRadiusPx = corner,
                        hold = hold, holdRecipeSidePx = side, shadowScale = { 0.36f },
                        inMotion = moving, interactiveGlow = true, backdrop = backdrop, material = lens,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(Modifier.fillMaxSize().background(colors.accent.copy(alpha = if (colors.isDark) 0.13f else 0.075f)))
                    }
                }
                val count = tabs.size
                val drag = rememberDraggableState { delta ->
                    if (interaction.finger.isFinite() && w > 0) {
                        interaction.finger = (interaction.finger + delta * count / w * (if (rtl) -1 else 1)).coerceIn(0f, count - 1f)
                        val next = interaction.finger.roundToInt()
                        if (next != interaction.detent) {
                            interaction.detent = next
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
                Row(Modifier.fillMaxSize().selectableGroup().draggable(
                    state = drag, orientation = Orientation.Horizontal,
                    onDragStarted = { start ->
                        interaction.cancelRelease()
                        val x = if (rtl) w - start.x else start.x
                        interaction.finger = (x / w.coerceAtLeast(1f) * count - 0.5f).coerceIn(0f, count - 1f)
                        interaction.detent = interaction.finger.roundToInt()
                    },
                    onDragStopped = {
                        if (interaction.finger.isFinite()) {
                            val from = interaction.finger
                            val chosen = from.roundToInt().coerceIn(0, tabs.lastIndex)
                            interaction.cancelRelease()
                            val generation = interaction.generation
                            interaction.release = if (motion) from else chosen.toFloat()
                            interaction.pending = chosen
                            interaction.releasing = motion && abs(from - chosen) > .001f
                            interaction.finger = Float.NaN
                            latestSelect.value(tabs[chosen])
                            if (interaction.releasing) {
                                interaction.releaseJob = scope.launch {
                                    try {
                                        animate(from, chosen.toFloat(), animationSpec = spring(dampingRatio = .79f, stiffness = 510f)) { value, _ ->
                                            if (interaction.generation == generation) interaction.release = value
                                        }
                                    } finally {
                                        if (interaction.generation == generation) {
                                            interaction.release = chosen.toFloat()
                                            interaction.releasing = false
                                            if (latestSettled.value == chosen) interaction.pending = -1
                                        }
                                    }
                                }
                            }
                        }
                    }
                )) {
                    LocalLiquidInkCompositionProbe.current?.let { observer -> SideEffect { observer() } }
                    tabs.forEachIndexed { i, tab ->
                        val selected = settledTab == tab
                        val lit = i == selectedVisual
                        val tint by animateColorAsState(if (lit) colors.accent else colors.text2, label = "tabInk")
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                                .selectable(selected = selected, role = Role.Tab) {
                                    interaction.cancelRelease()
                                    interaction.finger = Float.NaN
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestSelect.value(tab)
                                },
                            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            when (tab) {
                                AppTab.SHELF -> ShelfIcon(tint = tint, size = 20.dp)
                                AppTab.LIBRARY -> LibraryIcon(tint = tint, size = 20.dp)
                                AppTab.PROFILE -> ProfileIcon(tint = tint, size = 20.dp)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(tab.label, color = tint, fontSize = 12.sp, lineHeight = 15.sp,
                                fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
