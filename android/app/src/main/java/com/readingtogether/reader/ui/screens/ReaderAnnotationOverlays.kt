package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.BookBookmark
import com.readingtogether.reader.data.BookSearchEngine
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.HighlightColor
import com.readingtogether.reader.data.HighlightStyle
import com.readingtogether.reader.data.SearchHit
import com.readingtogether.reader.data.rangesOverlap
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.parser.ReaderDocument
import androidx.compose.runtime.mutableStateMapOf
import com.readingtogether.reader.ui.components.CloseIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.CopyIcon
import com.readingtogether.reader.ui.components.HighlightIcon
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.NoteIcon
import com.readingtogether.reader.ui.components.SearchIcon
import com.readingtogether.reader.ui.components.TrashIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private fun overlayGlassStyle(paper: PaperTheme, strong: Boolean = true): HazeStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tint = HazeTint(
        if (paper.isDark) {
            if (strong) Color(0x9E161A22) else Color(0x82191D26)
        } else {
            if (strong) Color(0xB8FFFDF9) else Color(0x78FFFDF9)
        }
    ),
    blurRadius = 24.dp,
    noiseFactor = 0.022f
)

private fun overlayRimBrush(paper: PaperTheme): Brush = if (paper.isDark) {
    Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.30f),
        0.45f to Color.White.copy(alpha = 0.07f),
        1f to Color.White.copy(alpha = 0.18f)
    )
} else {
    Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.94f),
        0.42f to Color.White.copy(alpha = 0.40f),
        1f to Color(0xFF221E1A).copy(alpha = 0.08f)
    )
}

/**
 * 选中文本或轻点已有划线后弹出的超通透毛玻璃操作条：
 * - 新选区：划线 | 写想法 | 复制 | 搜本书
 * - 已有划线：删除 | 写想法/改想法 | 复制 | 搜本书（切换颜色/样式立即实时生效！）
 */
@Composable
fun SelectionActionPopover(
    anchorCenterX: Float,
    selectionTopY: Float,
    selectionBottomY: Float,
    selectedColor: HighlightColor,
    selectedStyle: HighlightStyle,
    isExistingHighlight: Boolean,
    hasExistingNote: Boolean,
    paper: PaperTheme,
    hazeState: HazeState,
    onColorChange: (HighlightColor) -> Unit,
    onStyleChange: (HighlightStyle) -> Unit,
    onHighlight: () -> Unit,
    onDeleteHighlight: () -> Unit,
    onWriteNote: () -> Unit,
    onCopy: () -> Unit,
    onSearch: () -> Unit
) {
    val density = LocalDensity.current
    val popAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { popAnim.animateTo(1f, spring(stiffness = 520f, dampingRatio = 0.80f)) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        val screenWpx = with(density) { maxWidth.toPx() }
        val screenHpx = with(density) { maxHeight.toPx() }
        val cardWdp = minOf(maxWidth - 28.dp, 312.dp)
        val cardWpx = with(density) { cardWdp.toPx() }
        val cardHpx = with(density) { 98.dp.toPx() }
        val marginPx = with(density) { 14.dp.toPx() }
        val gapPx = with(density) { 28.dp.toPx() }

        val placeAbove = selectionTopY > cardHpx + with(density) { 36.dp.toPx() }
        val leftPx = (anchorCenterX - cardWpx * 0.5f).coerceIn(marginPx, (screenWpx - cardWpx - marginPx).coerceAtLeast(marginPx))
        val topPx = if (placeAbove) {
            (selectionTopY - cardHpx - with(density) { 14.dp.toPx() }).coerceAtLeast(marginPx)
        } else {
            (selectionBottomY + gapPx).coerceAtMost((screenHpx - cardHpx - marginPx).coerceAtLeast(marginPx))
        }

        val shape = RoundedCornerShape(22.dp)
        Column(
            modifier = Modifier
                .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                .width(cardWdp)
                .graphicsLayer {
                    val p = popAnim.value
                    scaleX = 0.92f + 0.08f * p
                    scaleY = 0.92f + 0.08f * p
                    alpha = p.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, if (placeAbove) 1f else 0f)
                }
                .shadow(if (paper.isDark) 22.dp else 14.dp, shape, ambientColor = Color.Black.copy(alpha = if (paper.isDark) 0.55f else 0.14f))
                .clip(shape)
                .hazeEffect(state = hazeState, style = overlayGlassStyle(paper, strong = false))
                .border(1.dp, overlayRimBrush(paper), shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                if (isExistingHighlight) {
                    val delTint = Color(0xFFD15442)
                    PopActionItem("删除", delTint, onDeleteHighlight) { TrashIcon(tint = delTint, size = 16.dp) }
                } else {
                    PopActionItem("划线", paper.textColor, onHighlight) { HighlightIcon(tint = paper.textColor, size = 16.dp) }
                }
                PopActionItem(
                    label = if (isExistingHighlight && hasExistingNote) "改想法" else "写想法",
                    tint = paper.textColor,
                    onClick = onWriteNote
                ) { NoteIcon(tint = paper.textColor, size = 16.dp) }
                PopActionItem("复制", paper.textColor, onCopy) { CopyIcon(tint = paper.textColor, size = 16.dp) }
                PopActionItem("搜本书", paper.textColor, onSearch) { SearchIcon(tint = paper.textColor, size = 16.dp) }
            }
            HorizontalDivider(thickness = 0.5.dp, color = paper.popoverBorderColor)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    HighlightColor.entries.forEach { hc ->
                        val c = hc.color(paper.isDark)
                        val active = hc == selectedColor
                        Box(
                            modifier = Modifier
                                .size(19.dp)
                                .clip(CircleShape)
                                .then(if (active) Modifier.border(1.6.dp, c, CircleShape).padding(2.5.dp) else Modifier.padding(1.dp))
                                .clip(CircleShape)
                                .background(c)
                                .tapScale { onColorChange(hc) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    HighlightStyle.entries.forEach { st ->
                        val active = st == selectedStyle
                        val accent = selectedColor.color(paper.isDark)
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) accent.copy(alpha = 0.20f) else Color.Transparent)
                                .tapScale { onStyleChange(st) }
                                .padding(horizontal = 8.dp, vertical = 3.5.dp)
                        ) {
                            Text(
                                text = st.label,
                                fontSize = 11.sp,
                                color = if (active) accent else paper.mutedColor,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopActionItem(label: String, tint: Color, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).tapScale(onClick).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        icon()
        Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * 活版印刷 × 超通透水晶毛玻璃「想法 Note」悬浮卡片：
 * - 34% 透度水晶毛玻璃 + 左上灯火环境微光 + 45° 镜面高光描边（对齐书架焦点卡美学）
 * - 标志性 `想法 Note` 标题 + 圆形毛玻璃关闭钮 + 随输入内容柔和点亮的保存胶囊
 * - 大号淡雅 `“` 活版引号排印原句，零输入框套壳感
 * - 底部样式切换器内嵌真实缩略笔触预览（底纹 / 直线 / 波浪）
 */
@Composable
fun NoteComposerSheet(
    quoteText: String,
    chapterTitle: String,
    initialNote: String,
    initialColor: HighlightColor,
    initialStyle: HighlightStyle,
    isEditingExisting: Boolean,
    paper: PaperTheme,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onSave: (noteText: String, color: HighlightColor, style: HighlightStyle) -> Unit
) {
    var note by remember(quoteText, initialNote) { mutableStateOf(initialNote) }
    var color by remember(initialColor) { mutableStateOf(initialColor) }
    var style by remember(initialStyle) { mutableStateOf(initialStyle) }
    val focusRequester = remember { FocusRequester() }
    val shape = RoundedCornerShape(32.dp)
    val accent = color.color(paper.isDark)

    val crystalStyle = remember(paper.isDark) {
        HazeStyle(
            backgroundColor = Color.Transparent,
            tint = HazeTint(if (paper.isDark) Color(0x88141820) else Color(0x64FFFDF8)),
            blurRadius = 26.dp,
            noiseFactor = 0.025f
        )
    }

    val hasInput = note.trim().isNotEmpty()
    val saveBg by animateColorAsState(
        targetValue = if (hasInput) accent else paper.dividerColor.copy(alpha = 0.88f),
        animationSpec = tween(220),
        label = "noteSaveBg"
    )
    val saveInk by animateColorAsState(
        targetValue = if (hasInput) {
            if (paper.isDark) Color(0xFF161310) else Color(0xFFFFFDF9)
        } else paper.mutedColor,
        animationSpec = tween(220),
        label = "noteSaveInk"
    )

    val enterAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterAnim.animateTo(1f, spring(stiffness = 380f, dampingRatio = 0.84f))
        delay(80)
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (if (paper.isDark) 0.48f else 0.22f) * enterAnim.value))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .graphicsLayer {
                    val p = enterAnim.value
                    translationY = (1f - p) * 64f
                    alpha = p.coerceIn(0f, 1f)
                }
                .shadow(
                    elevation = if (paper.isDark) 28.dp else 18.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (paper.isDark) 0.56f else 0.16f)
                )
                .clip(shape)
                .hazeEffect(state = hazeState, style = crystalStyle)
                .border(1.dp, overlayRimBrush(paper), shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
        ) {
            // 左上柔和灯火微光（呼应书架焦点卡氛围）
            Box(
                modifier = Modifier
                    .size(210.dp)
                    .align(Alignment.TopStart)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                accent.copy(alpha = if (paper.isDark) 0.20f else 0.14f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 14.dp, start = 20.dp, end = 20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(34.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(paper.mutedColor.copy(alpha = 0.26f))
                )
                Spacer(Modifier.height(12.dp))

                // 顶栏：圆形关闭 | 想法 Note | 渐亮保存胶囊
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(paper.dividerColor.copy(alpha = 0.65f))
                            .border(0.6.dp, overlayRimBrush(paper), CircleShape)
                            .tapScale(onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(tint = paper.mutedColor, size = 15.dp)
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (isEditingExisting && initialNote.isNotBlank()) "编辑想法" else "想法",
                            color = paper.textColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = VresoSans
                        )
                        Text(
                            text = "Note",
                            color = paper.mutedColor,
                            fontSize = 12.sp,
                            fontStyle = FontStyle.Italic,
                            fontFamily = VresoSans,
                            modifier = Modifier.padding(bottom = 1.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(saveBg)
                            .tapScale { onSave(note.trim(), color, style) }
                            .padding(horizontal = 15.dp, vertical = 6.5.dp)
                    ) {
                        Text(
                            text = "保存",
                            color = saveInk,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // 活版印刷风摘录（超大淡雅开引号 `“` + 原句 + 章节落款，彻底无输入框感）
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "“",
                        color = accent.copy(alpha = 0.56f),
                        fontSize = 28.sp,
                        lineHeight = 26.sp,
                        fontFamily = VresoSans,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.offset(y = (-3).dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = quoteText,
                            color = paper.textColor.copy(alpha = 0.78f),
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            fontFamily = VresoSans,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "— $chapterTitle",
                            color = paper.mutedColor.copy(alpha = 0.75f),
                            fontSize = 11.sp,
                            fontFamily = VresoSans,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(13.dp))
                // 渐隐极细发丝分割线
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.6.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, paper.dividerColor.copy(alpha = 0.9f), Color.Transparent)
                            )
                        )
                )
                Spacer(Modifier.height(14.dp))

                // 无边框呼吸感书写区
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 128.dp, max = 216.dp)
                        .padding(horizontal = 4.dp)
                ) {
                    if (note.isEmpty()) {
                        Text(
                            text = "写下此刻的共鸣与念头…",
                            color = paper.mutedColor.copy(alpha = 0.56f),
                            fontSize = 15.sp,
                            fontFamily = VresoSans
                        )
                    }
                    BasicTextField(
                        value = note,
                        onValueChange = { note = it },
                        textStyle = TextStyle(
                            color = paper.textColor,
                            fontSize = 15.sp,
                            lineHeight = 26.sp,
                            fontFamily = VresoSans
                        ),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 118.dp)
                            .focusRequester(focusRequester)
                    )
                    if (note.isNotEmpty()) {
                        Text(
                            text = "${note.length} 字",
                            color = paper.mutedColor.copy(alpha = 0.65f),
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.6.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, paper.dividerColor.copy(alpha = 0.9f), Color.Transparent)
                            )
                        )
                )
                Spacer(Modifier.height(12.dp))

                // 精致底栏：5 色灯火微珠 + 带真实缩略笔触的样式胶囊
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        HighlightColor.entries.forEach { hc ->
                            val c = hc.color(paper.isDark)
                            val active = hc == color
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (active) Modifier.background(c.copy(alpha = 0.18f)).border(1.4.dp, c, CircleShape).padding(3.5.dp)
                                        else Modifier.padding(2.5.dp)
                                    )
                                    .clip(CircleShape)
                                    .background(c)
                                    .tapScale { color = hc }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(paper.dividerColor.copy(alpha = 0.58f))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        HighlightStyle.entries.forEach { st ->
                            val active = st == style
                            Column(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) (if (paper.isDark) Color(0x36FFFFFF) else Color(0xDDFFFFFF)) else Color.Transparent)
                                    .tapScale { style = st }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(1.5.dp)
                            ) {
                                Text(
                                    text = st.label,
                                    fontSize = 11.sp,
                                    lineHeight = 12.sp,
                                    color = if (active) paper.textColor else paper.mutedColor,
                                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                                )
                                // 真实缩略笔触预览（底纹 / 直线 / 波浪）
                                Canvas(modifier = Modifier.width(20.dp).height(4.dp)) {
                                    when (st) {
                                        HighlightStyle.MARKER -> {
                                            drawRoundRect(
                                                color = accent.copy(alpha = 0.45f),
                                                topLeft = Offset(0f, 0f),
                                                size = Size(size.width, size.height),
                                                cornerRadius = CornerRadius(2.dp.toPx())
                                            )
                                        }
                                        HighlightStyle.UNDERLINE -> {
                                            drawLine(
                                                color = accent,
                                                start = Offset(0f, size.height * 0.5f),
                                                end = Offset(size.width, size.height * 0.5f),
                                                strokeWidth = 1.4.dp.toPx(),
                                                cap = StrokeCap.Round
                                            )
                                        }
                                        HighlightStyle.WAVE -> {
                                            val p = Path().apply {
                                                moveTo(0f, size.height * 0.5f)
                                                quadraticTo(size.width * 0.25f, 0f, size.width * 0.5f, size.height * 0.5f)
                                                quadraticTo(size.width * 0.75f, size.height, size.width, size.height * 0.5f)
                                            }
                                            drawPath(p, color = accent, style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 全书关键词检索毛玻璃面板
 */
@Composable
fun ReaderSearchSheet(
    doc: ReaderDocument,
    initialQuery: String,
    paper: PaperTheme,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onSelectHit: (SearchHit) -> Unit
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(query, doc.bookId) {
        val q = query.trim()
        if (q.isEmpty()) {
            hits = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(120)
        hits = withContext(Dispatchers.Default) {
            BookSearchEngine.search(doc, q)
        }
        isSearching = false
    }

    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (paper.isDark) 0.48f else 0.24f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.76f)
                .imePadding()
                .navigationBarsPadding()
                .shadow(24.dp, shape)
                .clip(shape)
                .hazeEffect(state = hazeState, style = overlayGlassStyle(paper, strong = true))
                .border(1.dp, overlayRimBrush(paper), shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .padding(top = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(paper.dividerColor)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SearchIcon(tint = paper.mutedColor, size = 16.dp)
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("搜索全书正文关键词", color = paper.mutedColor, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = paper.textColor, fontSize = 14.sp),
                            cursorBrush = SolidColor(paper.titleAccentColor),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(Modifier.size(20.dp).clip(CircleShape).tapScale { query = "" }, contentAlignment = Alignment.Center) {
                            CloseIcon(tint = paper.mutedColor, size = 14.dp)
                        }
                    }
                }
                Text("关闭", color = paper.mutedColor, fontSize = 14.sp, modifier = Modifier.tapScale(onDismiss).padding(6.dp))
            }

            if (query.isNotBlank()) {
                Text(
                    text = if (isSearching) "检索中…" else "共找到 ${hits.size} 处匹配",
                    color = paper.mutedColor,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }
            HorizontalDivider(thickness = 0.6.dp, color = paper.popoverBorderColor)

            if (query.isBlank()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("输入字词，秒速定位全书出处", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                }
            } else if (!isSearching && hits.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("未找到与「$query」相关的内容", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(hits) { hit ->
                        val annotated = buildAnnotatedString {
                            val s = hit.snippetMatchStart.coerceIn(0, hit.snippet.length)
                            val e = (s + hit.matchLength).coerceIn(s, hit.snippet.length)
                            append(hit.snippet.substring(0, s))
                            withStyle(
                                SpanStyle(
                                    color = paper.titleAccentColor,
                                    fontWeight = FontWeight.SemiBold,
                                    background = paper.titleAccentColor.copy(alpha = 0.16f)
                                )
                            ) {
                                append(hit.snippet.substring(s, e))
                            }
                            append(hit.snippet.substring(e))
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectHit(hit) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(hit.chapterTitle, color = paper.mutedColor, fontSize = 12.sp)
                            Text(annotated, color = paper.textColor, fontSize = 14.sp, lineHeight = 20.sp, fontFamily = VresoSans, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
        }
    }
}

/**
 * 活版印刷 × 超通透水晶毛玻璃「共读 Co-Read」悬浮卡片（与「想法 Note」视觉语言 1:1 统一）：
 * - 32.dp 水晶毛玻璃（0x64FFFDF8 / 0x88141820）+ 左上柔和灯火微光 + 45° 镜面高光描边
 * - 对称顶栏：圆形关闭 | 共读 Co-Read（重合时切换为 心有灵犀 Overlap） | 同划/已同划胶囊
 * - 无底框大号淡雅 `“` 活版引号排印原句 + 渐隐极细发丝分割线
 * - 无嵌套白底卡片的呼吸感想法正文（含毛玻璃防剧透遮罩）+ 简洁回复线程与无框回复条
 */
@Composable
fun CoReadDiscussionSheet(
    annotation: CoReadAnnotation,
    isOverlappedByMe: Boolean,
    paper: PaperTheme,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onHighlightSameSentence: () -> Unit,
    onSendReply: (String) -> Unit,
    onDeleteReply: (String) -> Unit
) {
    var replyText by remember(annotation.id) { mutableStateOf("") }
    var spoilerRevealed by remember(annotation.id) { mutableStateOf(false) }

    val gold = if (paper.isDark) Color(0xFFE5A44D) else Color(0xFFC48618)
    val friendColor = Color(annotation.authorColorArgb)
    val accent = if (isOverlappedByMe) gold else friendColor
    val shape = RoundedCornerShape(32.dp)
    val crystalStyle = remember(paper.isDark) {
        HazeStyle(
            backgroundColor = Color.Transparent,
            tint = HazeTint(if (paper.isDark) Color(0x88141820) else Color(0x64FFFDF8)),
            blurRadius = 26.dp,
            noiseFactor = 0.025f
        )
    }

    val enterAnim = remember(annotation.id) { Animatable(0f) }
    LaunchedEffect(annotation.id) {
        enterAnim.animateTo(1f, spring(stiffness = 380f, dampingRatio = 0.84f))
    }

    val timeLabel = remember(annotation.createdAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(annotation.createdAt))
    }
    val hasReply = replyText.trim().isNotEmpty()
    val sendBg by animateColorAsState(
        targetValue = if (hasReply) accent else paper.dividerColor.copy(alpha = 0.88f),
        animationSpec = tween(220),
        label = "replySendBg"
    )
    val sendInk by animateColorAsState(
        targetValue = if (hasReply) {
            if (paper.isDark) Color(0xFF161310) else Color(0xFFFFFDF9)
        } else paper.mutedColor,
        animationSpec = tween(220),
        label = "replySendInk"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (if (paper.isDark) 0.48f else 0.22f) * enterAnim.value))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .graphicsLayer {
                    val p = enterAnim.value
                    translationY = (1f - p) * 64f
                    alpha = p.coerceIn(0f, 1f)
                }
                .shadow(
                    elevation = if (paper.isDark) 28.dp else 18.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (paper.isDark) 0.56f else 0.16f)
                )
                .clip(shape)
                .hazeEffect(state = hazeState, style = crystalStyle)
                .border(1.dp, overlayRimBrush(paper), shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
        ) {
            // 左上柔和灯火微光（与 NoteComposerSheet 完全一致）
            Box(
                modifier = Modifier
                    .size(210.dp)
                    .align(Alignment.TopStart)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                accent.copy(alpha = if (paper.isDark) 0.20f else 0.14f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .padding(top = 10.dp, bottom = 14.dp, start = 20.dp, end = 20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(34.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(paper.mutedColor.copy(alpha = 0.26f))
                )
                Spacer(Modifier.height(12.dp))

                // 对称顶栏：圆形关闭 | 共读 Co-Read | 同划/已同划胶囊
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(paper.dividerColor.copy(alpha = 0.65f))
                            .border(0.6.dp, overlayRimBrush(paper), CircleShape)
                            .tapScale(onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(tint = paper.mutedColor, size = 15.dp)
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (isOverlappedByMe) "心有灵犀" else "共读",
                            color = if (isOverlappedByMe) accent else paper.textColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = VresoSans
                        )
                        Text(
                            text = if (isOverlappedByMe) "Overlap" else "Co-Read",
                            color = paper.mutedColor,
                            fontSize = 12.sp,
                            fontStyle = FontStyle.Italic,
                            fontFamily = VresoSans,
                            modifier = Modifier.padding(bottom = 1.dp)
                        )
                    }

                    if (!isOverlappedByMe) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(gold.copy(alpha = if (paper.isDark) 0.24f else 0.15f))
                                .border(0.6.dp, gold.copy(alpha = 0.42f), CircleShape)
                                .tapScale(onHighlightSameSentence)
                                .padding(horizontal = 13.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "同划",
                                color = if (paper.isDark) gold else Color(0xFF9A6708),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(gold.copy(alpha = 0.18f))
                                .padding(horizontal = 13.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "已同划",
                                color = if (paper.isDark) gold else Color(0xFF9A6708),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // 活版印刷风摘录（超大淡雅开引号 `“` + 原句 + 章节落款，彻底无灰底框）
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "“",
                        color = accent.copy(alpha = 0.56f),
                        fontSize = 28.sp,
                        lineHeight = 26.sp,
                        fontFamily = VresoSans,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.offset(y = (-3).dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = annotation.quoteText,
                            color = paper.textColor.copy(alpha = 0.78f),
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            fontFamily = VresoSans,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "— ${annotation.chapterTitle}",
                            color = paper.mutedColor.copy(alpha = 0.75f),
                            fontSize = 11.sp,
                            fontFamily = VresoSans,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(13.dp))
                // 渐隐极细发丝分割线
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.6.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, paper.dividerColor.copy(alpha = 0.9f), Color.Transparent)
                            )
                        )
                )
                Spacer(Modifier.height(14.dp))

                // 无边框呼吸感想法正文与回复线程
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(
                                modifier = Modifier.size(22.dp).clip(CircleShape).background(friendColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = annotation.authorInitial.take(1),
                                    color = Color(0xFFFFFDF9),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = VresoSans
                                )
                            }
                            Text(
                                text = annotation.authorName,
                                color = paper.textColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = VresoSans
                            )
                            if (annotation.isSpoiler) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0x20C95239))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text("含剧透", color = Color(0xFFC95239), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                        Text(timeLabel, color = paper.mutedColor, fontSize = 11.sp)
                    }

                    if (annotation.isSpoiler && !spoilerRevealed) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { spoilerRevealed = true }
                        ) {
                            val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier.blur(9.dp)
                            } else Modifier
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    annotation.thoughtText
                                } else {
                                    "此处内容涉及后文关键情节，已为你自动遮挡。"
                                },
                                color = paper.textColor.copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.72f else 0.14f),
                                fontSize = 15.sp,
                                lineHeight = 25.sp,
                                fontFamily = VresoSans,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp).then(blurMod)
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(if (paper.isDark) Color(0x88161A22) else Color(0x88FFFDF8))
                                    .border(0.6.dp, overlayRimBrush(paper), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "涉及后文剧透 · 轻触揭开",
                                    color = paper.textColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = VresoSans
                                )
                            }
                        }
                    } else {
                        Text(
                            text = annotation.thoughtText,
                            color = paper.textColor,
                            fontSize = 15.sp,
                            lineHeight = 25.sp,
                            fontFamily = VresoSans
                        )
                    }

                    // 回复线程
                    if (annotation.replies.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, paper.dividerColor.copy(alpha = 0.72f), Color.Transparent)
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            annotation.replies.forEach { reply ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 4.dp)
                                                .width(2.dp)
                                                .height(15.dp)
                                                .clip(CircleShape)
                                                .background(Color(reply.authorColorArgb).copy(alpha = 0.70f))
                                        )
                                        Text(
                                            text = buildAnnotatedString {
                                                withStyle(SpanStyle(color = paper.textColor, fontWeight = FontWeight.SemiBold)) {
                                                    append("${reply.authorName}  ")
                                                }
                                                withStyle(SpanStyle(color = paper.textColor.copy(alpha = 0.84f))) {
                                                    append(reply.content)
                                                }
                                            },
                                            fontSize = 13.sp,
                                            lineHeight = 20.sp,
                                            fontFamily = VresoSans
                                        )
                                    }
                                    if (reply.isMe) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .tapScale { onDeleteReply(reply.id) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            TrashIcon(tint = paper.mutedColor, size = 12.5.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.6.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, paper.dividerColor.copy(alpha = 0.9f), Color.Transparent)
                            )
                        )
                )
                Spacer(Modifier.height(10.dp))

                // 无边框呼吸感底部回复条（与「想法 Note」底栏一致）
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (replyText.isEmpty()) {
                            Text(
                                text = "回应 ${annotation.authorName} 的共鸣…",
                                color = paper.mutedColor.copy(alpha = 0.56f),
                                fontSize = 15.sp,
                                fontFamily = VresoSans,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = paper.textColor,
                                fontSize = 15.sp,
                                fontFamily = VresoSans
                            ),
                            cursorBrush = SolidColor(accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(sendBg)
                            .tapScale {
                                val trimmed = replyText.trim()
                                if (trimmed.isNotEmpty()) {
                                    onSendReply(trimmed)
                                    replyText = ""
                                }
                            }
                            .padding(horizontal = 15.dp, vertical = 6.5.dp)
                    ) {
                        Text("发送", color = sendInk, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

/**
 * 左侧四合一毛玻璃抽屉：目录 | 我的 | 共读 | 书签
 * 彻底分离「我的划线」与「共读划线」（问题 6）
 */
@Composable
fun ReaderLibraryDrawer(
    doc: ReaderDocument,
    currentChapterIdx: Int,
    annotations: List<BookAnnotation>,
    coReadAnnotations: List<CoReadAnnotation>,
    coReadEnabled: Boolean,
    bookmarks: List<BookBookmark>,
    paper: PaperTheme,
    hazeState: HazeState,
    onToggleCoRead: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onJumpToAnnotation: (BookAnnotation) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onJumpToCoRead: (CoReadAnnotation) -> Unit,
    onJumpToBookmark: (BookBookmark) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onClose: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    val shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
    val noteCountByChapter = remember(annotations, coReadAnnotations, coReadEnabled) {
        val map = mutableMapOf<Int, Int>()
        annotations.filter { it.isAnchored }.forEach {
            map[it.chapterIndex] = (map[it.chapterIndex] ?: 0) + 1
        }
        if (coReadEnabled) {
            coReadAnnotations.filter { it.isAnchored }.forEach {
                map[it.chapterIndex] = (map[it.chapterIndex] ?: 0) + 1
            }
        }
        map
    }

    DengyeTheme(isDark = paper.isDark, accentLamp = AccentLamp.MAPLE) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.84f)
                .shadow(22.dp, shape)
                .clip(shape)
                .hazeEffect(state = hazeState, style = overlayGlassStyle(paper, strong = true))
                .border(0.9.dp, overlayRimBrush(paper), shape)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(doc.title, color = paper.textColor, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${doc.author} · ${doc.chapters.size} 章 · ${annotations.size} 划线 · ${coReadAnnotations.size} 共读", color = paper.mutedColor, fontSize = 12.sp)
                }
                Box(Modifier.size(32.dp).clip(CircleShape).tapScale(onClose), contentAlignment = Alignment.Center) {
                    CloseIcon(tint = paper.mutedColor, size = 18.dp)
                }
            }

            MacSegmentedControl(
                options = listOf("目录", "我的", "共读", "书签"),
                selectedIndex = activeTab,
                onSelect = { activeTab = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            )
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(thickness = 0.6.dp, color = paper.dividerColor)

            when (activeTab) {
                0 -> {
                    val tocNodes = remember(doc) { doc.resolvedTocNodes() }
                    val hasHierarchy = remember(tocNodes) { tocNodes.any { it.depth > 0 } }
                    val hasChildrenSet = remember(tocNodes) {
                        buildSet {
                            for (i in 0 until tocNodes.lastIndex) {
                                if (tocNodes[i + 1].depth > tocNodes[i].depth) add(i)
                            }
                        }
                    }
                    val collapsedParents = remember(doc.bookId) { mutableStateMapOf<Int, Boolean>() }
                    val visibleIndices = remember(tocNodes, collapsedParents.toMap()) {
                        val out = mutableListOf<Int>()
                        var hideAboveDepth: Int? = null
                        for (i in tocNodes.indices) {
                            val d = tocNodes[i].depth
                            if (hideAboveDepth != null) {
                                if (d > hideAboveDepth) continue
                                else hideAboveDepth = null
                            }
                            out.add(i)
                            if (i in hasChildrenSet && collapsedParents[i] == true) {
                                hideAboveDepth = d
                            }
                        }
                        out
                    }

                    LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 6.dp)) {
                        items(visibleIndices, key = { it }) { i ->
                            val node = tocNodes[i]
                            val isParent = i in hasChildrenSet
                            val isCollapsed = collapsedParents[i] == true
                            val active = !node.isSectionOnly && node.chapterIndex == currentChapterIdx
                            val count = if (node.isSectionOnly) 0 else (noteCountByChapter[node.chapterIndex] ?: 0)
                            val indentDp = (node.depth.coerceAtMost(3) * 18).dp
                            val isTop = !hasHierarchy || node.depth == 0

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (node.isSectionOnly && isParent) {
                                            collapsedParents[i] = !isCollapsed
                                        } else {
                                            onSelectChapter(node.chapterIndex)
                                        }
                                    }
                                    .background(if (active) paper.titleAccentColor.copy(alpha = 0.14f) else Color.Transparent)
                                    .padding(
                                        start = 18.dp + indentDp,
                                        end = 18.dp,
                                        top = if (isTop) 12.dp else 10.dp,
                                        bottom = if (isTop) 12.dp else 10.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isParent) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(paper.mutedColor.copy(alpha = 0.12f))
                                                .clickable { collapsedParents[i] = !isCollapsed },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (isCollapsed) "▸" else "▾",
                                                color = paper.mutedColor,
                                                fontSize = 11.sp
                                            )
                                        }
                                    } else if (hasHierarchy && node.depth > 0) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(14.dp)
                                                .clip(CircleShape)
                                                .background(if (active) paper.titleAccentColor.copy(alpha = 0.65f) else paper.dividerColor)
                                        )
                                    }
                                    Text(
                                        text = node.title,
                                        color = if (active) paper.titleAccentColor else if (isTop) paper.textColor else paper.textColor.copy(alpha = 0.82f),
                                        fontSize = if (isTop) 14.2.sp else if (node.depth == 1) 13.2.sp else 12.4.sp,
                                        fontWeight = if (active || isParent || (hasHierarchy && node.depth == 0)) FontWeight.SemiBold else FontWeight.Normal,
                                        fontFamily = VresoSans,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (count > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(paper.titleAccentColor.copy(alpha = 0.16f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text("$count", color = paper.titleAccentColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                    }
                                } else if (active) {
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(paper.titleAccentColor))
                                }
                            }
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = paper.dividerColor,
                                modifier = Modifier.padding(start = 18.dp + indentDp, end = 18.dp)
                            )
                        }
                    }
                }

                1 -> if (annotations.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("长按正文即可自由滑选划线与写想法", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                    }
                } else {
                    val anchoredList = remember(annotations) { annotations.filter { it.isAnchored } }
                    val unmatchedWeRead = remember(annotations) { annotations.filter { !it.isAnchored } }
                    val weReadTint = Color(0xFF2F7D63)
                    LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                        item(key = "my_header") {
                            Text(
                                text = "我的划线（本机 · 微信读书，共 ${annotations.size} 条）",
                                color = paper.mutedColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                            )
                        }
                        items(anchoredList, key = { it.id }) { ann ->
                            val c = ann.color.color(paper.isDark)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJumpToAnnotation(ann) }
                                    .padding(horizontal = 18.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(ann.chapterTitle, color = paper.mutedColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                        if (ann.isFromWeRead) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(weReadTint.copy(alpha = 0.16f))
                                                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                            ) {
                                                Text("微信读书", color = if (paper.isDark) Color(0xFF6CB596) else weReadTint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                    Box(Modifier.size(26.dp).clip(CircleShape).tapScale { onDeleteAnnotation(ann.id) }, contentAlignment = Alignment.Center) {
                                        TrashIcon(tint = paper.mutedColor, size = 14.dp)
                                    }
                                }
                                Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.width(2.2.dp).fillMaxHeight().clip(CircleShape).background(c))
                                    Text(ann.quoteText, color = paper.textColor, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = VresoSans, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                                if (ann.noteText.isNotBlank()) {
                                    Text("思：${ann.noteText}", color = c, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.padding(horizontal = 18.dp))
                        }

                        if (unmatchedWeRead.isNotEmpty()) {
                            item(key = "unmatched_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (paper.isDark) Color(0xFF6CB596) else weReadTint))
                                    Text(
                                        text = "微信读书边注（跨版本未定位 · ${unmatchedWeRead.size}）",
                                        color = paper.mutedColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            items(unmatchedWeRead, key = { it.id }) { ann ->
                                val c = if (paper.isDark) Color(0xFF6CB596) else weReadTint
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onJumpToAnnotation(ann) }
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(ann.chapterTitle, color = paper.mutedColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Box(Modifier.size(26.dp).clip(CircleShape).tapScale { onDeleteAnnotation(ann.id) }, contentAlignment = Alignment.Center) {
                                            TrashIcon(tint = paper.mutedColor, size = 14.dp)
                                        }
                                    }
                                    Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.width(2.dp).fillMaxHeight().clip(CircleShape).background(c.copy(alpha = 0.6f)))
                                        Text(ann.quoteText, color = paper.textColor.copy(alpha = 0.88f), fontSize = 13.sp, lineHeight = 18.sp, fontFamily = VresoSans, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    }
                                    if (ann.noteText.isNotBlank()) {
                                        Text("思：${ann.noteText}", color = c, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.padding(horizontal = 18.dp))
                            }
                        }
                    }
                }

                2 -> Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("显示正文共读层", color = paper.textColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("关闭后回归纯净独读，零打扰", color = paper.mutedColor, fontSize = 11.sp)
                        }
                        MacSwitch(checked = coReadEnabled, onCheckedChange = onToggleCoRead)
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor)

                    if (coReadAnnotations.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                            Text("本书暂无书友共读想法，可在书籍详情页开启共读", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                        }
                    } else {
                        val gold = if (paper.isDark) Color(0xFFE5A44D) else Color(0xFFC48618)
                        LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                            items(coReadAnnotations, key = { it.id }) { cr ->
                                val isOverlap = annotations.any { my ->
                                    my.isAnchored && my.chapterIndex == cr.chapterIndex &&
                                        rangesOverlap(cr.startOffset, cr.endOffset, my.startOffset, my.endOffset)
                                }
                                val fColor = Color(cr.authorColorArgb)
                                val accent = if (isOverlap) gold else fColor
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onJumpToCoRead(cr) }
                                        .padding(horizontal = 18.dp, vertical = 11.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            DengyeUserAvatar(
                                                initial = cr.authorInitial,
                                                fallbackColor = fColor,
                                                localPath = cr.authorLocalAvatarPath,
                                                avatarUrl = cr.authorAvatarUrl,
                                                size = 22.dp
                                            )
                                            Text(cr.authorName, color = paper.textColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            if (isOverlap) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(gold.copy(alpha = 0.18f))
                                                        .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                                ) {
                                                    Text("心有灵犀", color = if (paper.isDark) gold else Color(0xFF9A6708), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                                }
                                            }
                                        }
                                        if (cr.replies.isNotEmpty()) {
                                            Text("${cr.replies.size} 回复", color = paper.mutedColor, fontSize = 11.sp)
                                        }
                                    }
                                    Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.width(2.2.dp).fillMaxHeight().clip(CircleShape).background(accent))
                                        Text(cr.quoteText, color = paper.textColor, fontSize = 13.sp, lineHeight = 18.5.sp, fontFamily = VresoSans, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    }
                                    Text(
                                        text = if (cr.isSpoiler) "涉及后文剧透 · 点此查看" else cr.thoughtText,
                                        color = if (cr.isSpoiler) Color(0xFFC95239) else paper.mutedColor,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.padding(horizontal = 18.dp))
                            }
                        }
                    }
                }

                3 -> if (bookmarks.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("轻触阅读器顶栏书签图标即可收藏页", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(bookmarks, key = { it.id }) { bm ->
                            val timeStr = remember(bm.createdAt) {
                                SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(bm.createdAt))
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJumpToBookmark(bm) }
                                    .padding(horizontal = 18.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${bm.chapterTitle} · $timeStr", color = paper.mutedColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Box(Modifier.size(26.dp).clip(CircleShape).tapScale { onDeleteBookmark(bm.id) }, contentAlignment = Alignment.Center) {
                                        TrashIcon(tint = paper.mutedColor, size = 14.dp)
                                    }
                                }
                                Text(bm.excerpt, color = paper.textColor, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = VresoSans, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.padding(horizontal = 18.dp))
                        }
                    }
                }
            }
        }
    }
}
