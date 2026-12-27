package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import com.readingtogether.reader.data.HighlightStyle
import android.graphics.Color as AndroidColor
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.BookBookmark
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.BookReadingStatSummary
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.PdfDocumentParser
import com.readingtogether.reader.reader.parser.ReaderDocument
import com.readingtogether.reader.ui.components.StatsIcon
import com.readingtogether.reader.ui.components.TocIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.VresoSans
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sqrt

private enum class PdfViewMode(val label: String) {
    PAGED("单页翻页"),
    SCROLL("连续滚动")
}

private class CachedPdfPage(val frame: PdfFrame) {
    val viewport = PdfViewport()
}

private enum class PdfFilterMode(val label: String) {
    ORIGINAL("原色"),
    WARM_PAPER("暖纸"),
    DARK_INVERT("暗夜")
}

/**
 * 线程安全的原生 PdfRenderer 包装器：
 * Android PdfRenderer 同时只允许打开 1 个 Page 且非线程安全，通过 Mutex 串行化所有光栅化请求。
 */
internal interface PdfPageSource {
    val pageCount: Int
    suspend fun renderPage(index: Int, targetWidthPx: Int, cropMargins: Boolean): PdfFrame?
    suspend fun close()
}

private class SafePdfSession(file: File) : PdfPageSource {
    private val mutex = Mutex()
    private val renderer = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).let { fd ->
        try {
            PdfRenderer(fd) // Takes ownership of fd on success.
        } catch (error: Throwable) {
            fd.close()
            throw error
        }
    }
    @Volatile
    private var closed = false

    override val pageCount = renderer.pageCount

    override suspend fun renderPage(
        index: Int,
        targetWidthPx: Int,
        cropMargins: Boolean
    ): PdfFrame? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (closed || index !in 0 until renderer.pageCount) return@withLock null
            runCatching {
                renderer.openPage(index).use { page ->
                    val safeTargetW = targetWidthPx.coerceIn(480, 2200)
                    val scale = minOf(safeTargetW.toFloat() / page.width.coerceAtLeast(1),
                        3600f / page.height.coerceAtLeast(1),
                        sqrt(4_000_000f / page.width.coerceAtLeast(1) / page.height.coerceAtLeast(1)))
                    val bmpW = (page.width * scale).roundToInt().coerceAtLeast(1)
                    val bmpH = (page.height * scale).roundToInt().coerceAtLeast(1)
                    val raw = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                    Canvas(raw).drawColor(AndroidColor.WHITE)
                    page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    if (cropMargins) cropWhiteMargins(raw) else PdfFrame(raw)
                }
            }.getOrNull()
        }
    }

    private fun cropWhiteMargins(src: Bitmap): PdfFrame {
        val w = src.width
        val h = src.height
        if (w < 64 || h < 64) return PdfFrame(src)
        val step = 6
        var left = w
        var right = 0
        var top = h
        var bottom = 0
        var foundInk = false
        for (y in 0 until h step step) {
            for (x in 0 until w step step) {
                val p = src.getPixel(x, y)
                val r = AndroidColor.red(p)
                val g = AndroidColor.green(p)
                val b = AndroidColor.blue(p)
                if (r < 242 || g < 242 || b < 242) {
                    foundInk = true
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (!foundInk) return PdfFrame(src)
        val pad = (minOf(w, h) * 0.025f).roundToInt().coerceAtLeast(12)
        val cLeft = (left - pad).coerceAtLeast(0)
        val cTop = (top - pad).coerceAtLeast(0)
        val cRight = (right + pad).coerceAtMost(w)
        val cBottom = (bottom + pad).coerceAtMost(h)
        val cw = cRight - cLeft
        val ch = cBottom - cTop
        if (cw < w * 0.35f || ch < h * 0.25f || (cw >= w - 16 && ch >= h - 16)) return PdfFrame(src)
        val cropped = Bitmap.createBitmap(src, cLeft, cTop, cw, ch)
        if (cropped != src) src.recycle()
        return PdfFrame(cropped, Rect(cLeft.toFloat() / w, cTop.toFloat() / h, cRight.toFloat() / w, cBottom.toFloat() / h))
    }

    override suspend fun close() = mutex.withLock {
        if (!closed) {
            closed = true
            renderer.close()
        }
    }
}

private val PDF_WARM_PAPER_FILTER = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.96f, 0f, 0f, 0f, 0f,
            0f, 0.94f, 0f, 0f, 0f,
            0f, 0f, 0.87f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

private val PDF_DARK_INVERT_FILTER = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -0.86f, 0f, 0f, 0f, 232f,
            0f, -0.86f, 0f, 0f, 230f,
            0f, 0f, -0.84f, 0f, 224f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

/**
 * 固定版式 PDF 专用原生阅读视图：
 * - 单页翻页 / 连续滚动双模式
 * - 双指缩放 (1.0x–5.0x) + 平移 + 双击快捷放大还原
 * - 原色 / 暖纸护眼 / 暗夜反色 3 档滤镜 + 智能白边裁切
 * - 完整接入大纲目录抽屉、书签、进度记忆、阅读统计与 Vreso 液态玻璃控制栏
 */
@Composable
internal fun PdfReaderView(
    book: BookItem,
    document: ReaderDocument,
    initialPageIndex: Int,
    typography: ReaderTypographyConfig,
    bookAnnotations: List<BookAnnotation>,
    onUpsertAnnotation: (BookAnnotation) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    bookBookmarks: List<BookBookmark>,
    bookStatSummary: BookReadingStatSummary,
    sessionSeconds: Int,
    onRefreshBookStats: () -> Unit,
    onPageReadable: (Boolean) -> Unit,
    onProgressSave: (chapterIndex: Int, charOffset: Int, percent: Float) -> Unit,
    onToggleBookmark: (chapterIndex: Int, chapterTitle: String, charOffset: Int, excerpt: String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onBack: () -> Unit,
    openPages: (File) -> PdfPageSource = ::SafePdfSession
) {
    val filePath = document.effectiveSourcePath
    val scope = rememberCoroutineScope()
    val hazeState = remember { HazeState() }

    var activeSession by remember(filePath) { mutableStateOf<PdfPageSource?>(null) }
    var opening by remember(filePath) { mutableStateOf(true) }
    LaunchedEffect(filePath) {
        var opened: PdfPageSource? = null
        try {
            withContext(Dispatchers.IO) {
                opened = filePath?.let { runCatching { openPages(File(it)) }.getOrNull() }
            }
            activeSession = opened
            opening = false
            awaitCancellation()
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { opened?.close() }
        }
    }
    val session = activeSession

    val totalPages = (session?.pageCount ?: document.totalPageCount).coerceAtLeast(1)
    var currentPage by remember(book.id) { mutableIntStateOf(initialPageIndex.coerceIn(0, totalPages - 1)) }
    var viewMode by remember(book.id) { mutableStateOf(PdfViewMode.PAGED) }
    var filterMode by remember(book.id) {
        mutableStateOf(if (typography.effectiveIsDark) PdfFilterMode.DARK_INVERT else PdfFilterMode.ORIGINAL)
    }
    var cropMargins by remember(book.id) { mutableStateOf(false) }
    var showChrome by remember { mutableStateOf(false) }
    var showDrawer by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var navigationDoc by remember(book.id, filePath) { mutableStateOf(document) }
    LaunchedEffect(showDrawer, filePath) {
        if (showDrawer && navigationDoc.tocNodes.isEmpty()) {
            navigationDoc = withContext(Dispatchers.IO) { PdfDocumentParser.withOutline(document) }
        }
    }

    var drawing by remember(book.id) { mutableStateOf(false) }
    val context = LocalContext.current
    var selecting by remember(book.id) { mutableStateOf(false) }
    var quote by remember(book.id) { mutableStateOf<BookAnnotation?>(null) }
    val selectQuote: (BookAnnotation) -> Unit = {
        quote = it
        selecting = false
        showChrome = false
    }
    var editing by remember(book.id) { mutableStateOf<BookAnnotation?>(null) }
    val editMark: (BookAnnotation) -> Unit = {
        quote = null
        selecting = false
        showChrome = false
        editing = it
    }
    val marks = remember(bookAnnotations) { bookAnnotations.filter { it.pdfLine() != null || it.isPdfText } }
    // Undo only the strokes made since entering drawing mode, including a
    // stroke on the adjacent page of a continuous spread.
    val strokes = remember(book.id, drawing) { mutableStateListOf<String>() }
    val lastMark = marks.firstOrNull { it.id == strokes.lastOrNull() }
    val saveStroke: (BookAnnotation) -> Unit = { mark ->
        strokes.add(mark.id)
        onUpsertAnnotation(mark)
    }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }

    val pageCache = remember(book.id, cropMargins, viewMode) { mutableStateMapOf<Int, CachedPdfPage?>() }
    val viewport = pageCache[currentPage]?.viewport ?: remember { PdfViewport() }
    val scrollListState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage)
    val paper = if (filterMode == PdfFilterMode.DARK_INVERT) PaperTheme.INK else typography.effectivePaper
    val canvasBg = when (filterMode) {
        PdfFilterMode.ORIGINAL -> Color(0xFFEAE7DF)
        PdfFilterMode.WARM_PAPER -> Color(0xFFE7E2D5)
        PdfFilterMode.DARK_INVERT -> Color(0xFF101216)
    }
    val activeFilter = when (filterMode) {
        PdfFilterMode.ORIGINAL -> null
        PdfFilterMode.WARM_PAPER -> PDF_WARM_PAPER_FILTER
        PdfFilterMode.DARK_INVERT -> PDF_DARK_INVERT_FILTER
    }

    BackHandler {
        when {
            editing != null -> editing = null
            quote != null -> quote = null
            selecting -> selecting = false
            drawing -> drawing = false
            showStats -> showStats = false
            showDrawer -> showDrawer = false
            showChrome -> showChrome = false
            viewport.scale > 1f -> viewport.reset()
            else -> onBack()
        }
    }

    // 保存阅读进度
    val readable = pageCache[currentPage] != null
    LaunchedEffect(currentPage, totalPages, readable) {
        onPageReadable(readable)
        if (!readable) return@LaunchedEffect
        val pct = ((currentPage + 1).toFloat() / totalPages.toFloat() * 100f).coerceIn(0f, 100f)
        onProgressSave(currentPage, 0, pct)
    }

    // A single producer prevents concurrent scroll/prefetch requests from
    // replacing a page (and its zoom) while a gesture is in progress.
    LaunchedEffect(session, viewMode, stageSize.width, cropMargins) {
        val s = session ?: return@LaunchedEffect
        if (stageSize.width <= 0) return@LaunchedEffect
        val targetW = stageSize.width * 14 / 10
        snapshotFlow {
            val visible = if (viewMode == PdfViewMode.SCROLL)
                scrollListState.layoutInfo.visibleItemsInfo.map { it.index } else emptyList()
            (listOf(currentPage) + visible).distinct()
        }.collectLatest { visible ->
            val targets = (visible + listOf(visible.max() + 1, visible.min() - 1))
                .filter { it in 0 until totalPages }
            pageCache.keys.filter { it !in targets }.forEach { pageCache.remove(it) }
            if (viewMode == PdfViewMode.PAGED) {
                pageCache.forEach { (idx, entry) -> if (idx != visible.first()) entry?.viewport?.reset() }
            }
            for (p in targets) {
                if (!pageCache.containsKey(p)) {
                    pageCache[p] = s.renderPage(p, targetW, cropMargins)?.let(::CachedPdfPage)
                }
            }
        }
    }

    val controlsVisible = showChrome && !showStats && !showDrawer && editing == null && quote == null && !drawing && !selecting
    val pageBackdrop = rememberMochiBackdrop(paper.bgColor)
    val backdrop = pageBackdrop.takeIf { controlsVisible && android.os.Build.VERSION.SDK_INT >= 33 }
    val sampling = when {
        backdrop != null -> Modifier.mochiBackdropSource(backdrop)
        controlsVisible || showStats || showDrawer || editing != null || quote != null -> Modifier.hazeSource(hazeState)
        else -> Modifier
    }
    val isBookmarked = bookBookmarks.any { it.chapterIndex == currentPage }
    LaunchedEffect(viewMode, scrollListState) {
        if (viewMode != PdfViewMode.SCROLL) return@LaunchedEffect
        scrollListState.scrollToItem(currentPage)
        snapshotFlow { scrollListState.scrollingPage() }
            .distinctUntilChanged()
            .collect { idx ->
                if (idx != null && idx in 0 until totalPages) currentPage = idx
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .onSizeChanged { stageSize = it }
    ) {
        Box(modifier = Modifier.fillMaxSize().then(sampling)) {
            if (opening) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = paper.titleAccentColor)
            } else if (session == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("无法初始化 PDF 渲染器", color = paper.textColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    Text("该 PDF 文件可能已损坏或受加密保护。", color = paper.mutedColor, fontSize = 14.sp)
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(paper.dividerColor)
                            .tapScale(onBack)
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) { Text("返回", color = paper.textColor, fontSize = 14.sp) }
                }
            } else if (viewMode == PdfViewMode.PAGED) {
                val bmp = pageCache[currentPage]?.frame
                Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                    contentAlignment = Alignment.Center) {
                    if (bmp != null) {
                        key(currentPage, bmp) {
                            PdfPageSurface(bmp, viewport, currentPage, book.id, true, drawing, marks, activeFilter,
                                Modifier.fillMaxSize(),
                                onTurn = { delta ->
                                    currentPage = (currentPage + delta).coerceIn(0, totalPages - 1)
                                    showChrome = false
                                },
                                onTap = { fraction ->
                                    when {
                                        showChrome -> showChrome = false
                                        viewport.scale > 1f -> showChrome = true
                                        fraction < .28f -> if (currentPage > 0) currentPage--
                                        fraction > .72f -> if (currentPage < totalPages - 1) currentPage++
                                        else -> showChrome = true
                                    }
                                },
                                onMark = saveStroke,
                                onSelect = editMark, path = filePath, selecting = selecting, onQuote = selectQuote,
                                selection = quote, onClearSelection = { quote = null }
                            )
                        }
                    } else if (pageCache.containsKey(currentPage)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("本页无法显示", color = paper.textColor)
                            ReaderTextAction("打开阅读工具", paper, { showChrome = true })
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = paper.titleAccentColor, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                            Text("正在渲染第 ${currentPage + 1} 页…", color = paper.mutedColor, fontSize = 13.sp)
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = scrollListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    userScrollEnabled = !drawing && !selecting && quote == null,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(totalPages) { pageIdx ->
                        val entry = pageCache[pageIdx]
                        val bmp = entry?.frame
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (filterMode == PdfFilterMode.DARK_INVERT) Color(0xFF1A1D24) else Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            if (bmp != null) {
                                val pageView = entry.viewport
                                key(pageView) {
                                    PdfPageSurface(bmp, pageView, pageIdx, book.id, false, drawing, marks, activeFilter,
                                        Modifier.fillMaxWidth().aspectRatio(bmp.aspect), onTurn = {},
                                        onTap = { currentPage = pageIdx; showChrome = !showChrome },
                                        onMark = saveStroke, onSelect = editMark, path = filePath, selecting = selecting, onQuote = selectQuote,
                                        selection = quote, onClearSelection = { quote = null })
                                }
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxWidth().fillParentMaxHeight(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(if (pageCache.containsKey(pageIdx)) "本页无法显示" else "第 ${pageIdx + 1} 页", color = paper.mutedColor, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            // 极简底部页码微标（隐藏控制栏时提供安静的阅读位置感）
            if (!showChrome && !drawing && !selecting && quote == null && session != null) {
                Text(
                    text = "${currentPage + 1} / $totalPages",
                    color = paper.mutedColor.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    fontFamily = VresoSans,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // ===== 顶部液态玻璃栏 =====
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(Modifier.statusBarsPadding()) {
                ReaderGlassTopBar(
                    title = book.title, chapterTitle = "PDF · 第 ${currentPage + 1} / $totalPages 页",
                    allowCoRead = false, coReadEnabled = false, paper = paper, isBookmarked = isBookmarked,
                    hazeState = hazeState, backdrop = backdrop, onBack = onBack, onToggleCoRead = {},
                    onOpenSearch = null, onToggleBookmark = {
                        onToggleBookmark(
                            currentPage,
                            "第 ${currentPage + 1} 页",
                            0,
                            "PDF 第 ${currentPage + 1} / $totalPages 页"
                        )
                    }
                )
            }
        }

        // ===== 底部 PDF 专属控制岛 =====
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            FixedPageControls(currentPage, totalPages, paper, hazeState, backdrop,
                onSeek = { target ->
                    currentPage = target
                    if (viewMode == PdfViewMode.SCROLL) scope.launch { scrollListState.scrollToItem(target) }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PdfModePill(
                        label = viewMode.label,
                        active = viewMode == PdfViewMode.SCROLL,
                        paper = paper,
                        modifier = Modifier.weight(1f)
                    ) {
                        val next = if (viewMode == PdfViewMode.PAGED) PdfViewMode.SCROLL else PdfViewMode.PAGED
                        viewMode = next
                    }
                    PdfModePill(
                        label = "滤镜:${filterMode.label}",
                        active = filterMode != PdfFilterMode.ORIGINAL,
                        paper = paper,
                        modifier = Modifier.weight(1f)
                    ) {
                        val entries = PdfFilterMode.entries
                        filterMode = entries[(entries.indexOf(filterMode) + 1) % entries.size]
                    }
                    PdfModePill(
                        label = if (cropMargins) "已裁白边" else "裁切白边",
                        active = cropMargins,
                        paper = paper,
                        modifier = Modifier.weight(1f)
                    ) {
                        cropMargins = !cropMargins
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically) {
                    ReaderTextAction("缩小", paper, { viewport.transform(.75f) }, viewport.scale > 1f)
                    ReaderTextAction("${(viewport.scale * 100).roundToInt()}%", paper, { viewport.reset() })
                    ReaderTextAction("放大", paper, { viewport.transform(1.5f) }, readable && viewport.scale < 5f)
                    ReaderTextAction("选字", paper, { selecting = true; showChrome = false }, readable)
                    ReaderTextAction("手绘", paper, { drawing = true; showChrome = false }, readable)
                }

                // 底部工具行（目录 / 统计）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .tapScale { showDrawer = true }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TocIcon(tint = paper.textColor, size = 16.dp)
                        Text("目录与书签", color = paper.textColor, fontSize = 12.sp, fontFamily = VresoSans)
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .tapScale {
                                onRefreshBookStats()
                                showStats = true
                            }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatsIcon(tint = paper.textColor, size = 16.dp)
                        Text("阅读统计", color = paper.textColor, fontSize = 12.sp, fontFamily = VresoSans)
                    }
                }
            }
        }

        if (selecting && editing == null) {
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp)
                .clip(RoundedCornerShape(24.dp)).background(paper.popoverBgColor).readerSurfaceInput().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("点选一行，或拖动选字", color = paper.textColor, fontFamily = VresoSans, fontSize = 13.sp)
                ReaderTextAction("退出", paper, { selecting = false })
            }
        }
        quote?.let { selected ->
            val existing = marks.firstOrNull { it.isPdfText && it.chapterIndex == selected.chapterIndex &&
                it.startOffset == selected.startOffset && it.endOffset == selected.endOffset }
            val mark = existing ?: selected
            fun save(style: HighlightStyle) {
                onUpsertAnnotation(mark.copy(style = style, updatedAt = System.currentTimeMillis()))
                quote = null
            }
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(10.dp)
                .clip(RoundedCornerShape(24.dp)).background(paper.popoverBgColor).readerSurfaceInput()
                .padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                ReaderTextAction("复制", paper, {
                    context.getSystemService(android.content.ClipboardManager::class.java)
                        ?.setPrimaryClip(android.content.ClipData.newPlainText("PDF", selected.quoteText))
                    quote = null
                })
                ReaderTextAction("划线", paper, { save(HighlightStyle.UNDERLINE) })
                ReaderTextAction("高亮", paper, { save(HighlightStyle.MARKER) })
                ReaderTextAction(if (existing == null) "写想法" else "编辑", paper, { editMark(mark) })
                ReaderTextAction("取消", paper, { quote = null })
            }
        }
        if (drawing && editing == null) {
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp)
                .clip(RoundedCornerShape(24.dp)).background(paper.popoverBgColor).readerSurfaceInput()
                .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("拖动划线", color = paper.mutedColor, fontFamily = VresoSans, fontSize = 12.sp)
                ReaderTextAction("撤销", paper, { lastMark?.let { strokes.remove(it.id); onDeleteAnnotation(it.id) } }, lastMark != null)
                ReaderTextAction("想法", paper, { editing = lastMark }, lastMark != null)
                ReaderTextAction("完成", paper, { drawing = false })
            }
        }
        editing?.let { mark ->
            NoteComposerSheet(mark.quoteText, mark.chapterTitle, mark.noteText, mark.color, mark.style,
                marks.any { it.id == mark.id }, paper, hazeState, onDismiss = { editing = null },
                onDelete = {
                    strokes.remove(mark.id)
                    editing = null
                    onDeleteAnnotation(mark.id)
                }) { note, color, style ->
                onUpsertAnnotation(mark.copy(noteText = note, color = color, style = style,
                    updatedAt = System.currentTimeMillis()))
                editing = null
            }
        }

        // ===== 目录与书签抽屉 =====
        AnimatedVisibility(visible = showDrawer, enter = fadeIn(), exit = fadeOut()) {
            ReaderLibraryDrawer(
                doc = navigationDoc,
                allowCoRead = false,
                onSearch = {},
                currentChapterIdx = currentPage,
                annotations = marks,
                coReadAnnotations = emptyList(),
                coReadEnabled = false,
                bookmarks = bookBookmarks,
                paper = paper,
                hazeState = hazeState,
                onToggleCoRead = {},
                onSelectChapter = { idx ->
                    val safe = idx.coerceIn(0, totalPages - 1)
                    currentPage = safe
                    showDrawer = false
                    showChrome = false
                    if (viewMode == PdfViewMode.SCROLL) {
                        scope.launch { scrollListState.scrollToItem(safe) }
                    }
                },
                onJumpToAnnotation = { ann ->
                    val target = ann.chapterIndex.coerceIn(0, totalPages - 1)
                    editing = ann
                    currentPage = target
                    viewport.reset()
                    if (viewMode == PdfViewMode.SCROLL) scope.launch { scrollListState.scrollToItem(target) }
                    showDrawer = false
                    showChrome = false
                },
                onDeleteAnnotation = onDeleteAnnotation,
                onJumpToCoRead = {},
                onJumpToBookmark = { bm ->
                    val safe = bm.chapterIndex.coerceIn(0, totalPages - 1)
                    currentPage = safe
                    showDrawer = false
                    showChrome = false
                    if (viewMode == PdfViewMode.SCROLL) {
                        scope.launch { scrollListState.scrollToItem(safe) }
                    }
                },
                onDeleteBookmark = onDeleteBookmark,
                onClose = { showDrawer = false }
            )
        }

        // ===== 阅读统计面板 =====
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

@Composable
private fun PdfModePill(
    label: String,
    active: Boolean,
    paper: PaperTheme,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (active) paper.titleAccentColor.copy(alpha = 0.18f) else paper.textColor.copy(alpha = 0.08f))
            .border(0.75.dp, if (active) paper.titleAccentColor else Color.Transparent, CircleShape)
            .tapScale(onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) paper.titleAccentColor else paper.textColor,
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            fontFamily = VresoSans,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
