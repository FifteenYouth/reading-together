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
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.BookmarkIcon
import com.readingtogether.reader.ui.components.StatsIcon
import com.readingtogether.reader.ui.components.TocIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.VresoSans
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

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

    val imageCache = remember(book.id) { mutableStateMapOf<Int, Bitmap>() }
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
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { idx -> if (idx in 0 until totalPages) currentPage = idx }
    }

    LaunchedEffect(readMode, pagerState) {
        if (readMode == ComicReadMode.WEBTOON) return@LaunchedEffect
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { idx -> if (idx in 0 until totalPages) currentPage = idx }
    }

    LaunchedEffect(currentPage, totalPages) {
        val pct = ((currentPage + 1).toFloat() / totalPages.toFloat() * 100f).coerceIn(0f, 100f)
        onProgressSave(currentPage, 0, pct)
    }

    // 预加载当前页及前后 2 页并控制内存驻留上限
    LaunchedEffect(currentPage, stageSize.width, sourcePath) {
        val targetW = (stageSize.width.takeIf { it > 0 } ?: 1080).coerceAtMost(1800)
        val targets = listOf(currentPage, currentPage + 1, currentPage + 2, currentPage - 1)
            .filter { it in pages.indices }
        for (idx in targets) {
            if (!imageCache.containsKey(idx)) {
                val bmp = repository.loadBookImage(sourcePath, pages[idx].zipEntryPath, null, targetW)
                if (bmp != null) imageCache[idx] = bmp
            }
        }
        val keep = ((currentPage - 3)..(currentPage + 4)).toSet()
        imageCache.keys.filter { it !in keep }.forEach { imageCache.remove(it) }
    }

    fun jumpToPage(target: Int) {
        val safe = target.coerceIn(0, totalPages - 1)
        currentPage = safe
        scope.launch {
            if (readMode == ComicReadMode.WEBTOON) listState.scrollToItem(safe)
            else pagerState.scrollToPage(safe)
        }
    }

    val isBookmarked = bookBookmarks.any { it.chapterIndex == currentPage }
    val curFolder = pages.getOrNull(currentPage)?.chapterTitle.orEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .onSizeChanged { stageSize = it }
    ) {
        Box(modifier = Modifier.fillMaxSize().hazeSource(hazeState)) {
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
                                if (bmp != null) imageCache[idx] = bmp
                            }
                        }
                        val bmp = imageCache[idx]
                        if (bmp != null) {
                            val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 3f)
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "漫画第 ${idx + 1} 页",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth().aspectRatio(ratio)
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(380.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = paper.titleAccentColor, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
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
                            .pointerInput(idx) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val next = (scale * zoom).coerceIn(1f, 3.5f)
                                    scale = next
                                    if (next <= 1.02f) {
                                        offset = Offset.Zero
                                    } else {
                                        val maxX = size.width * (next - 1f) * 0.55f
                                        val maxY = size.height * (next - 1f) * 0.55f
                                        offset = Offset(
                                            (offset.x + pan.x).coerceIn(-maxX, maxX),
                                            (offset.y + pan.y).coerceIn(-maxY, maxY)
                                        )
                                    }
                                }
                            },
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
            visible = showChrome && !showDrawer && !showStats,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(paper.popoverBgColor.copy(alpha = 0.94f))
                    .border(0.8.dp, paper.popoverBorderColor, RoundedCornerShape(24.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier.size(34.dp).clip(CircleShape).tapScale(onBack),
                    contentAlignment = Alignment.Center
                ) { BackIcon(tint = paper.textColor, size = 18.dp) }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        color = paper.textColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = VresoSans,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "CBZ · 第 ${currentPage + 1} / $totalPages 页",
                        color = paper.mutedColor,
                        fontSize = 11.sp,
                        fontFamily = VresoSans
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .tapScale {
                            onToggleBookmark(
                                currentPage,
                                curFolder.ifBlank { "第 ${currentPage + 1} 页" },
                                0,
                                "漫画第 ${currentPage + 1} / $totalPages 页"
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    BookmarkIcon(
                        tint = if (isBookmarked) paper.titleAccentColor else paper.textColor,
                        filled = isBookmarked,
                        size = 18.dp
                    )
                }
            }
        }

        // ===== 底栏 =====
        AnimatedVisibility(
            visible = showChrome && !showDrawer && !showStats,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(paper.popoverBgColor.copy(alpha = 0.95f))
                    .border(0.9.dp, paper.popoverBorderColor, RoundedCornerShape(28.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("第 ${currentPage + 1} / $totalPages 页", color = paper.textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = VresoSans)
                    Text(
                        text = String.format(Locale.US, "%.1f%%", (currentPage + 1).toFloat() / totalPages * 100f),
                        color = paper.titleAccentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = VresoSans
                    )
                }

                if (totalPages > 1) {
                    Slider(
                        value = currentPage.toFloat(),
                        onValueChange = { jumpToPage(it.roundToInt()) },
                        valueRange = 0f..(totalPages - 1).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = paper.titleAccentColor,
                            activeTrackColor = paper.titleAccentColor,
                            inactiveTrackColor = paper.dividerColor
                        ),
                        modifier = Modifier.fillMaxWidth().height(26.dp)
                    )
                }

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
                                .background(if (active) paper.titleAccentColor.copy(alpha = 0.18f) else paper.dividerColor.copy(alpha = 0.65f))
                                .border(0.75.dp, if (active) paper.titleAccentColor else Color.Transparent, CircleShape)
                                .tapScale {
                                    readMode = mode
                                    jumpToPage(currentPage)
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
