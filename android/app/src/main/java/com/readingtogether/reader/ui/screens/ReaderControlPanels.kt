package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

import android.graphics.Bitmap
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import com.readingtogether.reader.reader.engine.ReaderTypefaceProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookReadingStatSummary
import com.readingtogether.reader.data.AppThemeMode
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
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.tapScale
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlin.math.roundToInt
import ui.feice.mochi.basic.MochiSlider
import ui.feice.mochi.basic.MochiSliderDefaults

@Composable
private fun ReaderSettingGroup(
    paper: PaperTheme,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(
        Modifier.fillMaxWidth().readerIndexSurface(paper).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content
    )
}

@Composable
private fun ReaderFontChooser(
    config: ReaderTypographyConfig,
    onChange: (ReaderTypographyConfig) -> Unit,
    onImport: (Boolean) -> Unit
) {
    val paper = config.effectivePaper
    val accent = paper.titleAccentColor
    var title by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var manage by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<String?>(null) }
    val current = if (title) config.titleFont else config.font
    val currentPath = if (title) config.titleFontPath else config.customFontPath
    val shape = RoundedCornerShape(11.dp)
    val wideText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(shape).background(paper.dividerColor.copy(alpha = .10f))
                .padding(3.dp).selectableGroup()) {
                listOf("正文字体", "标题字体").forEachIndexed { index, label ->
                    val active = title == (index == 1)
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                        .background(if (active) paper.bgColor else Color.Transparent)
                        .selectable(active, role = Role.Tab) { title = index == 1; manage = false }
                        .heightIn(min = 42.dp).padding(3.dp), contentAlignment = Alignment.Center) {
                        Text(label, fontFamily = VresoSans, fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) paper.textColor else paper.mutedColor)
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            ReaderTextAction("导入字体", paper, { manage = false; onImport(title) })
        }
        val context = LocalContext.current
        val featured = listOf(ReaderFont.WENKAI, ReaderFont.ROUNDED, ReaderFont.XIAOWEI, ReaderFont.MASHAN)
        val classic = ReaderFont.entries.filterNot { it == ReaderFont.CUSTOM || it in featured }
        val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 356 ||
            androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.04f
        val rows = featured.chunked(if (compact) 2 else 4) + classic.chunked(if (wideText) 2 else 3)
        rows.forEach { fonts ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                fonts.forEach { font ->
                    val sample by produceState<FontFamily?>(null, font, context) {
                        value = withContext(Dispatchers.IO) {
                            FontFamily(ReaderTypefaceProvider.bodyTypeface(context, font))
                        }
                    }
                    FontChoice(font.label, current == font, paper, Modifier.weight(1f), sample) {
                        onChange(if (title) config.copy(titleFont = font) else config.copy(font = font))
                    }
                }
            }
        }
        if (config.importedFonts.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("已导入 · ${config.importedFonts.size}", color = paper.mutedColor,
                    fontFamily = VresoSans, fontSize = 12.sp)
                if (!manage && current == ReaderFont.CUSTOM && currentPath != null && !wideText) {
                    val preview by produceState<FontFamily?>(null, currentPath) {
                        value = withContext(Dispatchers.IO) {
                            FontFamily(ReaderTypefaceProvider.customTypeface(currentPath))
                        }
                    }
                    Text("山静日长，风过松间", Modifier.weight(1f).padding(horizontal = 4.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = paper.textColor, fontFamily = preview, fontSize = 16.sp)
                } else Spacer(Modifier.weight(1f))
                ReaderTextAction(if (manage) "退出管理" else "管理", paper, { manage = !manage })
            }
            val count = if (wideText || manage) 1 else 2
            config.importedFonts.entries.chunked(count).forEach { fonts ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    fonts.forEach { (path, name) ->
                        val active = current == ReaderFont.CUSTOM && currentPath == path
                        if (manage) {
                            Text(name, Modifier.weight(1f).padding(horizontal = 8.dp),
                                color = paper.textColor, fontSize = 13.sp, fontFamily = VresoSans)
                            ReaderTextAction("删除", paper, { pending = path })
                        } else {
                            FontChoice(name, active, paper, Modifier.weight(1f)) {
                                onChange(config.selectImportedFont(path, title))
                            }
                        }
                    }
                    if (fonts.size < count) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    pending?.let { path ->
        val name = config.importedFonts[path] ?: return@let
        val bodyReset = config.font == ReaderFont.CUSTOM && config.customFontPath == path
        val titleReset = config.titleFont == ReaderFont.CUSTOM && config.titleFontPath == path
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("删除导入的字体？") },
            text = { Text(buildString {
                append("将移除「$name」的应用内副本，原文件保留。")
                if (bodyReset) append("正文将切换为宋体。")
                if (titleReset) append("标题将恢复默认宋体。")
            }) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    pending = null
                    if (config.importedFonts.size == 1) manage = false
                    onChange(config.removeImportedFont(path))
                }) { Text("确认删除") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pending = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun FontChoice(
    label: String, active: Boolean, paper: PaperTheme, modifier: Modifier,
    sample: FontFamily? = null, select: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val accent = paper.titleAccentColor
    Box(modifier.clip(shape)
        .background(if (active) accent.copy(alpha = .09f) else Color.Transparent)
        .border(if (active) 1.dp else .75.dp, if (active) accent else paper.dividerColor, shape)
        .selectable(active, role = Role.RadioButton, onClick = select)
        .heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (active) accent else paper.textColor, fontFamily = sample ?: VresoSans,
            fontSize = if (sample == null) 13.sp else 15.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun ReaderAppearancePanel(
    config: ReaderTypographyConfig,
    customBgBitmap: Bitmap?,
    hazeState: HazeState,
    onChange: (ReaderTypographyConfig) -> Unit,
    onPickCustomBackground: () -> Unit,
    onClearCustomBackground: () -> Unit,
    onPickCustomFont: (Boolean) -> Unit,
    onSwitchToLayout: () -> Unit,
    onDone: () -> Unit,
    appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
    onSelectAppThemeMode: (AppThemeMode) -> Unit = {}
) {
    val paper = config.effectivePaper
    val isDark = config.effectiveIsDark
    val accent = paper.titleAccentColor

    ReaderInspector("阅读设置", paper, hazeState, onDone, navigation = {
        ReaderSettingsTabs(0) { if (it == 1) onSwitchToLayout() }
    }) {
        ReaderSettingGroup(paper) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ReaderSectionLabel("外观模式", paper)
            MacSegmentedControl(
                options = AppThemeMode.entries.map { it.label },
                selectedIndex = AppThemeMode.entries.indexOf(appThemeMode),
                onSelect = { onSelectAppThemeMode(AppThemeMode.entries[it]) },
                modifier = Modifier.fillMaxWidth()
            )
            Text("与应用同步 · 亮暗纸张分别记忆", color = paper.mutedColor,
                fontFamily = VresoSans, fontSize = 11.sp, lineHeight = 16.sp)
        }
        HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
        // 背景纸张与纹理 + 相册自定义背景图
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ReaderSectionLabel("纸张", paper)
                Text(
                    text = if (config.customBgImagePath != null) "当前：相册自定义图" else "当前：${paper.label}",
                    color = accent,
                    fontSize = 11.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PaperTheme.entries.filter { it.isDark == isDark }.forEach { pt ->
                    val active = config.customBgImagePath == null && paper == pt
                    Box(
                        modifier = Modifier
                            .width(50.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (active) 2.dp else 0.7.dp,
                                color = if (active) accent else paper.popoverBorderColor,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .selectable(selected = active, role = Role.RadioButton) {
                                onChange(config.withCurrentAppearancePaper(pt).copy(customBgImagePath = null))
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
                        .width(50.dp)
                        .height(48.dp)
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
                        .background(paper.textColor.copy(alpha = 0.065f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        ReaderSliderDraft(config.customBgScrimAlpha,
                            normalize = { it.coerceIn(.05f, .82f) },
                            onCommit = { onChange(config.copy(customBgScrimAlpha = it)) }) { value, change, finish ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("背景护眼遮罩", color = paper.mutedColor, fontFamily = VresoSans, fontSize = 11.sp)
                                Text("${(value * 100).roundToInt()}%", color = paper.textColor, fontFamily = VresoSans, fontSize = 11.sp)
                            }
                            ReaderMochiSlider(value, change, 0.05f..0.82f, paper,
                                modifier = Modifier.semantics { contentDescription = "背景护眼遮罩" },
                                onValueChangeFinished = finish)
                        }
                        if (config.effectiveCustomBgScrimAlpha > config.customBgScrimAlpha + .001f) {
                            Text("当前应用外观自动增强遮罩至 ${(config.effectiveCustomBgScrimAlpha * 100).roundToInt()}%，原偏好保留。",
                                color = paper.mutedColor, fontFamily = VresoSans, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                    }
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).tapScale(onClearCustomBackground).semantics { contentDescription = "移除自定义背景" },
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(tint = paper.mutedColor, size = 14.dp)
                    }
                }
            }
        }

        }

        ReaderSettingGroup(paper) {
        ReaderSliderDraft(config.fontSizeSp,
            normalize = { ((it * 2f).roundToInt() / 2f).coerceIn(12f, 32f) },
            onCommit = { onChange(config.copy(fontSizeSp = it)) }) { draft, change, finish ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    ReaderSectionLabel("字号", paper)
                    Text("${String.format(Locale.US, "%.1f", draft)} sp", color = paper.textColor,
                        fontFamily = VresoSans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReaderSizeStep("A−", "缩小字号", paper) {
                        val target = (draft - .5f).coerceIn(12f, 32f)
                        change(target); onChange(config.copy(fontSizeSp = target))
                    }
                    ReaderMochiSlider(draft, change, 12f..32f, paper,
                        modifier = Modifier.weight(1f).semantics { contentDescription = "正文字号" },
                        keyboardStep = .5f, onValueChangeFinished = finish)
                    ReaderSizeStep("A+", "增大字号", paper) {
                        val target = (draft + .5f).coerceIn(12f, 32f)
                        change(target); onChange(config.copy(fontSizeSp = target))
                    }
                }
            }
        }
        }

        ReaderSettingGroup(paper) {
            ReaderFontChooser(config, onChange, onPickCustomFont)

        HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
        // 引言字体
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            ReaderSectionLabel("引言与书信", paper)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                QuoteFont.entries.forEach { qf ->
                    val active = config.quoteFont == qf
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (active) accent.copy(alpha = .12f) else paper.dividerColor.copy(alpha = paper.dividerColor.alpha * .35f))
                            .border(0.75.dp, if (active) accent else paper.dividerColor, RoundedCornerShape(11.dp))
                            .selectable(selected = active, role = Role.RadioButton) { onChange(config.copy(quoteFont = qf)) }
                            .heightIn(min = 44.dp).padding(horizontal = 11.dp, vertical = 10.dp)
                    ) {
                        Text(qf.label, color = if (active) accent else paper.textColor, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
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
    var expandedSlot by remember { mutableStateOf<String?>(null) }

    ReaderInspector("阅读设置", paper, hazeState, onDone, navigation = {
        ReaderSettingsTabs(1) { if (it == 0) onSwitchToAppearance() }
    }) {
        ReaderSettingGroup(paper) {
        ReaderSectionLabel("版心与间距", paper)
        // 左右边距（8 ~ 56 dp）
        LayoutSliderRow(
            label = "左右边距",
            valueLabel = { "${it.roundToInt()} dp" },
            value = config.horizontalMarginDp,
            range = 8f..56f,
            accent = accent,
            paper = paper,
            onValueChange = { onChange(config.copy(horizontalMarginDp = it)) }
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("窄" to 12f, "适中" to 24f, "宽" to 36f, "书卷" to 48f).forEach { (lbl, dpVal) ->
                val active = kotlin.math.abs(config.horizontalMarginDp - dpVal) < 2f
                Box(Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).clip(RoundedCornerShape(9.dp))
                    .selectable(active, role = Role.RadioButton) { if (!active) onChange(config.copy(horizontalMarginDp = dpVal)) }
                    .padding(horizontal = 1.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.clip(RoundedCornerShape(8.dp))
                        .background(if (active) accent.copy(alpha = .15f) else paper.textColor.copy(alpha = .05f))
                        .padding(horizontal = 8.dp, vertical = 5.dp)) {
                        Text("$lbl ${dpVal.toInt()}", fontFamily = VresoSans, fontSize = 12.sp,
                            color = if (active) accent else paper.mutedColor)
                    }
                }
            }
        }

        // 上下边距（8 ~ 64 dp）
        LayoutSliderRow(
            label = "上下边距",
            valueLabel = { "${it.roundToInt()} dp" },
            value = config.verticalMarginDp,
            range = 8f..64f,
            accent = accent,
            paper = paper,
            onValueChange = { onChange(config.copy(verticalMarginDp = it)) }
        )

        // 行距（1.2 ~ 2.8 x）
        LayoutSliderRow(
            label = "行距",
            valueLabel = { String.format(Locale.US, "%.2f×", it) },
            normalize = { (it * 20f).roundToInt() / 20f },
            value = config.lineHeightMultiplier,
            range = 1.2f..2.8f,
            accent = accent,
            paper = paper,
            onValueChange = { onChange(config.copy(lineHeightMultiplier = it)) }
        )

        LayoutSliderRow(
            label = "字距",
            valueLabel = { "${(it * 100f).roundToInt()}%" },
            value = config.letterSpacingEm,
            range = 0f..0.24f,
            accent = accent,
            paper = paper,
            normalize = { (it * 100f).roundToInt() / 100f },
            keyboardStep = .01f,
            onValueChange = { onChange(config.copy(letterSpacingEm = it)) }
        )

        // 段距（0 ~ 24 dp）
        LayoutSliderRow(
            label = "段距",
            valueLabel = { "${it.roundToInt()} dp" },
            value = config.paragraphSpacingDp,
            range = 0f..24f,
            accent = accent,
            paper = paper,
            onValueChange = { onChange(config.copy(paragraphSpacingDp = it)) }
        )

        }

        ReaderSettingGroup(paper) {
        ReaderSectionLabel("页眉与页脚", paper)
        Row(modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("显示页眉", color = paper.textColor, fontFamily = VresoSans, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            MacSwitch(checked = config.showHeader, onCheckedChange = { expandedSlot = null; onChange(config.copy(showHeader = !config.showHeader)) }, modifier = Modifier.semantics { contentDescription = "显示页眉" })
        }
        if (config.showHeader) {
            LayoutSliderRow(
                label = "页眉位置", value = config.headerOffsetDp.toFloat(),
                range = -14f..6f, keyboardStep = 1f, accent = accent, paper = paper,
                valueLabel = { if (it == 0f) "默认" else (if (it < 0) "上移 " else "下移 ") + kotlin.math.abs(it.roundToInt()) + " dp" },
                onValueChange = { onChange(config.copy(headerOffsetDp = it.roundToInt())) }
            )
            SlotSelectorRow("页眉左", HeaderSlot.entries.map { it.label }, HeaderSlot.entries.indexOf(config.headerLeft), accent, paper,
                expanded = expandedSlot == "页眉左", onExpandedChange = { expandedSlot = if (it) "页眉左" else null }) {
                onChange(config.copy(headerLeft = HeaderSlot.entries[it]))
            }
            SlotSelectorRow("页眉右", HeaderSlot.entries.map { it.label }, HeaderSlot.entries.indexOf(config.headerRight), accent, paper,
                expanded = expandedSlot == "页眉右", onExpandedChange = { expandedSlot = if (it) "页眉右" else null }) {
                onChange(config.copy(headerRight = HeaderSlot.entries[it]))
            }
        }

        HorizontalDivider(thickness = 0.6.dp, color = paper.dividerColor)

        // 页脚自定义
        Row(modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("显示页脚", color = paper.textColor, fontFamily = VresoSans, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            MacSwitch(checked = config.showFooter, onCheckedChange = { expandedSlot = null; onChange(config.copy(showFooter = !config.showFooter)) }, modifier = Modifier.semantics { contentDescription = "显示页脚" })
        }
        if (config.showFooter) {
            LayoutSliderRow(
                label = "页脚位置", value = config.footerOffsetDp.toFloat(),
                range = -10f..6f, keyboardStep = 1f, accent = accent, paper = paper,
                valueLabel = { if (it == 0f) "默认" else (if (it < 0) "上移 " else "下移 ") + kotlin.math.abs(it.roundToInt()) + " dp" },
                onValueChange = { onChange(config.copy(footerOffsetDp = it.roundToInt())) }
            )
            SlotSelectorRow("页脚左", FooterSlot.entries.map { it.label }, FooterSlot.entries.indexOf(config.footerLeft), accent, paper,
                expanded = expandedSlot == "页脚左", onExpandedChange = { expandedSlot = if (it) "页脚左" else null }) {
                onChange(config.copy(footerLeft = FooterSlot.entries[it]))
            }
            SlotSelectorRow("页脚中", FooterSlot.entries.map { it.label }, FooterSlot.entries.indexOf(config.footerCenter), accent, paper,
                expanded = expandedSlot == "页脚中", onExpandedChange = { expandedSlot = if (it) "页脚中" else null }) {
                onChange(config.copy(footerCenter = FooterSlot.entries[it]))
            }
            SlotSelectorRow("页脚右", FooterSlot.entries.map { it.label }, FooterSlot.entries.indexOf(config.footerRight), accent, paper,
                expanded = expandedSlot == "页脚右", onExpandedChange = { expandedSlot = if (it) "页脚右" else null }) {
                onChange(config.copy(footerRight = FooterSlot.entries[it]))
            }
        }

        }

        ReaderSettingGroup(paper) {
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
}

@Composable
private fun ReaderSettingsTabs(selectedIndex: Int, onSelect: (Int) -> Unit) {
    MacSegmentedControl(listOf("外观", "排版"), selectedIndex, onSelect,
        Modifier.fillMaxWidth())
}

/** Keep the native thumb and value label live while the expensive pagination
 * and DataStore update happen only once when the user actually commits. */
@Composable
private fun ReaderSliderDraft(
    value: Float,
    normalize: (Float) -> Float,
    onCommit: (Float) -> Unit,
    content: @Composable (Float, (Float) -> Unit, () -> Unit) -> Unit
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    var lastCommitted by remember(value) { mutableFloatStateOf(value) }
    val commit by rememberUpdatedState(onCommit)
    val normalizeValue by rememberUpdatedState(normalize)
    content(draft, { draft = normalizeValue(it) }, {
        val next = draft
        if (next != lastCommitted) {
            lastCommitted = next
            commit(next)
        }
    })
}

@Composable
private fun ReaderSizeStep(label: String, description: String, paper: PaperTheme, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center) {
        Box(Modifier.clip(RoundedCornerShape(8.dp)).background(paper.dividerColor)
            .padding(horizontal = 7.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
            Text(label, color = paper.textColor, fontFamily = VresoSans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LayoutSliderRow(
    label: String,
    valueLabel: (Float) -> String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    paper: PaperTheme,
    normalize: (Float) -> Float = { it.roundToInt().toFloat() },
    keyboardStep: Float = (range.endInclusive - range.start) / 20f,
    onValueChange: (Float) -> Unit
) {
    ReaderSliderDraft(value, { normalize(it).coerceIn(range.start, range.endInclusive) },
        onCommit = onValueChange) { draft, change, finish ->
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth >= 232.dp && LocalDensity.current.fontScale <= 1.30f
            val slider: @Composable (Modifier) -> Unit = { modifier ->
                ReaderMochiSlider(value = draft.coerceIn(range.start, range.endInclusive),
                    onValueChange = change, valueRange = range, paper = paper,
                    keyboardStep = keyboardStep, onValueChangeFinished = finish,
                    modifier = modifier.semantics { contentDescription = label })
            }
            if (compact) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.width(76.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        Text(label, color = paper.textColor, fontFamily = VresoSans, fontSize = 13.sp)
                        Text(valueLabel(draft), color = paper.mutedColor, fontFamily = VresoSans,
                            fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                    slider(Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, color = paper.textColor, fontFamily = VresoSans, fontSize = 13.sp)
                        Text(valueLabel(draft), color = paper.mutedColor, fontFamily = VresoSans,
                            fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    slider(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun SlotSelectorRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    accent: Color,
    paper: PaperTheme,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit
) {
    val current = options.getOrNull(selectedIndex).orEmpty()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button) { onExpandedChange(!expanded) }
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    stateDescription = current
                }
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(label, Modifier.weight(1f), color = paper.textColor, fontFamily = VresoSans,
                fontSize = 13.sp)
            // The compact 28dp visual chip is inside a full-width 44dp target.
            Row(Modifier.clip(RoundedCornerShape(9.dp))
                .background(paper.textColor.copy(alpha = .065f))
                .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(current, color = paper.textColor, fontFamily = VresoSans, fontSize = 12.sp,
                    fontWeight = FontWeight.Medium)
                ChevronRightIcon(paper.mutedColor, 11.dp, Modifier.rotate(if (expanded) 90f else 0f))
            }
        }
        if (expanded) {
            // All the choices live in the scrollable sheet itself. Normal font
            // sizes fit a single row; increased system fonts wrap into complete
            // rows. No detached Popup, no competing blur/capture, no clipped options.
            BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 3.dp)) {
                val fontScale = LocalDensity.current.fontScale
                val longest = options.maxOfOrNull { it.length } ?: 1
                val minimum = (longest * 12f * fontScale + 10f).coerceAtLeast(44f).dp
                val perRow = (maxWidth.value / minimum.value).toInt().coerceIn(1, options.size)
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    options.chunked(perRow).forEachIndexed { rowIndex, choices ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                            choices.forEachIndexed { columnIndex, option ->
                                val index = rowIndex * perRow + columnIndex
                                val active = index == selectedIndex
                                Box(Modifier.weight(1f).heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .selectable(selected = active, role = Role.RadioButton) {
                                        onExpandedChange(false)
                                        if (!active) onSelect(index)
                                    }
                                    .semantics { contentDescription = "$label：$option" }
                                    .padding(horizontal = 1.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center) {
                                    Box(Modifier.fillMaxWidth().heightIn(min = 28.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (active) accent.copy(alpha = .14f) else paper.textColor.copy(alpha = .035f))
                                        .then(if (active) Modifier.border(.7.dp, accent.copy(alpha = .5f), RoundedCornerShape(7.dp)) else Modifier)
                                        .padding(horizontal = 2.dp, vertical = 5.dp),
                                        contentAlignment = Alignment.Center) {
                                        Text(option, color = if (active) accent else paper.textColor,
                                            fontFamily = VresoSans, fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                                    }
                                }
                            }
                            // Keep wrapped final choices the same width.
                            repeat(perRow - choices.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
    }
}

/**
 * Real Mochi v0.7.0 slider (fine track and 38×24dp optical thumb).
 * Mochi natively supports relative drags and TalkBack setProgress. Add an unconsumed
 * tap-to-position without stealing its drag, plus directional keyboard support.
 */
@Composable
internal fun ReaderMochiSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    paper: PaperTheme,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardStep: Float = (valueRange.endInclusive - valueRange.start) / 20f,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val latestValue by rememberUpdatedState(value)
    val latestChange by rememberUpdatedState(onValueChange)
    val latestFinish by rememberUpdatedState(onValueChangeFinished)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val input = if (enabled && valueRange.endInclusive > valueRange.start) {
        Modifier.pointerInput(valueRange, rtl) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                // Mochi consumes a horizontal drag as soon as it accepts the touch slop,
                // which cancels this observer so a release can never scrub twice.
                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                val thumb = MochiSliderDefaults.ThumbWidth.toPx()
                val travel = (size.width - thumb).coerceAtLeast(1f)
                val fraction = ((up.position.x - thumb / 2f) / travel).coerceIn(0f, 1f)
                val logicalFraction = if (rtl) 1f - fraction else fraction
                up.consume()
                latestChange(valueRange.start + logicalFraction * (valueRange.endInclusive - valueRange.start))
                latestFinish?.invoke()
            }
        }.onKeyEvent { event ->
            val delta = when (event.key) {
                Key.DirectionLeft -> if (rtl) keyboardStep else -keyboardStep
                Key.DirectionRight -> if (rtl) -keyboardStep else keyboardStep
                Key.DirectionUp -> keyboardStep
                Key.DirectionDown -> -keyboardStep
                else -> return@onKeyEvent false
            }
            if (event.type == KeyEventType.KeyDown) {
                val next = (latestValue + delta).coerceIn(valueRange.start, valueRange.endInclusive)
                latestChange(next)
                latestFinish?.invoke()
            }
            true
        }.focusable()
    } else Modifier
    MochiSlider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.then(input),
        enabled = enabled,
        valueRange = valueRange,
        onValueChangeFinished = onValueChangeFinished,
        colors = MochiSliderDefaults.colors(
            activeTrack = paper.titleAccentColor,
            inactiveTrack = paper.textColor.copy(alpha = .13f),
            // A slightly ink-tinted matte capsule remains discernible even
            // when hardware shadows are unavailable. Still use Mochi's own
            // genuine 38dp moving thumb, not an independently drawn overlay.
            thumb = if (paper.isDark) lerp(paper.textColor, paper.bgColor, .12f)
                else lerp(paper.popoverBgColor.copy(alpha = 1f), paper.textColor, .115f),
            thumbShadow = Color.Black.copy(alpha = if (paper.isDark) .43f else .28f),
            tick = paper.textColor.copy(alpha = .45f)
        )
    )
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
        ReaderSettingGroup(paper) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(bookTitle, color = paper.mutedColor, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(formatReadableDuration(bookTotal), color = accent, fontFamily = VresoSans, fontSize = 31.sp,
                lineHeight = 38.sp, fontWeight = FontWeight.SemiBold)
            Text("本书累计阅读", color = paper.mutedColor, fontSize = 13.sp)
        }
        HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTileCard("全库总时长", formatReadableDuration(allTotal), paper, Modifier.weight(1f))
            StatTileCard("今日时长", formatReadableDuration(todayTotal), paper, Modifier.weight(1f))
        }
        }
        // 近 7 天每日阅读时长原生 Canvas 柱状图
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .readerIndexSurface(paper)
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
