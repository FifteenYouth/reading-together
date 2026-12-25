package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans

/** A quiet paper surface for account pages. Only navigation floats; editable content never blurs. */
@Composable
internal fun AccountPage(
    onBack: () -> Unit,
    navTitle: String = "",
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDengyeColors.current
    Column(
        Modifier.fillMaxSize().background(c.bg).pointerInput(Unit) { /* Block hit testing into the hidden page. */ }.statusBarsPadding().navigationBarsPadding().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.widthIn(max = 660.dp).fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AccountIcon("返回", onBack) { BackIcon(tint = c.text, size = 20.dp) }
            Text(navTitle, modifier = Modifier.weight(1f), color = c.text2, fontSize = 15.sp)
            trailing()
        }
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f), content = content)
    }
}

@Composable
internal fun AccountIcon(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { icon() }
}

@Composable
internal fun AccountTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    val c = LocalDengyeColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, Modifier.semantics { heading() }, color = c.text, fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold, fontSize = 31.sp, lineHeight = 40.sp)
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
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.bgSolid),
            content = content
        )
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
    val fill = when { !enabled -> c.chipBg; primary -> c.text; else -> c.chipBg }
    val ink = when {
        !enabled -> c.text3
        primary -> c.bgSolid
        destructive -> if (c.isDark) Color(0xFFFF9D8E) else Color(0xFF9C352C)
        else -> c.text
    }
    Box(
        modifier.clip(RoundedCornerShape(13.dp)).background(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = ink, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp) }
}

@Composable
internal fun AccountChoices(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalDengyeColors.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(c.chipBg).padding(3.dp)
            .selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (active) c.bgSolid else Color.Transparent)
                    .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(index) })
                    .heightIn(min = 44.dp).padding(vertical = 5.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, color = if (active) c.text else c.text2, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp) }
        }
    }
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
                Box(Modifier.fillMaxWidth().heightIn(min = if (multiline) 66.dp else 46.dp).padding(vertical = 8.dp),
                    contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, color = c.text3, fontSize = 15.sp, lineHeight = 21.sp)
                    inner()
                }
            })
        HorizontalDivider(thickness = if (focused) 1.dp else 0.6.dp, color = if (focused) c.accent else c.divider)
    }
}
