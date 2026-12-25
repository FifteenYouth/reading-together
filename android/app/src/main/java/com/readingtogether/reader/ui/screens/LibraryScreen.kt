package com.readingtogether.reader.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.MoreDotsIcon
import com.readingtogether.reader.ui.components.SearchIcon
import com.readingtogether.reader.ui.components.TrashIcon
import com.readingtogether.reader.ui.components.UploadIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import dev.chrisbanes.haze.HazeState

@Composable
fun LibraryScreen(
    state: ReaderUiState,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onToggleShelf: (String) -> Unit,
    onJoinCoReadRound: (String) -> Unit = {},
    onOpenAuth: () -> Unit = {},
    onOpenUpload: () -> Unit = {},
    onManageBook: (String) -> Unit = {},
    onRefreshCatalog: () -> Unit = {}
) {
    val c = LocalDengyeColors.current
    val catalog = state.catalogBooks
    val rounds = remember(state.allCoReadRounds) { state.allCoReadRounds.filter { it.isActive }.associateBy { it.bookId } }
    val categories = remember(catalog) {
        (listOf("全部", "文学", "哲学", "社科", "随笔") + catalog.map { it.category }.filter { it.isNotBlank() } + "共读精选").distinct()
    }
    val filtered = remember(catalog, state.libCategory, state.libQuery, rounds) {
        val q = state.libQuery.trim()
        catalog.filter { b ->
            val matches = when (state.libCategory) { "全部" -> true; "共读精选" -> b.coread || b.id in rounds; else -> b.category == state.libCategory }
            matches && (q.isBlank() || listOf(b.title, b.author, b.translator).any { it.contains(q, ignoreCase = true) })
        }
    }
    val admin = state.isCloudSignedIn && state.isCurrentUserAdmin

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(top = 14.dp, bottom = 132.dp, start = 22.dp, end = 22.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)) {
        item("heading") {
            CollectionTitle("书库", "公共藏书 · ${catalog.size} 本") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.isCloudSignedIn) CollectionIconButton("刷新公共书库", onRefreshCatalog) { com.readingtogether.reader.ui.components.RefreshIcon(c.text2, 18.dp) }
                    if (admin) CollectionAction("上传电子书", onOpenUpload, filled = true, description = "上传电子书到公共书库") { UploadIcon(c.text, 16.dp) }
                }
            }
        }
        item("search") { CollectionSearch(state.libQuery, "搜索公共书名、作者或译者", onChange = onQueryChange) }
        item("categories") { CollectionTabs(categories.map { it to it }, state.libCategory, onSelectCategory) }
        if (filtered.isEmpty()) {
            item("empty") {
                when {
                    state.isSyncingCloud && catalog.isEmpty() -> Row(Modifier.padding(vertical = 30.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(19.dp), color = c.accent, strokeWidth = 2.dp)
                        Text("正在读取公共书库…", color = c.text2, fontSize = 15.sp)
                    }
                    state.libQuery.isNotBlank() || state.libCategory != "全部" ->
                        CollectionEmpty("没有找到书籍", "试试其他关键词，或查看全部分类。") {
                            CollectionAction("清除筛选", { onQueryChange(""); onSelectCategory("全部") }, filled = true)
                        }
                    !state.isCloudSignedIn -> CollectionEmpty("连接公共书库", "登录后可以访问共享藏书。只想读自己的书？从书架导入即可，不需要登录。") {
                        CollectionAction("登录或注册", onOpenAuth, primary = true)
                    }
                    admin -> CollectionEmpty("书库尚未上架新书", "上传的电子书将对服务器成员公开；个人藏书请从书架导入。") {
                        CollectionAction("上传第一本电子书", onOpenUpload, primary = true)
                    }
                    else -> CollectionEmpty("公共书库暂无藏书", "管理员上架后，书目会出现在这里。本机导入的书不会出现在公共书库。") {
                        CollectionAction("刷新书库", onRefreshCatalog, filled = true)
                    }
                }
            }
        } else items(filtered, key = { it.id }) { book ->
            val round = rounds[book.id]
            var menuOpen by remember(book.id) { mutableStateOf(false) }
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(76.dp).aspectRatio(.69f).clickable(role = Role.Button, onClickLabel = "打开书籍详情") { onOpenDetail(book.id) }
                            .semantics { contentDescription = book.title }) {
                        LiteraryBookCover(book, titleSize = 13.sp, showKicker = false, showAuthor = false,
                            showCoreadBadge = false, modifier = Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f)) {
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenDetail(book.id) },
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(book.title, color = c.text, fontFamily = FontFamily.Serif, fontSize = 20.sp, lineHeight = 26.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(book.author, book.translator.takeIf { it.isNotBlank() }?.let { "${it} 译" }.orEmpty())
                                    .filter(String::isNotBlank).joinToString("  /  "), color = c.text2, fontSize = 14.sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (book.intro.isNotBlank()) Text(book.intro, color = c.text2, fontSize = 13.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(book.category, book.format, when { round != null -> "共读中"; book.coread -> "共读精选"; else -> "" })
                                .filter(String::isNotBlank).joinToString("  ·  "), color = c.text2, fontSize = 12.sp)
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                            CollectionAction(if (book.inShelf) "已在书架" else "加入书架", { onToggleShelf(book.id) },
                                description = if (book.inShelf) "从书架移除：${book.title}" else "加入书架：${book.title}")
                            if (admin || (round != null && !round.hasMeJoined)) {
                                Box {
                                    CollectionIconButton("更多书目操作", { menuOpen = true }) { MoreDotsIcon(c.text2) }
                                    DropdownMenu(menuOpen, { menuOpen = false }, containerColor = c.bgSolid) {
                                        if (round != null && !round.hasMeJoined)
                                            DropdownMenuItem(text = { Text("加入共读", color = c.text) }, onClick = { menuOpen = false; onJoinCoReadRound(round.id) })
                                        if (admin) DropdownMenuItem(text = { Text("管理书目", color = c.text) }, onClick = { menuOpen = false; onManageBook(book.id) })
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = c.divider, thickness = 0.5.dp)
            }
        }
    }
}

/**
 * 管理员上传电子书 Bottom Sheet
 */
@Composable
fun UploadBookSheet(
    visible: Boolean,
    hazeState: HazeState,
    stagedName: String?,
    stagedMeta: com.readingtogether.reader.reader.parser.ImportedBookMeta?,
    isPublishing: Boolean = false,
    onPickFile: () -> Unit,
    onScrapeInfo: (initialQuery: String) -> Unit,
    onDismiss: () -> Unit,
    onPublish: (title: String, author: String, category: String, intro: String, coread: Boolean) -> Unit
) {
    val colors = LocalDengyeColors.current
    var title by remember(visible) { mutableStateOf("") }
    var author by remember(visible) { mutableStateOf("") }
    var category by remember(visible) { mutableStateOf("文学") }
    var intro by remember(visible) { mutableStateOf("") }
    var coread by remember(visible) { mutableStateOf(true) }

    LaunchedEffect(stagedMeta, visible) {
        if (stagedMeta != null) {
            title = stagedMeta.title
            author = stagedMeta.author
            intro = stagedMeta.intro
        }
    }

    val fileLabel = when {
        stagedMeta != null -> "已读取：${stagedName ?: stagedMeta.title}（${stagedMeta.wordCountText} · ${stagedMeta.chapterCount} 章）"
        else -> "点此选取本地 EPUB / TXT 文件"
    }

    GlassOverlaySheet(
        visible = visible, title = "发布到公共书库", hazeState = hazeState,
        onDismiss = onDismiss, canDismiss = !isPublishing
    ) {
        if (isPublishing) {
            Row(Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CircularProgressIndicator(Modifier.size(21.dp), strokeWidth = 2.dp, color = colors.accent)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("正在发布…", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    Text("等待服务器确认《${title.ifBlank { stagedName.orEmpty() }}》。", color = colors.text2, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
            return@GlassOverlaySheet
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.chipBg)
                .border(1.dp, colors.glassBorder, RoundedCornerShape(18.dp))
                .tapScale(onPickFile)
                .padding(vertical = 18.dp, horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            UploadIcon(tint = colors.accent, size = 24.dp)
            Text(fileLabel, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text("发布后，书籍和书目信息将对服务器成员可见", color = colors.text3, fontSize = 12.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("书目信息", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.chipBg)
                    .border(0.7.dp, colors.glassBorder, CircleShape)
                    .tapScale { onScrapeInfo(title.ifBlank { stagedMeta?.title.orEmpty() }) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SearchIcon(tint = colors.accent, size = 12.5.dp)
                Text("查找书目信息", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }

        SheetField(label = "书名", value = title, placeholder = "例如：局外人", onValueChange = { title = it })
        SheetField(label = "作者", value = author, placeholder = "阿尔贝·加缪", onValueChange = { author = it })

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("分类", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("文学", "哲学", "社科", "随笔").forEach { cat ->
                    val active = category == cat
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) colors.accentSoft else colors.chipBg)
                            .border(0.7.dp, if (active) colors.accent else colors.glassBorder, CircleShape)
                            .tapScale { category = cat }
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        Text(cat, color = if (active) colors.accent else colors.text2, fontSize = 12.sp)
                    }
                }
            }
        }

        SheetField(
            label = "简介",
            value = intro,
            placeholder = "简短介绍这本书的气质与看点",
            onValueChange = { intro = it },
            singleLine = false
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("设为共读精选", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("书友可在书库筛选中优先看见", color = colors.text3, fontSize = 12.sp)
            }
            MacSwitch(checked = coread, onCheckedChange = { coread = !coread })
        }

        CollectionAction("确认发布到公共书库",
            { onPublish(title.trim(), author.trim(), category, intro.trim(), coread) },
            Modifier.fillMaxWidth(), primary = true, enabled = stagedMeta != null && title.isNotBlank())
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
internal fun SheetField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true
) {
    val colors = LocalDengyeColors.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = colors.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        BasicTextField(value, onValueChange, singleLine = singleLine, maxLines = if (singleLine) 1 else 5,
            textStyle = TextStyle(color = colors.text, fontSize = 16.sp, lineHeight = 23.sp),
            cursorBrush = SolidColor(colors.accent), modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.chipBg)
                    .heightIn(min = if (singleLine) 48.dp else 70.dp).padding(horizontal = 14.dp, vertical = 11.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, color = colors.text3, fontSize = 15.sp)
                    inner()
                }
            })
    }
}

/**
 * 管理员书籍管理面板（编辑元数据、更换封面、两步确认删除云端与本地文件）
 */
@Composable
fun AdminBookManageSheet(
    visible: Boolean,
    book: BookItem?,
    stagedCoverBytes: ByteArray?,
    isBusy: Boolean,
    hazeState: HazeState,
    onPickCover: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (title: String, author: String, translator: String, publisher: String, category: String, intro: String, coread: Boolean) -> Unit,
    onDelete: (bookId: String) -> Unit
) {
    val colors = LocalDengyeColors.current
    var title by remember(book?.id, visible) { mutableStateOf(book?.title.orEmpty()) }
    var author by remember(book?.id, visible) { mutableStateOf(book?.author.orEmpty()) }
    var translator by remember(book?.id, visible) { mutableStateOf(book?.translator.orEmpty()) }
    var publisher by remember(book?.id, visible) { mutableStateOf(book?.publisher.orEmpty()) }
    var category by remember(book?.id, visible) { mutableStateOf(book?.category ?: "文学") }
    var intro by remember(book?.id, visible) { mutableStateOf(book?.intro.orEmpty()) }
    var coread by remember(book?.id, visible) { mutableStateOf(book?.coread ?: false) }
    var confirmDelete by remember(book?.id, visible) { mutableStateOf(false) }

    LaunchedEffect(book?.id, visible) {
        if (book != null && visible) {
            title = book.title
            author = book.author
            translator = book.translator
            publisher = book.publisher
            category = book.category
            intro = book.intro
            coread = book.coread
            confirmDelete = false
        }
    }

    val previewBitmap = remember(stagedCoverBytes) {
        stagedCoverBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    GlassOverlaySheet(
        visible = visible && book != null,
        title = "编辑书目",
        hazeState = hazeState,
        onDismiss = onDismiss
    ) {
        if (book != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(56.dp).height(82.dp).clip(RoundedCornerShape(4.dp))) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = "新封面预览",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LiteraryBookCover(
                            book = book,
                            titleSize = 9.sp,
                            showKicker = false,
                            showAuthor = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(book.title, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = (if (book.isRemoteBook) "云端共享书目" else "本地书籍") + " · ${book.format} · ${book.chapterCount} 章",
                        color = colors.text3,
                        fontSize = 11.sp,
                        fontFamily = VresoSans
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.chipBg)
                            .border(0.75.dp, colors.glassBorder, CircleShape)
                            .tapScale(onPickCover)
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(if (previewBitmap != null) "已选新封面（点击重选）" else "更换封面", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            SheetField("书名", title, "输入书名", { title = it })
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f)) { SheetField("作者", author, "作者", { author = it }) }
                Box(modifier = Modifier.weight(1f)) { SheetField("译者", translator, "选填", { translator = it }) }
            }
            SheetField("出版社", publisher, "选填", { publisher = it })
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("分类", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("文学", "哲学", "社科", "随笔").forEach { c ->
                        val active = category == c
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.text else colors.chipBg)
                                .tapScale { category = c }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(c, color = if (active) colors.bgSolid else colors.text2, fontSize = 12.sp)
                        }
                    }
                }
            }
            SheetField("简介", intro, "输入简介", { intro = it }, singleLine = false)

            if (!book.isPrivateImport) Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("设为共读精选", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                MacSwitch(checked = coread, onCheckedChange = { coread = !coread })
            }
            if (book.isPrivateImport) Text("这些修改只保存在本机，不会发布到公共书库。", color = colors.text2, fontSize = 13.sp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(colors.text)
                    .tapScale {
                        if (!isBusy) onSave(title, author, translator, publisher, category, intro, coread && !book.isPrivateImport)
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (isBusy) "保存中…" else "保存修改", color = colors.bgSolid, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }

            HorizontalDivider(thickness = 0.6.dp, color = colors.divider)

            if (!confirmDelete) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Color(0x12D63E26))
                        .border(0.75.dp, Color(0x38D63E26), CircleShape)
                        .tapScale { confirmDelete = true }
                        .padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrashIcon(tint = Color(0xFFD63E26), size = 15.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("删除此书", color = Color(0xFFD63E26), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x18D63E26))
                        .border(0.75.dp, Color(0x55D63E26), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (book.isRemoteBook) "将同步删除云端共享书库文件、本地缓存及本书全部划线记录，无法撤销。" else "将删除本地书文件与本书全部划线记录，无法撤销。",
                        color = Color(0xFFD63E26),
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(colors.chipBg)
                                .tapScale { confirmDelete = false }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("取消", color = colors.text, fontSize = 13.sp)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.4f)
                                .clip(CircleShape)
                                .background(Color(0xFFD63E26))
                                .tapScale { if (!isBusy) onDelete(book.id) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (isBusy) "删除中…" else "确认永久删除", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
