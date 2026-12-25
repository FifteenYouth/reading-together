package com.readingtogether.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.CoReadRound
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.GridTuneIcon
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.PlusIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import dev.chrisbanes.haze.HazeState
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShelfScreen(
    state: ReaderUiState,
    onSetFilter: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onQuickRead: (BookItem) -> Unit,
    onImportLocalBook: () -> Unit,
    onOpenCustomize: () -> Unit,
    onToggleHideBook: (String) -> Unit
) {
    val colors = LocalDengyeColors.current
    val roundsByBook = state.allCoReadRounds.groupBy { it.bookId }

    val focus = state.books.firstOrNull { it.id == "siddhartha" && it.id !in state.hiddenBookIds }
        ?: state.books.firstOrNull { it.inShelf && it.id !in state.hiddenBookIds }
        ?: state.books.firstOrNull()

    val baseShelf = state.books.filter { b ->
        if (state.shelfFilter == "hidden") {
            b.id in state.hiddenBookIds
        } else {
            b.inShelf && b.id !in state.hiddenBookIds && when (state.shelfFilter) {
                "reading" -> b.progress > 0f && b.progress < 100f
                "unread" -> b.progress <= 0f
                "done" -> b.progress >= 100f
                "coread" -> b.coread || (roundsByBook[b.id]?.any { it.isActive } == true)
                "local" -> b.localFilePath != null
                else -> true
            }
        }
    }
    val shelfBooks = when (state.shelfSortBy) {
        "progress" -> baseShelf.sortedByDescending { it.progress }
        "title" -> baseShelf.sortedBy { it.title }
        else -> baseShelf
    }

    val cols = state.shelfColumns.coerceIn(2, 5)
    val visibleRows = state.shelfVisibleRows.coerceIn(2, 4)
    val rows = shelfBooks.chunked(cols)
    val gridGap = when (cols) {
        2 -> 18.dp
        3 -> 14.dp
        4 -> 10.dp
        else -> 8.dp
    }
    val rowGap = when (visibleRows) {
        2 -> 24.dp
        3 -> 18.dp
        else -> 12.dp
    }
    val coverAspect = when (visibleRows) {
        2 -> 1f / 1.54f
        3 -> 1f / 1.44f
        else -> 1f / 1.32f
    }
    val coverTitleSize = when (cols) {
        2 -> 14.sp
        3 -> 11.4.sp
        4 -> 9.6.sp
        else -> 8.5.sp
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 114.dp, bottom = 122.dp, start = 20.dp, end = 20.dp),
        verticalArrangement = Arrangement.spacedBy(rowGap)
    ) {
        // 焦点在读卡（可在书架排版设置中隐藏）
        if (!state.shelfHideHero && focus != null) {
            item(key = "hero") {
                val activeRound = roundsByBook[focus.id]?.firstOrNull { it.isActive }
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .size(160.dp)
                                .align(Alignment.TopEnd)
                                .background(
                                    Brush.radialGradient(
                                        listOf(colors.accentGlow.copy(alpha = 0.52f), Color.Transparent)
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiteraryBookCover(
                                book = focus,
                                titleSize = 14.sp,
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(122.dp)
                                    .tapScale { onOpenDetail(focus.id) }
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (activeRound != null) colors.friend else colors.accent)
                                    )
                                    Text(
                                        text = activeRound?.let { "共读中 · ${it.participants.size} 人" }
                                            ?: if (focus.coread) "与${focus.friendName}共读 · 第 ${focus.coreadDay} 日" else "上次阅读",
                                        color = colors.text3,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = focus.title,
                                    color = colors.text,
                                    fontSize = 19.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Serif
                                )
                                Text(
                                    text = "读至第 ${focus.currentChapter + 1} 章 · ${focus.lastRead}",
                                    color = colors.text2,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(3.5.dp)
                                            .clip(CircleShape)
                                            .background(colors.track)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth((focus.progress / 100f).coerceIn(0f, 1f))
                                                .clip(CircleShape)
                                                .background(colors.accent)
                                        )
                                    }
                                    Text(
                                        text = String.format(Locale.US, "%.1f%%", focus.progress),
                                        color = colors.text2,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Row(
                                    modifier = Modifier.padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.text)
                                            .tapScale { onQuickRead(focus) }
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text("继续阅读", color = colors.bgSolid, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.chipBg)
                                            .border(0.8.dp, colors.glassBorder, CircleShape)
                                            .tapScale { onOpenDetail(focus.id) }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text("详情", color = colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 筛选胶囊 + 排版设置按钮 + 导入按钮
        item(key = "filters") {
            val filterOptions = buildList {
                add("all" to "全部")
                add("reading" to "在读")
                add("unread" to "未读")
                add("done" to "已读完")
                add("coread" to "共读中")
                add("local" to "本地")
                if (state.hiddenBookIds.isNotEmpty()) {
                    add("hidden" to "已隐藏 ${state.hiddenBookIds.size}")
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    filterOptions.forEach { (key, label) ->
                        val active = state.shelfFilter == key
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.glassActive else colors.chipBg)
                                .border(0.8.dp, if (active) colors.glassBorder else Color.Transparent, CircleShape)
                                .tapScale { onSetFilter(key) }
                                .padding(horizontal = 13.dp, vertical = 6.5.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (active) colors.text else colors.text2,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.shelfFilter == "hidden") "长按书籍可隐藏 · 点击恢复"
                        else "共 ${shelfBooks.size} 本 · ${cols}列×${visibleRows}行 · 长按隐藏",
                        color = colors.text3,
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.glass)
                                .border(0.8.dp, colors.glassBorder, CircleShape)
                                .tapScale(onOpenCustomize)
                                .padding(horizontal = 10.dp, vertical = 5.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GridTuneIcon(tint = colors.text2, size = 13.dp)
                            Text("排版", color = colors.text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.glass)
                                .border(0.8.dp, colors.glassBorder, CircleShape)
                                .tapScale(onImportLocalBook)
                                .padding(horizontal = 10.dp, vertical = 5.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PlusIcon(tint = colors.accent, size = 12.dp)
                            Text("导入", color = colors.text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        // 封面网格 ↔ 竖排书脊切换
        if (shelfBooks.isEmpty()) {
            item(key = "shelf-empty") {
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                        Text("当前筛选下暂无书籍", color = colors.text3, fontSize = 13.sp, fontFamily = FontFamily.Serif)
                    }
                }
            }
        } else if (state.shelfViewMode == "grid") {
            items(items = rows, key = { row -> row.joinToString("-") { it.id } }) { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gridGap)
                ) {
                    rowItems.forEach { book ->
                        val activeRound = roundsByBook[book.id]?.firstOrNull { it.isActive }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .combinedClickable(
                                    onClick = { onOpenDetail(book.id) },
                                    onLongClick = { onToggleHideBook(book.id) }
                                ),
                            verticalArrangement = Arrangement.spacedBy(if (visibleRows >= 4) 4.dp else 6.dp)
                        ) {
                            Box {
                                LiteraryBookCover(
                                    book = book,
                                    titleSize = coverTitleSize,
                                    showCoreadBadge = activeRound == null && book.coread && cols <= 3,
                                    showKicker = cols <= 3,
                                    showAuthor = cols <= 3,
                                    paddingHorizontal = if (cols >= 4) 5.dp else 8.dp,
                                    paddingVertical = if (cols >= 4) 6.dp else 9.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(coverAspect)
                                )
                                // 问题 8：书上直接显示「共读中 · N人 / 可加入」状态角标
                                if (activeRound != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(5.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xB818221F))
                                            .padding(horizontal = if (cols >= 4) 4.dp else 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (cols >= 4) "共${activeRound.participants.size}"
                                            else if (activeRound.hasMeJoined) "共读·${activeRound.participants.size}人"
                                            else "可加入",
                                            color = Color(0xFFB5E6CF),
                                            fontSize = if (cols >= 4) 8.sp else 9.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (!state.shelfHideCoverMeta) {
                                Text(
                                    text = book.title,
                                    color = colors.text,
                                    fontSize = if (cols >= 4) 10.5.sp else 12.2.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = FontFamily.Serif,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (cols <= 4) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = when {
                                                book.progress >= 100f -> "已读完"
                                                book.progress <= 0f -> "未读"
                                                else -> String.format(Locale.US, "%.0f%%", book.progress)
                                            },
                                            color = colors.text3,
                                            fontSize = if (cols == 4) 9.5.sp else 10.8.sp
                                        )
                                        if (cols <= 3) {
                                            Text(book.category, color = colors.text3, fontSize = 10.8.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    repeat(cols - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            item(key = "spine-shelf") {
                val heights = listOf(198.dp, 180.dp, 212.dp, 186.dp, 204.dp, 176.dp)
                AnimatedContent(
                    targetState = shelfBooks.size,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
                    label = "spineCount"
                ) { _ ->
                    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 16.dp, top = 26.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            shelfBooks.forEachIndexed { i, book ->
                                val h = heights[i % heights.size]
                                Column(
                                    modifier = Modifier
                                        .width(46.dp)
                                        .height(h)
                                        .shadow(5.dp, RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .background(book.spineBg)
                                        .background(
                                            Brush.horizontalGradient(
                                                0f to Color.White.copy(alpha = 0.14f),
                                                0.18f to Color.Transparent,
                                                0.82f to Color.Transparent,
                                                1f to Color.Black.copy(alpha = 0.22f)
                                            )
                                        )
                                        .combinedClickable(
                                            onClick = { onOpenDetail(book.id) },
                                            onLongClick = { onToggleHideBook(book.id) }
                                        )
                                        .padding(vertical = 12.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        book.title.take(7).forEach { ch ->
                                            Text(ch.toString(), color = Color(0xFFF4EDE0), fontSize = 12.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Serif)
                                        }
                                    }
                                    Text(if (book.progress > 0f) "${book.progress.toInt()}%" else "新", color = Color(0xCCF4EDE0), fontSize = 10.5.sp)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().height(10.dp)
                                .background(Brush.verticalGradient(listOf(if (colors.isDark) Color(0x1FFFFFFF) else Color(0x221F1C18), Color.Transparent)))
                        )
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("轻触翻阅 · 长按隐藏", color = colors.text3, fontSize = 12.sp)
                            Text("共 ${shelfBooks.size} 册", color = colors.text3, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 底部轻量共读动态微卡（可在书架排版设置中隐藏）
        if (!state.shelfHideCoreadBanner && focus != null) {
            item(key = "coread-banner") {
                val activeCount = state.allCoReadRounds.count { it.isActive }
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    onClick = { onQuickRead(focus) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.width(46.dp).height(28.dp)) {
                                Box(modifier = Modifier.size(27.dp).clip(CircleShape).background(colors.accent).border(1.8.dp, colors.bgSolid, CircleShape), contentAlignment = Alignment.Center) {
                                    Text(state.currentUserInitial, color = Color(0xFFFFFDF8), fontSize = 11.5.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)
                                }
                                Box(modifier = Modifier.padding(start = 18.dp).size(27.dp).clip(CircleShape).background(colors.friend).border(1.8.dp, colors.bgSolid, CircleShape), contentAlignment = Alignment.Center) {
                                    Text("林", color = Color(0xFFFFFDF8), fontSize = 11.5.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("当前有 $activeCount 轮共读正在进行", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("点进书籍详情可发起或加入新一轮共读", color = colors.text3, fontSize = 11.5.sp)
                            }
                        }
                        ChevronRightIcon(tint = colors.text3, size = 16.dp)
                    }
                }
            }
        }
    }
}

/**
 * 问题 9：书架深度自定义排版面板（行列数、排序、隐藏模块、恢复已隐藏书籍）
 */
@Composable
fun ShelfCustomizeSheet(
    visible: Boolean,
    columns: Int,
    visibleRows: Int,
    sortBy: String,
    hideHero: Boolean,
    hideCoreadBanner: Boolean,
    hideCoverMeta: Boolean,
    hiddenBooks: List<BookItem>,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onChangeLayout: (columns: Int, visibleRows: Int, sortBy: String, hideHero: Boolean, hideCoreadBanner: Boolean, hideCoverMeta: Boolean) -> Unit,
    onRestoreBook: (String) -> Unit
) {
    val colors = LocalDengyeColors.current
    val sortKeys = listOf("recent", "progress", "title")
    val sortLabels = listOf("最近", "进度", "书名")

    GlassOverlaySheet(
        visible = visible,
        title = "书架排版与筛选",
        hazeState = hazeState,
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("每行放置书本数（列数）", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            MacSegmentedControl(
                options = listOf("2本", "3本", "4本", "5本"),
                selectedIndex = (columns - 2).coerceIn(0, 3),
                onSelect = { onChangeLayout(it + 2, visibleRows, sortBy, hideHero, hideCoreadBanner, hideCoverMeta) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("纵向密度（每屏行数）", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            MacSegmentedControl(
                options = listOf("2行宽松", "3行均衡", "4行紧凑"),
                selectedIndex = (visibleRows - 2).coerceIn(0, 2),
                onSelect = { onChangeLayout(columns, it + 2, sortBy, hideHero, hideCoreadBanner, hideCoverMeta) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("默认排序", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            MacSegmentedControl(
                options = sortLabels,
                selectedIndex = sortKeys.indexOf(sortBy).coerceAtLeast(0),
                onSelect = { onChangeLayout(columns, visibleRows, sortKeys[it], hideHero, hideCoreadBanner, hideCoverMeta) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        HorizontalDivider(thickness = 0.6.dp, color = colors.divider)

        ShelfToggleRow("隐藏顶部焦点在读卡", hideHero) {
            onChangeLayout(columns, visibleRows, sortBy, !hideHero, hideCoreadBanner, hideCoverMeta)
        }
        ShelfToggleRow("隐藏底部共读动态", hideCoreadBanner) {
            onChangeLayout(columns, visibleRows, sortBy, hideHero, !hideCoreadBanner, hideCoverMeta)
        }
        ShelfToggleRow("极简纯封面（隐藏书名与进度）", hideCoverMeta) {
            onChangeLayout(columns, visibleRows, sortBy, hideHero, hideCoreadBanner, !hideCoverMeta)
        }

        if (hiddenBooks.isNotEmpty()) {
            HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
            Text("已隐藏书籍（${hiddenBooks.size}）", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            hiddenBooks.forEach { b ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.chipBg)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(b.title, color = colors.text, fontSize = 13.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accentSoft)
                            .tapScale { onRestoreBook(b.id) }
                            .padding(horizontal = 11.dp, vertical = 4.5.dp)
                    ) {
                        Text("恢复显示", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun ShelfToggleRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    val colors = LocalDengyeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = colors.text, fontSize = 13.sp)
        MacSwitch(checked = checked, onCheckedChange = onToggle)
    }
}
