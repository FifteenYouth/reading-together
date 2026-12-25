package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.ui.components.CloseIcon
import com.readingtogether.reader.ui.components.GlassPanel
import com.readingtogether.reader.ui.components.vresoDropdownAppearance
import com.readingtogether.reader.ui.components.vresoDropdownWidth
import com.readingtogether.reader.ui.components.SearchIcon
import com.readingtogether.reader.ui.components.ShelfIcon
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.basic.MochiIconDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiItemLayout
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.theme.MochiHostTheme
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.MochiMaterialsScope
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle

/** A symmetric navigation capsule, separate from the scrolling sampling layer. */
@Composable
internal fun CollectionNavHeight(): Dp = if (LocalDensity.current.fontScale > 1.3f) 68.dp else 56.dp

@Composable
internal fun CollectionNavHeader(title: String, subtitle: String, backdrop: MochiBackdrop?,
    modifier: Modifier = Modifier, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    val c = LocalDengyeColors.current
    GlassPanel(modifier.fillMaxWidth(), radius = CollectionNavHeight() / 2f, backdrop = backdrop, strong = true) {
        Box(Modifier.fillMaxWidth().height(CollectionNavHeight()).padding(horizontal = 6.dp)) {
            Box(Modifier.align(Alignment.CenterStart).width(84.dp), contentAlignment = Alignment.Center) { left() }
            Column(Modifier.align(Alignment.Center).padding(horizontal = 84.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, Modifier.semantics { heading() }, color = c.text, fontFamily = VresoSans,
                    fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-.35).sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = c.text2, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.align(Alignment.CenterEnd).width(84.dp), contentAlignment = Alignment.Center) { right() }
        }
    }
}

@Composable
internal fun CollectionAction(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    primary: Boolean = false, filled: Boolean = false, enabled: Boolean = true,
    description: String? = null, icon: (@Composable () -> Unit)? = null
) {
    val c = LocalDengyeColors.current
    val fg = when { !enabled -> c.text3; primary -> c.bgSolid; else -> c.text }
    val bg = when { primary && enabled -> c.text; filled || primary -> c.chipBg; else -> Color.Transparent }
    Row(modifier.clip(CircleShape).background(bg)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
        .heightIn(min = 48.dp).padding(horizontal = if (filled || primary) 14.dp else 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { icon(); Spacer(Modifier.width(5.dp)) }
        Text(label, color = fg, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun CollectionIconButton(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).background(LocalDengyeColors.current.chipBg).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) { icon() }

@Composable
internal fun CollectionSearch(value: String, label: String, onSubmit: (() -> Unit)? = null, onChange: (String) -> Unit) {
    val c = LocalDengyeColors.current
    val focus = LocalFocusManager.current
    BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = c.text, fontSize = 15.sp),
        cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); onSubmit?.invoke() }),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        decorationBox = { inner ->
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(c.chipBg).heightIn(min = 48.dp)
                .padding(start = 15.dp, end = if (value.isEmpty()) 15.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                SearchIcon(tint = c.text2, size = 17.dp)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(label, color = c.text3, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
                if (value.isNotEmpty()) CollectionIconButton("清除搜索", { onChange("") }) { CloseIcon(c.text2, size = 15.dp) }
            }
        })
}

@Composable
internal fun CollectionTabs(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val c = LocalDengyeColors.current
    val compact = options.size <= 3 && LocalDensity.current.fontScale <= 1.35f
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(c.chipBg)
        .then(if (compact) Modifier else Modifier.horizontalScroll(rememberScrollState()))
        .padding(horizontal = 3.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        options.forEach { (key, label) ->
            val active = key == selected
            Box((if (compact) Modifier.weight(1f) else Modifier).clip(CircleShape).background(if (active) c.bgSolid else Color.Transparent)
                .then(if (active) Modifier.border(.5.dp, c.glassBorder, CircleShape) else Modifier)
                .selectable(active, role = Role.Tab) { onSelect(key) }.heightIn(min = 43.dp).padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center) {
                Text(label, color = if (active) c.text else c.text2, fontSize = 14.sp, maxLines = 1,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
internal fun CollectionEmpty(title: String, explanation: String, action: (@Composable () -> Unit)? = null) {
    val c = LocalDengyeColors.current
    Column(Modifier.fillMaxWidth().collectionPanel().padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ShelfIcon(tint = c.text3, size = 30.dp)
        Spacer(Modifier.height(4.dp))
        Text(title, color = c.text, fontFamily = VresoSans, fontSize = 22.sp, lineHeight = 29.sp)
        Text(explanation, color = c.text2, fontSize = 14.sp, lineHeight = 22.sp)
        action?.invoke()
    }
}


/** Rounded opaque content group, distinct from live refractive chrome. */
@Composable
internal fun Modifier.collectionPanel(radius: Int = 24): Modifier {
    val c = LocalDengyeColors.current
    val shape = RoundedCornerShape(radius.dp)
    return this.clip(shape).background(c.bgSolid).border(.6.dp, c.glassBorder, shape)
}


/** During a real scroll/drag, only small body optics use the matching static
 * colour/rim. Floating nav and refractive page chrome never use this flag. */
internal val LocalCollectionMotion = staticCompositionLocalOf { false }

/** Denser editorial toolbar actions. The visual label stays small; taps keep a 44dp target. */
@Composable
internal fun CollectionCompactAction(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, emphasis: Boolean = false, description: String? = null,
    optical: Boolean = emphasis, trailingIcon: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null
) {
    val c = LocalDengyeColors.current
    val moving = LocalCollectionMotion.current
    val style = when {
        optical && moving -> MochiButtonStyle.Tonal
        optical -> MochiButtonStyle.Glass
        else -> MochiButtonStyle.Text
    }
    val fg = if (!enabled) c.text3 else if (optical || emphasis) c.text else c.text2
    // Glass-style body controls use Mochi's own isolated solid optical source,
    // not another capture of the scrolling root; no feedback/recursive blur.
    val surface = lerp(c.bgSolid, c.bg, if (c.isDark) .20f else .52f)
    val materials = MochiTheme.materials.let {
        if (!optical || moving) it else it.copy(control = MochiGlass(style = MochiGlassStyle.Regular,
            adaptive = false, tint = surface.copy(alpha = .10f), fallback = surface))
    }
    Box(modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        MochiMaterialsScope(materials) {
            MochiButton(onClick = { if (enabled) onClick() }, enabled = enabled, style = style,
                modifier = (if (optical) Modifier.widthIn(min = 62.dp) else Modifier)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        if (!enabled) disabled()
                        if (description != null) contentDescription = description
                    },
                colors = MochiButtonDefaults.colors(style).copy(
                    container = if (optical) surface else Color.Transparent,
                    content = fg, outline = if (optical) c.glassBorder.copy(alpha = c.glassBorder.alpha * .62f) else Color.Transparent,
                    pressedContainer = c.chipBg, glow = c.glassHighlight.copy(alpha = if (c.isDark) .11f else .28f),
                    disabledContainer = if (optical) surface.copy(alpha = .55f) else Color.Transparent,
                    disabledContent = c.text3),
                minHeight = 32.dp, cornerRadius = 17.dp,
                contentPadding = PaddingValues(horizontal = if (optical) 9.dp else 7.dp, vertical = 5.dp)) {
                // One Row child: MochiButton's own 8dp inter-child spacing would
                // otherwise add to each explicit icon spacer.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (icon != null) icon()
                    Text(label, color = fg, fontSize = 13.sp,
                        fontWeight = if (emphasis) FontWeight.SemiBold else FontWeight.Medium,
                        lineHeight = 18.sp, maxLines = 1)
                    trailingIcon?.invoke()
                }
            }
        }
    }
}

/** Test-only observation of the backdrop seen by the actual library controls.
 * These controls live inside the recorded collection content: a reference to
 * that page's source here makes the native render graph cyclic. */
internal val LocalCollectionControlBackdropProbe =
    staticCompositionLocalOf<((String, MochiBackdrop?) -> Unit)?> { null }

@Composable
private fun observeCollectionControlBackdrop(label: String) {
    val probe = LocalCollectionControlBackdropProbe.current
    if (probe != null) {
        val source = LocalMochiBackdrop.current
        SideEffect { probe(label, source) }
    }
}

/** Real Mochi search field with native focus/cancel animation, inside a compact touch area. */
@Composable
internal fun CollectionCompactSearch(value: String, label: String, onChange: (String) -> Unit, onFocus: (Boolean) -> Unit = {}) {
    val focus = LocalFocusManager.current
    val c = LocalDengyeColors.current
    val scheme = MochiTheme.colorScheme
    // Native Mochi SearchBar composites its 8% ink over surfaceContainer.
    // On our ivory deck that base should be the paper itself, not the heavier grouped background.
    MochiHostTheme(colors = scheme.copy(surfaceContainer = c.bgSolid, surfaceContainerHigh = c.bgSolid),
        textStyles = MochiTheme.textStyles, shapes = MochiTheme.shapes,
        motionScheme = MochiTheme.motionScheme, materials = MochiTheme.materials, shadows = MochiTheme.shadows) {
        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
            observeCollectionControlBackdrop(label)
            MochiSearchBar(query = value, onQueryChange = onChange, placeholder = label,
                modifier = Modifier.fillMaxWidth().onFocusChanged { onFocus(it.hasFocus) }.focusGroup()
                    .semantics { contentDescription = label },
                height = if (LocalDensity.current.fontScale > 1.3f) 44.dp else 36.dp,
                onSearch = { focus.clearFocus() }, onCancel = { focus.clearFocus() })
        }
    }
}

/** The selected criterion is an editorial index, not a row of bulky chips. */
@Composable
internal fun CollectionFilterRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val c = LocalDengyeColors.current
    val scroll = rememberScrollState()
    // The paper edge fades the final partial label instead of cutting a visible glyph
    // against the sort control. Scrolling still exposes every category and its hit target.
    Box(Modifier.fillMaxWidth().drawWithContent {
        drawContent()
        val fade = 23.dp.toPx().coerceAtMost(size.width / 3f)
        if (scroll.canScrollForward && fade > 0f) {
            val start = size.width - fade
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.bgSolid), startX = start, endX = size.width),
                topLeft = Offset(start, 0f), size = Size(fade, size.height))
        }
        if (scroll.canScrollBackward && fade > 0f) {
            drawRect(Brush.horizontalGradient(listOf(c.bgSolid, Color.Transparent), startX = 0f, endX = fade),
                size = Size(fade, size.height))
        }
    }) {
        Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 1.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            options.forEach { (key, label) ->
                val active = key == selected
                Box(Modifier.selectable(active, role = Role.Tab) { onSelect(key) }.heightIn(min = 40.dp),
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.clip(CircleShape).background(if (active) c.accentSoft else Color.Transparent)
                        .then(if (active) Modifier.border(.5.dp, c.accent.copy(alpha = .12f), CircleShape) else Modifier)
                        .padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(label, color = if (active) c.accent else c.text2, fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            lineHeight = 17.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CollectionMenu(
    label: String, expanded: Boolean, onExpandedChange: (Boolean) -> Unit,
    items: List<MochiItem>, onItemClick: (Int) -> Unit, icon: @Composable () -> Unit
) {
    val c = LocalDengyeColors.current
    // MochiPageMenuHost creates a source only when its overlay needs one.
    // Do not supply a captured LazyColumn as LocalMochiBackdrop: the search
    // and controls inside it must never sample their own recording.
    val appearance = vresoDropdownAppearance(c.bgSolid, c.text, c.isDark)
    val width = vresoDropdownWidth(items)
    val materials = MochiTheme.materials.copy(menu = appearance.glass)
    MochiMaterialsScope(materials) {
        observeCollectionControlBackdrop(label)
        MochiIconDropdown(
            expanded = expanded, onExpandedChange = onExpandedChange, items = items.toImmutableList(),
            onItemClick = onItemClick, modifier = Modifier.semantics { contentDescription = label },
            menuWidth = width, size = 38.dp,
            behavior = MochiDropdownDefaults.iconBehavior().copy(itemLayout = MochiItemLayout.Ios),
            colors = MochiDropdownDefaults.dropdownColors(
                buttonColor = Color.Transparent, buttonContentColor = c.text2,
                panelColor = appearance.fallback, panelContentColor = c.text,
                selectedColor = c.accentSoft, selectedContentColor = c.text,
                shadowColor = Color.Black.copy(alpha = if (c.isDark) .82f else .57f)
            ),
            icon = icon
        )
    }
}


/** Small, calm paper group framing the collection's search/index. */
@Composable
internal fun Modifier.collectionDeck(): Modifier {
    val c = LocalDengyeColors.current
    val shape = RoundedCornerShape(22.dp)
    return this.shadow(1.dp, shape, ambientColor = c.text.copy(alpha = .035f), spotColor = c.text.copy(alpha = .035f))
        .clip(shape).background(c.bgSolid).border(.6.dp, c.glassBorder, shape)
}
