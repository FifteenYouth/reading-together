package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookBookmark
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.BookReadingStatSummary
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.LocalBookRepository
import com.readingtogether.reader.reader.parser.ReaderDocument
import com.readingtogether.reader.ui.components.StatsIcon
import com.readingtogether.reader.ui.components.TocIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.VresoSans
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private enum class ComicReadMode(val label: String) {
    WEBTOON("条漫滚动"),
    MANGA_RTL("日漫右翻"),
    PAGER_LTR("普通左翻")
}

/**
 * 漫画 / 画册专用原生阅读引擎（支持 CBZ 等图包）：
 * - 条漫无缝垂直滚动 / 日漫右→左翻页 / 普通左→右翻页 三模式切换
 * - 双指缩放 (1.0x–3.5x) + 双击放大还原
 * - 按需降采样 LRU 预加载前后页（有界缓存防 OOM）
 * - 完整支持分话目录跳转、书签、进度记忆与读时统计
 */
@Composable
fun ComicReaderView(
    book: BookItem,
    document: ReaderDocument,
    initialPageIndex: Int,
    typography: ReaderTypographyConfig,
    repository: LocalBookRepository,
    bookBookmarks: List<BookBookmark>,
    bookStatSummary: BookReadingStatSummary,
    sessionSeconds: Int,
    onRefreshBookStats: () -> Unit,
    onPageReadable: (Boolean) -> Unit,
    onProgressSave: (chapterIndex: Int, charOffset: Int, percent: Float) -> Unit,
    onToggleBookmark: (chapterIndex: Int, chapterTitle: String, charOffset: Int, excerpt: String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onBack: () -> Unit
) {
    val pages = document.comicPages
    val totalPages = pages.size.coerceAtLeast(1)
    val sourcePath = document.effectiveSourcePath
    val scope = rememberCoroutineScope()
    val hazeState = remember { HazeState() }

    var currentPage by remember(book.id) { mutableIntStateOf(initialPageIndex.coerceIn(0, totalPages - 1)) }
    var readMode by remember(book.id) { mutableStateOf(ComicReadMode.WEBTOON) }
    var darkCanvas by remember(book.id) { mutableStateOf(true) }
    var showChrome by remember { mutableStateOf(false) }
    var showDrawer by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }

    val imageCache = remember(book.id) { mutableStateMapOf<Int, Bitmap?>() }
    val paper = if (darkCanvas) PaperTheme.INK else PaperTheme.PAPER
    val bgColor = if (darkCanvas) Color(0xFF0A0B0E) else Color(0xFFF2EFE7)

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage)
    val pagerState = rememberPagerState(initialPage = currentPage, pageCount = { totalPages })

    BackHandler {
        when {
            showStats -> showStats = false
            showDrawer -> showDrawer = false
            showChrome -> showChrome = false
            else -> onBack()
        }
    }

    LaunchedEffect(readMode, listState) {
        if (readMode != ComicReadMode.WEBTOON) return@LaunchedEffect
        listState.scrollToItem(currentPage)
        snapshotFlow { listState.scrollingPage() }
            .distinctUntilChanged()
            .collect { idx -> if (idx != null && idx in 0 until totalPages) currentPage = idx }
    }

    LaunchedEffect(readMode, pagerState) {
        if (readMode == ComicReadMode.WEBTOON) return@LaunchedEffect
        pagerState.scrollToPage(currentPage)
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { idx -> if (idx in 0 until totalPages) currentPage = idx }
    }

    val readable = imageCache[currentPage] != null
    LaunchedEffect(currentPage, totalPages, readable) {
        onPageReadable(readable)
        if (!readable) return@LaunchedEffect
        val pct = ((currentPage + 1).toFloat() / totalPages.toFloat() * 100f).coerceIn(0f, 100f)
        onProgressSave(currentPage, 0, pct)
    }

    // 预加载当前页及前后 2 页并控制内存驻留上限
    LaunchedEffect(currentPage, stageSize.width, sourcePath) {
        imageCache.keys.filter { it !in (currentPage - 2)..(currentPage + 3) }.forEach { imageCache.remove(it) }
        val targetW = (stageSize.width.takeIf { it > 0 } ?: 1080).coerceAtMost(1800)
        val targets = listOf(currentPage, currentPage + 1, currentPage + 2, currentPage - 1)
            .filter { it in pages.indices }
        for (idx in targets) {
            if (!imageCache.containsKey(idx)) {
                val bmp = repository.loadBookImage(sourcePath, pages[idx].zipEntryPath, null, targetW)
                imageCache[idx] = bmp
            }
        }
    }

    fun jumpToPage(target: Int) {
        val safe = target.coerceIn(0, totalPages - 1)
        currentPage = safe
        scope.launch {
            if (readMode == ComicReadMode.WEBTOON) listState.scrollToItem(safe)
            else pagerState.scrollToPage(safe)
        }
    }

    val controlsVisible = showChrome && !showStats && !showDrawer
    val pageBackdrop = rememberMochiBackdrop(paper.bgColor)
    val backdrop = pageBackdrop.takeIf { controlsVisible && android.os.Build.VERSION.SDK_INT >= 33 }
    val sampling = when {
        backdrop != null -> Modifier.mochiBackdropSource(backdrop)
        controlsVisible || showStats || showDrawer -> Modifier.hazeSource(hazeState)
        else -> Modifier
    }
    val isBookmarked = bookBookmarks.any { it.chapterIndex == currentPage }
    val curFolder = pages.getOrNull(currentPage)?.chapterTitle.orEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .onSizeChanged { stageSize = it }
    ) {
        Box(modifier = Modifier.fillMaxSize().then(sampling)) {
            if (readMode == ComicReadMode.WEBTOON) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { showChrome = !showChrome })
                        },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    items(totalPages) { idx ->
                        LaunchedEffect(idx, stageSize.width) {
                            if (!imageCache.containsKey(idx) && idx in pages.indices) {
                                val w = (stageSize.width.takeIf { it > 0 } ?: 1080).coerceAtMost(1600)
                                val bmp = repository.loadBookImage(sourcePath, pages[idx].zipEntryPath, null, w)
                                imageCache[idx] = bmp
                            }
                        }
                        val bmp = imageCache[idx]
                        if (bmp != null) {
                            val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "漫画第 ${idx + 1} 页",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth().aspectRatio(ratio)
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxWidth().fillParentMaxHeight(),
                                contentAlignment = Alignment.Center
                            ) {
                                if (imageCache.containsKey(idx)) Text("第 ${idx + 1} 页图片无法显示", color = paper.textColor)
                                else CircularProgressIndicator(color = paper.titleAccentColor, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            } else {
                val rtl = readMode == ComicReadMode.MANGA_RTL
                HorizontalPager(
                    state = pagerState,
                    reverseLayout = rtl,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) { idx ->
                    var scale by remember(idx) { mutableFloatStateOf(1f) }
                    var offset by remember(idx) { mutableStateOf(Offset.Zero) }
                    val bmp = imageCache[idx]
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(idx, rtl) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1.15f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                        } else {
                                            scale = 2.2f
                                        }
                                    },
                                    onTap = { tap ->
                                        if (showChrome) {
                                            showChrome = false
                                            return@detectTapGestures
                                        }
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        when {
                                            tap.x < w * 0.28f -> jumpToPage(if (rtl) idx + 1 else idx - 1)
                                            tap.x > w * 0.72f -> jumpToPage(if (rtl) idx - 1 else idx + 1)
                                            else -> showChrome = true
                                        }
                                    }
                                )
                            }
                            .transformable(
                                canPan = { scale > 1.02f },
                                state = rememberTransformableState { zoom, pan, _ ->
                                    scale = (scale * zoom).coerceIn(1f, 3.5f)
                                    val maxX = stageSize.width * (scale - 1f) / 2
                                    val maxY = stageSize.height * (scale - 1f) / 2
                                    offset = Offset(
                                        (offset.x + pan.x).coerceIn(-maxX, maxX),
                                        (offset.y + pan.y).coerceIn(-maxY, maxY)
                                    )
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "漫画第 ${idx + 1} 页",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offset.x
                                        translationY = offset.y
                                    }
                            )
                        } else if (imageCache.containsKey(idx)) {
                            Text("第 ${idx + 1} 页图片无法显示", color = paper.textColor)
                        } else {
                            CircularProgressIndicator(color = paper.titleAccentColor, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }

            if (!showChrome) {
                Text(
                    text = if (curFolder.isNotEmpty()) "$curFolder · ${currentPage + 1}/$totalPages" else "${currentPage + 1} / $totalPages",
                    color = paper.mutedColor.copy(alpha = 0.75f),
                    fontSize = 11.sp,
                    fontFamily = VresoSans,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // ===== 顶栏 =====
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(Modifier.statusBarsPadding()) {
                ReaderGlassTopBar(
                    title = book.title, chapterTitle = "${document.format} · 第 ${currentPage + 1} / $totalPages 页",
                    allowCoRead = false, coReadEnabled = false, paper = paper, isBookmarked = isBookmarked,
                    hazeState = hazeState, backdrop = backdrop, onBack = onBack, onToggleCoRead = {},
                    onOpenSearch = null, onToggleBookmark = {
                        onToggleBookmark(
                            currentPage,
                            curFolder.ifBlank { "第 ${currentPage + 1} 页" },
                            0,
                            "漫画第 ${currentPage + 1} / $totalPages 页"
                        )
                    }
                )
            }
        }

        // ===== 底栏 =====
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            FixedPageControls(currentPage, totalPages, paper, hazeState, backdrop,
                onSeek = ::jumpToPage
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ComicReadMode.entries.forEach { mode ->
                        val active = readMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (active) paper.titleAccentColor.copy(alpha = 0.18f) else paper.textColor.copy(alpha = 0.08f))
                                .border(0.75.dp, if (active) paper.titleAccentColor else Color.Transparent, CircleShape)
                                .tapScale {
                                    readMode = mode
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) paper.titleAccentColor else paper.textColor,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                fontFamily = VresoSans
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.clip(CircleShape).tapScale { showDrawer = true }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        TocIcon(tint = paper.textColor, size = 16.dp)
                        Text("目录", color = paper.textColor, fontSize = 12.sp, fontFamily = VresoSans)
                    }
                    Row(
                        modifier = Modifier.clip(CircleShape).tapScale { darkCanvas = !darkCanvas }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (darkCanvas) "浅色底" else "暗房底", color = paper.textColor, fontSize = 12.sp, fontFamily = VresoSans)
                    }
                    Row(
                        modifier = Modifier.clip(CircleShape).tapScale { onRefreshBookStats(); showStats = true }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        StatsIcon(tint = paper.textColor, size = 16.dp)
                        Text("统计", color = paper.textColor, fontSize = 12.sp, fontFamily = VresoSans)
                    }
                }
            }
        }

        AnimatedVisibility(visible = showDrawer, enter = fadeIn(), exit = fadeOut()) {
            ReaderLibraryDrawer(
                doc = document,
                allowCoRead = false,
                onSearch = {},
                currentChapterIdx = currentPage,
                annotations = emptyList(),
                coReadAnnotations = emptyList(),
                coReadEnabled = false,
                bookmarks = bookBookmarks,
                paper = paper,
                hazeState = hazeState,
                onToggleCoRead = {},
                onSelectChapter = { idx ->
                    jumpToPage(idx)
                    showDrawer = false
                    showChrome = false
                },
                onJumpToAnnotation = {},
                onDeleteAnnotation = {},
                onJumpToCoRead = {},
                onJumpToBookmark = { bm ->
                    jumpToPage(bm.chapterIndex)
                    showDrawer = false
                    showChrome = false
                },
                onDeleteBookmark = onDeleteBookmark,
                onClose = { showDrawer = false }
            )
        }

        AnimatedVisibility(
            visible = showStats,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
        ) {
            ReaderStatsPanel(
                bookTitle = book.title,
                summary = bookStatSummary,
                sessionSeconds = sessionSeconds,
                config = typography.copy(paper = paper),
                hazeState = hazeState,
                onDone = { showStats = false }
            )
        }
    }
}
