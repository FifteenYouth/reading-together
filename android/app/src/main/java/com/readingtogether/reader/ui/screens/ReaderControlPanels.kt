package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

import android.graphics.Bitmap
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookReadingStatSummary
import com.readingtogether.reader.reader.engine.FooterSlot
import com.readingtogether.reader.reader.engine.HeaderSlot
import com.readingtogether.reader.reader.engine.PageNumberMode
import com.readingtogether.reader.reader.engine.PageTurnMode
import com.readingtogether.reader.reader.engine.PaperTextureStyle
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.engine.QuoteFont
import com.readingtogether.reader.reader.engine.ReaderFont
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.ui.components.CloseIcon
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.tapScale
import dev.chrisbanes.haze.HazeState
import java.util.Locale

@Composable
fun ReaderAppearancePanel(
    config: ReaderTypographyConfig,
    customBgBitmap: Bitmap?,
    hazeState: HazeState,
    onChange: (ReaderTypographyConfig) -> Unit,
    onToggleNight: () -> Unit,
    onPickCustomBackground: () -> Unit,
    onClearCustomBackground: () -> Unit,
    onPickCustomFont: () -> Unit,
    onSwitchToLayout: () -> Unit,
    onDone: () -> Unit
) {
    val paper = config.effectivePaper
    val isDark = config.effectiveIsDark
    val accent = paper.titleAccentColor

    ReaderInspector("阅读设置", paper, hazeState, onDone, navigation = {
        ReaderSettingsTabs(0) { if (it == 1) onSwitchToLayout() }
    }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            ReaderSectionLabel("夜间阅读", paper)
            MacSwitch(checked = isDark, onCheckedChange = onToggleNight, modifier = Modifier.semantics { contentDescription = "夜间阅读" })
        }
        // 背景纸张与纹理 + 相册自定义背景图
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ReaderSectionLabel("纸张", paper)
                Text(
                    text = if (config.customBgImagePath != null) "当前：相册自定义图" else "当前：${config.paper.label}",
                    color = accent,
                    fontSize = 11.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                PaperTheme.entries.forEach { pt ->
                    val active = config.customBgImagePath == null && config.paper == pt
                    Box(
                        modifier = Modifier
                            .width(62.dp)
                            .height(66.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (active) 2.dp else 0.7.dp,
                                color = if (active) accent else paper.popoverBorderColor,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .selectable(selected = active, role = Role.RadioButton) {
                                onChange(config.copy(paper = pt, customBgImagePath = null))
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(pt.bgColor)
                            when (pt.textureStyle) {
                                PaperTextureStyle.MIST_MOUNTAIN -> {
                                    val m = Path().apply {
                                        moveTo(0f, size.height * 0.80f)
                                        cubicTo(size.width * 0.3f, size.height * 0.62f, size.width * 0.65f, size.height * 0.78f, size.width, size.height * 0.66f)
                                        lineTo(size.width, size.height); lineTo(0f, size.height); close()
                                    }
                                    drawPath(m, Color(0x382E6F95))
                                }
                                PaperTextureStyle.STARRY_PEAK -> {
                                    drawCircle(Color(0x99FFFFFF), 1.4f, Offset(size.width * 0.25f, size.height * 0.22f))
                                    drawCircle(Color(0xCCFFE8B8), 1.8f, Offset(size.width * 0.72f, size.height * 0.18f))
                                    drawCircle(Color(0x88FFFFFF), 1.2f, Offset(size.width * 0.56f, size.height * 0.36f))
                                    val r = Path().apply {
                                        moveTo(0f, size.height * 0.84f); lineTo(size.width * 0.42f, size.height * 0.66f)
                                        lineTo(size.width * 0.78f, size.height * 0.78f); lineTo(size.width, size.height * 0.68f)
                                        lineTo(size.width, size.height); lineTo(0f, size.height); close()
                                    }
                                    drawPath(r, Color(0xB3090D15))
                                }
                                PaperTextureStyle.VINTAGE_VIGNETTE -> {
                                    drawRect(
                                        Brush.radialGradient(listOf(Color.Transparent, Color(0x30825A2C)))
                                    )
                                }
                                PaperTextureStyle.SILK_WAVE -> {
                                    drawLine(Color(0x28337558), Offset(0f, size.height * 0.74f), Offset(size.width, size.height * 0.66f), 2f)
                                    drawLine(Color(0x1E337558), Offset(0f, size.height * 0.84f), Offset(size.width, size.height * 0.76f), 2f)
                                }
                                PaperTextureStyle.PARCHMENT_GRAIN -> {
                                    drawCircle(Color(0x22997A50), 1.5f, Offset(size.width * 0.3f, size.height * 0.3f))
                                    drawCircle(Color(0x22997A50), 1.5f, Offset(size.width * 0.7f, size.height * 0.6f))
                                }
                                PaperTextureStyle.NONE -> Unit
                            }
                        }
                        Text(
                            text = pt.label,
                            color = pt.textColor,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            fontFamily = VresoSans,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                // 相册自定义背景图卡片
                Box(
                    modifier = Modifier
                        .width(66.dp)
                        .height(66.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(paper.dividerColor)
                        .border(
                            width = if (config.customBgImagePath != null) 2.dp else 0.8.dp,
                            color = if (config.customBgImagePath != null) accent else paper.popoverBorderColor,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .tapScale(onPickCustomBackground),
                    contentAlignment = Alignment.Center
                ) {
                    if (config.customBgImagePath != null && customBgBitmap != null) {
                        Image(
                            bitmap = customBgBitmap.asImageBitmap(),
                            contentDescription = "自定义背景",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("换图", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    } else {
                        Text("相册\n背景", color = paper.textColor, fontSize = 11.sp, lineHeight = 14.sp, fontFamily = VresoSans)
                    }
                }
            }

            if (config.customBgImagePath != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(paper.dividerColor.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("背景护眼遮罩", color = paper.mutedColor, fontSize = 11.sp)
                            Text("${(config.customBgScrimAlpha * 100).toInt()}%", color = paper.textColor, fontSize = 11.sp)
                        }
                        Slider(
                            value = config.customBgScrimAlpha,
                            onValueChange = { onChange(config.copy(customBgScrimAlpha = it)) },
                            valueRange = 0.05f..0.82f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = paper.dividerColor),
                            modifier = Modifier.semantics { contentDescription = "背景护眼遮罩" }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (config.customBgDarkMode) accent.copy(alpha = 0.2f) else paper.popoverBgColor)
                            .tapScale { onChange(config.copy(customBgDarkMode = !config.customBgDarkMode)) }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(if (config.customBgDarkMode) "浅字" else "深字", color = paper.textColor, fontSize = 11.sp)
                    }
                    Box(
                        modifier = Modifier.size(42.dp).clip(CircleShape).tapScale(onClearCustomBackground).semantics { contentDescription = "移除自定义背景" },
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(tint = paper.mutedColor, size = 14.dp)
                    }
                }
            }
        }

        // 字号（超大范围 12.0 ~ 32.0 sp）
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ReaderSectionLabel("字号", paper)
                Text("${String.format(Locale.US, "%.1f", config.fontSizeSp)} sp", color = paper.textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.clip(CircleShape).background(paper.dividerColor)
                        .tapScale { onChange(config.copy(fontSizeSp = (config.fontSizeSp - 0.5f).coerceIn(12f, 32f))) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("A−", modifier = Modifier.semantics { contentDescription = "缩小字号" }, color = paper.textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                Slider(
                    value = config.fontSizeSp,
                    onValueChange = { onChange(config.copy(fontSizeSp = (it * 2).toInt() / 2f)) },
                    valueRange = 12f..32f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = paper.dividerColor),
                    modifier = Modifier.weight(1f).semantics { contentDescription = "正文字号" }
                )
                Box(
                    Modifier.clip(CircleShape).background(paper.dividerColor)
                        .tapScale { onChange(config.copy(fontSizeSp = (config.fontSizeSp + 0.5f).coerceIn(12f, 32f))) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("A+", modifier = Modifier.semantics { contentDescription = "增大字号" }, color = paper.textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
        }

        // 正文字体（6 套内置 + 导入本地自定义 .ttf/.otf）
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ReaderSectionLabel("正文字体", paper)
                ReaderTextAction("导入字体", paper, onPickCustomFont)
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                ReaderFont.entries.filter { it != ReaderFont.CUSTOM || config.customFontPath != null }.forEach { rf ->
                    val active = config.font == rf
                    val label = if (rf == ReaderFont.CUSTOM) config.customFontName.ifBlank { "自定义" } else rf.label
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) accent.copy(alpha = .12f) else Color.Transparent)
                            .border(0.75.dp, if (active) accent else Color.Transparent, CircleShape)
                            .selectable(selected = active, role = Role.RadioButton) { onChange(config.copy(font = rf)) }
                            .padding(horizontal = 13.dp, vertical = 12.dp)
                    ) {
                        Text(label, color = if (active) accent else paper.textColor, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }

        // 引言字体
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            ReaderSectionLabel("引言与书信", paper)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                QuoteFont.entries.forEach { qf ->
                    val active = config.quoteFont == qf
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) accent.copy(alpha = .12f) else Color.Transparent)
                            .border(0.75.dp, if (active) accent else Color.Transparent, CircleShape)
                            .selectable(selected = active, role = Role.RadioButton) { onChange(config.copy(quoteFont = qf)) }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Text(qf.label, color = if (active) accent else paper.textColor, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

/**
 * 独立分栏 2：排版面板（左右/上下边距超大范围、行距、段距、自定义页眉页脚、页数显示模式、翻页方式）
 */
@Composable
fun ReaderLayoutPanel(
    config: ReaderTypographyConfig,
    hazeState: HazeState,
    onChange: (ReaderTypographyConfig) -> Unit,
    onSwitchToAppearance: () -> Unit,
    onDone: () -> Unit
) {
    val paper = config.effectivePaper
    val accent = paper.titleAccentColor

    ReaderInspector("阅读设置", paper, hazeState, onDone, navigation = {
        ReaderSettingsTabs(1) { if (it == 0) onSwitchToAppearance() }
    }) {
        ReaderSectionLabel("版心与间距", paper)
        // 左右边距（8 ~ 56 dp）
        LayoutSliderRow(
            label = "左右边距",
            valueLabel = "${config.horizontalMarginDp.toInt()} dp",
            value = config.horizontalMarginDp,
            range = 8f..56f,
            accent = accent,
            paper = paper,
            onValueChange = { onChange(config.copy(horizontalMarginDp = it)) }
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("窄" to 12f, "适中" to 24f, "宽" to 36f, "书卷" to 48f).forEach { (lbl, dpVal) ->
                val active = kotlin.math.abs(config.horizontalMarginDp - dpVal) < 2f
                Box(
                    Modifier.clip(CircleShape)
                        .background(if (active) accent.copy(alpha = 0.20f) else paper.dividerColor.copy(alpha = 0.55f))
                        .tapScale { onChange(config.copy(horizontalMarginDp = dpVal)) }
                        .padding(horizontal = 11.dp, vertical = 4.dp)
                ) { Text("$lbl ${dpVal.toInt()}", fontSize = 11.sp, color = if (active) accent else paper.mutedColor) }
            }
        }

        // 上下边距（8 ~ 64 dp）
        LayoutSliderRow(
            label = "上下边距",
            valueLabel = "${config.verticalMarginDp.toInt()} dp",
            value = config.verticalMarginDp,
            range = 8f..64f,
            accent = accent,
            paper = paper,
            onValueChange = { onChange(config.copy(verticalMarginDp = it)) }
        )

        // 行距（1.2 ~ 2.8 x）
        LayoutSliderRow(
            label = "行距",
            valueLabel = String.format(Locale.US, "%.2fx", config.lineHeightMultiplier),
            value = config.lineHeightMultiplier,
            range = 1.2f..2.8f,
            accent = accent,
            paper = paper,
            onValueChange = { onChange(config.copy(lineHeightMultiplier = (it * 20).toInt() / 20f)) }
        )

        // 段距（0 ~ 24 dp）
        LayoutSliderRow(
            label = "段距",
            valueLabel = "${config.paragraphSpacingDp.toInt()} dp",
            value = config.paragraphSpacingDp,
            range = 0f..24f,
            accent = accent,
            paper = paper,
            onValueChange = { onChange(config.copy(paragraphSpacingDp = it)) }
        )

        HorizontalDivider(thickness = 0.6.dp, color = paper.dividerColor)

        ReaderSectionLabel("页眉与页脚", paper)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("显示页眉", color = paper.textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            MacSwitch(checked = config.showHeader, onCheckedChange = { onChange(config.copy(showHeader = !config.showHeader)) }, modifier = Modifier.semantics { contentDescription = "显示页眉" })
        }
        if (config.showHeader) {
            SlotSelectorRow("页眉左", HeaderSlot.entries.map { it.label }, HeaderSlot.entries.indexOf(config.headerLeft), accent, paper) {
                onChange(config.copy(headerLeft = HeaderSlot.entries[it]))
            }
            SlotSelectorRow("页眉右", HeaderSlot.entries.map { it.label }, HeaderSlot.entries.indexOf(config.headerRight), accent, paper) {
                onChange(config.copy(headerRight = HeaderSlot.entries[it]))
            }
        }

        HorizontalDivider(thickness = 0.6.dp, color = paper.dividerColor)

        // 页脚自定义
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("显示页脚", color = paper.textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            MacSwitch(checked = config.showFooter, onCheckedChange = { onChange(config.copy(showFooter = !config.showFooter)) }, modifier = Modifier.semantics { contentDescription = "显示页脚" })
        }
        if (config.showFooter) {
            SlotSelectorRow("页脚左", FooterSlot.entries.map { it.label }, FooterSlot.entries.indexOf(config.footerLeft), accent, paper) {
                onChange(config.copy(footerLeft = FooterSlot.entries[it]))
            }
            SlotSelectorRow("页脚中", FooterSlot.entries.map { it.label }, FooterSlot.entries.indexOf(config.footerCenter), accent, paper) {
                onChange(config.copy(footerCenter = FooterSlot.entries[it]))
            }
            SlotSelectorRow("页脚右", FooterSlot.entries.map { it.label }, FooterSlot.entries.indexOf(config.footerRight), accent, paper) {
                onChange(config.copy(footerRight = FooterSlot.entries[it]))
            }
        }

        HorizontalDivider(thickness = 0.6.dp, color = paper.dividerColor)

        ReaderSectionLabel("阅读方式", paper)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("页数显示方式", color = paper.mutedColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            MacSegmentedControl(
                options = PageNumberMode.entries.map { it.label },
                selectedIndex = PageNumberMode.entries.indexOf(config.pageNumberMode),
                onSelect = { onChange(config.copy(pageNumberMode = PageNumberMode.entries[it])) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 翻页模式
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("翻页动画", color = paper.mutedColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            MacSegmentedControl(
                options = PageTurnMode.entries.map { it.label },
                selectedIndex = PageTurnMode.entries.indexOf(config.turnMode),
                onSelect = { onChange(config.copy(turnMode = PageTurnMode.entries[it])) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ReaderSettingsTabs(selectedIndex: Int, onSelect: (Int) -> Unit) {
    MacSegmentedControl(listOf("外观", "排版"), selectedIndex, onSelect,
        Modifier.fillMaxWidth().padding(bottom = 10.dp))
}

@Composable
private fun LayoutSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    paper: PaperTheme,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = paper.textColor, fontSize = 14.sp)
            Text(valueLabel, color = paper.mutedColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = paper.dividerColor),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
        )
    }
}

@Composable
private fun SlotSelectorRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    accent: Color,
    paper: PaperTheme,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, color = paper.mutedColor, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEachIndexed { idx, opt ->
                val active = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) accent.copy(alpha = 0.20f) else paper.dividerColor.copy(alpha = 0.55f))
                        .selectable(selected = active, role = Role.RadioButton) { onSelect(idx) }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Text(opt, color = if (active) accent else paper.mutedColor, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

/**
 * 独立分栏 3：阅读器底栏「统计」面板（问题 4：总阅读时长 + 每天的阅读时长柱状图）
 */
@Composable
fun ReaderStatsPanel(
    bookTitle: String,
    summary: BookReadingStatSummary,
    sessionSeconds: Int,
    config: ReaderTypographyConfig,
    hazeState: HazeState,
    onDone: () -> Unit
) {
    val paper = config.effectivePaper
    val isDark = config.effectiveIsDark
    val accent = paper.titleAccentColor
    val pine = if (isDark) Color(0xFF6CB596) else Color(0xFF2F7D63)

    val allTotal = summary.allLocalSeconds + summary.allWeReadSeconds + sessionSeconds
    val bookTotal = summary.bookLocalSeconds + summary.bookWeReadSeconds + sessionSeconds
    val todayTotal = summary.todaySeconds + sessionSeconds

    ReaderInspector("阅读统计", paper, hazeState, onDone) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(bookTitle, color = paper.mutedColor, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(formatReadableDuration(bookTotal), color = paper.textColor, fontFamily = FontFamily.Serif, fontSize = 31.sp,
                lineHeight = 38.sp, fontWeight = FontWeight.SemiBold)
            Text("本书累计阅读", color = paper.mutedColor, fontSize = 13.sp)
        }
        HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTileCard("全库总时长", formatReadableDuration(allTotal), paper, Modifier.weight(1f))
            StatTileCard("今日时长", formatReadableDuration(todayTotal), paper, Modifier.weight(1f))
        }
        // 近 7 天每日阅读时长原生 Canvas 柱状图
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .border(.6.dp, paper.dividerColor, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("近七日", color = paper.textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot("本机", accent, paper.mutedColor)
                    LegendDot("微信", pine, paper.mutedColor)
                }
            }

            val days = if (summary.last7Days.isEmpty()) emptyList() else summary.last7Days.mapIndexed { idx, p ->
                if (idx == summary.last7Days.lastIndex) p.copy(localSeconds = p.localSeconds + sessionSeconds) else p
            }
            val maxSec = (days.maxOfOrNull { it.totalSeconds } ?: 0L).coerceAtLeast(60L)

            if (days.isEmpty()) {
                Text("还没有七日记录。", color = paper.mutedColor, fontSize = 14.sp)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().height(112.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    days.forEach { d ->
                        val totalFrac = (d.totalSeconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        val localFrac = if (d.totalSeconds > 0) d.localSeconds.toFloat() / d.totalSeconds.toFloat() else 0f
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(
                                text = when {
                                    d.totalSeconds >= 3600 -> String.format(Locale.US, "%.1fh", d.totalSeconds / 3600f)
                                    d.totalSeconds >= 60 -> "${d.totalSeconds / 60}m"
                                    d.totalSeconds > 0 -> "${d.totalSeconds}s"
                                    else -> "—"
                                },
                                color = if (d.totalSeconds > 0) paper.textColor else paper.mutedColor,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(4.dp))
                            Canvas(
                                modifier = Modifier.width(18.dp).height(66.dp)
                            ) {
                                val trackR = CornerRadius(5.dp.toPx())
                                drawRoundRect(paper.dividerColor, size = size, cornerRadius = trackR)
                                val barH = (size.height * totalFrac).coerceAtLeast(if (d.totalSeconds > 0) 5.dp.toPx() else 0f)
                                if (barH > 0f) {
                                    val barTop = size.height - barH
                                    val wereadH = barH * (1f - localFrac)
                                    if (wereadH > 0.5f) {
                                        drawRoundRect(
                                            color = pine,
                                            topLeft = Offset(0f, barTop),
                                            size = Size(size.width, barH),
                                            cornerRadius = trackR
                                        )
                                    }
                                    val localH = barH * localFrac
                                    if (localH > 0.5f) {
                                        drawRoundRect(
                                            color = accent,
                                            topLeft = Offset(0f, size.height - localH),
                                            size = Size(size.width, localH),
                                            cornerRadius = trackR
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(d.label, color = paper.mutedColor, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTileCard(title: String, value: String, paper: PaperTheme, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = paper.mutedColor, fontSize = 13.sp)
        Text(value, color = paper.textColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun LegendDot(label: String, color: Color, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(label, color = textColor, fontSize = 11.sp)
    }
}

private fun formatReadableDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    return when {
        h > 0L -> "${h}小时${if (m > 0) "${m}分" else ""}"
        m > 0L -> "${m}分"
        else -> "${safe}秒"
    }
}
