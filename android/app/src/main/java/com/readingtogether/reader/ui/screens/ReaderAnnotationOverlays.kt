package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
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
import com.readingtogether.reader.reader.parser.DocumentRenderMode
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
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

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
        val cardWdp = minOf((maxWidth - 16.dp).coerceAtLeast(1.dp), 360.dp)
        val cardWpx = with(density) { cardWdp.toPx() }
        var cardHeight by remember { mutableIntStateOf(0) }
        val cardHpx = if (cardHeight > 0) cardHeight.toFloat() else with(density) { 150.dp.toPx() }
        val marginPx = with(density) { 8.dp.toPx() }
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
                .width(cardWdp).heightIn(max = maxHeight).onSizeChanged { cardHeight = it.height }
                .graphicsLayer {
                    val p = popAnim.value
                    scaleX = 0.92f + 0.08f * p
                    scaleY = 0.92f + 0.08f * p
                    alpha = p.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, if (placeAbove) 1f else 0f)
                }
                .readerGlass(paper, hazeState, shape).readerSurfaceInput()
                .verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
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
            HighlightPalette(selectedColor, selectedStyle, paper, onColorChange, onStyleChange)
        }
    }
}

/** Colours remain visible even at large font sizes. Styles scroll independently on narrow screens. */
@Composable
private fun HighlightPalette(
    color: HighlightColor,
    style: HighlightStyle,
    paper: PaperTheme,
    onColor: (HighlightColor) -> Unit,
    onStyle: (HighlightStyle) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 450.dp && LocalDensity.current.fontScale <= 1.2f
        val swatches: @Composable () -> Unit = {
            Row(Modifier.selectableGroup().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                HighlightColor.entries.forEach { hc ->
                    val selected = hc == color
                    val tint = hc.color(paper.isDark)
                    Box(Modifier.size(44.dp).clip(CircleShape)
                        .selectable(selected, role = Role.RadioButton) { onColor(hc) }
                        .semantics { contentDescription = hc.label }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(25.dp).then(if (selected) Modifier.border(1.6.dp, tint, CircleShape) else Modifier)
                            .padding(4.dp).clip(CircleShape).background(tint))
                    }
                }
            }
        }
        val styles: @Composable () -> Unit = {
            Row(Modifier.selectableGroup().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                HighlightStyle.entries.forEach { st ->
                    val selected = st == style
                    Column(Modifier.clip(RoundedCornerShape(10.dp)).background(if (selected) paper.dividerColor else Color.Transparent)
                        .selectable(selected, role = Role.RadioButton) { onStyle(st) }.heightIn(min = 44.dp)
                        .padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        Text(st.label, color = if (selected) paper.textColor else paper.mutedColor, fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                        val ink = color.color(paper.isDark)
                        Canvas(Modifier.width(22.dp).height(5.dp)) {
                            val y = size.height / 2
                            when (st) {
                                HighlightStyle.MARKER -> drawRoundRect(ink.copy(alpha = .46f),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(y))
                                HighlightStyle.UNDERLINE -> drawLine(ink, Offset(0f, y), Offset(size.width, y),
                                    strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                                HighlightStyle.WAVE -> drawPath(Path().apply {
                                    moveTo(0f, y)
                                    quadraticTo(size.width * .25f, -y / 2, size.width / 2, y)
                                    quadraticTo(size.width * .75f, y * 2.5f, size.width, y)
                                }, ink, style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round))
                            }
                        }
                    }
                }
            }
        }
        if (wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { swatches(); styles() }
        else Column { swatches(); styles() }
    }
}

@Composable
private fun PopActionItem(label: String, tint: Color, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).padding(horizontal = 3.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        icon()
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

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
    onDelete: (() -> Unit)? = null,
    onShare: ((String, HighlightColor, HighlightStyle, Boolean) -> Unit)? = null,
    onSave: (noteText: String, color: HighlightColor, style: HighlightStyle) -> Unit
) {
    var note by rememberSaveable(quoteText, initialNote) { mutableStateOf(initialNote) }
    var color by rememberSaveable(initialColor) { mutableStateOf(initialColor) }
    var style by rememberSaveable(initialStyle) { mutableStateOf(initialStyle) }
    val focus = remember { FocusRequester() }
    var share by remember(quoteText, initialNote) { mutableStateOf(false) }
    var spoiler by remember(quoteText, initialNote) { mutableStateOf(false) }
    val publishing = share && onShare != null && note.isNotBlank()
    var confirmDelete by remember(quoteText) { mutableStateOf(false) }
    val title = if (isEditingExisting && initialNote.isNotBlank()) "编辑想法" else "写想法"
    LaunchedEffect(quoteText) { if (!isEditingExisting || onDelete == null) focus.requestFocus() }

    ReaderModal(title, paper, hazeState, onDismiss) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ReaderIconAction("关闭", onDismiss) { CloseIcon(tint = paper.mutedColor, size = 17.dp) }
            Text(title, Modifier.weight(1f).semantics { heading() }, color = paper.textColor, fontFamily = VresoSans,
                fontSize = 22.sp, fontWeight = FontWeight.Medium)
            if (isEditingExisting && onDelete != null) {
                val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
                ReaderTextAction("删除", paper, {
                    focusManager.clearFocus()
                    confirmDelete = true
                })
            }
            ReaderTextAction(if (publishing) "保存并分享" else "保存", paper, {
                if (publishing) onShare?.invoke(note.trim(), color, style, spoiler)
                else onSave(note.trim(), color, style)
            }, !confirmDelete)
        }
        HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (confirmDelete && onDelete != null) {
                val hasNote = initialNote.isNotBlank()
                Text(if (hasNote) "删除整条标注，还是只删除想法并保留划线？" else "确定删除这条划线吗？",
                    color = paper.textColor, fontSize = 15.sp, lineHeight = 22.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ReaderTextAction("取消", paper, { confirmDelete = false })
                    if (hasNote) ReaderTextAction("仅删除想法", paper, { onSave("", initialColor, initialStyle) })
                    ReaderTextAction(if (hasNote) "删除整条" else "确认删除", paper, onDelete)
                }
            }
            ReaderCitation(quoteText, chapterTitle, paper)
            BasicTextField(value = note, onValueChange = { note = it },
                textStyle = TextStyle(color = paper.textColor, fontSize = 16.sp, lineHeight = 25.sp),
                cursorBrush = SolidColor(paper.titleAccentColor),
                modifier = Modifier.fillMaxWidth().heightIn(min = 108.dp).focusRequester(focus)
                    .semantics { contentDescription = "想法正文" },
                decorationBox = { field ->
                    Box {
                        if (note.isEmpty()) Text("写下你的想法…", color = paper.mutedColor, fontSize = 16.sp)
                        field()
                    }
                })
            if (onShare != null && !confirmDelete) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("分享到共读", color = paper.textColor, fontSize = 15.sp)
                        Text(if (share) "本书书友可见摘录和想法，独立于个人笔记" else "仅保存为个人笔记",
                            color = paper.mutedColor, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                    MacSwitch(checked = share, onCheckedChange = { share = !share },
                        modifier = Modifier.semantics { contentDescription = "分享到共读" })
                }
                if (share) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("含剧透，默认折叠", Modifier.weight(1f), color = paper.textColor, fontSize = 14.sp)
                    MacSwitch(checked = spoiler, onCheckedChange = { spoiler = !spoiler },
                        modifier = Modifier.semantics { contentDescription = "含剧透" })
                }
            }
            Text("${note.length} 字", color = paper.mutedColor, fontSize = 12.sp)
            HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
            HighlightPalette(color, style, paper, { color = it }, { style = it })
        }
    }
}

@Composable
fun ReaderSearchSheet(
    doc: ReaderDocument,
    query: String,
    onQueryChange: (String) -> Unit,
    paper: PaperTheme,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onSelectHit: (SearchHit) -> Unit
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(doc.bookId) { if (query.isBlank()) focus.requestFocus() }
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

    ReaderModal("搜索全书", paper, hazeState, onDismiss) {
        ReaderHeading("搜索全书", paper, onDismiss, "关闭")
        Column(Modifier.fillMaxWidth().fillMaxHeight(.74f)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(paper.dividerColor)
                .padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SearchIcon(tint = paper.mutedColor, size = 17.dp)
                BasicTextField(
                    value = query, onValueChange = onQueryChange, singleLine = true,
                    textStyle = TextStyle(color = paper.textColor, fontSize = 16.sp),
                    cursorBrush = SolidColor(paper.titleAccentColor),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).focusRequester(focus).semantics { contentDescription = "书内关键词" },
                    decorationBox = { field -> Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text("输入书中的字词", color = paper.mutedColor, fontSize = 16.sp)
                        field()
                    } }
                )
                if (query.isNotEmpty()) ReaderIconAction("清除搜索", { onQueryChange("") }) { CloseIcon(tint = paper.mutedColor, size = 15.dp) }
            }
            if (query.isNotBlank()) {
                Text(
                    text = if (isSearching) "正在搜索…" else "${hits.size} 处匹配",
                    color = paper.mutedColor,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            }
            HorizontalDivider(thickness = 0.6.dp, color = paper.popoverBorderColor)

            if (query.isBlank()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("输入字词可查找正文中的位置。", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                }
            } else if (isSearching) {
                Spacer(Modifier.weight(1f))
            } else if (hits.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("未找到与「$query」相关的内容", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(hits, key = { "${it.chapterIndex}:${it.charOffset}" }) { hit ->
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
                                .padding(vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(hit.chapterTitle, color = paper.mutedColor, fontSize = 12.sp)
                            Text(annotated, color = paper.textColor, fontSize = 14.sp, lineHeight = 23.sp, fontFamily = VresoSans, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
fun CoReadDiscussionSheet(
    annotation: CoReadAnnotation,
    isOverlappedByMe: Boolean,
    paper: PaperTheme,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onHighlightSameSentence: () -> Unit,
    onSendReply: (String) -> Unit,
    onDeleteReply: (String) -> Unit,
    onWithdraw: (() -> Unit)? = null
) {
    var confirming by remember(annotation.id) { mutableStateOf(false) }
    var replyText by rememberSaveable(annotation.id) { mutableStateOf("") }
    var revealed by rememberSaveable(annotation.id) { mutableStateOf(false) }
    val authorTint = Color(annotation.authorColorArgb)
    val date = remember(annotation.createdAt) { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(annotation.createdAt)) }
    val title = if (isOverlappedByMe) "心有灵犀" else "共读想法"
    ReaderModal(title, paper, hazeState, onDismiss) {
        ReaderHeading(title, paper, onDismiss, "关闭")
        HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ReaderCitation(annotation.quoteText, annotation.chapterTitle, paper)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DengyeUserAvatar(initial = annotation.authorInitial, fallbackColor = authorTint, localPath = annotation.authorLocalAvatarPath,
                    avatarUrl = annotation.authorAvatarUrl, size = 30.dp)
                Column(Modifier.weight(1f)) {
                    Text(annotation.authorName, color = paper.textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(date, color = paper.mutedColor, fontSize = 12.sp)
                }
                if (!isOverlappedByMe) ReaderTextAction("同划此句", paper, onHighlightSameSentence)
                else Text("已同划", color = paper.mutedColor, fontSize = 13.sp)
            }
            if (annotation.isSpoiler && !revealed) {
                // Do not put the spoiler itself in the semantics tree before explicit reveal.
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(paper.dividerColor)
                    .clickable(role = Role.Button) { revealed = true }.padding(16.dp)) {
                    Text("含剧透 · 点击查看", color = paper.textColor, fontSize = 15.sp)
                }
            } else {
                Text(annotation.thoughtText, color = paper.textColor, fontSize = 16.sp, lineHeight = 25.sp)
            }
            if (onWithdraw != null) {
                if (confirming) {
                    Text("撤回将删除这条分享及全部回复，个人笔记保留。", color = paper.textColor, fontSize = 14.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ReaderTextAction("取消", paper, { confirming = false })
                        ReaderTextAction("确认撤回", paper, { confirming = false; onWithdraw() })
                    }
                } else ReaderTextAction("撤回分享", paper, { confirming = true })
            }
            if (annotation.replies.isNotEmpty()) {
                HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
                ReaderSectionLabel("回复 · ${annotation.replies.size}", paper)
                annotation.replies.forEach { reply ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(reply.authorName, color = paper.mutedColor, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            Text(reply.content, color = paper.textColor, fontSize = 15.sp, lineHeight = 22.sp)
                        }
                        if (reply.isMe) ReaderIconAction("删除我的回复", { onDeleteReply(reply.id) }) { TrashIcon(tint = paper.mutedColor, size = 16.dp) }
                    }
                }
            }
        }
        HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(value = replyText, onValueChange = { replyText = it }, maxLines = 3,
                textStyle = TextStyle(color = paper.textColor, fontSize = 15.sp, lineHeight = 22.sp),
                cursorBrush = SolidColor(paper.titleAccentColor),
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(paper.dividerColor)
                    .padding(horizontal = 12.dp, vertical = 10.dp).semantics { contentDescription = "回复内容" },
                decorationBox = { field -> Box {
                    if (replyText.isEmpty()) Text("回复${annotation.authorName}…", color = paper.mutedColor, fontSize = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                } })
            ReaderTextAction("发送", paper, { val text = replyText.trim(); if (text.isNotEmpty()) { onSendReply(text); replyText = "" } },
                enabled = replyText.isNotBlank())
        }
    }
}

@Composable
fun ReaderLibraryDrawer(
    doc: ReaderDocument,
    allowCoRead: Boolean,
    onSearch: () -> Unit,
    currentChapterIdx: Int,
    annotations: List<BookAnnotation>,
    coReadAnnotations: List<CoReadAnnotation>,
    coReadEnabled: Boolean,
    bookmarks: List<BookBookmark>,
    paper: PaperTheme,
    hazeState: HazeState,
    onToggleCoRead: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onReadAt: (Int, Int) -> Unit = { index, _ -> onSelectChapter(index) },
    currentOffset: Int = 0,
    startWithOriginal: Boolean = false,
    onJumpToAnnotation: (BookAnnotation) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onJumpToCoRead: (CoReadAnnotation) -> Unit,
    onJumpToBookmark: (BookBookmark) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onClose: () -> Unit
) {
    val fixedPages = doc.renderMode != DocumentRenderMode.FLOW
    val tabs = when {
        doc.renderMode == DocumentRenderMode.FIXED_PDF -> listOf("目录", "划线", "书签")
        fixedPages -> listOf("目录", "书签")
        allowCoRead -> listOf("目录", "划线", "共读", "书签")
        else -> listOf("目录", "划线", "书签")
    }
    var tabIndex by rememberSaveable(doc.bookId, allowCoRead) { mutableIntStateOf(0) }
    val selectedIndex = tabIndex.coerceIn(tabs.indices)
    val activeTab = tabs[selectedIndex]
    val shape = RoundedCornerShape(topEnd = 29.dp, bottomEnd = 29.dp)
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
                .fillMaxHeight().widthIn(max = 430.dp).fillMaxWidth(.90f)
                .readerGlass(paper, hazeState, shape).readerSurfaceInput()
                .semantics { paneTitle = "书内导航" }
                .statusBarsPadding().navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 17.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(doc.title, color = paper.textColor, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold,
                        fontFamily = VresoSans, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                    Text(listOf(doc.author, if (fixedPages) "${doc.totalPageCount} 页" else "${doc.chapters.size} 章").filter(String::isNotBlank).joinToString(" · "),
                        color = paper.mutedColor, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (!fixedPages) ReaderRaisedIconAction("搜索本书", paper, onSearch) { SearchIcon(tint = paper.textColor, size = 18.dp) }
                ReaderRaisedIconAction("关闭书内导航", paper, onClose) {
                    CloseIcon(tint = paper.mutedColor, size = 17.dp)
                }
            }

            ReaderLibraryTabs(tabs, selectedIndex, paper) { tabIndex = it }

            when (activeTab) {
                "目录" -> {
                    var original by remember(doc.bookId) { mutableStateOf(startWithOriginal) }
                    if (doc.originalContents.isNotEmpty()) {
                        ReaderTextAction(if (original) "切换到章节目录" else "查看原书目录", paper, { original = !original })
                    }
                    ReaderTocList(
                        doc = doc,
                        nodes = if (original && doc.originalContents.isNotEmpty()) doc.originalContents else doc.resolvedTocNodes(),
                        currentOffset = currentOffset,
                        onReadAt = onReadAt,
                        currentChapterIdx = currentChapterIdx,
                        noteCountByChapter = noteCountByChapter,
                        paper = paper,
                        onSelectChapter = onSelectChapter,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                "划线" -> if (annotations.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text(if (fixedPages) "在阅读工具栏点「划线」，然后在页面上拖动。" else "还没有划线。长按正文可标记或写想法。", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                    }
                } else {
                    val anchoredList = remember(annotations) { annotations.filter { it.isAnchored } }
                    val unmatchedWeRead = remember(annotations) { annotations.filter { !it.isAnchored } }
                    val weReadTint = Color(0xFF2F7D63)
                    LazyColumn(modifier = Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).readerIndexSurface(paper), contentPadding = PaddingValues(vertical = 4.dp)) {
                        item(key = "my_header") {
                            Text(
                                text = if (allowCoRead) "我的划线 · ${annotations.size} 条" else "本机划线 · ${annotations.size} 条",
                                color = paper.mutedColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                            )
                        }
                        items(anchoredList, key = { it.id }) { ann ->
                            val c = ann.color.color(paper.isDark)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJumpToAnnotation(ann) }
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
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
                                    ReaderIconAction("删除划线", { onDeleteAnnotation(ann.id) }) {
                                        TrashIcon(tint = paper.mutedColor, size = 14.dp)
                                    }
                                }
                                Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.width(2.2.dp).fillMaxHeight().clip(CircleShape).background(c))
                                    Text(ann.quoteText, color = paper.textColor, fontSize = 15.sp, lineHeight = 23.sp, fontFamily = VresoSans, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                                if (ann.noteText.isNotBlank()) {
                                    Text(ann.noteText, color = c, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.padding(horizontal = 11.dp))
                        }

                        if (unmatchedWeRead.isNotEmpty()) {
                            item(key = "unmatched_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (paper.isDark) Color(0xFF6CB596) else weReadTint))
                                    Text(
                                        text = "微信读书边注与点评 · ${unmatchedWeRead.size} 条",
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
                                        .then(if (ann.quoteText.isNotBlank()) Modifier.clickable { onJumpToAnnotation(ann) } else Modifier)
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(ann.chapterTitle, color = paper.mutedColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        ReaderIconAction(if (ann.quoteText.isBlank()) "删除想法" else "删除划线", { onDeleteAnnotation(ann.id) }) {
                                            TrashIcon(tint = paper.mutedColor, size = 14.dp)
                                        }
                                    }
                                    if (ann.quoteText.isNotBlank()) {
                                        Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(Modifier.width(2.dp).fillMaxHeight().clip(CircleShape).background(c.copy(alpha = 0.6f)))
                                            Text(ann.quoteText, color = paper.textColor.copy(alpha = 0.88f), fontSize = 13.sp, lineHeight = 18.sp, fontFamily = VresoSans, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        }
                                        Text("当前版本未定位", color = paper.mutedColor, fontSize = 11.sp)
                                    } else {
                                        Text("想法 / 点评 · 无对应原文", color = paper.mutedColor, fontSize = 11.sp)
                                    }
                                    if (ann.noteText.isNotBlank()) {
                                        Text(ann.noteText, color = if (ann.quoteText.isBlank()) paper.textColor else c,
                                            fontSize = if (ann.quoteText.isBlank()) 14.sp else 12.sp,
                                            lineHeight = if (ann.quoteText.isBlank()) 21.sp else 17.sp,
                                            maxLines = if (ann.quoteText.isBlank()) Int.MAX_VALUE else 3,
                                            overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.padding(horizontal = 11.dp))
                            }
                        }
                    }
                }

                "共读" -> Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("显示正文共读层", color = paper.textColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("关闭后仅显示自己的标记", color = paper.mutedColor, fontSize = 11.sp)
                        }
                        MacSwitch(checked = coReadEnabled, onCheckedChange = onToggleCoRead, modifier = Modifier.semantics { contentDescription = "显示正文共读层" })
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor)

                    if (coReadAnnotations.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                            Text("暂无共读想法。选中文字，写想法时打开「分享到共读」。", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                        }
                    } else {
                        val gold = if (paper.isDark) Color(0xFFE5A44D) else Color(0xFFC48618)
                        LazyColumn(modifier = Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).readerIndexSurface(paper), contentPadding = PaddingValues(vertical = 4.dp)) {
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
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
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
                                HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.padding(horizontal = 11.dp))
                            }
                        }
                    }
                }

                "书签" -> if (bookmarks.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text("还没有书签。轻触阅读工具栏的书签可收藏当前页。", color = paper.mutedColor, fontSize = 13.sp, fontFamily = VresoSans)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).readerIndexSurface(paper), contentPadding = PaddingValues(vertical = 4.dp)) {
                        items(bookmarks, key = { it.id }) { bm ->
                            val timeStr = remember(bm.createdAt) {
                                SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(bm.createdAt))
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJumpToBookmark(bm) }
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${bm.chapterTitle} · $timeStr", color = paper.mutedColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    ReaderIconAction("删除书签", { onDeleteBookmark(bm.id) }) {
                                        TrashIcon(tint = paper.mutedColor, size = 14.dp)
                                    }
                                }
                                Text(bm.excerpt, color = paper.textColor, fontSize = 15.sp, lineHeight = 23.sp, fontFamily = VresoSans, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = paper.dividerColor, modifier = Modifier.padding(horizontal = 11.dp))
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}
