package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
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
import com.readingtogether.reader.data.BookReview
import com.readingtogether.reader.data.BookReviewPage
import com.readingtogether.reader.data.ReviewKind
import com.readingtogether.reader.data.ChapterPreview
import com.readingtogether.reader.data.BookReadingStatSummary
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.CoReadRound
import com.readingtogether.reader.data.MetadataScrapeOptions
import com.readingtogether.reader.data.WeReadClient
import com.readingtogether.reader.data.WeReadSearchBook
import com.readingtogether.reader.data.WeReadShelfBook
import com.readingtogether.reader.data.rangesOverlap
import com.readingtogether.reader.ui.components.AmbientBackdrop
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.GlassPanel
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiHorizontalDivider
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.basic.MochiSurface
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiPageMenuHost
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
    canEditMetadata: Boolean = false,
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
    onReadAt: (Int, Int) -> Unit = { index, _ -> onStartRead(index) },
    isPreparingBook: Boolean = false,
    documentUnavailable: Boolean = false,
    isLoadingChapters: Boolean = false,
    bookStatsReady: Boolean = false,
    bookStatsSourceLabel: String? = null,
    reviewScopeIdentity: String? = null,
    reviewPage: BookReviewPage? = null,
    reviewKind: ReviewKind? = null,
    reviewLoading: Boolean = false,
    reviewError: String? = null,
    reviewsUnsupported: Boolean = false,
    reviewsCanWrite: Boolean = false,
    onRefreshReviews: () -> Unit = {},
    onLoadMoreReviews: () -> Unit = {},
    onSelectReviewKind: (ReviewKind?) -> Unit = {},
    onSaveReview: suspend (String?, ReviewKind, String, String) -> Result<Unit> = { _, _, _, _ ->
        Result.failure(IllegalStateException("书评功能暂不可用"))
    },
    onDeleteReview: suspend (String) -> Result<Unit> = {
        Result.failure(IllegalStateException("书评功能暂不可用"))
    },
    onReviewLogin: () -> Unit = {}
) {
    val c = LocalDengyeColors.current
    val privateBook = book.isPrivateImport
    val sections = listOf("contents" to "目录", "journal" to "阅读记录", "reviews" to "书评") +
        if (privateBook) emptyList() else listOf("rounds" to "共读")
    var section by rememberSaveable(book.id) { mutableStateOf("contents") }
    var openedReviewId by rememberSaveable(book.id, reviewScopeIdentity) { mutableStateOf<String?>(null) }
    var editingReviewId by rememberSaveable(book.id, reviewScopeIdentity) { mutableStateOf<String?>(null) }
    var editingReviewKind by rememberSaveable(book.id, reviewScopeIdentity) { mutableStateOf<String?>(null) }
    var reviewSnapshot by remember(book.id, reviewScopeIdentity) { mutableStateOf<BookReview?>(null) }
    val openedReview = reviewPage?.reviews?.firstOrNull { it.id == openedReviewId }
        ?: reviewSnapshot?.takeIf { it.id == openedReviewId }
    val editingReview = reviewPage?.reviews?.firstOrNull { it.id == editingReviewId }
        ?: reviewSnapshot?.takeIf { it.id == editingReviewId }
    val beginReview: (ReviewKind, BookReview?) -> Unit = { kind, review ->
        openedReviewId = null
        reviewSnapshot = review
        editingReviewId = review?.id
        editingReviewKind = kind.name
    }
    LaunchedEffect(book.id, section, reviewScopeIdentity) {
        if (section == "reviews" && reviewPage == null && !reviewLoading && reviewError == null && !reviewsUnsupported) onRefreshReviews()
    }
    var more by remember(book.id) { mutableStateOf(false) }
    var confirm by rememberSaveable(book.id) { mutableStateOf<String?>(null) }
    // Every parent starts closed. Reopening a parent preserves its nested expansion choices.
    // An ArrayList of integer row indexes survives device recreation via rememberSaveable.
    var expanded by rememberSaveable(book.id) { mutableStateOf(arrayListOf<Int>()) }
    val toggleParent: (Int) -> Unit = { index ->
        expanded = ArrayList(if (index in expanded) expanded.filterNot { it == index } else expanded + index)
    }
    val backdrop = rememberMochiBackdrop(c.bg)
    val activeEntry = remember(chaptersPreview, book.currentChapter, book.currentCharOffset) {
        chaptersPreview.indices.filter { i ->
            val node = chaptersPreview[i]
            !node.isSectionOnly && node.chapterIndex == book.currentChapter && node.charOffset <= book.currentCharOffset
        }.maxByOrNull { chaptersPreview[it].charOffset }
    }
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
    val reviewModalVisible = openedReviewId != null || editingReviewKind != null
    // The review windows are siblings of the detail content. Keep TalkBack focus
    // inside the active modal, instead of announcing the dimmed cards behind it.
    MochiPageMenuHost(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
        .then(if (reviewModalVisible) Modifier.clearAndSetSemantics { } else Modifier)) {
        Box(Modifier.fillMaxSize().mochiBackdropSource(backdrop)) {
        AmbientBackdrop()
        LazyColumn(
            Modifier.fillMaxSize().testTag("book-detail-content"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 65.dp, bottom = 86.dp)
        ) {
            item("book") {
                DetailHeroCard(book, introExpanded, onToggleIntro)
            }
            item("stats") {
                if (isHiddenFromShelf) {
                    Text("隐藏阅读 · 进度 ${book.progress.toInt()}% · 不计入时长和记录",
                        modifier = Modifier.padding(top = 10.dp, bottom = 15.dp), color = c.text2, fontSize = 13.sp)
                } else DetailReadingSummary(book, bookStatSummary, bookStatsReady, bookStatsSourceLabel,
                    Modifier.padding(top = 10.dp, bottom = 15.dp))
            }
            item("sections") { DetailSectionTabs(sections, section) { section = it } }
            when (section) {
                "contents" -> {
                    if (visibleNodes.isEmpty()) item("noToc") {
                        DetailPaperSection(bottom = true) {
                            when {
                                isLoadingChapters -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    CircularProgressIndicator(Modifier.size(16.dp), color = c.accent, strokeWidth = 1.8.dp)
                                    Text("正在读取目录…", color = c.text2, fontSize = 13.sp)
                                }
                                book.localFilePath == null && !privateBook && book.isRemoteBook -> DetailEmptyContents(
                                    "尚未下载正文", "封面和阅读进度可离线查看。联网后，点击阅读即可下载正文与目录。"
                                )
                                documentUnavailable -> DetailEmptyContents("正文不可用", "文件可能已移动或损坏。可重新导入原文件，或联网重新下载。")
                                else -> DetailEmptyContents("暂无目录", "点击下方阅读按钮即可打开正文。")
                            }
                        }
                    }
                    if (visibleNodes.isNotEmpty()) item("contents-label") {
                        Row(Modifier.fillMaxWidth().background(c.bgSolid).padding(start = 18.dp, end = 18.dp, top = 9.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("${chaptersPreview.count { !it.isSectionOnly }} 章", Modifier.weight(1f), color = c.text2, fontSize = 12.sp,
                                fontWeight = FontWeight.Medium)
                            if (parents.isNotEmpty()) Text("分级目录", color = c.text3, fontSize = 12.sp)
                        }
                    }
                    items(visibleNodes, key = { "chapter:$it" }) { i ->
                        val chapter = chaptersPreview[i]
                        val parent = i in parents
                        val collapsed = i !in expanded
                        val active = book.progress > 0f && i == activeEntry
                        DetailPaperSection(bottom = i == visibleNodes.lastOrNull()) {
                            DetailTocRow(index = i, chapter = chapter, parent = parent, collapsed = collapsed,
                                active = active, enabled = !isPreparingBook, onToggle = { toggleParent(i) },
                                onRead = { onReadAt(chapter.chapterIndex.coerceAtLeast(0), chapter.charOffset) },
                                showRule = i != visibleNodes.lastOrNull())
                        }
                    }
                }
                "journal" -> item("journal") {
                    DetailPaperSection(bottom = true) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("我的划线 ${personalAnnotations.size} 条 · 其中 ${personalAnnotations.count { it.isFromWeRead }} 条来自微信读书",
                                color = c.text2, fontSize = 13.sp, lineHeight = 20.sp)
                            if (book.wereadBookId != null || book.wereadProgress > 0f) Text("微信读书进度 ${book.wereadProgress.toInt()}% · ${book.wereadSyncAt}", color = c.text2, fontSize = 13.sp)
                            HorizontalDivider(Modifier.padding(top = 6.dp), color = c.divider)
                            DetailInlineAction("从微信读书导入记录…", { if (privateBook) confirm = "records" else onOpenWeReadImport() })
                            if (!privateBook || book.wereadBookId != null) {
                                HorizontalDivider(color = c.divider)
                                DetailInlineAction(if (isSyncing) "正在同步…" else "同步微信读书记录",
                                    { if (privateBook) confirm = "sync" else onSyncWeRead() }, enabled = !isSyncing)
                            }
                        }
                    }
                }
                "reviews" -> bookReviewItems(
                    book = book, page = reviewPage, selectedKind = reviewKind,
                    loading = reviewLoading, error = reviewError,
                    unsupported = reviewsUnsupported, canWrite = reviewsCanWrite,
                    onSelectKind = onSelectReviewKind, onRefresh = onRefreshReviews,
                    onLoadMore = onLoadMoreReviews, onLogin = onReviewLogin,
                    onCompose = { beginReview(it, null) },
                    onOpen = { review -> reviewSnapshot = review; openedReviewId = review.id }
                )
                "rounds" -> {
                    item("roundHeading") {
                        DetailPaperSection(bottom = coReadRounds.isEmpty()) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                DetailInlineAction("发起一轮共读", onOpenStartCoRead)
                                if (coReadAnnotations.isNotEmpty()) {
                                    val matches = remember(coReadAnnotations, personalAnnotations) {
                                        coReadAnnotations.count { cr -> personalAnnotations.any { my -> my.isAnchored && my.chapterIndex == cr.chapterIndex &&
                                                rangesOverlap(cr.startOffset, cr.endOffset, my.startOffset, my.endOffset) } }
                                    }
                                    Text("${coReadAnnotations.size} 条共读想法 · ${matches} 处重叠划线", color = c.text2, fontSize = 13.sp)
                                }
                                if (coReadRounds.isEmpty()) Text("还没有共读记录。发起后，其他书友可以加入。", color = c.text2,
                                    modifier = Modifier.padding(bottom = 10.dp), fontSize = 13.sp, lineHeight = 19.sp)
                                else HorizontalDivider(color = c.divider)
                            }
                        }
                    }
                    items(coReadRounds, key = { "round:${it.id}" }) { round ->
                        val date = remember(round.startedAt, round.finishedAt) {
                            val f = SimpleDateFormat("yyyy.MM.dd", Locale.CHINA)
                            f.format(Date(round.startedAt)) + (round.finishedAt?.let { " 至 ${f.format(Date(it))}" } ?: " 发起")
                        }
                        DetailPaperSection(bottom = round.id == coReadRounds.lastOrNull()?.id) {
                            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenRoundDetail(round.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                DengyeUserAvatar(initial = round.initiatorInitial, fallbackColor = c.friend, localPath = round.initiatorLocalAvatarPath,
                                    avatarUrl = round.initiatorAvatarUrl, size = 32.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("${round.roundNumber}. ${round.title}", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    Text("${if (round.isActive) "进行中" else "已结束"} · ${round.participants.size} 人 · ${round.noteCount} 条想法",
                                        color = c.text2, fontSize = 12.sp)
                                    Text(date, color = c.text3, fontSize = 11.sp)
                                }
                                if (round.isActive && !round.hasMeJoined) DetailFooterAction("加入", { onJoinCoReadRound(round.id) }, primary = false)
                                else ChevronRightIcon(c.text2, size = 14.dp)
                            }
                            if (round.id != coReadRounds.lastOrNull()?.id) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.divider)
                        }
                    }
                }
            }
        }
        }
        // Individual floating glass controls keep the navigation balanced without a full-width
        // oversized capsule. Each samples the same scrolling page, not another glass control.
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            GlassPanel(Modifier.size(44.dp), radius = 22.dp, backdrop = backdrop, strong = true) {
                DetailGlassIcon("返回", onBack) { BackIcon(c.text, 19.dp) }
            }
            GlassPanel(radius = 20.dp, backdrop = backdrop, strong = true) {
                Text(if (privateBook) "本机藏书" else "书目详情", Modifier.padding(horizontal = 20.dp, vertical = 11.dp),
                    color = c.text, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }
            val menuActions = buildList<Pair<MochiItem, () -> Unit>> {
                if (book.inShelf || isHiddenFromShelf) add(MochiItem(if (isHiddenFromShelf) "恢复在书架显示" else "隐藏这本书") to onToggleHideBook)
                add(MochiItem("在线查找书目信息…") to { if (privateBook) confirm = "metadata" else onOpenScraper() })
                if (privateBook || canEditMetadata) add(MochiItem(if (privateBook) "编辑本地书目" else "编辑书目") to onOpenAdminManage)
            }
            GlassPanel(Modifier.size(44.dp), radius = 22.dp, backdrop = backdrop, strong = true) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CollectionMenu("更多书目操作", more, { more = it }, menuActions.map { it.first }, { index ->
                        more = false
                        menuActions.getOrNull(index)?.second?.invoke()
                    }) { MoreDotsIcon(c.text, size = 19.dp) }
                }
            }
        }
        GlassPanel(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
            radius = 25.dp, backdrop = backdrop, strong = true) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DetailFooterAction(if (book.inShelf) "已在书架" else "加入书架",
                { if (book.inShelf) confirm = "remove" else onToggleShelf() }, Modifier.weight(1f), primary = false)
            DetailFooterAction(when {
                isPreparingBook -> "正在准备正文…"
                book.progress >= 100 -> "重读此书"
                book.progress > 0 -> "继续阅读"
                else -> "开始阅读"
            }, { onStartRead(if (book.progress >= 100f) 0 else null) }, Modifier.weight(1.25f),
                primary = true, enabled = !isPreparingBook)
        }
        }
    }
    if (openedReviewId != null) {
        BookReviewReadSheet(
            book = book, review = openedReview, canWrite = reviewsCanWrite,
            onDismiss = { openedReviewId = null },
            onEdit = { review -> beginReview(review.kind, review) },
            onDelete = onDeleteReview
        )
    }
    editingReviewKind?.let { key ->
        ReviewKind.entries.firstOrNull { it.name == key }?.let { kind ->
            BookReviewEditorSheet(
                book = book, kind = kind, editingId = editingReviewId, initialReview = editingReview,
                onDismiss = { editingReviewKind = null; editingReviewId = null; reviewSnapshot = null },
                onSave = onSaveReview
            )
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

/** One designed book card: a printed jacket, a clear masthead, and a full-width excerpt. */
@Composable
private fun DetailHeroCard(book: BookItem, introExpanded: Boolean, onToggleIntro: () -> Unit) {
    val c = LocalDengyeColors.current
    val shape = RoundedCornerShape(22.dp)
    val tintedPaper = lerp(c.bgSolid, book.bgTop, if (c.isDark) .07f else .035f)
    MochiSurface(modifier = Modifier.fillMaxWidth().border(.7.dp, c.glassBorder.copy(alpha = if (c.isDark) .15f else .09f), shape),
        shape = shape, color = c.bgSolid, contentColor = c.text) {
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(tintedPaper, c.bgSolid))).padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val narrow = maxWidth < 240.dp || LocalDensity.current.fontScale > 1.4f
                val cover: @Composable () -> Unit = {
                    LiteraryBookCover(book, titleSize = 15.sp, showAuthor = false, showKicker = false, showCoreadBadge = false,
                        modifier = Modifier.width(if (narrow) 104.dp else (maxWidth * .36f).coerceIn(92.dp, 128.dp)).aspectRatio(2f / 3f))
                }
                val identity: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        val edition = listOf(book.category, book.format).filter(String::isNotBlank).joinToString(" · ")
                        if (edition.isNotBlank()) {
                            MochiSurface(shape = RoundedCornerShape(50), color = c.chipBg, contentColor = c.text2) {
                                Text(edition, Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    color = c.text2, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        Text(book.title, Modifier.semantics { heading() }, color = c.text, fontFamily = VresoSans,
                            fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-.35).sp, fontWeight = FontWeight.SemiBold)
                        val byline = listOf(book.author, book.translator.takeIf(String::isNotBlank)?.let { "${it} 译" }.orEmpty())
                            .filter(String::isNotBlank).joinToString(" / ")
                        if (byline.isNotEmpty()) Text(byline, color = c.text, fontSize = 14.sp, lineHeight = 20.sp)
                        if (book.publisher.isNotBlank()) Text(book.publisher, color = c.text3, fontSize = 12.sp, lineHeight = 18.sp)
                        if (book.isPrivateImport) Text("仅本机 · 私人藏书", color = c.accent, fontSize = 11.sp, lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium)
                    }
                }
                if (narrow) Column(verticalArrangement = Arrangement.spacedBy(11.dp)) { cover(); identity() }
                else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    cover(); Box(Modifier.weight(1f)) { identity() }
                }
            }
            if (book.intro.isNotBlank()) {
                MochiHorizontalDivider(thickness = .5.dp, color = c.divider)
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("关于本书", Modifier.weight(1f), color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp)
                    Row(Modifier.clickable(role = Role.Button, onClick = onToggleIntro).heightIn(min = 44.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (introExpanded) "收起书籍资料" else "展开书籍资料", color = c.accent, fontSize = 12.sp,
                            lineHeight = 17.sp, fontWeight = FontWeight.Medium)
                        ChevronRightIcon(c.accent, size = 13.dp, modifier = Modifier.rotate(if (introExpanded) -90f else 90f))
                    }
                }
                Text(book.intro, color = c.text2, fontSize = 14.sp, lineHeight = 22.sp,
                    maxLines = if (introExpanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The facts and measured reading time share one compact editorial card. */
@Composable
private fun DetailReadingSummary(
    book: BookItem, summary: BookReadingStatSummary, statsReady: Boolean, sourceLabel: String?, modifier: Modifier = Modifier
) {
    val c = LocalDengyeColors.current
    val progress = if (book.progress.isFinite()) book.progress.coerceIn(0f, 100f) else 0f
    val shape = RoundedCornerShape(18.dp)
    MochiSurface(modifier = modifier.fillMaxWidth().border(.7.dp, c.glassBorder.copy(alpha = if (c.isDark) .13f else .08f), shape),
        shape = shape, color = c.bgSolid, contentColor = c.text) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1.2f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("我的进度", color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    MochiProgressRing(progress = progress / 100f, size = 18.dp, strokeWidth = 2.2.dp, color = c.accent, trackColor = c.track)
                    Text("${progress.toInt()}%", color = if (progress > 0f) c.accent else c.text, fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp, lineHeight = 23.sp)
                }
            }
            Box(Modifier.width(.5.dp).height(30.dp).background(c.divider))
            DetailMetric("篇幅", book.words.ifBlank { "未知" }, Modifier.weight(1.05f))
            Box(Modifier.width(.5.dp).height(30.dp).background(c.divider))
            DetailMetric("章节", book.chapterCount.takeIf { it > 0 }?.toString() ?: "未知", Modifier.weight(.63f))
        }
        MochiHorizontalDivider(thickness = .5.dp, color = c.divider)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DetailDuration("本机阅读", summary.deviceSeconds, statsReady,
                Modifier.weight(1f), "detail-reading-duration")
            Box(Modifier.width(.5.dp).height(32.dp).background(c.divider))
            DetailDuration("微信读书", summary.bookWeReadSeconds, statsReady,
                Modifier.weight(1f), "detail-weread-duration")
        }
        if (!statsReady && sourceLabel == "读取失败") {
            Text("暂时无法读取本书的统计", color = c.text3, fontSize = 12.sp)
        }
        }
    }
}

@Composable
private fun DetailMetric(label: String, value: String, modifier: Modifier) {
    val c = LocalDengyeColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
        Text(value, color = c.text, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 23.sp)
    }
}

@Composable
private fun DetailSectionTabs(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val c = LocalDengyeColors.current
    val density = LocalDensity.current
    val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(c.bgSolid).padding(start = 13.dp, end = 13.dp, top = 13.dp, bottom = 7.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth.value / options.size >= 64 * density.fontScale) {
                MochiSegmentedControl(selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0),
                    onSelect = { options.getOrNull(it)?.let { entry -> onSelect(entry.first) } },
                    items = remember(options) { options.map { it.second }.toImmutableList() }, modifier = Modifier.fillMaxWidth(),
                    colors = MochiSegmentedDefaults.colors(track = c.chipBg,
                        thumb = if (c.isDark) lerp(c.bgSolid, c.text, .12f) else c.bgSolid,
                        selectedContent = c.text, content = c.text2, shadow = Color.Black.copy(alpha = if (c.isDark) .20f else .10f)),
                    behavior = MochiSegmentedDefaults.behavior(height = (42 + 12 * (density.fontScale - 1f).coerceIn(0f, 2f)).dp,
                        segmentPadding = 7.dp, gel = .86f, trail = .75f, pressScale = 1.10f))
            } else {
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    options.chunked(2).forEach { group ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            group.forEach { (key, label) ->
                                val active = key == selected
                                val tile = RoundedCornerShape(12.dp)
                                Box(Modifier.weight(1f).clip(tile).background(if (active) c.bgSolid else c.chipBg)
                                    .then(if (active) Modifier.border(.7.dp, c.glassBorder, tile) else Modifier)
                                    .selectable(active, role = Role.Tab) { onSelect(key) }
                                    .heightIn(min = 44.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center) {
                                    Text(label, color = if (active) c.text else c.text2, fontSize = 14.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Every list item shares its neighbours' paper: only the group's outer corners are rounded. */
@Composable
internal fun DetailPaperSection(bottom: Boolean, content: @Composable () -> Unit) {
    val c = LocalDengyeColors.current
    Column(Modifier.fillMaxWidth().then(if (bottom) Modifier.clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)) else Modifier)
        .background(c.bgSolid)) { content() }
}

@Composable
private fun DetailTocRow(index: Int, chapter: ChapterPreview, parent: Boolean, collapsed: Boolean, active: Boolean,
                         enabled: Boolean, onToggle: () -> Unit, onRead: () -> Unit, showRule: Boolean) {
    val c = LocalDengyeColors.current
    val depth = chapter.depth.coerceIn(0, 4)
    val indent = (16 + depth * 13).dp
    val disclosure = (if (collapsed) "展开：" else "收起：") + chapter.title
    val sectionOnly = chapter.isSectionOnly && parent
    val guide = c.divider.copy(alpha = if (c.isDark) .18f else .13f)
    Row(Modifier.fillMaxWidth().testTag("detail-toc-row-$index")
        .background(if (active) c.accent.copy(alpha = if (c.isDark) .095f else .045f) else Color.Transparent)
        .drawBehind {
            // Thin continuation guides occupy only the indentation gutter, not the text column.
            for (level in 0 until depth) {
                val x = (10 + level * 13).dp.toPx()
                drawLine(guide, Offset(x, 0f), Offset(x, size.height), strokeWidth = .7.dp.toPx())
            }
            if (active) {
                val x = (10 + depth * 13).dp.toPx()
                drawLine(c.accent, Offset(x, size.height * .29f), Offset(x, size.height * .71f), strokeWidth = 2.dp.toPx())
            }
            if (showRule) drawLine(c.divider.copy(alpha = .08f), Offset(indent.toPx(), size.height - .5.dp.toPx()),
                Offset(size.width - 12.dp.toPx(), size.height - .5.dp.toPx()), strokeWidth = .5.dp.toPx())
        }
        .then(if (sectionOnly) Modifier.clickable(role = Role.Button, onClick = onToggle).semantics {
            contentDescription = disclosure
            stateDescription = if (collapsed) "已收起" else "已展开"
        } else Modifier)
        .heightIn(min = 44.dp).padding(start = indent, end = if (parent) 2.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).then(if (!sectionOnly) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onRead) else Modifier)
            .heightIn(min = 44.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(chapter.title, Modifier.weight(1f).then(if (active) Modifier.semantics { stateDescription = "当前章节" } else Modifier),
                color = if (active) c.accent else c.text,
                fontSize = if (depth == 0) 15.sp else 14.sp, lineHeight = if (depth == 0) 20.sp else 19.sp,
                fontWeight = if (parent || active) FontWeight.Medium else FontWeight.Normal)
            if (chapter.noteCount > 0) Text("${chapter.noteCount} 条批注", color = if (active) c.accent else c.text3, fontSize = 11.sp)
        }
        if (parent) {
            Box(Modifier.size(44.dp).then(if (sectionOnly) Modifier else Modifier.clickable(role = Role.Button, onClick = onToggle)
                .semantics { contentDescription = disclosure; stateDescription = if (collapsed) "已收起" else "已展开" }),
                contentAlignment = Alignment.Center) {
                ChevronRightIcon(if (active) c.accent else c.text2, size = 15.dp, modifier = Modifier.rotate(if (collapsed) 0f else 90f))
            }
        }
    }
}

@Composable
private fun DetailEmptyContents(title: String, explanation: String) {
    val c = LocalDengyeColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = c.text, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp)
        Text(explanation, color = c.text2, fontSize = 13.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun DetailInlineAction(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val c = LocalDengyeColors.current
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = if (enabled) c.text else c.text3, fontSize = 14.sp)
        ChevronRightIcon(c.text3, size = 14.dp)
    }
}

@Composable
private fun DetailGlassIcon(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) { icon() }
}

@Composable
internal fun DetailFooterAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean, enabled: Boolean = true) {
    val c = LocalDengyeColors.current
    val style = if (primary) MochiButtonStyle.Filled else MochiButtonStyle.Tonal
    val foreground = when { !enabled -> c.text3; primary -> c.bgSolid; else -> c.text }
    MochiButton(onClick = onClick, modifier = modifier.semantics(mergeDescendants = true) {
        role = Role.Button
        if (!enabled) disabled()
    }, enabled = enabled, style = style, cornerRadius = 18.dp,
        minHeight = 44.dp, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        colors = MochiButtonDefaults.colors(style).copy(container = if (primary) c.text else c.chipBg,
            content = foreground, disabledContainer = c.chipBg, disabledContent = c.text3)) {
        Text(label, color = foreground, fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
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
private fun VersionRow(title: String, byline: String, cover: String, summary: String, action: String, enabled: Boolean,
                       editionId: String? = null, run: () -> Unit) {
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
            if (summary.isNotBlank()) Text(summary, color = c.text2, fontSize = 12.sp, lineHeight = 17.sp,
                maxLines = if (editionId == null) 2 else 3, overflow = TextOverflow.Ellipsis)
            editionId?.let { id ->
                val visibleId = if (id.length <= 24) id else "${id.take(8)}…${id.takeLast(10)}"
                Text("版本 ID：$visibleId", color = c.text3, fontSize = 11.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { contentDescription = "版本 ID：$id" })
            }
        }
        CollectionAction(action, run, enabled = enabled, description = editionId?.let { "导入版本 $it" })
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
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    return when {
        h > 0L -> "${h}小时${if (m > 0) "${m}分" else ""}"
        m > 0L -> "${m}分"
        else -> "${safe}秒"
    }
}

@Composable
private fun DetailDuration(label: String, seconds: Long, ready: Boolean, modifier: Modifier, tag: String) {
    val c = LocalDengyeColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
        Text(if (ready) formatBookDurationLong(seconds) else "暂未取得",
            color = if (ready) c.text else c.text2, fontWeight = FontWeight.Medium,
            fontSize = if (ready) 17.sp else 13.sp, lineHeight = 23.sp, modifier = Modifier.testTag(tag))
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
    onOpenWeReadConfig: () -> Unit,
    linkedId: String? = null,
    onSwitch: (String, Int, String) -> Unit = { id, finish, _ -> onImport(id, finish) }
) {
    if (!visible) return
    val c = LocalDengyeColors.current
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var source by rememberSaveable { mutableStateOf("shelf") }
    var storeQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var limit by remember(source, shelfCandidates, storeCandidates) { mutableStateOf(8) }
    var pending by remember(linkedId, query, source) { mutableStateOf<String?>(null) }
    fun select(id: String, finish: Int) {
        if (linkedId.isNullOrBlank() || linkedId == id) onImport(id, finish)
        else pending = id
    }
    @Composable fun switchPrompt(id: String, finish: Int) {
        if (pending != id || linkedId.isNullOrBlank()) return
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("切换后将用这个版本的微信读书时长、进度和笔记替换原记录。本机阅读和自己的划线不变。",
                color = c.text2, fontSize = 13.sp, lineHeight = 20.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                CollectionAction("取消", { pending = null })
                CollectionAction("确认切换并导入", { pending = null; onSwitch(id, finish, linkedId) },
                    primary = true, enabled = importingId == null)
            }
        }
    }
    GlassOverlaySheet(true, "导入微信读书记录", hazeState, onDismiss) {
        if (!isWeReadConnected) {
            CollectionEmpty("需要连接微信读书", "配置 API Key 后，选择匹配的版本，将读时、进度、划线和想法导入这本书。") {
                CollectionAction("去配置", onOpenWeReadConfig, primary = true)
            }
        } else {
            Text("优先选择个人记录中的版本；同名图书的读时与笔记可能不同。", color = c.text2, fontSize = 14.sp, lineHeight = 21.sp)
            val searchStore = {
                if (query.isNotBlank() && !isLoading && importingId == null) {
                    storeQuery = query.trim(); onSearchStore(query.trim())
                }
            }
            CollectionSearch(query, "按书名或作者筛选", onSubmit = { if (source == "store") searchStore() }) { query = it; onFilterQuery(it) }
            CollectionTabs(listOf("shelf" to "个人记录", "store" to "查询书城"), source) { source = it }
            if (source == "store") {
                Text("书城版本不代表此账号有阅读记录。", color = c.text2, fontSize = 12.sp)
                CollectionAction("在微信书城查询", searchStore, Modifier.fillMaxWidth(),
                    primary = true, enabled = query.isNotBlank() && !isLoading && importingId == null)
            }
            if (isLoading) LookupProgress("正在获取微信读书记录…")
            else {
                if (!errorMessage.isNullOrBlank()) Text(errorMessage, color = c.text2, fontSize = 14.sp)
                if (source == "shelf") {
                    if (shelfCandidates.isEmpty()) Text("个人书架与笔记本没有匹配版本。可修改关键词或查询书城。", color = c.text2, fontSize = 14.sp)
                    shelfCandidates.take(limit).forEach { candidate ->
                        val record = buildList {
                            add(if (candidate.fromNotebook) "笔记本" else "个人书架")
                            if (candidate.finishReading != 0) add("已读完")
                            candidate.knownUnderlineCount?.let { add("划线 $it") }
                            candidate.knownReviewCount?.let { add("想法/点评 $it") }
                        }.joinToString(" · ")
                        VersionRow(candidate.title, candidate.author, candidate.cover, record,
                            if (importingId == candidate.bookId) "导入中…" else if (linkedId == candidate.bookId) "已关联" else "导入", importingId == null,
                            editionId = candidate.bookId) {
                            select(candidate.bookId, candidate.finishReading)
                        }
                        switchPrompt(candidate.bookId, candidate.finishReading)
                    }
                } else {
                    if (storeCandidates.isEmpty()) Text(if (storeQuery == null) "输入书名，从微信书城查找对应版本。" else "本次查询未找到对应版本，可以换个关键词。", color = c.text2, fontSize = 14.sp)
                    else storeQuery?.let { Text("「$it」的匹配版本", color = c.text2, fontSize = 13.sp) }
                    storeCandidates.take(limit).forEach { candidate ->
                        VersionRow(candidate.title, listOf(candidate.author, candidate.translator.takeIf(String::isNotBlank)?.let { "${it} 译" }.orEmpty())
                            .filter(String::isNotBlank).joinToString(" · "), candidate.cover, candidate.publisher,
                            if (importingId == candidate.bookId) "导入中…" else if (linkedId == candidate.bookId) "已关联" else "导入", importingId == null,
                            editionId = candidate.bookId) {
                            select(candidate.bookId, 0)
                        }
                        switchPrompt(candidate.bookId, 0)
                    }
                }
                if ((if (source == "shelf") shelfCandidates.size else storeCandidates.size) > limit)
                    CollectionAction("显示更多版本", { limit += 8 })
            }
        }
    }
}
