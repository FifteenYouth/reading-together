package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.CheckIcon
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.EyeOffIcon
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.GridTuneIcon
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.PlusIcon
import com.readingtogether.reader.ui.components.TrashIcon
import com.readingtogether.reader.ui.components.rememberGlassRimBrush
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.dengyeGlassHazeStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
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
    onEnterManage: (initialBookId: String?) -> Unit,
    onExitManage: () -> Unit,
    onToggleSelectBook: (String) -> Unit,
    onToggleSelectAll: (List<String>) -> Unit,
    onOpenAuth: () -> Unit = {}
) {
    val colors = LocalDengyeColors.current
    val roundsByBook = state.allCoReadRounds.groupBy { it.bookId }
    val isHiddenView = state.shelfFilter == "hidden"
    val hiddenCount = state.books.count { it.id in state.hiddenBookIds }

    val focus = state.books.firstOrNull { it.inShelf && it.id !in state.hiddenBookIds }

    val baseShelf = state.books.filter { b ->
        if (isHiddenView) {
            b.id in state.hiddenBookIds
        } else {
            b.inShelf && b.id !in state.hiddenBookIds && when {
                state.shelfFilter.startsWith("group:") -> {
                    val targetGroup = state.shelfFilter.removePrefix("group:")
                    state.bookShelfGroupMap[b.id] == targetGroup
                }
                state.shelfFilter == "reading" -> b.progress > 0f && b.progress < 100f
                state.shelfFilter == "unread" -> b.progress <= 0f
                state.shelfFilter == "done" -> b.progress >= 100f
                state.shelfFilter == "coread" -> b.coread || (roundsByBook[b.id]?.any { it.isActive } == true)
                state.shelfFilter == "local" -> b.localFilePath != null
                else -> true
            }
        }
    }
    val shelfBooks = when (state.shelfSortBy) {
        "progress" -> baseShelf.sortedByDescending { it.progress }
        "title" -> baseShelf.sortedBy { it.title }
        else -> baseShelf
    }
    val visibleBookIds = shelfBooks.map { it.id }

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
        contentPadding = PaddingValues(top = 114.dp, bottom = 132.dp, start = 20.dp, end = 20.dp),
        verticalArrangement = Arrangement.spacedBy(rowGap)
    ) {
        // 多选管理顶栏（长按任意书籍或点「管理」进入）
        if (state.isManagingShelf) {
            item(key = "manage-banner") {
                val allSelected = visibleBookIds.isNotEmpty() && visibleBookIds.all { it in state.selectedShelfBookIds }
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "MANAGE / MULTI-SELECT",
                                color = colors.accent,
                                fontSize = 11.sp,
                                fontFamily = VresoSans,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                text = "已选 ${state.selectedShelfBookIds.size} 本（共 ${shelfBooks.size} 本）",
                                color = colors.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.chipBg)
                                    .border(0.75.dp, colors.glassBorder, CircleShape)
                                    .tapScale { onToggleSelectAll(visibleBookIds) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(if (allSelected) "取消全选" else "全选", color = colors.text, fontSize = 12.sp)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.text)
                                    .tapScale(onExitManage)
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("完成", color = colors.bgSolid, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        } else if (isHiddenView) {
            // 隐藏书架清晰标识条
            item(key = "hidden-banner") {
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            EyeOffIcon(tint = colors.accent, size = 16.dp)
                            Column {
                                Text("HIDDEN SHELF", color = colors.accent, fontSize = 11.sp, fontFamily = VresoSans, letterSpacing = 1.2.sp)
                                Text("已隐藏 $hiddenCount 本书 · 长按勾选可恢复显示", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.text)
                                .tapScale { onSetFilter("all") }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text("返回书架", color = colors.bgSolid, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        } else if (!state.shelfHideHero && focus != null) {
            // 焦点在读卡
            item(key = "hero") {
                val activeRound = roundsByBook[focus.id]?.firstOrNull { it.isActive }
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiteraryBookCover(
                                book = focus,
                                titleSize = 14.sp,
                                modifier = Modifier
                                    .width(82.dp)
                                    .height(118.dp)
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
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (activeRound != null) colors.friend else colors.accent)
                                    )
                                    Text(
                                        text = activeRound?.let { "共读中 · ${it.participants.size} 人" }
                                            ?: "CONTINUE READING",
                                        color = colors.text3,
                                        fontSize = 11.sp,
                                        fontFamily = VresoSans,
                                        letterSpacing = 1.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = focus.title,
                                    color = colors.text,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = VresoSans
                                )
                                Text(
                                    text = "第 ${focus.currentChapter + 1} 章 · ${focus.lastRead}",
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
                                            .height(4.dp)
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
                                        fontSize = 11.sp,
                                        fontFamily = VresoSans,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Row(
                                    modifier = Modifier.padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.text)
                                            .tapScale { onQuickRead(focus) }
                                            .padding(horizontal = 15.dp, vertical = 7.5.dp)
                                    ) {
                                        Text("继续阅读", color = colors.bgSolid, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.chipBg)
                                            .border(0.75.dp, colors.glassBorder, CircleShape)
                                            .tapScale { onOpenDetail(focus.id) }
                                            .padding(horizontal = 13.dp, vertical = 7.5.dp)
                                    ) {
                                        Text("详情", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 筛选条（含用户自定义分组）+ 常驻「管理 / 隐藏 / 排版 / 导入」工具栏
        item(key = "filters") {
            val baseFilters = listOf(
                "all" to "全部",
                "reading" to "在读",
                "unread" to "未读",
                "coread" to "共读中",
                "local" to "本地"
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    baseFilters.forEach { (key, label) ->
                        val active = state.shelfFilter == key
                        ShelfFilterChip(label, active) { onSetFilter(key) }
                    }
                    state.shelfGroups.forEach { grp ->
                        val count = state.books.count { it.inShelf && it.id !in state.hiddenBookIds && state.bookShelfGroupMap[it.id] == grp }
                        val key = "group:$grp"
                        ShelfFilterChip("$grp · $count", state.shelfFilter == key) { onSetFilter(key) }
                    }
                }

                // 常驻一眼可见的工具栏：管理 / 隐藏书架入口 / 排版 / 导入
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ShelfToolButton(
                            label = if (state.isManagingShelf) "管理中" else "管理",
                            active = state.isManagingShelf,
                            onClick = { if (state.isManagingShelf) onExitManage() else onEnterManage(null) }
                        )
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isHiddenView) colors.accentSoft else colors.glass)
                                .border(0.75.dp, if (isHiddenView) colors.accent else colors.glassBorder, CircleShape)
                                .tapScale { onSetFilter(if (isHiddenView) "all" else "hidden") }
                                .height(31.dp)
                                .padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            EyeOffIcon(tint = if (isHiddenView) colors.accent else colors.text2, size = 13.dp)
                            Text(
                                text = if (hiddenCount > 0) "隐藏 $hiddenCount" else "隐藏",
                                color = if (isHiddenView) colors.accent else colors.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.glass)
                                .border(0.75.dp, colors.glassBorder, CircleShape)
                                .tapScale(onOpenCustomize)
                                .height(31.dp)
                                .padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GridTuneIcon(tint = colors.text2, size = 13.dp)
                            Text("排版", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.glass)
                                .border(0.75.dp, colors.glassBorder, CircleShape)
                                .tapScale(onImportLocalBook)
                                .height(31.dp)
                                .padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PlusIcon(tint = colors.accent, size = 13.dp)
                            Text("导入", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        // 封面网格 ↔ 竖排书脊切换
        if (shelfBooks.isEmpty()) {
            item(key = "shelf-empty") {
                val isBrandEmpty = state.shelfFilter == "all" && state.books.none { it.inShelf }
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = when {
                                isHiddenView -> "00 / HIDDEN SHELF"
                                isBrandEmpty -> "00 / EMPTY SHELF"
                                else -> "NO MATCHES"
                            },
                            color = colors.text3,
                            fontSize = 11.sp,
                            fontFamily = VresoSans,
                            letterSpacing = 1.6.sp
                        )
                        Text(
                            text = when {
                                isHiddenView -> "隐藏书架是空的"
                                isBrandEmpty -> "书架还是空的"
                                else -> "当前筛选下暂无书籍"
                            },
                            color = colors.text,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = VresoSans
                        )
                        if (isHiddenView) {
                            Text(
                                text = "长按书架上的书籍进入多选管理，点击「隐藏」即可移入这里。",
                                color = colors.text2,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        } else if (isBrandEmpty) {
                            Text(
                                text = "可先导入手机里的 EPUB / TXT，或登录云端书房同步共享书库。",
                                color = colors.text2,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                            Row(
                                modifier = Modifier.padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.text)
                                        .tapScale(onImportLocalBook)
                                        .padding(horizontal = 18.dp, vertical = 10.dp)
                                ) {
                                    Text("导入本地书", color = colors.bgSolid, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                                if (!state.isCloudSignedIn) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.accent)
                                            .tapScale(onOpenAuth)
                                            .padding(horizontal = 18.dp, vertical = 10.dp)
                                    ) {
                                        Text("登录云端书房", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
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
                        val isSelected = book.id in state.selectedShelfBookIds
                        val groupLabel = state.bookShelfGroupMap[book.id]

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .combinedClickable(
                                    onClick = {
                                        if (state.isManagingShelf) onToggleSelectBook(book.id)
                                        else onOpenDetail(book.id)
                                    },
                                    onLongClick = {
                                        if (state.isManagingShelf) onToggleSelectBook(book.id)
                                        else onEnterManage(book.id)
                                    }
                                ),
                            verticalArrangement = Arrangement.spacedBy(if (visibleRows >= 4) 4.dp else 6.dp)
                        ) {
                            Box(
                                modifier = if (isSelected) {
                                    Modifier
                                        .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp))
                                        .border(2.dp, colors.accent, RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp))
                                } else Modifier
                            ) {
                                LiteraryBookCover(
                                    book = book,
                                    titleSize = coverTitleSize,
                                    showCoreadBadge = false,
                                    showKicker = cols <= 3,
                                    showAuthor = cols <= 3,
                                    paddingHorizontal = if (cols >= 4) 5.dp else 8.dp,
                                    paddingVertical = if (cols >= 4) 6.dp else 9.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(coverAspect)
                                )
                                if (activeRound != null && !state.isManagingShelf) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xB80A0B0D))
                                            .padding(horizontal = if (cols >= 4) 5.dp else 7.dp, vertical = 2.5.dp)
                                    ) {
                                        Text(
                                            text = if (cols >= 4) "共${activeRound.participants.size}"
                                            else if (activeRound.hasMeJoined) "共读·${activeRound.participants.size}人"
                                            else "可加入",
                                            color = Color(0xFFB6C8FF),
                                            fontSize = if (cols >= 4) 8.sp else 9.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                                // 多选模式复选框（圆润气泡）
                                if (state.isManagingShelf) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) colors.accent else Color(0x9A0A0B0D))
                                            .border(
                                                1.2.dp,
                                                if (isSelected) colors.accent else Color(0xE6FFFFFF),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            CheckIcon(tint = Color.White, size = 13.dp)
                                        }
                                    }
                                }
                            }
                            if (!state.shelfHideCoverMeta) {
                                Text(
                                    text = book.title,
                                    color = colors.text,
                                    fontSize = if (cols >= 4) 10.5.sp else 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = VresoSans,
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
                                            fontSize = if (cols == 4) 9.5.sp else 10.5.sp,
                                            fontFamily = VresoSans
                                        )
                                        if (cols <= 3) {
                                            Text(
                                                text = groupLabel ?: book.category,
                                                color = if (groupLabel != null) colors.accent else colors.text3,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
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
                                val isSelected = book.id in state.selectedShelfBookIds
                                Box {
                                    Column(
                                        modifier = Modifier
                                            .width(46.dp)
                                            .height(h)
                                            .shadow(5.dp, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(book.spineBg)
                                            .then(
                                                if (isSelected) Modifier.border(2.dp, colors.accent, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                else Modifier
                                            )
                                            .combinedClickable(
                                                onClick = {
                                                    if (state.isManagingShelf) onToggleSelectBook(book.id)
                                                    else onOpenDetail(book.id)
                                                },
                                                onLongClick = {
                                                    if (state.isManagingShelf) onToggleSelectBook(book.id)
                                                    else onEnterManage(book.id)
                                                }
                                            )
                                            .padding(vertical = 12.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            book.title.take(7).forEach { ch ->
                                                Text(ch.toString(), color = Color(0xFFF4F3EE), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, fontFamily = VresoSans)
                                            }
                                        }
                                        Text(if (book.progress > 0f) "${book.progress.toInt()}%" else "新", color = Color(0xCCF4F3EE), fontSize = 11.sp, fontFamily = VresoSans)
                                    }
                                    if (state.isManagingShelf) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) colors.accent else Color(0xAA0A0B0D)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) CheckIcon(tint = Color.White, size = 10.dp)
                                        }
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                                .background(Brush.verticalGradient(listOf(if (colors.isDark) Color(0x1FFFFFFF) else Color(0x1F111214), Color.Transparent)))
                        )
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("轻触翻阅 · 长按进入多选管理", color = colors.text3, fontSize = 12.sp)
                            Text("共 ${shelfBooks.size} 册", color = colors.text3, fontSize = 12.sp, fontFamily = VresoSans)
                        }
                    }
                }
            }
        }

        // 底部共读动态微卡（仅在存在进行中轮次且非多选管理时显示）
        val firstActiveRound = state.allCoReadRounds.firstOrNull { it.isActive }
        val activeRoundBook = firstActiveRound?.let { r -> state.books.firstOrNull { it.id == r.bookId } } ?: focus
        if (!state.isManagingShelf && !isHiddenView && !state.shelfHideCoreadBanner && firstActiveRound != null && activeRoundBook != null) {
            item(key = "coread-banner") {
                val activeCount = state.allCoReadRounds.count { it.isActive }
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    onClick = { onOpenDetail(activeRoundBook.id) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            DengyeUserAvatar(
                                initial = firstActiveRound.initiatorInitial.ifBlank { "D" },
                                fallbackColor = colors.friend,
                                localPath = firstActiveRound.initiatorLocalAvatarPath,
                                avatarUrl = firstActiveRound.initiatorAvatarUrl,
                                size = 34.dp
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("当前有 $activeCount 轮共读正在进行", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("点进《${activeRoundBook.title}》可查看或加入", color = colors.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        ChevronRightIcon(tint = colors.text3, size = 16.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfFilterChip(label: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalDengyeColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) colors.text else colors.chipBg)
            .border(0.75.dp, if (active) Color.Transparent else colors.glassBorder, CircleShape)
            .tapScale(onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (active) colors.bgSolid else colors.text2,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun ShelfToolButton(label: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalDengyeColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) colors.text else colors.glass)
            .border(0.75.dp, if (active) Color.Transparent else colors.glassBorder, CircleShape)
            .tapScale(onClick)
            .height(31.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) colors.bgSolid else colors.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * 悬浮底部多选管理操作栏（移至分组 / 隐藏或恢复显示 / 移出书架 / 两步确认删除）
 */
@Composable
fun ShelfManageBottomBar(
    selectedCount: Int,
    isHiddenView: Boolean,
    hazeState: HazeState,
    onMoveToGroup: () -> Unit,
    onToggleHide: () -> Unit,
    onRemoveFromShelf: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDengyeColors.current
    val rimBrush = rememberGlassRimBrush()
    var confirmDelete by remember(selectedCount) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (confirmDelete && selectedCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE81C1210))
                    .border(0.8.dp, Color(0x88D63E26), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "确认删除选中的 $selectedCount 本书？",
                    color = Color(0xFFFFD8D0),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "取消",
                        color = Color(0xB8FFFFFF),
                        fontSize = 12.sp,
                        modifier = Modifier.tapScale { confirmDelete = false }.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFD63E26))
                            .tapScale {
                                confirmDelete = false
                                onDeleteSelected()
                            }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text("确认删除", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        val barShape = RoundedCornerShape(16.dp)
        val enabled = selectedCount > 0
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(14.dp, barShape, ambientColor = Color.Black.copy(alpha = 0.25f))
                .clip(barShape)
                .hazeEffect(state = hazeState, style = dengyeGlassHazeStyle(colors, strong = true))
                .border(0.8.dp, rimBrush, barShape)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ManageBarAction("分组", colors.text, enabled, onMoveToGroup, Modifier.weight(1f))
            ManageBarAction(
                if (isHiddenView) "恢复显示" else "隐藏",
                if (isHiddenView) colors.friendText else colors.text,
                enabled,
                onToggleHide,
                Modifier.weight(1f)
            )
            ManageBarAction("移出书架", colors.text2, enabled, onRemoveFromShelf, Modifier.weight(1f))
            ManageBarAction("删除", Color(0xFFD63E26), enabled, { confirmDelete = true }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ManageBarAction(
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .then(if (enabled) Modifier.tapScale(onClick) else Modifier)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) tint else tint.copy(alpha = 0.35f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * 新建书架分组 & 批量移动已选书籍弹窗
 */
@Composable
fun MoveToShelfGroupSheet(
    visible: Boolean,
    selectedCount: Int,
    groups: List<String>,
    groupCounts: Map<String, Int>,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onCreateAndMove: (String) -> Unit,
    onMoveToGroup: (String?) -> Unit,
    onDeleteGroup: (String) -> Unit
) {
    val colors = LocalDengyeColors.current
    var newGroupName by remember(visible) { mutableStateOf("") }

    GlassOverlaySheet(
        visible = visible,
        title = "移动 $selectedCount 本书至分组",
        hazeState = hazeState,
        onDismiss = onDismiss
    ) {
        // 直接新建分组并移入
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.chipBg)
                    .border(0.75.dp, colors.glassBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (newGroupName.isEmpty()) {
                    Text("新建分组名称（如：现代小说）", color = colors.text3, fontSize = 13.sp)
                }
                BasicTextField(
                    value = newGroupName,
                    onValueChange = { newGroupName = it },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.text, fontSize = 13.sp),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.accent)
                    .tapScale { onCreateAndMove(newGroupName) }
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("创建并移入", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        HorizontalDivider(thickness = 0.6.dp, color = colors.divider)

        // 移回未分组
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.chipBg)
                .tapScale { onMoveToGroup(null) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("未分组（默认书架）", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text("移入", color = colors.text3, fontSize = 12.sp)
        }

        if (groups.isNotEmpty()) {
            groups.forEach { grp ->
                val count = groupCounts[grp] ?: 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.chipBg)
                        .border(0.6.dp, colors.glassBorder, RoundedCornerShape(16.dp))
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).tapScale { onMoveToGroup(grp) }.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(grp, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$count 本", color = colors.text3, fontSize = 12.sp, fontFamily = VresoSans)
                    }
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .tapScale { onDeleteGroup(grp) },
                        contentAlignment = Alignment.Center
                    ) {
                        TrashIcon(tint = colors.text3, size = 14.dp)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

/**
 * 书架深度自定义排版面板（行列数、排序、隐藏模块、恢复已隐藏书籍）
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
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.chipBg)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(b.title, color = colors.text, fontSize = 13.sp, fontFamily = VresoSans, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
