package com.readingtogether.reader.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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

/** A real refracted tray with an independently moving lens (both sample the page, never themselves). */
@Composable
fun FloatingGlassTabBar(
    settledTab: AppTab,
    pagerProgressProvider: () -> Float,
    backdrop: MochiBackdrop,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier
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
                var finger by remember { mutableFloatStateOf(Float.NaN) }
                // On release the lens stays on the chosen detent until the pager catches up;
                // no flash back to the page the drag began on.
                var pending by remember { mutableStateOf<Int?>(null) }
                var detent by remember { mutableIntStateOf(settledTab.ordinal) }
                LaunchedEffect(settledTab, pending) {
                    if (pending == settledTab.ordinal) pending = null
                }
                val linkedPage by rememberUpdatedState(pagerProgressProvider)
                val position = when {
                    !finger.isNaN() -> finger
                    pending != null -> pending!!.toFloat()
                    else -> linkedPage()
                }
                val smooth by animateFloatAsState(position, spring(dampingRatio = 0.79f, stiffness = 510f), label = "liquidLens")
                val geometry = { lensBounds(w, h, tabs.size, if (motion) smooth else position, rtl, motion) }
                // Bounds are already in physical pixels (including RTL mirroring).
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    MochiMorphGlassSurface(
                    bounds = geometry, cornerRadiusPx = { geometry().height * 0.5f },
                    hold = { Rect(0f, 0f, w, h) },
                    holdRecipeSidePx = { h }, shadowScale = { 0.36f },
                    inMotion = motion && (!finger.isNaN() || abs(smooth - position) > 0.008f),
                    interactiveGlow = true, backdrop = backdrop, material = lens,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(Modifier.fillMaxSize().background(colors.accent.copy(alpha = if (colors.isDark) 0.13f else 0.075f)))
                }
                }
                val count = tabs.size
                val drag = rememberDraggableState { delta ->
                    if (!finger.isNaN() && w > 0) {
                        finger = (finger + delta * count / w * (if (rtl) -1 else 1)).coerceIn(0f, count - 1f)
                        val next = finger.roundToInt()
                        if (next != detent) {
                            detent = next
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
                Row(Modifier.fillMaxSize().selectableGroup().draggable(
                    state = drag, orientation = Orientation.Horizontal,
                    onDragStarted = { start ->
                        pending = null
                        val x = if (rtl) w - start.x else start.x
                        finger = (x / w.coerceAtLeast(1f) * count - 0.5f).coerceIn(0f, count - 1f)
                        detent = finger.roundToInt()
                    },
                    onDragStopped = {
                        if (!finger.isNaN()) {
                            val chosen = finger.roundToInt().coerceIn(0, tabs.lastIndex)
                            pending = if (chosen == settledTab.ordinal) null else chosen
                            finger = Float.NaN
                            onSelect(tabs[chosen])
                        }
                    }
                )) {
                    tabs.forEachIndexed { i, tab ->
                        val selected = settledTab == tab
                        val lit = i == position.roundToInt()
                        val tint by animateColorAsState(if (lit) colors.accent else colors.text2, label = "tabInk")
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                                .selectable(selected = selected, role = Role.Tab) {
                                    pending = null
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(tab)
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
