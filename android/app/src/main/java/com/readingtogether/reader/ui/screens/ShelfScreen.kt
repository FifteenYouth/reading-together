package com.readingtogether.reader.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.CheckIcon
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.CloseIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.GlassPanel
import ui.feice.mochi.effect.glass.MochiBackdrop
import com.readingtogether.reader.ui.components.GridTuneIcon
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.PlusIcon
import com.readingtogether.reader.ui.components.TrashIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.components.vresoPaperGround
import com.readingtogether.reader.ui.components.vresoBackdropCapture
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import dev.chrisbanes.haze.HazeState
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiPageMenuHost
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.glass.LocalMochiBackdrop

private sealed interface ShelfEntry {
    val key: String
    class Single(val book: BookItem) : ShelfEntry { override val key = book.id }
    class Folder(val name: String, val books: List<BookItem>) : ShelfEntry { override val key = "folder:$name" }
}

private fun shelfEntries(books: List<BookItem>, groups: Map<String, String>, inside: Boolean): List<ShelfEntry> {
    if (inside) return books.map { ShelfEntry.Single(it) }
    val grouped = books.groupBy { groups[it.id]?.takeIf(String::isNotBlank) }
    return buildList {
        grouped[null].orEmpty().forEach { add(ShelfEntry.Single(it)) }
        grouped.forEach { (name, members) -> if (name != null) add(ShelfEntry.Folder(name, members)) }
    }
}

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
    onDismissImportFeedback: () -> Unit = {},
    sharedBackdrop: MochiBackdrop? = null,
    captureBackdrop: Boolean = true,
    movingInPager: Boolean = false,
    onTransientMenuVisibility: (Boolean) -> Unit = {}
) {
    val c = LocalDengyeColors.current
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    val latestTransient = rememberUpdatedState(onTransientMenuVisibility)
    LaunchedEffect(menu, searchFocused) { latestTransient.value(menu || searchFocused) }
    DisposableEffect(Unit) { onDispose { latestTransient.value(false) } }
    LaunchedEffect(state.activeTab, captureBackdrop) { if (state.activeTab != AppTab.SHELF || !captureBackdrop) menu = false }
    val hidden = state.shelfFilter == "hidden"
    val managing = state.isManagingShelf
    val roundsByBook = remember(state.allCoReadRounds) { state.allCoReadRounds.filter { it.isActive }.groupBy { it.bookId } }
    val shelf = remember(state.books, state.hiddenBookIds) { state.books.filter { it.inShelf && it.id !in state.hiddenBookIds } }
    val focus = shelf.firstOrNull { it.progress > 0f && it.progress < 100f } ?: shelf.firstOrNull()
    val onDevice = remember(state.books, state.hiddenBookIds) {
        state.books.filter { (it.isPrivateImport || it.localFilePath != null) && it.id !in state.hiddenBookIds }
    }
    val filters = listOf("all" to "全部", "reading" to "在读", "unread" to "未读", "done" to "读完",
        "local" to "本机", "coread" to "共读") + ("hidden" to "已隐藏")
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
                else -> true
            }
            matches && (q.isEmpty() || listOf(b.title, b.author, b.translator, state.bookShelfGroupMap[b.id].orEmpty()).any { it.contains(q, ignoreCase = true) })
        }
        when (state.shelfSortBy) { "progress" -> books.sortedByDescending { it.progress }; "title" -> books.sortedBy { it.title }; else -> books }
    }
    var folder by rememberSaveable(state.shelfFilter) { mutableStateOf<String?>(null) }
    val currentFolder = folder
    val shownBooks = remember(filtered, currentFolder, state.bookShelfGroupMap) {
        if (currentFolder == null) filtered else filtered.filter { state.bookShelfGroupMap[it.id] == currentFolder }
    }
    val entries = remember(shownBooks, currentFolder, state.bookShelfGroupMap) {
        shelfEntries(shownBooks, state.bookShelfGroupMap, currentFolder != null)
    }
    val visibleIds = remember(shownBooks) { shownBooks.map { it.id } }
    BackHandler(currentFolder != null && state.activeTab == AppTab.SHELF && state.detailBookId == null &&
        state.activeReaderBookId == null && !managing && !menu && !state.showShelfCustomizeSheet) { folder = null }
    LaunchedEffect(currentFolder, shownBooks, query) {
        if (currentFolder != null && shownBooks.isEmpty() && query.isBlank()) folder = null
    }
    val openFolder: (ShelfEntry.Folder) -> Unit = { entry ->
        if (managing) onToggleSelectAll(entry.books.map { it.id })
        else folder = entry.name
    }
    val click: (BookItem) -> Unit = { if (managing) onToggleSelectBook(it.id) else onOpenDetail(it.id) }
    val hold: (BookItem) -> Unit = { if (managing) onToggleSelectBook(it.id) else onEnterManage(it.id) }
    MochiPageMenuHost(Modifier.fillMaxSize().statusBarsPadding()) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gutter = if (maxWidth < 360.dp) 15.dp else 18.dp
        // Keep the user's preferred column count on phones; reflow before large text is squeezed.
        val available = maxWidth - gutter * 2
        val minWidth = if (LocalDensity.current.fontScale > 1.3f) 108.dp else 52.dp
        val cols = minOf(state.shelfColumns.coerceIn(2, 5), ((available + 12.dp) / (minWidth + 12.dp)).toInt().coerceAtLeast(1))
        val gap = if (cols >= 4) 8.dp else 12.dp
        val density = state.shelfVisibleRows.coerceIn(2, 4)
        val rows = remember(entries, cols) { entries.chunked(cols) }
        val headerHeight = CollectionNavHeight()
        val backdrop = sharedBackdrop ?: rememberMochiBackdrop(c.bg)
        val captured = if (captureBackdrop) backdrop else null
        val rootListState = rememberLazyListState()
        val listState = if (currentFolder == null) rootListState else rememberLazyListState()
        // The recorded content must not be given its own source: MochiSearchBar
        // resolves its control glass from LocalMochiBackdrop and would sample
        // the very layer currently recording it. On native HWUI this creates a
        // recursive graphics dependency when launch reveal enables capture.
        // Header and bottom navigation receive the source explicitly as siblings;
        // page menus capture their own page only while the menu is open.
        CompositionLocalProvider(LocalMochiBackdrop provides null,
            LocalCollectionMotion provides (movingInPager || listState.isScrollInProgress)) {
        LazyColumn(Modifier.fillMaxSize().vresoBackdropCapture(captured).vresoPaperGround(), state = listState,
            contentPadding = PaddingValues(start = gutter, end = gutter, top = headerHeight + 11.dp, bottom = 115.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item("controls") {
                Column(Modifier.fillMaxWidth().collectionDeck().padding(horizontal = 8.dp, vertical = 3.dp)) {
                    CollectionCompactSearch(query, "搜索书架中的书名、作者", onChange = { query = it }, onFocus = { searchFocused = it })
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(Modifier.weight(1f)) { CollectionFilterRow(filters, state.shelfFilter, onSetFilter) }
                        Box(Modifier.width(1.dp).height(22.dp).background(c.divider))
                        val menuItems = sorts.map { (key, label) -> MochiItem("按${label}排序", checked = state.shelfSortBy == key) } +
                            listOf(MochiItem(if (state.shelfViewMode == "grid") "切换为列表" else "切换为封面", divider = true),
                                MochiItem("书架排版"))
                        CollectionMenu("排序与书架显示", menu, { menu = it }, menuItems, { index ->
                            when (index) {
                                in sorts.indices -> onShelfSort(sorts[index].first)
                                sorts.size -> onSetShelfMode(if (state.shelfViewMode == "grid") "spine" else "grid")
                                else -> onOpenCustomize()
                            }
                            menu = false
                        }) { GridTuneIcon(c.text2, size = 19.dp) }
                    }
                }
            }
            if (state.isImportingBook || state.shelfImportFeedback != null) item("import-feedback") {
                Column(Modifier.fillMaxWidth().collectionPanel(24)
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
            if (currentFolder == null && !managing && !hidden && !state.shelfHideHero && focus != null && query.isBlank() && state.shelfFilter == "all") {
                item("resume") {
                    val preparing = state.preparingReaderBookId == focus.id
                    val reading = focus.progress > 0f && focus.progress < 100f
                    Row(Modifier.fillMaxWidth().collectionDeck().clickable(enabled = !preparing, role = Role.Button) { onQuickRead(focus) }
                        .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(c.bgSolid, focus.aura.copy(alpha = if (c.isDark) .065f else .045f))))
                        .padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        LiteraryBookCover(focus, modifier = Modifier.width(36.dp).aspectRatio(2f/3f),
                            titleSize = 9.sp, showAuthor = false, showKicker = false)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(if (focus.progress >= 100f) "回顾藏书" else if (reading) "上次阅读" else "书架上的第一本",
                                color = c.text2, fontSize = 10.5.sp, lineHeight = 14.sp)
                            Text(focus.title, color = c.text, fontFamily = VresoSans, fontSize = 14.5.sp, lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                MochiProgressBar((focus.progress / 100f).coerceIn(0f, 1f),
                                    modifier = Modifier.weight(1f), color = c.accent, trackColor = c.track, height = 3.dp)
                                Text("${focus.progress.toInt()}%", color = c.text2, fontSize = 10.5.sp, lineHeight = 14.sp)
                            }
                        }
                        if (preparing) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 1.5.dp, color = c.accent)
                        else CollectionCompactAction(when { focus.progress >= 100f -> "重读"; reading -> "继续阅读"; else -> "开始阅读" },
                            { onQuickRead(focus) }, emphasis = true, trailingIcon = { ChevronRightIcon(c.text, size = 10.dp) })
                    }
                }
            }
            if (shownBooks.isEmpty()) {
                item("empty") {
                    val first = shelf.isEmpty() && state.shelfFilter == "all" && query.isBlank()
                    CollectionEmpty(when { first -> "你的第一本藏书"; hidden && query.isBlank() -> "没有隐藏的书"; else -> "未找到书籍" },
                        when { first -> "从设备选择电子书或文档（支持 EPUB、TXT、PDF、MD、MOBI、AZW3、DOCX、FB2、HTML、RTF、CBZ），即可离线阅读。书籍和封面保存在本机，不会发布到公共书库。"
                            hidden -> "在书架中选择书籍后可将其隐藏，也可以在这里恢复。"; else -> "换个关键词，或返回全部藏书查看。" }) {
                        if (first) {
                            CollectionAction("导入本地书籍", onImportLocalBook, primary = true, enabled = !state.isImportingBook)
                            if (onDevice.isNotEmpty()) CollectionAction("查看保留在本机的书", { onSetFilter("local") })
                            if (!state.isCloudSignedIn) CollectionAction("登录云端书房", onOpenAuth)
                        } else CollectionAction("查看全部", { folder = null; query = ""; onSetFilter("all") })
                    }
                }
            }
            if (state.shelfViewMode == "grid") {
                items(rows, key = { it.first().key }) { row ->
                    Row(Modifier.fillMaxWidth().testTag("shelf-covers-${row.first().key}").padding(top = if (density == 4) 5.dp else 8.dp, bottom = when (density) { 2 -> 13.dp; 3 -> 8.dp; else -> 4.dp }),
                        horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { entry ->
                            if (entry is ShelfEntry.Folder) {
                                ShelfFolder(entry, state, false, Modifier.weight(1f)) { openFolder(entry) }
                                return@forEach
                            }
                            val book = (entry as ShelfEntry.Single).book
                            val selected = book.id in state.selectedShelfBookIds
                            val context = when {
                                book.isPrivateImport && !book.inShelf -> "未在书架"
                                book.isPrivateImport -> "仅本机"
                                !roundsByBook[book.id].isNullOrEmpty() -> "共读中"
                                else -> ""
                            }
                            Column(Modifier.weight(1f).combinedClickable(role = Role.Button, onClickLabel = if (managing) "切换选择" else "打开详情",
                                onLongClickLabel = "选择书籍", onClick = { click(book) }, onLongClick = { hold(book) })
                                .semantics(mergeDescendants = true) {
                                    if (state.shelfHideCoverMeta) contentDescription = book.title
                                    if (managing) stateDescription = if (selected) "已选择" else "未选择"
                                }, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box {
                                    LiteraryBookCover(book, titleSize = if (cols > 3) 11.sp else 14.sp,
                                        showCoreadBadge = false, showKicker = false, showAuthor = cols <= 3,
                                        paddingHorizontal = if (cols > 3) 5.dp else 8.dp,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(2f/3f).testTag("shelf-cover-${book.id}"))
                                    if (managing) ShelfSelectionMark(selected, Modifier.align(Alignment.TopEnd).padding(5.dp))
                                }
                                if (!state.shelfHideCoverMeta) {
                                    Text(book.title, color = c.text, fontSize = if (cols > 3) 12.sp else 13.5.sp,
                                        lineHeight = 18.sp, fontWeight = FontWeight.Medium,
                                        maxLines = if (cols <= 2 || LocalDensity.current.fontScale > 1.30f) 2 else 1, overflow = TextOverflow.Ellipsis)
                                    val progress = when { book.progress >= 100f -> "已读完"; book.progress <= 0f -> "未读"; else -> "${book.progress.toInt()}%" }
                                    Text(listOf(progress, context).filter(String::isNotBlank).joinToString(" · "),
                                        color = if (book.progress > 0f && book.progress < 100f) c.accent else c.text2, fontSize = 11.sp, lineHeight = 15.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                // Migrate the old stored "spine" preference into a real-cover list view.
                // No synthetic vertical text strips or rendered faux book spines.
                items(entries, key = { it.key }) { entry ->
                    if (entry is ShelfEntry.Folder) {
                        ShelfFolder(entry, state, true, Modifier.fillMaxWidth()) { openFolder(entry) }
                        return@items
                    }
                    val book = (entry as ShelfEntry.Single).book
                    val selected = book.id in state.selectedShelfBookIds
                    Column {
                        Row(Modifier.fillMaxWidth().testTag("shelf-list-${book.id}").combinedClickable(role = Role.Button,
                            onClickLabel = if (managing) "切换选择" else "翻阅书籍", onLongClickLabel = "选择书籍",
                            onClick = { click(book) }, onLongClick = { hold(book) })
                            .semantics(mergeDescendants = true) {
                                contentDescription = book.title
                                if (managing) stateDescription = if (selected) "已选择" else "未选择"
                            }.heightIn(min = 66.dp).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LiteraryBookCover(book, modifier = Modifier.width(40.dp).aspectRatio(2f/3f), titleSize = 9.sp,
                                showAuthor = false, showKicker = false)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(book.title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (!state.shelfHideCoverMeta) Text(
                                    listOf(book.author, "${book.progress.toInt()}%", if (book.isPrivateImport) "仅本机" else "").filter(String::isNotBlank).joinToString(" · "),
                                    color = c.text2, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (managing) ShelfSelectionMark(selected) else ChevronRightIcon(c.text2, size = 13.dp)
                        }
                        HorizontalDivider(color = c.divider, thickness = .5.dp)
                    }
                }
            }
            if (currentFolder == null && !managing && !hidden && query.isBlank() && !state.shelfHideCoreadBanner) {
                val publicBooks = state.catalogBooks.filter { it.id !in state.hiddenBookIds }
                val round = state.allCoReadRounds.firstOrNull { r -> r.isActive && publicBooks.any { it.id == r.bookId } }
                val featured = publicBooks.firstOrNull { it.id == round?.bookId }
                if (round != null && featured != null) item("round") {
                    Column(Modifier.fillMaxWidth().collectionPanel(22)) {
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenDetail(featured.id) }.padding(15.dp),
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
        val order = sorts.firstOrNull { it.first == state.shelfSortBy }?.second ?: "默认"
        CollectionNavHeader(if (managing) "选择书籍" else currentFolder ?: "书架",
            if (managing) "已选 ${state.selectedShelfBookIds.size} 本" else "${if (currentFolder == null) shelf.size else shownBooks.size} 本 · ${order}排序",
            captured, Modifier.align(Alignment.TopCenter).padding(horizontal = gutter, vertical = 5.dp),
            left = {
                if (managing) {
                    val all = visibleIds.isNotEmpty() && visibleIds.all { it in state.selectedShelfBookIds }
                    CollectionCompactAction(if (all) "取消全选" else "全选", { onToggleSelectAll(visibleIds) }, enabled = visibleIds.isNotEmpty(), optical = true)
                } else if (currentFolder != null) {
                    CollectionCompactAction("书架", { folder = null }, optical = true, description = "返回书架") {
                        BackIcon(c.text, size = 14.dp)
                    }
                } else CollectionCompactAction(if (state.isImportingBook) "导入中…" else "导入",
                    onImportLocalBook, emphasis = true, enabled = !state.isImportingBook,
                    description = "导入本地书籍，仅保存在此设备") { PlusIcon(c.text, size = 14.dp) }
            },
            right = {
                if (managing) CollectionCompactAction("完成", onExitManage, emphasis = true)
                else CollectionCompactAction("选择", { onEnterManage(null) }, enabled = visibleIds.isNotEmpty(), optical = true) { CheckIcon(c.text, size = 14.dp) }
            })

        }
    }
    }
}

@Composable
private fun ShelfFolder(folder: ShelfEntry.Folder, state: ReaderUiState, list: Boolean, modifier: Modifier, open: () -> Unit) {
    val c = LocalDengyeColors.current
    val selected = folder.books.all { it.id in state.selectedShelfBookIds }
    val action = modifier.testTag("shelf-folder-${folder.name}")
        .clickable(role = Role.Button, onClickLabel = if (state.isManagingShelf) "选择整组" else "打开分组", onClick = open)
        .semantics(mergeDescendants = true) {
            contentDescription = "分组 ${folder.name}，${folder.books.size} 本"
            if (state.isManagingShelf) stateDescription = if (selected) "已选择" else "未选择"
        }
    @Composable fun mosaic(slot: Modifier) {
        val shape = RoundedCornerShape(2.dp)
        val gap = if (list) 1.dp else 2.dp
        Box(slot.aspectRatio(2f / 3f).shadow(1.7.dp, shape).background(c.bgSolid, shape)
            .border(.5.dp, c.divider, shape)) {
            Column(Modifier.fillMaxSize().padding(if (list) 3.dp else 7.dp),
                verticalArrangement = Arrangement.spacedBy(gap)) {
                repeat(2) { y ->
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        repeat(2) { x ->
                            val book = folder.books.getOrNull(y * 2 + x)
                            val cell = Modifier.weight(1f).fillMaxSize()
                            if (book == null) Spacer(cell)
                            else LiteraryBookCover(book, cell, titleSize = if (list) 5.sp else 8.sp,
                                showKicker = false, showAuthor = false, paddingHorizontal = 1.dp,
                                paddingVertical = 1.dp, largestEdge = 256)
                        }
                    }
                }
            }
            if (!list && state.isManagingShelf) ShelfSelectionMark(selected, Modifier.align(Alignment.TopEnd).padding(5.dp))
        }
    }
    if (list) {
        Row(action.heightIn(min = 66.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            mosaic(Modifier.width(40.dp))
            Text(folder.name, Modifier.weight(1f), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${folder.books.size} 本", color = c.text2, fontSize = 12.sp)
            if (state.isManagingShelf) ShelfSelectionMark(selected) else ChevronRightIcon(c.text2, size = 13.dp)
        }
        HorizontalDivider(color = c.divider, thickness = .5.dp)
    } else {
        Column(action, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            mosaic(Modifier.fillMaxWidth())
            Text(folder.name, color = c.text, fontSize = if (state.shelfColumns > 3) 12.sp else 13.5.sp,
                fontWeight = FontWeight.Medium, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
    modifier: Modifier = Modifier,
    backdrop: MochiBackdrop? = null
) {
    val colors = LocalDengyeColors.current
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

        val enabled = selectedCount > 0
        GlassPanel(Modifier.fillMaxWidth(), radius = 34.dp, backdrop = backdrop, strong = true) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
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
            .clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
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
