package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.ui.components.CloseIcon
import com.readingtogether.reader.ui.components.SearchIcon
import com.readingtogether.reader.ui.components.ShelfIcon
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans

/** Shared vocabulary for the shelf and catalogue: type, paper and thin rules.
 * Actions are buttons, not tiny pieces of clickable text. */
@Composable
internal fun CollectionTitle(title: String, subtitle: String, actions: @Composable () -> Unit) {
    val c = LocalDengyeColors.current
    val titleBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, Modifier.semantics { heading() }, color = c.text, fontFamily = VresoSans,
                fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = c.text2, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 292.dp || LocalDensity.current.fontScale > 1.30f) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { titleBlock(); actions() }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { titleBlock() }
                actions()
            }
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
    return this.clip(shape).background(c.bgSolid).border(.5.dp, c.divider.copy(alpha = if (c.isDark) .16f else .07f), shape)
}
