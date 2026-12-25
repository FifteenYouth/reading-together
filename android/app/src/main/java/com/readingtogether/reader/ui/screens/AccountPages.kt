package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.GlassPanel
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop

/** Content and chrome have separate recording layers. Nothing samples a backdrop that includes itself. */
private val LocalAccountGlass = staticCompositionLocalOf<MochiBackdrop?> { null }
internal val LocalAccountHeaderInset = staticCompositionLocalOf { 0.dp }

@Composable
internal fun AccountViewport(
    compactChrome: Boolean = false,
    chrome: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDengyeColors.current
    val fontScale = LocalDensity.current.fontScale
    val chromeHeight = (54 + 14 * (fontScale - 1f).coerceIn(0f, 2f)).dp
    val paper = rememberMochiBackdrop(c.bg)
    val page = rememberMochiBackdrop(c.bg)
    Box(
        Modifier.fillMaxSize().background(c.bg).pointerInput(Unit) { /* Block the page below. */ }
            .statusBarsPadding().navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        // A restrained ambient light field gives refractive group edges a real, independently recorded surface.
        Box(
            Modifier.fillMaxSize().mochiBackdropSource(paper)
                .background(c.bg)
                .background(Brush.verticalGradient(listOf(
                    c.bgSolid, c.bg, c.bgSolid.copy(alpha = if (c.isDark) .34f else .48f)
                )))
        )
        CompositionLocalProvider(LocalAccountGlass provides paper, LocalAccountHeaderInset provides chromeHeight + 18.dp) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxSize().mochiBackdropSource(page),
                content = content
            )
            Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                GlassPanel(
                    modifier = if (compactChrome) Modifier.width(chromeHeight + 2.dp) else Modifier.fillMaxWidth(),
                    radius = chromeHeight / 2, backdrop = page, strong = true
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = chromeHeight).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (compactChrome) Arrangement.Center else Arrangement.spacedBy(6.dp),
                        content = chrome
                    )
                }
            }
        }
    }
}

@Composable
internal fun AccountPage(
    onBack: () -> Unit,
    navTitle: String = "",
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDengyeColors.current
    AccountViewport(compactChrome = navTitle.isBlank(), chrome = {
        AccountIcon("返回", onBack) { BackIcon(tint = c.text, size = 20.dp) }
        if (navTitle.isNotBlank()) {
            Text(navTitle, modifier = Modifier.weight(1f), color = c.text, fontSize = 16.sp,
                fontFamily = VresoSans, fontWeight = FontWeight.Medium)
            trailing()
        }
    }, content = content)
}

@Composable
internal fun AccountIcon(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val c = LocalDengyeColors.current
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(c.glassPill)
            .border(.7.dp, c.glassBorder, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { icon() }
}

@Composable
internal fun AccountTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    val c = LocalDengyeColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, Modifier.semantics { heading() }, color = c.text, fontFamily = VresoSans,
            fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 40.sp)
        if (!subtitle.isNullOrBlank()) AccountCaption(subtitle)
    }
}

@Composable
internal fun AccountCaption(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = LocalDengyeColors.current.text2, fontSize = 13.sp, lineHeight = 20.sp)
}

@Composable
internal fun AccountGroup(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDengyeColors.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (title != null) {
            Text(title, Modifier.padding(start = 3.dp).semantics { heading() }, color = c.text2,
                fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        GlassPanel(Modifier.fillMaxWidth(), radius = 27.dp, backdrop = LocalAccountGlass.current, strong = true) {
            // One reflective surface per section, never a fragile shader per settings row.
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(27.dp)), content = content)
        }
    }
}

@Composable
internal fun AccountRule() {
    HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.6.dp, color = LocalDengyeColors.current.divider)
}

@Composable
internal fun AccountRow(
    title: String,
    detail: String? = null,
    action: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val c = LocalDengyeColors.current
    Row(
        Modifier.fillMaxWidth().then(if (action == null) Modifier else Modifier.clickable(role = Role.Button, onClick = action))
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = c.text, fontSize = 16.sp, lineHeight = 22.sp)
            if (!detail.isNullOrBlank()) AccountCaption(detail)
        }
        if (trailing != null) trailing() else if (action != null) ChevronRightIcon(tint = c.text3, size = 14.dp)
    }
}

@Composable
internal fun AccountAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false
) {
    val c = LocalDengyeColors.current
    val tint = when {
        !enabled -> c.chipBg
        primary -> c.accentSoft
        else -> c.glassPill
    }
    val ink = when {
        !enabled -> c.text3
        destructive -> if (c.isDark) Color(0xFFFF9D8E) else Color(0xFF9C352C)
        else -> c.text
    }
    GlassPanel(modifier, radius = 26.dp, strong = primary) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(tint)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) { Text(label, color = ink, fontFamily = VresoSans,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp) }
    }
}

@Composable
internal fun AccountChoices(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalDengyeColors.current
    val scale = LocalDensity.current.fontScale
    MochiSegmentedControl(
        selectedIndex = selected, onSelect = onSelect, items = remember(labels) { labels.toImmutableList() },
        modifier = Modifier.fillMaxWidth(),
        colors = MochiSegmentedDefaults.colors(track = c.chipBg, thumb = c.bgSolid,
            selectedContent = c.text, content = c.text2, shadow = Color.Black.copy(alpha = if (c.isDark) .24f else .13f)),
        behavior = MochiSegmentedDefaults.behavior(height = (50 + 14 * (scale - 1f).coerceIn(0f, 2f)).dp,
            segmentPadding = 8.dp, gel = .9f, trail = .75f, pressScale = 1.10f)
    )
}

@Composable
internal fun AccountError(message: String) {
    val c = LocalDengyeColors.current
    Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = if (c.isDark) Color(0xFFFFA899) else Color(0xFFA13B2C),
        fontSize = 14.sp, lineHeight = 21.sp)
}

/** Persistent labels (not placeholders) keep keyboard and TalkBack navigation meaningful. */
@Composable
internal fun AccountField(
    label: String, value: String, onChange: (String) -> Unit,
    hint: String, password: Boolean = false, secretKeyboard: Boolean = password,
    multiline: Boolean = false, url: Boolean = false, trailing: @Composable (() -> Unit)? = null
) {
    val c = LocalDengyeColors.current
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = c.text2, fontSize = 13.sp, lineHeight = 18.sp)
            trailing?.invoke()
        }
        BasicTextField(value = value, onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
            singleLine = !multiline,
            textStyle = TextStyle(color = c.text, fontFamily = VresoSans, fontSize = 16.sp, lineHeight = 24.sp),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = when { secretKeyboard -> KeyboardType.Password; url -> KeyboardType.Uri; else -> KeyboardType.Text }),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().padding(top = 5.dp)
                    .heightIn(min = if (multiline) 72.dp else 46.dp)
                    .clip(RoundedCornerShape(18.dp)).background(c.chipBg)
                    .border(if (focused) 1.1.dp else .7.dp, if (focused) c.accent else c.glassBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, color = c.text3, fontSize = 15.sp, lineHeight = 21.sp)
                    inner()
                }
            })
    }
}
