package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.SearchIcon
import com.readingtogether.reader.ui.components.TrashIcon
import com.readingtogether.reader.ui.components.UploadIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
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
    onManageBook: (String) -> Unit = {}
) {
    val colors = LocalDengyeColors.current
    val roundsByBook = state.allCoReadRounds.groupBy { it.bookId }
    val isAdmin = state.isCurrentUserAdmin
    val cats = listOf("全部", "文学", "哲学", "社科", "随笔", "共读精选")
    val q = state.libQuery.trim().lowercase()
    val filtered = state.books.filter { b ->
        val catOk = state.libCategory == "全部" ||
            if (state.libCategory == "共读精选") b.coread else b.category == state.libCategory
        val qOk = q.isEmpty() || "${b.title} ${b.author} ${b.translator}".lowercase().contains(q)
        catOk && qOk
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 114.dp, bottom = 122.dp, start = 20.dp, end = 20.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        // 毛玻璃搜索栏
        item(key = "search") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SearchIcon(tint = colors.text3, size = 16.dp)
                    Box(modifier = Modifier.weight(1f)) {
                        if (state.libQuery.isEmpty()) {
                            Text("搜索书名、作者或译者", color = colors.text3, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = state.libQuery,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(color = colors.text, fontSize = 14.sp),
                            cursorBrush = SolidColor(colors.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // 管理员权限提示条
        if (isAdmin) {
            item(key = "admin-banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.accentSoft)
                        .border(0.7.dp, colors.glassBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.size(6.5.dp).clip(CircleShape).background(colors.accent))
                    Text(
                        text = "管理员权限已开启，可上传 EPUB 至公共书库",
                        color = colors.text2,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 分类筛选
        item(key = "cats") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                cats.forEach { cat ->
                    val active = state.libCategory == cat
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) colors.glassActive else colors.chipBg)
                            .border(0.8.dp, if (active) colors.glassBorder else Color.Transparent, CircleShape)
                            .tapScale { onSelectCategory(cat) }
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = cat,
                            color = if (active) colors.text else colors.text2,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty") {
                val isCatalogEmpty = state.books.isEmpty() && state.libQuery.isBlank() && state.libCategory == "全部"
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 42.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isCatalogEmpty) "00 / EMPTY LIBRARY" else "NO MATCHES",
                            color = colors.text3,
                            fontSize = 11.sp,
                            fontFamily = VresoSans,
                            letterSpacing = 1.6.sp
                        )
                        when {
                            !state.isCloudSignedIn && isCatalogEmpty -> {
                                Text("尚未连接云端书库", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans)
                                Text("登录或注册云端账号后，即可同步共享书库、划线与多轮共读。", color = colors.text2, fontSize = 13.sp, lineHeight = 19.sp)
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                        .tapScale(onOpenAuth)
                                        .padding(horizontal = 20.dp, vertical = 10.dp)
                                ) {
                                    Text("登录 / 注册云端书房", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            isCatalogEmpty && isAdmin -> {
                                Text("公共书库暂无藏书", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans)
                                Text("你是管理员，可上传第一本 EPUB / TXT 到云端书库供所有成员共读。", color = colors.text2, fontSize = 13.sp, lineHeight = 19.sp)
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .clip(CircleShape)
                                        .background(colors.text)
                                        .tapScale(onOpenUpload)
                                        .padding(horizontal = 20.dp, vertical = 10.dp)
                                ) {
                                    Text("上传第一本电子书", color = colors.bgSolid, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            isCatalogEmpty -> {
                                Text("公共书库暂无藏书", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans)
                                Text("管理员上传书目后，刷新或重新进入即可同步到这里。", color = colors.text3, fontSize = 13.sp)
                            }
                            else -> {
                                Text("没有找到匹配的书籍", color = colors.text3, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        } else {
            items(items = filtered, key = { it.id }) { book ->
                val activeRound = roundsByBook[book.id]?.firstOrNull { it.isActive }
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    onClick = { onOpenDetail(book.id) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 上层：封面 + 纯净书目信息与状态标签
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            LiteraryBookCover(
                                book = book,
                                titleSize = 10.5.sp,
                                showKicker = false,
                                showAuthor = false,
                                showCoreadBadge = false,
                                paddingHorizontal = 7.dp,
                                paddingVertical = 8.dp,
                                modifier = Modifier.width(68.dp).height(98.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = book.title,
                                        color = colors.text,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = VresoSans,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(start = 8.dp)
                                            .clip(CircleShape)
                                            .background(colors.chipBg)
                                            .padding(horizontal = 8.dp, vertical = 2.5.dp)
                                    ) {
                                        Text(
                                            text = book.format.ifBlank { "EPUB" }.uppercase(),
                                            color = colors.text3,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                Text(
                                    text = if (book.translator.isNotEmpty()) "${book.author} · ${book.translator} 译" else book.author,
                                    color = colors.text2,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = book.intro,
                                    color = colors.text3,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.chipBg)
                                            .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                    ) {
                                        Text(book.category, color = colors.text2, fontSize = 11.sp)
                                    }
                                    if (activeRound != null) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(colors.friendSoft)
                                                .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                        ) {
                                            Text(
                                                text = "共读中 · ${activeRound.participants.size}人",
                                                color = colors.friendText,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    } else if (book.coread) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(colors.friendSoft)
                                                .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                        ) {
                                            Text("共读精选", color = colors.friendText, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // 细分割线 + 下层独立舒展操作条（彻底消除 360dp 屏幕拥挤感）
                        HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isAdmin) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.glassPill)
                                            .border(0.75.dp, colors.glassBorder, CircleShape)
                                            .tapScale { onManageBook(book.id) }
                                            .padding(horizontal = 13.dp, vertical = 7.dp)
                                    ) {
                                        Text("管理", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                } else {
                                    Text(
                                        text = if (book.words.isNotBlank()) "${book.words} · ${book.chapterCount} 章" else "${book.chapterCount} 章",
                                        color = colors.text3,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (activeRound != null && !activeRound.hasMeJoined) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.friendSoft)
                                            .border(0.75.dp, colors.friend.copy(alpha = 0.30f), CircleShape)
                                            .tapScale { onJoinCoReadRound(activeRound.id) }
                                            .padding(horizontal = 13.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = "加入共读",
                                            color = colors.friendText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (book.inShelf) colors.glassPill else colors.text)
                                        .border(
                                            0.75.dp,
                                            if (book.inShelf) colors.glassBorder else Color.Transparent,
                                            CircleShape
                                        )
                                        .tapScale { onToggleShelf(book.id) }
                                        .padding(horizontal = 15.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = if (book.inShelf) "已在书架" else "加入书架",
                                        color = if (book.inShelf) colors.text2 else colors.bgSolid,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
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
 * 管理员上传电子书 Bottom Sheet
 */
@Composable
fun UploadBookSheet(
    visible: Boolean,
    hazeState: HazeState,
    stagedName: String?,
    stagedMeta: com.readingtogether.reader.reader.parser.ImportedBookMeta?,
    onPickFile: () -> Unit,
    onScrapeInfo: (initialQuery: String) -> Unit,
    onDismiss: () -> Unit,
    onPublish: (title: String, author: String, category: String, intro: String, coread: Boolean) -> Unit
) {
    val colors = LocalDengyeColors.current
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("文学") }
    var intro by remember { mutableStateOf("") }
    var coread by remember { mutableStateOf(true) }

    androidx.compose.runtime.LaunchedEffect(stagedMeta) {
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
        visible = visible,
        title = "上传至书库",
        hazeState = hazeState,
        onDismiss = onDismiss
    ) {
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
            Text("自动读取封面、目录、行内注释与文楷引言", color = colors.text3, fontSize = 12.sp)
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
                Text("刮削书目信息", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }

        SheetField(label = "书名", value = title, placeholder = "例如：局外人", onValueChange = { title = it })
        SheetField(label = "作者", value = author, placeholder = "阿尔贝·加缪", onValueChange = { author = it })

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("分类", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(colors.accent)
                .tapScale {
                    onPublish(title, author, category, intro, coread)
                    if (title.isNotBlank() || stagedMeta != null) {
                        title = ""; author = ""; intro = ""
                    }
                }
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("发布至书库", color = Color(0xFFFFFDF9), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun SheetField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true
) {
    val colors = LocalDengyeColors.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.chipBg)
                .border(0.8.dp, colors.glassBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            if (value.isEmpty()) {
                Text(placeholder, color = colors.text3, fontSize = 14.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 3,
                textStyle = TextStyle(color = colors.text, fontSize = 14.sp, lineHeight = 20.sp),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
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
        title = "管理书库书籍",
        hazeState = hazeState,
        onDismiss = onDismiss
    ) {
        if (book != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(56.dp).height(82.dp).clip(CircleShape)) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = "new-cover",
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("设为共读精选", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                MacSwitch(checked = coread, onCheckedChange = { coread = !coread })
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(colors.text)
                    .tapScale {
                        if (!isBusy) onSave(title, author, translator, publisher, category, intro, coread)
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
