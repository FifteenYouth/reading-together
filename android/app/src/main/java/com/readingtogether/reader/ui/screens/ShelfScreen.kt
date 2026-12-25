package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.CheckIcon
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.CloseIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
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
import com.readingtogether.reader.ui.theme.VresoSans
import com.readingtogether.reader.ui.theme.dengyeGlassHazeStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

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
    onOpenAuth: () -> Unit = {},
    onSetShelfMode: (String) -> Unit = {},
    onShelfSort: (String) -> Unit = {},
    onDismissImportFeedback: () -> Unit = {}
) {
    val c = LocalDengyeColors.current
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val hidden = state.shelfFilter == "hidden"
    val managing = state.isManagingShelf
    val roundsByBook = remember(state.allCoReadRounds) { state.allCoReadRounds.filter { it.isActive }.groupBy { it.bookId } }
    val shelf = remember(state.books, state.hiddenBookIds) { state.books.filter { it.inShelf && it.id !in state.hiddenBookIds } }
    val focus = shelf.firstOrNull { it.progress > 0f && it.progress < 100f } ?: shelf.firstOrNull()
    val onDevice = remember(state.books, state.hiddenBookIds) {
        state.books.filter { (it.isPrivateImport || it.localFilePath != null) && it.id !in state.hiddenBookIds }
    }
    val groups = state.shelfGroups
    val filters = listOf("all" to "全部", "reading" to "在读", "unread" to "未读", "done" to "读完",
        "local" to "本机", "coread" to "共读") + groups.map { "group:$it" to it } + ("hidden" to "已隐藏")
    val sorts = listOf("recent" to "默认", "progress" to "进度", "title" to "书名")
    val filtered = remember(shelf, onDevice, state.books, state.shelfFilter, state.hiddenBookIds, state.bookShelfGroupMap,
        roundsByBook, state.shelfSortBy, query) {
        val q = query.trim()
        val candidates = when {
            hidden -> state.books.filter { it.id in state.hiddenBookIds }
            state.shelfFilter == "local" -> onDevice
            else -> shelf
        }
        val books = candidates.filter { b ->
            val matches = when (state.shelfFilter) {
                "reading" -> b.progress > 0f && b.progress < 100f
                "unread" -> b.progress <= 0f
                "done" -> b.progress >= 100f
                "coread" -> !b.isPrivateImport && (b.coread || roundsByBook[b.id]?.isNotEmpty() == true)
                else -> !state.shelfFilter.startsWith("group:") ||
                    state.bookShelfGroupMap[b.id] == state.shelfFilter.removePrefix("group:")
            }
            matches && (q.isEmpty() || listOf(b.title, b.author, b.translator).any { it.contains(q, ignoreCase = true) })
        }
        when (state.shelfSortBy) { "progress" -> books.sortedByDescending { it.progress }; "title" -> books.sortedBy { it.title }; else -> books }
    }
    val visibleIds = remember(filtered) { filtered.map { it.id } }
    val click: (BookItem) -> Unit = { if (managing) onToggleSelectBook(it.id) else onOpenDetail(it.id) }
    val hold: (BookItem) -> Unit = { if (managing) onToggleSelectBook(it.id) else onEnterManage(it.id) }
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        val gutter = if (maxWidth < 360.dp) 16.dp else 22.dp
        // Keep the user's preferred column count on phones; reflow before large text is squeezed.
        val available = maxWidth - gutter * 2
        val minWidth = if (LocalDensity.current.fontScale > 1.3f) 108.dp else 52.dp
        val cols = minOf(state.shelfColumns.coerceIn(2, 5), ((available + 12.dp) / (minWidth + 12.dp)).toInt().coerceAtLeast(1))
        val gap = if (cols >= 4) 9.dp else 15.dp
        val density = state.shelfVisibleRows.coerceIn(2, 4)
        val rows = remember(filtered, cols) { filtered.chunked(cols) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = gutter, end = gutter, top = 14.dp, bottom = 132.dp),
            verticalArrangement = Arrangement.spacedBy(if (density == 4) 12.dp else 18.dp)) {
            item("heading") {
                CollectionTitle(if (managing) "选择书籍" else "书架",
                    if (managing) "已选 ${state.selectedShelfBookIds.size} 本" else "${shelf.size} 本藏书") {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (managing) {
                            val all = visibleIds.isNotEmpty() && visibleIds.all { it in state.selectedShelfBookIds }
                            CollectionAction(if (all) "取消全选" else "全选", { onToggleSelectAll(visibleIds) }, enabled = visibleIds.isNotEmpty())
                            CollectionAction("完成", onExitManage, filled = true)
                        } else {
                            CollectionAction(if (state.isImportingBook) "导入中…" else "本地导入", onImportLocalBook,
                                enabled = !state.isImportingBook, description = "导入本地书籍，仅保存在此设备") {
                                PlusIcon(c.text, size = 14.dp)
                            }
                            CollectionAction("选择", { onEnterManage(null) }, enabled = visibleIds.isNotEmpty())
                        }
                    }
                }
            }
            if (state.isImportingBook || state.shelfImportFeedback != null) item("import-feedback") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.chipBg)
                    .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        if (state.isImportingBook) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = c.accent)
                        Text(if (state.isImportingBook) "正在本机读取书籍…" else state.shelfImportFeedback.orEmpty(),
                            color = c.text, fontSize = 14.sp, lineHeight = 21.sp,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                        if (!state.isImportingBook) CollectionIconButton("关闭导入提示", onDismissImportFeedback) { CloseIcon(c.text2, size = 14.dp) }
                    }
                    if (!state.isImportingBook) {
                        if (state.shelfImportFailed) CollectionAction("重新选择文件", onImportLocalBook)
                        else state.shelfImportedBookId?.let { id -> CollectionAction("查看书目", { onOpenDetail(id) }) }
                    }
                }
            }
            item("search") { CollectionSearch(query, "在书架中搜索书名或作者") { query = it } }
            item("filters") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { CollectionTabs(filters, state.shelfFilter, onSetFilter) }
                    Box {
                        CollectionIconButton("排序与书架显示", { menu = true }) { GridTuneIcon(c.text, size = 21.dp) }
                        DropdownMenu(menu, { menu = false }, containerColor = c.bgSolid) {
                            sorts.forEach { (key, label) ->
                                DropdownMenuItem(text = { Text("按${label}排序", color = c.text) },
                                    trailingIcon = { if (state.shelfSortBy == key) CheckIcon(c.accent) },
                                    onClick = { onShelfSort(key); menu = false })
                            }
                            HorizontalDivider(color = c.divider)
                            DropdownMenuItem(text = { Text(if (state.shelfViewMode == "grid") "切换为书脊" else "切换为封面", color = c.text) },
                                onClick = { onSetShelfMode(if (state.shelfViewMode == "grid") "spine" else "grid"); menu = false })
                            DropdownMenuItem(text = { Text("书架排版", color = c.text) }, onClick = { menu = false; onOpenCustomize() })
                        }
                    }
                }
            }
            if (!managing && !hidden && !state.shelfHideHero && focus != null && query.isBlank() && state.shelfFilter == "all") {
                item("resume") {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(c.chipBg)
                        .clickable(role = Role.Button) { onQuickRead(focus) }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.width(2.dp).height(31.dp).background(c.accent))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(when {
                                focus.progress >= 100f -> "重新阅读"
                                focus.progress > 0f -> "继续阅读 · ${focus.progress.toInt()}%"
                                else -> "开始阅读"
                            }, color = c.text2, fontSize = 12.sp)
                            Text(focus.title, color = c.text, fontFamily = FontFamily.Serif, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        ChevronRightIcon(tint = c.text2, size = 17.dp)
                    }
                }
            }
            if (filtered.isEmpty()) {
                item("empty") {
                    val first = shelf.isEmpty() && state.shelfFilter == "all" && query.isBlank()
                    CollectionEmpty(when { first -> "你的第一本藏书"; hidden && query.isBlank() -> "没有隐藏的书"; else -> "未找到书籍" },
                        when { first -> "从设备选择 EPUB 或 TXT，即可离线阅读。书籍和封面保存在本机，不会发布到公共书库。"
                            hidden -> "在书架中选择书籍后可将其隐藏，也可以在这里恢复。"; else -> "换个关键词，或返回全部藏书查看。" }) {
                        if (first) {
                            CollectionAction("导入本地书籍", onImportLocalBook, primary = true, enabled = !state.isImportingBook)
                            if (onDevice.isNotEmpty()) CollectionAction("查看保留在本机的书", { onSetFilter("local") })
                            if (!state.isCloudSignedIn) CollectionAction("登录云端书房", onOpenAuth)
                        } else CollectionAction("查看全部", { query = ""; onSetFilter("all") })
                    }
                }
            } else if (state.shelfViewMode == "grid") {
                items(rows, key = { it.first().id }) { books ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        books.forEach { book ->
                            val selected = book.id in state.selectedShelfBookIds
                            val context = when {
                                book.isPrivateImport && !book.inShelf -> "未在书架"
                                book.isPrivateImport -> "仅本机"
                                !roundsByBook[book.id].isNullOrEmpty() -> "共读中"
                                else -> state.bookShelfGroupMap[book.id].orEmpty()
                            }
                            Column(Modifier.weight(1f).combinedClickable(role = Role.Button, onClickLabel = if (managing) "切换选择" else "打开详情",
                                onLongClickLabel = "选择书籍", onClick = { click(book) }, onLongClick = { hold(book) })
                                .semantics(mergeDescendants = true) {
                                    if (state.shelfHideCoverMeta) contentDescription = book.title
                                    if (managing) stateDescription = if (selected) "已选择" else "未选择"
                                }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box {
                                    LiteraryBookCover(book, titleSize = if (cols > 3) 11.sp else 14.sp,
                                        showCoreadBadge = false, showKicker = false, showAuthor = cols <= 3,
                                        paddingHorizontal = if (cols > 3) 5.dp else 8.dp,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(when (density) { 2 -> .65f; 4 -> .73f; else -> .69f }))
                                    if (managing) ShelfSelectionMark(selected, Modifier.align(Alignment.TopEnd).padding(5.dp))
                                }
                                if (!state.shelfHideCoverMeta) {
                                    Text(book.title, color = c.text, fontSize = if (cols > 3) 13.sp else 15.sp,
                                        lineHeight = 20.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val progress = when { book.progress >= 100f -> "已读完"; book.progress <= 0f -> "未读"; else -> "${book.progress.toInt()}%" }
                                    Text(listOf(progress, context).filter(String::isNotBlank).joinToString(" · "), color = c.text2, fontSize = 12.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        repeat(cols - books.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                item("spines") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
                        itemsIndexed(filtered, key = { _, book -> book.id }) { index, book ->
                            val selected = book.id in state.selectedShelfBookIds
                            val spineShape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                            Box(Modifier.width(49.dp).height((184 + index % 3 * 9).dp).clip(spineShape).background(book.spineBg)
                                .combinedClickable(role = Role.Button, onClickLabel = "翻阅书籍", onLongClickLabel = "选择书籍", onClick = { click(book) }, onLongClick = { hold(book) })
                                .semantics(mergeDescendants = true) { contentDescription = book.title; if (managing) stateDescription = if (selected) "已选择" else "未选择" }) {
                                Text(book.title.take(7).toCharArray().joinToString("\n"), color = Color.White, fontFamily = FontFamily.Serif,
                                    fontSize = 14.sp, lineHeight = 18.sp, maxLines = 7, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.Center))
                                if (managing) ShelfSelectionMark(selected, Modifier.align(Alignment.TopEnd).padding(3.dp))
                            }
                        }
                    }
                    HorizontalDivider(color = c.divider, thickness = 1.dp)
                }
            }
            if (!managing && !hidden && query.isBlank() && !state.shelfHideCoreadBanner) {
                val publicBooks = state.catalogBooks.filter { it.id !in state.hiddenBookIds }
                val round = state.allCoReadRounds.firstOrNull { r -> r.isActive && publicBooks.any { it.id == r.bookId } }
                val featured = publicBooks.firstOrNull { it.id == round?.bookId }
                if (round != null && featured != null) item("round") {
                    Column {
                        HorizontalDivider(color = c.divider, thickness = .5.dp)
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenDetail(featured.id) }.padding(vertical = 15.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            DengyeUserAvatar(initial = round.initiatorInitial.ifBlank { "读" }, fallbackColor = c.friend,
                                localPath = round.initiatorLocalAvatarPath, avatarUrl = round.initiatorAvatarUrl, size = 32.dp)
                            Column(Modifier.weight(1f)) {
                                Text("共读中", color = c.friendText, fontSize = 12.sp)
                                Text(featured.title, color = c.text, fontSize = 15.sp)
                            }
                            ChevronRightIcon(c.text2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfSelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    val c = LocalDengyeColors.current
    Box(modifier.size(22.dp).clip(CircleShape).background(if (selected) c.text else Color.Black.copy(alpha = .38f))
        .border(1.2.dp, if (selected) c.text else Color.White, CircleShape), contentAlignment = Alignment.Center) {
        if (selected) CheckIcon(c.bgSolid, 14.dp)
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
            AlertDialog(onDismissRequest = { confirmDelete = false }, containerColor = colors.bgSolid,
                title = { Text("删除选中的 ${selectedCount} 本书？", color = colors.text) },
                text = { Text("此操作无法撤销。本地文件及相关记录将被清除；管理员删除的公共书籍也会从服务器移除。如果只想整理书架，请使用「移出书架」。",
                    color = colors.text2, fontSize = 15.sp, lineHeight = 23.sp) },
                dismissButton = { CollectionAction("取消", { confirmDelete = false }) },
                confirmButton = { CollectionAction("确认删除", { confirmDelete = false; onDeleteSelected() }, filled = true) })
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
            .clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) tint else tint.copy(alpha = 0.35f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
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
        SheetField("新建分组", newGroupName, "分组名称", { newGroupName = it })
        CollectionAction("创建并移入", { onCreateAndMove(newGroupName.trim()) }, Modifier.fillMaxWidth(),
            filled = true, enabled = newGroupName.isNotBlank() && newGroupName.trim() !in groups)
        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
        CollectionAction("回到未分组书架", { onMoveToGroup(null) })
        var deleting by remember(visible) { mutableStateOf<String?>(null) }
        groups.forEach { group ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable(role = Role.Button) { onMoveToGroup(group) }.heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(group, Modifier.weight(1f), color = colors.text, fontSize = 16.sp)
                    Text("${groupCounts[group] ?: 0} 本", color = colors.text2, fontSize = 13.sp)
                }
                CollectionIconButton("删除分组：$group", { deleting = group }) { TrashIcon(colors.text2, 17.dp) }
            }
            HorizontalDivider(color = colors.divider, thickness = .5.dp)
        }
        deleting?.let { group ->
            AlertDialog(onDismissRequest = { deleting = null }, containerColor = colors.bgSolid,
                title = { Text("删除分组「$group」？", color = colors.text) },
                text = { Text("书籍仍然保留在书架上。", color = colors.text2) },
                dismissButton = { CollectionAction("取消", { deleting = null }) },
                confirmButton = { CollectionAction("删除分组", { deleting = null; onDeleteGroup(group) }, filled = true) })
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
        title = "书架显示",
        hazeState = hazeState,
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("每行封面", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            MacSegmentedControl(
                options = listOf("2本", "3本", "4本", "5本"),
                selectedIndex = (columns - 2).coerceIn(0, 3),
                onSelect = { onChangeLayout(it + 2, visibleRows, sortBy, hideHero, hideCoreadBanner, hideCoverMeta) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("封面密度", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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

        ShelfToggleRow("隐藏「继续阅读」", hideHero) {
            onChangeLayout(columns, visibleRows, sortBy, !hideHero, hideCoreadBanner, hideCoverMeta)
        }
        ShelfToggleRow("隐藏共读动态", hideCoreadBanner) {
            onChangeLayout(columns, visibleRows, sortBy, hideHero, !hideCoreadBanner, hideCoverMeta)
        }
        ShelfToggleRow("仅显示封面", hideCoverMeta) {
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
        Text(label, modifier = Modifier.weight(1f).padding(end = 10.dp), color = colors.text, fontSize = 15.sp)
        MacSwitch(checked = checked, onCheckedChange = onToggle)
    }
}
