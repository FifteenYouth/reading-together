package com.readingtogether.reader.ui.screens

import android.os.Build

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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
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
import com.readingtogether.reader.ui.components.AmbientBackdrop
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.GlassPanel
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.rememberGlassRimBrush
import com.readingtogether.reader.ui.components.vresoBackdropCapture
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.list.MochiListIconTile
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.rememberMochiBackdrop

/** Content and chrome have separate recording layers. Nothing samples a backdrop that includes itself. */
internal val LocalAccountHeaderInset = staticCompositionLocalOf { 0.dp }
private val LocalAccountPaper = staticCompositionLocalOf<MochiBackdrop?> { null }

@Composable
internal fun AccountViewport(
    compactChrome: Boolean = false,
    sharedBackdrop: MochiBackdrop? = null,
    captureBackdrop: Boolean = true,
    chrome: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDengyeColors.current
    val fontScale = LocalDensity.current.fontScale
    val chromeHeight = (44 + 12 * (fontScale - 1f).coerceIn(0f, 2f)).dp
    // Below API 33 GlassPanel uses its supported solid material path.
    // Do not install recording layers where no optical surface can sample them.
    val optical = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    // The shared page feeds the legacy tab tray too; only standalone screens
    // may skip all capture below API 33 (their GlassPanel is already matte).
    val page = if (captureBackdrop) {
        sharedBackdrop ?: if (optical) rememberMochiBackdrop(c.bg) else null
    } else null
    // The grouped cards sit on a static paper ground: use the shared matte
    // material fallback, not a second full-screen capture purely for texture.
    val paper: MochiBackdrop? = null
    Box(
        Modifier.fillMaxSize().background(c.bg).pointerInput(Unit) { /* Block the page below. */ }
            .statusBarsPadding().navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Only this static ground is sampled by the individual content groups.
        // The independently captured scrolling page is sampled by the floating chrome.
        AmbientBackdrop()
        CompositionLocalProvider(LocalAccountHeaderInset provides chromeHeight + 10.dp,
            LocalAccountPaper provides paper, LocalMochiBackdrop provides page) {
            // Body controls cannot sample a capture containing themselves; the
            // floating header/menu outside this recording may use the page.
            CompositionLocalProvider(LocalMochiBackdrop provides paper) {
                Column(
                    Modifier.widthIn(max = 640.dp).fillMaxSize().vresoBackdropCapture(page),
                    content = content
                )
            }
            Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)) {
                if (compactChrome) {
                    Box(Modifier.size(chromeHeight), contentAlignment = Alignment.Center) {
                        GlassPanel(Modifier.size(36.dp), radius = 18.dp, backdrop = page, strong = true) {}
                        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center, content = chrome)
                    }
                } else GlassPanel(
                    modifier = Modifier.fillMaxWidth(), radius = 19.dp, backdrop = page, strong = true
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = chromeHeight).padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp), content = chrome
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
    prominentTitle: Boolean = false,
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDengyeColors.current
    AccountViewport(compactChrome = navTitle.isBlank(), chrome = {
        AccountIcon("返回", onBack, visual = false) { BackIcon(tint = c.text, size = 17.dp) }
        if (navTitle.isNotBlank()) {
            Text(navTitle, modifier = Modifier.weight(1f), color = c.text, fontSize = if (prominentTitle) 22.sp else 15.sp,
                fontFamily = VresoSans, fontWeight = if (prominentTitle) FontWeight.SemiBold else FontWeight.Medium)
            trailing()
        }
    }, content = content)
}

@Composable
internal fun AccountIcon(label: String, onClick: () -> Unit, visual: Boolean = true, icon: @Composable () -> Unit) {
    val c = LocalDengyeColors.current
    Box(
        Modifier.size(44.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }, contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape)
            .then(if (visual) Modifier.background(c.glassPill).border(.6.dp, rememberGlassRimBrush(), CircleShape) else Modifier),
            contentAlignment = Alignment.Center) { icon() }
    }
}

@Composable
internal fun AccountTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    val c = LocalDengyeColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, Modifier.semantics { heading() }, color = c.text, fontFamily = VresoSans,
            fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 34.sp)
        if (!subtitle.isNullOrBlank()) AccountCaption(subtitle)
    }
}

@Composable
internal fun AccountCaption(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = LocalDengyeColors.current.text2, fontSize = 12.sp, lineHeight = 18.sp)
}

@Composable
internal fun AccountGroup(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDengyeColors.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (title != null) {
            Text(title, Modifier.padding(start = 3.dp).semantics { heading() }, color = c.text2,
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        AccountSurface(radius = 18.dp, strong = true, content = content)
    }
}

/**
 * Single material per logical section. Feature surfaces can carry a whisper of
 * the selected accent, while regular groups stay neutral for long settings text.
 */
@Composable
internal fun AccountSurface(
    modifier: Modifier = Modifier,
    radius: Dp = 20.dp,
    strong: Boolean = false,
    accented: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDengyeColors.current
    val top = if (accented) c.accent.copy(alpha = if (c.isDark) .10f else .075f) else c.glassHighlight.copy(alpha = .055f)
    val bottom = if (accented) c.accent.copy(alpha = if (c.isDark) .035f else .015f) else Color.Transparent
    val shape = RoundedCornerShape(radius)
    GlassPanel(modifier = modifier.fillMaxWidth(), radius = radius, backdrop = LocalAccountPaper.current, strong = strong) {
        Column(Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(top, bottom, Color.Transparent)))
            .border(.65.dp, rememberGlassRimBrush(), shape), content = content)
    }
}

@Composable
internal fun AccountRule() {
    HorizontalDivider(modifier = Modifier.padding(start = 12.dp), thickness = 0.6.dp, color = LocalDengyeColors.current.divider)
}

@Composable
internal fun AccountRow(
    title: String,
    detail: String? = null,
    action: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val c = LocalDengyeColors.current
    Row(
        Modifier.fillMaxWidth().then(if (action == null) Modifier else Modifier.clickable(role = Role.Button, onClick = action))
            .heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = c.text, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
            if (!detail.isNullOrBlank()) AccountCaption(detail)
        }
        if (trailing != null) trailing() else if (action != null) ChevronRightIcon(tint = c.text3, size = 14.dp)
    }
}

@Composable
internal fun AccountTile(icon: @Composable () -> Unit) {
    val c = LocalDengyeColors.current
    MochiListIconTile(containerColor = lerp(c.bgSolid, c.accent, if (c.isDark) .13f else .075f), contentColor = c.text, size = 30.dp, cornerRadius = 9.dp,
        content = icon)
}

@Composable
internal fun AccountAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
    quiet: Boolean = false
) {
    val c = LocalDengyeColors.current
    val style = when {
        destructive || quiet -> MochiButtonStyle.Text
        primary -> MochiButtonStyle.ProminentGlass
        else -> MochiButtonStyle.Glass
    }
    val ink = when {
        !enabled -> c.text3
        destructive -> if (c.isDark) Color(0xFFFF9D8E) else Color(0xFF9C352C)
        primary -> c.bgSolid
        else -> c.text
    }
    // Expose a single meaningful accessible control, including disabled state;
    // Mochi's internal text is otherwise an independent semantics node.
    MochiButton(onClick = onClick, modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        role = Role.Button
        if (!enabled) disabled()
    }, enabled = enabled, style = style,
        cornerRadius = 19.dp, minHeight = 44.dp, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors = MochiButtonDefaults.colors(style).copy(
            container = when (style) { MochiButtonStyle.ProminentGlass -> lerp(c.text, c.bgSolid, .10f); MochiButtonStyle.Glass -> c.glassActive; else -> Color.Transparent },
            content = ink, disabledContainer = c.chipBg, disabledContent = c.text3
        )) {
        Text(label, color = ink, fontFamily = VresoSans, fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 14.sp, lineHeight = 18.sp)
    }
}

@Composable
internal fun AccountChoices(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalDengyeColors.current
    val scale = LocalDensity.current.fontScale
    MochiSegmentedControl(
        selectedIndex = selected, onSelect = onSelect, items = remember(labels) { labels.toImmutableList() },
        modifier = Modifier.fillMaxWidth(),
        colors = MochiSegmentedDefaults.colors(track = c.track, thumb = c.bgSolid,
            selectedContent = c.text, content = c.text2, shadow = Color.Black.copy(alpha = if (c.isDark) .24f else .13f)),
        behavior = MochiSegmentedDefaults.behavior(height = (44 + 12 * (scale - 1f).coerceIn(0f, 2f)).dp,
            segmentPadding = 8.dp, gel = .9f, trail = .75f, pressScale = 1.10f)
    )
}

@Composable
internal fun AccountError(message: String) {
    val c = LocalDengyeColors.current
    Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = if (c.isDark) Color(0xFFFFA899) else Color(0xFFA13B2C),
        fontSize = 13.sp, lineHeight = 19.sp)
}

/** Persistent labels (not placeholders) keep keyboard and TalkBack navigation meaningful. */
@Composable
internal fun ServerAddressField(value: String, connected: Boolean, testing: Boolean, onChange: (String) -> Unit) {
    var revealed by remember(connected, testing) { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { revealed = false }
    if (connected && !revealed) {
        // Keep the underlying address out of the accessibility tree and clipboard.
        AccountRow("服务器地址", "••••  ••••  ••••", { revealed = true }) { AccountCaption("显示地址") }
    } else {
        AccountField("服务器地址", value, onChange, "https://…", url = true, trailing = {
            if (connected) {
                Box(Modifier.clickable(role = Role.Button) { revealed = false }
                    .heightIn(min = 36.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    AccountCaption("隐藏地址")
                }
            }
        })
    }
}

@Composable
internal fun AccountField(
    label: String, value: String, onChange: (String) -> Unit,
    hint: String, password: Boolean = false, secretKeyboard: Boolean = password,
    multiline: Boolean = false, url: Boolean = false, trailing: @Composable (() -> Unit)? = null
) {
    val c = LocalDengyeColors.current
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = c.text2, fontSize = 12.sp, lineHeight = 17.sp)
            trailing?.invoke()
        }
        BasicTextField(value = value, onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
            singleLine = !multiline,
            textStyle = TextStyle(color = c.text, fontFamily = VresoSans, fontSize = 14.sp, lineHeight = 20.sp),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = when { secretKeyboard -> KeyboardType.Password; url -> KeyboardType.Uri; else -> KeyboardType.Text }),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().padding(top = 3.dp)
                    .heightIn(min = if (multiline) 60.dp else 44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.verticalGradient(listOf(c.chipBg, c.glassPill)))
                    .border(if (focused) 1.dp else .6.dp, if (focused) c.accent else c.glassBorder, RoundedCornerShape(13.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                    contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, color = c.text3, fontSize = 13.sp, lineHeight = 18.sp)
                    inner()
                }
            })
    }
}
