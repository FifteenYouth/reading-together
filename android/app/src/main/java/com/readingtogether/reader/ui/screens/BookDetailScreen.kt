package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.BookReadingStatSummary
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.CoReadRound
import com.readingtogether.reader.data.MetadataScrapeOptions
import com.readingtogether.reader.data.WeReadClient
import com.readingtogether.reader.data.WeReadSearchBook
import com.readingtogether.reader.data.WeReadShelfBook
import com.readingtogether.reader.data.rangesOverlap
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.GlassPanel
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.MoreDotsIcon
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import dev.chrisbanes.haze.HazeState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BookDetailScreen(
    book: BookItem,
    introExpanded: Boolean,
    isSyncing: Boolean,
    chaptersPreview: List<com.readingtogether.reader.data.ChapterPreview> = emptyList(),
    coReadAnnotations: List<CoReadAnnotation> = emptyList(),
    personalAnnotations: List<BookAnnotation> = emptyList(),
    coReadRounds: List<CoReadRound> = emptyList(),
    bookStatSummary: BookReadingStatSummary = BookReadingStatSummary(),
    isAdmin: Boolean = false,
    isHiddenFromShelf: Boolean = false,
    onBack: () -> Unit,
    onToggleIntro: () -> Unit,
    onToggleShelf: () -> Unit,
    onToggleHideBook: () -> Unit = {},
    onOpenStartCoRead: () -> Unit = {},
    onOpenRoundDetail: (String) -> Unit = {},
    onJoinCoReadRound: (String) -> Unit = {},
    onSyncWeRead: () -> Unit,
    onOpenWeReadImport: () -> Unit = {},
    onOpenScraper: () -> Unit,
    onOpenAdminManage: () -> Unit = {},
    onStartRead: (chapterIndex: Int?) -> Unit,
    isPreparingBook: Boolean = false,
    documentUnavailable: Boolean = false,
    isLoadingChapters: Boolean = false
) {
    val c = LocalDengyeColors.current
    val privateBook = book.isPrivateImport
    val sections = listOf("contents" to "目录", "journal" to "阅读记录") +
        if (privateBook) emptyList() else listOf("rounds" to "共读")
    var section by rememberSaveable(book.id) { mutableStateOf("contents") }
    var more by remember(book.id) { mutableStateOf(false) }
    var confirm by rememberSaveable(book.id) { mutableStateOf<String?>(null) }
    // Every parent starts closed. Reopening a parent preserves its nested expansion choices.
    // An ArrayList of integer row indexes survives device recreation via rememberSaveable.
    var expanded by rememberSaveable(book.id) { mutableStateOf(arrayListOf<Int>()) }
    val toggleParent: (Int) -> Unit = { index ->
        expanded = ArrayList(if (index in expanded) expanded.filterNot { it == index } else expanded + index)
    }
    val backdrop = rememberMochiBackdrop(c.bg)
    val parents = remember(chaptersPreview) { chaptersPreview.indices.filter { i ->
        i < chaptersPreview.lastIndex && chaptersPreview[i + 1].depth > chaptersPreview[i].depth
    }.toSet() }
    val visibleNodes = remember(chaptersPreview, expanded) {
        buildList {
            var hiddenBelow: Int? = null
            for (i in chaptersPreview.indices) {
                val depth = chaptersPreview[i].depth
                if (hiddenBelow?.let { depth > it } == true) continue
                hiddenBelow = if (i in parents && i !in expanded) depth else null
                add(i)
            }
        }
    }
    Box(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        LazyColumn(
            Modifier.fillMaxSize().background(c.bg).mochiBackdropSource(backdrop).testTag("book-detail-content"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 78.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            item("book") {
                BoxWithConstraints(Modifier.fillMaxWidth().collectionPanel(26).padding(16.dp)) {
                    val narrow = maxWidth < 275.dp || LocalDensity.current.fontScale > 1.45f
                    val cover: @Composable () -> Unit = {
                        LiteraryBookCover(book, titleSize = 16.sp, showAuthor = false, showKicker = false, showCoreadBadge = false,
                            modifier = Modifier.width(if (narrow) 94.dp else (maxWidth * .33f).coerceIn(92.dp, 146.dp)).aspectRatio(.69f))
                    }
                    val identity: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(book.title, Modifier.semantics { heading() }, color = c.text, fontFamily = VresoSans,
                                fontSize = 26.sp, lineHeight = 33.sp, fontWeight = FontWeight.SemiBold)
                            val byline = listOf(book.author, book.translator.takeIf(String::isNotBlank)?.let { "${it} 译" }.orEmpty())
                                .filter(String::isNotBlank).joinToString("  /  ")
                            if (byline.isNotEmpty()) Text(byline, color = c.text, fontSize = 15.sp, lineHeight = 22.sp)
                            Text(listOf(book.category, book.format, if (privateBook) "仅本机" else "")
                                .filter(String::isNotBlank).joinToString(" · "), color = c.text2, fontSize = 13.sp)
                            if (!introExpanded && book.intro.isNotBlank()) {
                                Text(book.intro, color = c.text2, fontSize = 14.sp, lineHeight = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (narrow) Column(verticalArrangement = Arrangement.spacedBy(13.dp)) { cover(); identity() }
                    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(17.dp), verticalAlignment = Alignment.Top) {
                        cover(); Box(Modifier.weight(1f)) { identity() }
                    }
                }
            }
            if (book.intro.isNotBlank() || book.publisher.isNotBlank()) item("about") {
                Column(Modifier.fillMaxWidth().collectionPanel().padding(horizontal = 14.dp, vertical = 4.dp)) {
                    if (introExpanded) Column(Modifier.padding(horizontal = 2.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (book.intro.isNotBlank()) Text(book.intro, color = c.text, fontSize = 16.sp, lineHeight = 25.sp)
                        if (book.publisher.isNotBlank()) Text("出版社  ${book.publisher}", color = c.text2, fontSize = 14.sp)
                    }
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggleIntro).heightIn(min = 48.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(if (introExpanded) "收起书籍资料" else "展开书籍资料", Modifier.weight(1f), color = c.text, fontSize = 14.sp)
                        Text(if (introExpanded) "⌃" else "⌄", color = c.text2, fontSize = 18.sp)
                    }
                }
            }
            item("stats") {
                Row(Modifier.fillMaxWidth().collectionPanel().padding(vertical = 16.dp, horizontal = 17.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailMetric("我的进度", "${book.progress.toInt().coerceIn(0,100)}%", Modifier.weight(1f))
                    DetailMetric("篇幅", book.words.ifBlank { "未知" }, Modifier.weight(1f))
                    DetailMetric("章节", book.chapterCount.takeIf { it > 0 }?.toString() ?: "未知", Modifier.weight(1f))
                }
            }
            item("sections") { CollectionTabs(sections, section) { section = it } }
            when (section) {
                "contents" -> {
                    if (visibleNodes.isEmpty()) item("noToc") {
                        when {
                            isLoadingChapters -> Row(Modifier.fillMaxWidth().collectionPanel().padding(18.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, strokeWidth = 2.dp)
                                Text("正在读取目录…", color = c.text2, fontSize = 14.sp)
                            }
                            book.localFilePath == null && !privateBook && book.isRemoteBook -> CollectionEmpty(
                                "尚未下载正文", "此书的封面和阅读进度可离线查看。联网后，点击下方阅读按钮即可下载正文和目录。"
                            )
                            documentUnavailable -> CollectionEmpty("正文不可用", "文件可能已移动或损坏。可回到书架重新导入源文件，或检查书籍是否已下载。")
                            else -> CollectionEmpty("暂无目录", "可用底部的阅读按钮打开正文。")
                        }
                    }
                    items(visibleNodes, key = { "chapter:$it" }) { i ->
                        val ch = chaptersPreview[i]
                        val parent = i in parents
                        val isCollapsed = i !in expanded
                        Row(Modifier.fillMaxWidth().collectionPanel(16).clickable(enabled = !isPreparingBook || ch.isSectionOnly, role = Role.Button) {
                            if (ch.isSectionOnly && parent) toggleParent(i) else onStartRead(ch.chapterIndex.coerceAtLeast(0))
                        }.then(if (parent) Modifier.semantics { stateDescription = if (isCollapsed) "已收起" else "已展开" } else Modifier)
                            .heightIn(min = 48.dp).padding(start = (8 + ch.depth.coerceIn(0,3) * 12).dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (parent) CollectionIconButton(if (isCollapsed) "展开：${ch.title}" else "收起：${ch.title}", { toggleParent(i) }) {
                                Text(if (isCollapsed) "▸" else "▾", color = c.text2, fontSize = 15.sp)
                            }
                            Text(ch.title, Modifier.weight(1f).padding(vertical = 8.dp), color = c.text,
                                fontSize = if (ch.depth == 0) 16.sp else 14.sp, lineHeight = 23.sp,
                                fontWeight = if (parent) FontWeight.Medium else FontWeight.Normal)
                            if (ch.noteCount > 0) Text("${ch.noteCount} 条批注", color = c.text2, fontSize = 12.sp)
                        }
                    }
                }
                "journal" -> item("journal") {
                    Column(Modifier.fillMaxWidth().collectionPanel(24).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("本书阅读时长", color = c.text2, fontSize = 14.sp)
                        Text(formatBookDurationLong(bookStatSummary.bookLocalSeconds + bookStatSummary.bookWeReadSeconds),
                            color = c.text, fontFamily = VresoSans, fontSize = 26.sp)
                        Text("本机 ${formatBookDurationShort(bookStatSummary.bookLocalSeconds)} · 微信 ${formatBookDurationShort(bookStatSummary.bookWeReadSeconds)}",
                            color = c.text2, fontSize = 14.sp)
                        Text("我的划线 ${personalAnnotations.size} 条 · 其中 ${personalAnnotations.count { it.isFromWeRead }} 条来自微信读书",
                            color = c.text2, fontSize = 14.sp, lineHeight = 21.sp)
                        if (book.wereadBookId != null || book.wereadProgress > 0f) Text("微信读书进度 ${book.wereadProgress.toInt()}% · ${book.wereadSyncAt}", color = c.text2, fontSize = 13.sp)
                        HorizontalDivider(color = c.divider)
                        CollectionAction("从微信读书导入记录…", { if (privateBook) confirm = "records" else onOpenWeReadImport() }, filled = true)
                        if (!privateBook || book.wereadBookId != null) CollectionAction(if (isSyncing) "正在同步…" else "同步微信读书记录",
                            { if (privateBook) confirm = "sync" else onSyncWeRead() }, enabled = !isSyncing)
                    }
                }
                "rounds" -> {
                    item("roundHeading") {
                        Column(Modifier.fillMaxWidth().collectionPanel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            CollectionAction("发起一轮共读", onOpenStartCoRead, filled = true)
                            if (coReadAnnotations.isNotEmpty()) {
                                val matches = remember(coReadAnnotations, personalAnnotations) {
                                    coReadAnnotations.count { cr -> personalAnnotations.any { my -> my.isAnchored && my.chapterIndex == cr.chapterIndex &&
                                            rangesOverlap(cr.startOffset, cr.endOffset, my.startOffset, my.endOffset) } }
                                }
                                Text("${coReadAnnotations.size} 条共读想法 · ${matches} 处重叠划线", color = c.text2, fontSize = 13.sp)
                            }
                            if (coReadRounds.isEmpty()) Text("还没有共读记录。发起后，其他书友可以加入。", color = c.text2, fontSize = 14.sp)
                        }
                    }
                    items(coReadRounds, key = { "round:${it.id}" }) { round ->
                        val date = remember(round.startedAt, round.finishedAt) {
                            val f = SimpleDateFormat("yyyy.MM.dd", Locale.CHINA)
                            f.format(Date(round.startedAt)) + (round.finishedAt?.let { " 至 ${f.format(Date(it))}" } ?: " 发起")
                        }
                        Row(Modifier.fillMaxWidth().collectionPanel(20).clickable(role = Role.Button) { onOpenRoundDetail(round.id) }.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            DengyeUserAvatar(initial = round.initiatorInitial, fallbackColor = c.friend, localPath = round.initiatorLocalAvatarPath,
                                avatarUrl = round.initiatorAvatarUrl, size = 34.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${round.roundNumber}. ${round.title}", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Text("${if (round.isActive) "进行中" else "已结束"} · ${round.participants.size} 人 · ${round.noteCount} 条想法",
                                    color = c.text2, fontSize = 13.sp)
                                Text(date, color = c.text2, fontSize = 12.sp)
                            }
                            if (round.isActive && !round.hasMeJoined) CollectionAction("加入", { onJoinCoReadRound(round.id) }, filled = true)
                            else ChevronRightIcon(c.text2)
                        }
                    }
                }
            }
        }
        GlassPanel(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            radius = 32.dp, backdrop = backdrop, strong = true) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            CollectionIconButton("返回", onBack) { BackIcon(c.text, 21.dp) }
            Text(if (privateBook) "本机藏书" else "书目详情", Modifier.weight(1f), color = c.text2,
                fontSize = 14.sp, textAlign = TextAlign.Center)
            Box {
                CollectionIconButton("更多书目操作", { more = true }) { MoreDotsIcon(c.text, size = 22.dp) }
                DropdownMenu(more, { more = false }, containerColor = c.bgSolid) {
                    if (book.inShelf || isHiddenFromShelf) DropdownMenuItem(
                        text = { Text(if (isHiddenFromShelf) "恢复在书架显示" else "隐藏这本书", color = c.text) },
                        onClick = { more = false; onToggleHideBook() })
                    DropdownMenuItem(text = { Text("在线查找书目信息…", color = c.text) },
                        onClick = { more = false; if (privateBook) confirm = "metadata" else onOpenScraper() })
                    if (privateBook || isAdmin) DropdownMenuItem(text = { Text(if (privateBook) "编辑本地书目" else "管理书目", color = c.text) },
                        onClick = { more = false; onOpenAdminManage() })
                }
            }
        }
        }
        GlassPanel(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            radius = 34.dp, backdrop = backdrop, strong = true) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CollectionAction(if (book.inShelf) "已在书架" else "加入书架",
                { if (book.inShelf) confirm = "remove" else onToggleShelf() }, Modifier.weight(1f), filled = true)
            CollectionAction(when {
                isPreparingBook -> "正在准备正文…"
                book.progress >= 100 -> "重读此书"
                book.progress > 0 -> "继续阅读"
                else -> "开始阅读"
            }, { onStartRead(if (book.progress >= 100f) 0 else null) }, Modifier.weight(1.25f),
                primary = true, enabled = !isPreparingBook)
        }
        }
    }
    val action = confirm
    if (action != null) {
        val removal = action == "remove"
        AlertDialog(onDismissRequest = { confirm = null }, containerColor = c.bgSolid,
            title = { Text(if (removal) "从书架移除？" else "连接微信读书？", color = c.text) },
            text = { Text(when (action) {
                "remove" -> "此操作仅从书架移除《${book.title}》，不会删除文件或阅读记录。"
                "metadata" -> "将用书名查询在线书目；不会上传这本书的文件。"
                else -> "将查询微信读书并把匹配的阅读记录导入本机；不会把本机书籍上传到书库。"
            }, color = c.text2, lineHeight = 23.sp) },
            dismissButton = { CollectionAction("取消", { confirm = null }) },
            confirmButton = { CollectionAction(if (removal) "移出书架" else "继续", {
                confirm = null
                when (action) { "remove" -> onToggleShelf(); "metadata" -> onOpenScraper(); "records" -> onOpenWeReadImport(); "sync" -> onSyncWeRead() }
            }, filled = true) })
    }
}

@Composable
private fun DetailMetric(label: String, value: String, modifier: Modifier) {
    val c = LocalDengyeColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = c.text2, fontSize = 12.sp)
        Text(value, color = c.text, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 23.sp)
    }
}

/**
 * TMDB 式微信读书书城元数据与高清封面刮削毛玻璃面板
 */
@Composable
fun BookMetadataScraperSheet(
    visible: Boolean,
    initialQuery: String,
    isWeReadConnected: Boolean,
    hasExistingCover: Boolean,
    hasExistingIntro: Boolean,
    results: List<WeReadSearchBook>,
    isSearching: Boolean,
    applyingBookId: String?,
    errorMessage: String?,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onApply: (WeReadSearchBook, MetadataScrapeOptions) -> Unit,
    onOpenWeReadConfig: () -> Unit
) {
    if (!visible) return
    val c = LocalDengyeColors.current
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var fields by rememberSaveable { mutableStateOf(false) }
    var optCover by rememberSaveable { mutableStateOf(!hasExistingCover) }
    var optIntro by rememberSaveable { mutableStateOf(!hasExistingIntro) }
    var optTitle by rememberSaveable { mutableStateOf(true) }
    var optAuthor by rememberSaveable { mutableStateOf(true) }
    var optPublisher by rememberSaveable { mutableStateOf(true) }
    var optBind by rememberSaveable { mutableStateOf(true) }
    var limit by remember(results) { mutableStateOf(6) }
    val chosen = listOf("书名" to optTitle, "作者与译者" to optAuthor, "出版社" to optPublisher,
        "封面" to optCover, "简介" to optIntro, "关联微信读书" to optBind).filter { it.second }.map { it.first }
    GlassOverlaySheet(true, "查找在线书目", hazeState, onDismiss) {
        if (!isWeReadConnected) {
            CollectionEmpty("需要连接微信读书", "配置微信读书 API Key 后，才能查找其他版本的书目资料。") {
                CollectionAction("去配置", onOpenWeReadConfig, primary = true)
            }
        } else {
            CollectionSearch(query, "输入书名或作者", onSubmit = {
                if (!isSearching && applyingBookId == null && query.isNotBlank()) onSearch(query.trim())
            }) { query = it }
            CollectionAction(if (isSearching) "正在查找…" else "查找版本", { onSearch(query.trim()) },
                Modifier.fillMaxWidth(), primary = true, enabled = !isSearching && applyingBookId == null && query.isNotBlank())
            HorizontalDivider(color = c.divider, thickness = .5.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("应用到这本书", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(chosen.joinToString("、").ifBlank { "尚未选择字段" }, color = c.text2, fontSize = 13.sp)
                }
                CollectionAction(if (fields) "收起" else "更改", { fields = !fields })
            }
            if (fields) {
                MetadataToggle("书名", optTitle) { optTitle = it }
                MetadataToggle("作者与译者", optAuthor) { optAuthor = it }
                MetadataToggle("出版社", optPublisher) { optPublisher = it }
                MetadataToggle("封面", optCover) { optCover = it }
                MetadataToggle("简介", optIntro) { optIntro = it }
                MetadataToggle("关联微信读书", optBind) { optBind = it }
            }
            if (hasExistingCover || hasExistingIntro) Text("已有封面与简介默认保留。", color = c.text2, fontSize = 13.sp)
            HorizontalDivider(color = c.divider, thickness = .5.dp)
            when {
                isSearching -> LookupProgress("正在查询书目")
                !errorMessage.isNullOrBlank() -> Text(errorMessage, color = c.text2, fontSize = 14.sp)
                results.isEmpty() -> Text("检索后可查看候选版本，并选择应用哪些信息。", color = c.text2, fontSize = 14.sp)
            }
            if (!isSearching && results.isNotEmpty()) {
                Text("「${initialQuery}」的版本 · ${results.size}", color = c.text2, fontSize = 13.sp)
                results.take(limit).forEach { result ->
                    val byline = listOf(result.author, result.translator.takeIf(String::isNotBlank)?.let { "${it} 译" }.orEmpty(), result.publisher)
                        .filter(String::isNotBlank).joinToString(" · ")
                    VersionRow(result.title, byline, result.cover, result.intro, if (applyingBookId == result.bookId) "应用中…" else "应用",
                        applyingBookId == null && chosen.isNotEmpty()) {
                        onApply(result, MetadataScrapeOptions(applyTitle = optTitle, applyAuthor = optAuthor,
                            applyPublisher = optPublisher, applyIntro = optIntro, applyCover = optCover, bindWeReadId = optBind))
                    }
                }
                if (results.size > limit) CollectionAction("再显示 6 个版本", { limit += 6 })
            }
        }
    }
}

@Composable
private fun MetadataToggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    val c = LocalDengyeColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = c.text, fontSize = 15.sp)
        com.readingtogether.reader.ui.components.MacSwitch(checked, { change(!checked) })
    }
}

@Composable
private fun LookupProgress(label: String) {
    val c = LocalDengyeColors.current
    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
        Text(label, color = c.text2, fontSize = 14.sp)
    }
}

@Composable
private fun VersionRow(title: String, byline: String, cover: String, summary: String, action: String, enabled: Boolean, run: () -> Unit) {
    val c = LocalDengyeColors.current
    var thumb by remember(cover) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(cover) { if (cover.isNotBlank()) thumb = WeReadClient.loadThumbnailBitmap(cover) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(45.dp).aspectRatio(.69f).clip(RoundedCornerShape(3.dp)).background(c.chipBg), contentAlignment = Alignment.Center) {
            thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                ?: Text(title.take(1), color = c.text2, fontFamily = VresoSans, fontSize = 17.sp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title.ifBlank { "未命名书目" }, color = c.text, fontFamily = VresoSans, fontSize = 16.sp, lineHeight = 21.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (byline.isNotBlank()) Text(byline, color = c.text2, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (summary.isNotBlank()) Text(summary, color = c.text2, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        CollectionAction(action, run, enabled = enabled)
    }
    HorizontalDivider(color = c.divider, thickness = .5.dp)
}

/**
 * 发起新一轮共读弹窗（任意用户均可发起，发起后在书封显示并供其他书友加入）
 */
@Composable
fun StartCoReadSheet(
    visible: Boolean,
    bookTitle: String,
    nextRoundNumber: Int,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onConfirm: (title: String) -> Unit
) {
    val colors = LocalDengyeColors.current
    var title by rememberSaveable(visible, bookTitle, nextRoundNumber) { mutableStateOf("第 ${nextRoundNumber} 次共读") }

    GlassOverlaySheet(visible = visible, title = "发起共读", hazeState = hazeState, onDismiss = onDismiss) {
        Text(bookTitle, color = colors.text, fontFamily = VresoSans, fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
        Text("其他书友能看到这轮共读并加入。", color = colors.text2, fontSize = 14.sp, lineHeight = 21.sp)
        SheetField("共读名称", title, "输入本轮共读名称", { title = it })
        CollectionAction("发起共读", { onConfirm(title.trim()) }, Modifier.fillMaxWidth(), primary = true, enabled = title.isNotBlank())
    }
}

private fun formatBookDurationLong(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    if (safe == 0L) return "0 分钟"
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    return when {
        h > 0L && m > 0L -> "${h}h ${m}m"
        h > 0L -> "${h} 小时"
        m > 0L -> "$m 分钟"
        else -> "${safe} 秒"
    }
}

private fun formatBookDurationShort(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    return when {
        safe >= 3600L -> String.format(Locale.US, "%.1fh", safe / 3600f)
        safe >= 60L -> "${safe / 60L}m"
        else -> "${safe}s"
    }
}

/**
 * 按书名匹配导入微信读书历史阅读记录（读时 / 进度 / 划线 / 想法，含已读完书籍）
 */
@Composable
fun WeReadRecordImportSheet(
    visible: Boolean,
    initialQuery: String,
    isWeReadConnected: Boolean,
    isLoading: Boolean,
    importingId: String?,
    shelfCandidates: List<WeReadShelfBook>,
    storeCandidates: List<WeReadSearchBook>,
    errorMessage: String?,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onFilterQuery: (String) -> Unit,
    onSearchStore: (String) -> Unit,
    onImport: (wereadBookId: String, finishReading: Int) -> Unit,
    onOpenWeReadConfig: () -> Unit
) {
    if (!visible) return
    val c = LocalDengyeColors.current
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var source by rememberSaveable { mutableStateOf("shelf") }
    var storeQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var limit by remember(source, shelfCandidates, storeCandidates) { mutableStateOf(8) }
    GlassOverlaySheet(true, "导入微信读书记录", hazeState, onDismiss) {
        if (!isWeReadConnected) {
            CollectionEmpty("需要连接微信读书", "配置 API Key 后，选择匹配的版本，将读时、进度、划线和想法导入这本书。") {
                CollectionAction("去配置", onOpenWeReadConfig, primary = true)
            }
        } else {
            Text("先确认书名、作者与版本。历史记录仅从微信读书导入。", color = c.text2, fontSize = 14.sp, lineHeight = 21.sp)
            val searchStore = {
                if (query.isNotBlank() && !isLoading && importingId == null) {
                    storeQuery = query.trim(); onSearchStore(query.trim())
                }
            }
            CollectionSearch(query, "按书名或作者筛选", onSubmit = { if (source == "store") searchStore() }) { query = it; onFilterQuery(it) }
            CollectionTabs(listOf("shelf" to "我的微信书架", "store" to "查询书城"), source) { source = it }
            if (source == "store") CollectionAction("在微信书城查询", searchStore, Modifier.fillMaxWidth(),
                primary = true, enabled = query.isNotBlank() && !isLoading && importingId == null)
            if (isLoading) LookupProgress("正在获取微信读书记录…")
            else {
                if (!errorMessage.isNullOrBlank()) Text(errorMessage, color = c.text2, fontSize = 14.sp)
                if (source == "shelf") {
                    if (shelfCandidates.isEmpty()) Text("书架中没有匹配版本。可修改关键词或切换到「查询书城」。", color = c.text2, fontSize = 14.sp)
                    shelfCandidates.take(limit).forEach { candidate ->
                        VersionRow(candidate.title, candidate.author, candidate.cover, if (candidate.finishReading != 0) "已读完" else "在读",
                            if (importingId == candidate.bookId) "导入中…" else "导入", importingId == null) {
                            onImport(candidate.bookId, candidate.finishReading)
                        }
                    }
                } else {
                    if (storeCandidates.isEmpty()) Text(if (storeQuery == null) "输入书名，从微信书城查找对应版本。" else "本次查询未找到对应版本，可以换个关键词。", color = c.text2, fontSize = 14.sp)
                    else storeQuery?.let { Text("「$it」的匹配版本", color = c.text2, fontSize = 13.sp) }
                    storeCandidates.take(limit).forEach { candidate ->
                        VersionRow(candidate.title, listOf(candidate.author, candidate.translator.takeIf(String::isNotBlank)?.let { "${it} 译" }.orEmpty())
                            .filter(String::isNotBlank).joinToString(" · "), candidate.cover, candidate.publisher,
                            if (importingId == candidate.bookId) "导入中…" else "导入", importingId == null) {
                            onImport(candidate.bookId, 0)
                        }
                    }
                }
                if ((if (source == "shelf") shelfCandidates.size else storeCandidates.size) > limit)
                    CollectionAction("显示更多版本", { limit += 8 })
            }
        }
    }
}
