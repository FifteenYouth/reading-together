package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

import android.os.Build
import android.graphics.Bitmap
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.BookBookmark
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.BookReadingStatSummary
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.HighlightColor
import com.readingtogether.reader.data.HighlightStyle
import com.readingtogether.reader.data.HighlightPreferences
import com.readingtogether.reader.data.rangesOverlap
import com.readingtogether.reader.data.readingDateKey
import com.readingtogether.reader.reader.engine.AnnotationCanvasDrawer
import com.readingtogether.reader.reader.engine.CurlDirection
import com.readingtogether.reader.reader.engine.FooterSlot
import com.readingtogether.reader.reader.engine.HeaderSlot
import com.readingtogether.reader.reader.engine.InlineBadgeRun
import com.readingtogether.reader.reader.engine.LaidOutPage
import com.readingtogether.reader.reader.engine.LineKind
import com.readingtogether.reader.reader.engine.PageCurlRenderer
import com.readingtogether.reader.reader.engine.PageLayoutEngine
import com.readingtogether.reader.reader.engine.PageNumberMode
import com.readingtogether.reader.reader.engine.PageSheetRenderer
import com.readingtogether.reader.reader.engine.PageTurnMode
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.engine.ReaderBackgroundDrawer
import com.readingtogether.reader.reader.engine.ReaderBookProgress
import com.readingtogether.reader.reader.parser.BookLocation
import com.readingtogether.reader.reader.engine.ReaderTypefaceProvider
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.DocumentRenderMode
import com.readingtogether.reader.reader.parser.LocalBookRepository
import com.readingtogether.reader.reader.parser.ReaderDocument
import com.readingtogether.reader.reader.parser.extractTextRange
import com.readingtogether.reader.reader.sync.WeReadAnchoringEngine
import com.readingtogether.reader.ui.components.AppearanceIcon
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.BookmarkIcon
import com.readingtogether.reader.ui.components.CloseIcon
import com.readingtogether.reader.ui.components.CoReadIcon
import com.readingtogether.reader.ui.components.LayoutTuneIcon
import com.readingtogether.reader.ui.components.MoonIcon
import com.readingtogether.reader.ui.components.SearchIcon
import com.readingtogether.reader.ui.components.StatsIcon
import com.readingtogether.reader.ui.components.SunIcon
import com.readingtogether.reader.ui.components.TocIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class ReaderPanel { Appearance, Layout, Stats }

private data class ActiveFootnoteState(
    val badge: InlineBadgeRun,
    val pageTopOffsetPx: Float
)

/** Real glyph/geometry bundle; only published after native pagination completes. */
private data class PublishedReaderLayout(
    val config: ReaderTypographyConfig,
    val pages: List<LaidOutPage>
)

// Exact logical metadata for native interaction regression; TalkBack still uses the
// existing human-readable chapter/page state description.
internal val ReaderPageStartKey = SemanticsPropertyKey<Int>("ReaderPageStart")
internal val ReaderPageEndKey = SemanticsPropertyKey<Int>("ReaderPageEnd")
internal val ReaderLogicalAnchorKey = SemanticsPropertyKey<Int>("ReaderLogicalAnchor")
internal val ReaderAppliedTrackingKey = SemanticsPropertyKey<Float>("ReaderAppliedTracking")
internal val ReaderAppliedLineHeightKey = SemanticsPropertyKey<Float>("ReaderAppliedLineHeight")
internal val ReaderBatteryLabelKey = SemanticsPropertyKey<String>("ReaderBatteryLabel")

private fun readerBatteryLabel(percent: Int?): String = percent?.let { "电量 $it%" } ?: "电量 —"

private data class CachedPageBitmap(
    val key: String,
    val bitmap: Bitmap
)

/** Keep recently visited illustration data bounded without recycling a bitmap that
 * an existing Canvas/display list or a native render worker may still hold. */
internal fun trimReaderImageCache(
    images: MutableMap<String, Bitmap>,
    protectedKeys: Set<String>,
    budgetBytes: Long = 24L * 1024L * 1024L
): Boolean {
    var retained = images.values.sumOf { it.allocationByteCount.toLong() }
    if (retained <= budgetBytes) return false
    var removed = false
    val entries = images.entries.iterator()
    while (retained > budgetBytes && entries.hasNext()) {
        val entry = entries.next()
        if (entry.key !in protectedKeys) {
            retained -= entry.value.allocationByteCount.toLong()
            entries.remove()
            removed = true
        }
    }
    return removed
}

private data class ActiveSelectionState(
    val chapterIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val color: HighlightColor = HighlightColor.LAMP,
    val style: HighlightStyle = HighlightStyle.WAVE,
    val isSweeping: Boolean = false,
    val existingAnnotationId: String? = null,
    val existingNoteText: String = "",
    val activeDragSide: Int = 0, // 0=idle, 1=extending start/left, 2=extending end/right
    val fingerTipX: Float? = null,
    val fingerTipY: Float? = null
)

private data class NoteComposerState(
    val chapterIndex: Int,
    val chapterTitle: String,
    val startOffset: Int,
    val endOffset: Int,
    val quoteText: String,
    val initialNote: String,
    val color: HighlightColor,
    val style: HighlightStyle,
    val existingId: String? = null
)

private sealed interface HitAnnotationResult {
    data class ThoughtBubble(val annotation: BookAnnotation) : HitAnnotationResult
    data class HighlightBody(val annotation: BookAnnotation) : HitAnnotationResult
}

@Composable
fun ReaderScreen(
    book: BookItem,
    initialChapterIndex: Int?,
    typography: ReaderTypographyConfig,
    repository: LocalBookRepository,
    bookAnnotations: List<BookAnnotation>,
    bookBookmarks: List<BookBookmark>,
    coReadAnnotations: List<CoReadAnnotation> = emptyList(),
    initialCoReadEnabled: Boolean = true,
    coReadUserId: String = "",
    onWithdrawThought: (String) -> Unit = {},
    onShareThought: ((BookAnnotation, Boolean) -> Unit)? = null,
    onRefreshCoRead: () -> Unit = {},
    bookStatSummary: BookReadingStatSummary = BookReadingStatSummary(),
    onRefreshBookStats: () -> Unit = {},
    onPickCustomBackground: () -> Unit = {},
    onPickCustomFont: (Boolean) -> Unit = {},
    onTypographyChange: (ReaderTypographyConfig) -> Unit,
    onProgressSave: (chapterIndex: Int, charOffset: Int, percent: Float) -> Unit,
    onUpsertAnnotation: (BookAnnotation) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onToggleBookmark: (chapterIndex: Int, chapterTitle: String, charOffset: Int, excerpt: String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onAddCoReadReply: (annotationId: String, content: String) -> Unit = { _, _ -> },
    onDeleteCoReadReply: (replyId: String) -> Unit = {},
    onRecordReadingSeconds: (Int) -> Unit,
    onBack: () -> Unit,
    onShowToast: (String) -> Unit,
    // Production defaults to background native layout/rendering. The native Robolectric
    // harness runs the same work on its deterministic UI dispatcher (not a fake renderer).
    renderDispatcher: CoroutineDispatcher = Dispatchers.Default,
    appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
    onSelectAppThemeMode: (AppThemeMode) -> Unit = {},
    onRecordReadingSecondsByDate: ((seconds: Int, dateKey: String) -> Unit)? = null,
    trackReadingTime: Boolean = true,
    initialCharOffset: Int = 0,
    highlightPreferences: HighlightPreferences = HighlightPreferences(),
    onHighlightChoice: (HighlightStyle?, HighlightColor?) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val paper = typography.effectivePaper
    var customBgBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(typography.customBgImagePath) {
        val path = typography.customBgImagePath
        customBgBitmap = if (!path.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching { android.graphics.BitmapFactory.decodeFile(path) }.getOrNull()
            }
        } else null
    }

    // ===== 前台活跃阅读时长心跳（切后台暂停，每 15 秒与退出时自动落库）=====
    var isResumed by remember(lifecycleOwner, book.id) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    val readingBuckets = remember(book.id) { ReaderHeartbeatBuckets() }
    var sessionAccumSec by remember(book.id) { mutableIntStateOf(0) }
    var hasReadablePage by remember(book.id) { mutableStateOf(false) }
    fun flushReadingSeconds() {
        val batch = readingBuckets.drain()
        if (batch.isEmpty()) return
        sessionAccumSec = 0
        val recordDated = onRecordReadingSecondsByDate
        if (recordDated != null) batch.forEach { (date, seconds) -> recordDated(seconds, date) }
        else onRecordReadingSeconds(batch.values.sum())
    }
    DisposableEffect(book.id) {
        onDispose { PageLayoutEngine.clearCache() }
    }
    DisposableEffect(lifecycleOwner, book.id) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE -> {
                    isResumed = false
                    flushReadingSeconds()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            flushReadingSeconds()
        }
    }
    LaunchedEffect(isResumed, hasReadablePage, book.id, trackReadingTime) {
        while (trackReadingTime && isResumed && hasReadablePage) {
            delay(1_000L)
            // A queued timer may resume just after pause/page loss. Do not
            // count an inactive second, or move previous-day seconds to today.
            if (!isResumed || !hasReadablePage) break
            readingBuckets.tick(readingDateKey())
            sessionAccumSec = readingBuckets.totalSeconds
            if (sessionAccumSec >= 15) flushReadingSeconds()
        }
    }

    val readerHazeState = remember { HazeState() }
    val readerChromeBackdrop = rememberMochiBackdrop(paper.bgColor)

    var document by remember(book.id) { mutableStateOf<ReaderDocument?>(null) }
    var isLoadingDoc by remember(book.id) { mutableStateOf(true) }

    var chapterIndex by remember(book.id) {
        mutableIntStateOf((initialChapterIndex ?: book.currentChapter).coerceAtLeast(0))
    }
    var openAttempt by remember(book.id) { mutableIntStateOf(0) }
    LaunchedEffect(book.id, book.localFilePath, openAttempt) {
        hasReadablePage = false
        isLoadingDoc = true
        document = try {
            repository.loadDocument(book, includePdfOutline = false).takeIf { it.chapters.isNotEmpty() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val loaded = document
        if (loaded != null && loaded.format in setOf("MOBI", "AZW3") && chapterIndex == 0 &&
            book.progress == 0f && book.currentCharOffset == 0 && loaded.chapters.firstOrNull()?.title == "目录" && initialChapterIndex == null) {
            chapterIndex = loaded.tocNodes.firstOrNull()?.chapterIndex ?: 0
        }
        isLoadingDoc = false
    }

    var anchorCharOffset by remember(book.id) {
        mutableIntStateOf(if (initialChapterIndex != null) initialCharOffset else book.currentCharOffset)
    }
    var pageIndexInChapter by remember(book.id) { mutableIntStateOf(0) }
    var progressEndOffset by remember(book.id) { mutableIntStateOf(-1) }
    var requestedScrollJump by remember(book.id) { mutableIntStateOf(0) }
    var didInitialAnchor by remember(book.id) { mutableStateOf(false) }

    var showChrome by remember { mutableStateOf(false) }
    var panel by remember(book.id) { mutableStateOf(ReaderPanel.Appearance) }
    var showPanel by remember(book.id) { mutableStateOf(false) }
    fun openPanel(next: ReaderPanel) {
        panel = next
        showPanel = true
    }
    var originalDirectory by remember(book.id) { mutableStateOf(false) }
    val returnStack = remember(book.id) { androidx.compose.runtime.mutableStateListOf<BookLocation>() }
    var showLibraryDrawer by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var searchQuery by androidx.compose.runtime.saveable.rememberSaveable(book.id) { mutableStateOf("") }
    var activeFootnote by remember { mutableStateOf<ActiveFootnoteState?>(null) }
    var activeSelection by remember { mutableStateOf<ActiveSelectionState?>(null) }
    var noteComposer by remember { mutableStateOf<NoteComposerState?>(null) }
    var lastHighlightColor by remember(highlightPreferences.color) { mutableStateOf(highlightPreferences.color ?: HighlightColor.LAMP) }
    var lastHighlightStyle by remember(highlightPreferences.style) { mutableStateOf(highlightPreferences.style) }
    var dismissedWeReadHint by remember(book.id) { mutableStateOf(false) }
    var coReadEnabled by remember(book.id) { mutableStateOf(!book.isPrivateImport && initialCoReadEnabled) }
    var activeCoReadDiscussionId by remember { mutableStateOf<String?>(null) }
    var lightboxImage by remember { mutableStateOf<Pair<Bitmap, String>?>(null) }
    val imageCache = remember(book.id) { linkedMapOf<String, Bitmap>() }
    fun openPlate(page: LaidOutPage): Boolean {
        val art = page.plate ?: return false
        val bitmap = imageCache[art.path] ?: return false
        lightboxImage = bitmap to page.chapterTitle
        return true
    }

    // Rendering failure should never turn a readable document into an application crash.
    // Restrict the fallback to this reader instance; the saved preference remains unchanged.
    var curlDegraded by remember(book.id, typography.turnMode) { mutableStateOf(false) }
    val turnMode = if (curlDegraded && typography.turnMode == PageTurnMode.SIMULATION) PageTurnMode.COVER else typography.turnMode


    var clockText by remember { mutableStateOf(currentClockString()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = currentClockString()
            delay(30_000L)
        }
    }

    BackHandler {
        when {
            lightboxImage != null -> lightboxImage = null
            activeCoReadDiscussionId != null -> activeCoReadDiscussionId = null
            noteComposer != null -> noteComposer = null
            activeSelection != null -> activeSelection = null
            activeFootnote != null -> activeFootnote = null
            showSearchSheet -> showSearchSheet = false
            showPanel -> showPanel = false
            showLibraryDrawer -> showLibraryDrawer = false
            showChrome -> showChrome = false
            else -> onBack()
        }
    }

    val sourcePath = document?.effectiveSourcePath
    var imageRefreshTick by remember { mutableIntStateOf(0) }

    Box(modifier = Modifier.fillMaxSize().background(paper.bgColor)) {
        if (isLoadingDoc || document == null) {
            Column(
                modifier = Modifier.align(Alignment.Center).widthIn(max = 420.dp).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(book.title, color = paper.textColor, fontFamily = VresoSans, fontWeight = FontWeight.Medium,
                    fontSize = 23.sp, lineHeight = 32.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (isLoadingDoc) {
                    CircularProgressIndicator(color = paper.titleAccentColor, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    Text("正在打开正文…", color = paper.mutedColor, fontSize = 14.sp)
                } else {
                    Text("无法读取正文。请确认文件完整后再试。", color = paper.mutedColor, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ReaderTextAction("返回", paper, onBack)
                        ReaderTextAction("重试", paper, { openAttempt++ })
                    }
                }
            }
            return@Box
        }

        val doc = document!!
        // 固定版式 PDF 与漫画画册自动路由至对应原生渲染引擎，同时共享前台读时心跳
        if (doc.renderMode == DocumentRenderMode.FIXED_PDF) {
            PdfReaderView(
                book = book,
                document = doc,
                initialPageIndex = (initialChapterIndex ?: book.currentChapter).coerceAtLeast(0),
                typography = typography,
                bookAnnotations = bookAnnotations,
                onUpsertAnnotation = onUpsertAnnotation,
                onDeleteAnnotation = onDeleteAnnotation,
                bookBookmarks = bookBookmarks,
                bookStatSummary = bookStatSummary,
                sessionSeconds = sessionAccumSec,
                onRefreshBookStats = onRefreshBookStats,
                onPageReadable = { hasReadablePage = it },
                onProgressSave = onProgressSave,
                onToggleBookmark = onToggleBookmark,
                onDeleteBookmark = onDeleteBookmark,
                onBack = onBack
            )
            return@Box
        }
        if (doc.renderMode == DocumentRenderMode.COMIC) {
            ComicReaderView(
                book = book,
                document = doc,
                initialPageIndex = (initialChapterIndex ?: book.currentChapter).coerceAtLeast(0),
                typography = typography,
                repository = repository,
                bookBookmarks = bookBookmarks,
                bookStatSummary = bookStatSummary,
                sessionSeconds = sessionAccumSec,
                onRefreshBookStats = onRefreshBookStats,
                onPageReadable = { hasReadablePage = it },
                onProgressSave = onProgressSave,
                onToggleBookmark = onToggleBookmark,
                onDeleteBookmark = onDeleteBookmark,
                onBack = onBack
            )
            return@Box
        }
        val safeChapterIdx = chapterIndex.coerceIn(0, doc.chapters.lastIndex)
        if (safeChapterIdx != chapterIndex) {
            // Downloaded editions may have fewer chapters than cloud metadata.
            // An offset associated with the missing chapter is not a valid EOF
            // anchor for the new edition's final chapter.
            Snapshot.withMutableSnapshot {
                chapterIndex = safeChapterIdx
                pageIndexInChapter = 0
                anchorCharOffset = 0
                progressEndOffset = -1
            }
        }
        val curChapter = doc.chapters[safeChapterIdx]

        val annotationsByChapter = remember(bookAnnotations) {
            bookAnnotations.filter { it.isAnchored }.groupBy { it.chapterIndex }
        }
        val curChapterAnnotations = annotationsByChapter[safeChapterIdx].orEmpty()
        val coReadByChapter = remember(coReadAnnotations) {
            coReadAnnotations.filter { it.isAnchored }.groupBy { it.chapterIndex }
        }
        val curChapterCoRead = if (coReadEnabled) coReadByChapter[safeChapterIdx].orEmpty() else emptyList()

        val bookProgress = remember(doc) { ReaderBookProgress(doc.chapters.map { it.totalChars }) }
        val totalBookChars = bookProgress.totalUnits.coerceAtLeast(1L)
        fun logicalPercent(chapter: Int, offset: Int): Float = bookProgress.percent(chapter, offset)
        fun pageProgressEnd(page: LaidOutPage): Int {
            val length = bookProgress.chapterUnits(page.chapterIndex)
            return if (page.pageIndexInChapter == page.totalPagesInChapter - 1) length
                else page.endCharOffset.coerceIn(0, length)
        }

        // Measure the actual inset-adjusted viewport in the ordinary composition. Never start
        // asynchronous native pagination from a measure-time subcomposition: on some hosts it
        // may be abandoned/recreated as window insets or glass layers attach.
        var stageSize by remember(book.id) { mutableStateOf(IntSize.Zero) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .onSizeChanged { stageSize = it }
        ) stage@{
            val fullWidthPx = stageSize.width.toFloat()
            val fullHeightPx = stageSize.height.toFloat()
            if (fullWidthPx <= 0f || fullHeightPx <= 0f) {
                Text("正在准备页面…", Modifier.align(Alignment.Center), color = paper.mutedColor, fontSize = 14.sp)
                return@stage
            }
            val requestedTypography = typography
            // Only geometry fields participate in a layout request. Theme, paper,
            // clock/battery slots and turn mode may update without repagination.
            val requestedLayout = remember(requestedTypography) {
                ReaderTypographyConfig().withLayoutFrom(requestedTypography)
            }
            val scaledD = density.fontScale * density.density
            fun topDp(config: ReaderTypographyConfig) = if (config.showHeader) 34.dp else 6.dp
            fun bottomDp(config: ReaderTypographyConfig) = if (config.showFooter) 28.dp else 6.dp
            fun hPad(config: ReaderTypographyConfig) = with(density) { config.horizontalMarginDp.dp.toPx() }
            fun vPad(config: ReaderTypographyConfig) = with(density) { config.verticalMarginDp.dp.toPx() }
            fun measuredWidth(config: ReaderTypographyConfig) = (fullWidthPx - hPad(config) * 2f).coerceAtLeast(120f)
            fun measuredHeight(config: ReaderTypographyConfig) = (fullHeightPx -
                with(density) { topDp(config).toPx() + bottomDp(config).toPx() } - vPad(config) * 2f).coerceAtLeast(180f)
            fun cachedChapter(index: Int, config: ReaderTypographyConfig) =
                PageLayoutEngine.getCachedPages(doc.bookId, index, measuredWidth(config), measuredHeight(config),
                    config, density.density, scaledD, hPad(config))

            // A chapter or actual viewport change gets a new host. Within the same
            // viewport/chapter, typography changes retain the last complete actual page,
            // paint it with its matching old geometry, and publish new glyphs atomically.
            var published by remember(doc.bookId, safeChapterIdx, stageSize, density.density, density.fontScale) {
                mutableStateOf<PublishedReaderLayout?>(null)
            }
            var prevChapterLastPage by remember(doc.bookId, safeChapterIdx, stageSize, density.density, density.fontScale) {
                mutableStateOf<LaidOutPage?>(null)
            }
            var nextChapterFirstPage by remember(doc.bookId, safeChapterIdx, stageSize, density.density, density.fontScale) {
                mutableStateOf<LaidOutPage?>(null)
            }
            var layoutAttempt by remember(safeChapterIdx, requestedLayout, stageSize) { mutableIntStateOf(0) }
            var layoutFailure by remember(safeChapterIdx, requestedLayout, stageSize) { mutableStateOf(false) }
            LaunchedEffect(safeChapterIdx, requestedLayout, stageSize, density.density, density.fontScale, layoutAttempt) {
                layoutFailure = false
                if (published == null) hasReadablePage = false
                val requestConfig = requestedTypography
                suspend fun paginate(chapter: com.readingtogether.reader.reader.parser.ParsedChapter): List<LaidOutPage> =
                    withContext(renderDispatcher) {
                        PageLayoutEngine.paginateChapter(
                            bookId = doc.bookId, chapter = chapter,
                            contentWidthPx = measuredWidth(requestConfig), contentHeightPx = measuredHeight(requestConfig),
                            density = density.density, scaledDensity = scaledD, config = requestConfig,
                            context = context, horizontalPaddingPx = hPad(requestConfig),
                            checkCancelled = { coroutineContext.ensureActive() }
                        )
                    }
                val computed = try { paginate(curChapter) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) {
                    android.util.Log.e("DengyeReader", "Page layout failed", e)
                    layoutFailure = true
                    if (published == null) hasReadablePage = false
                    else onShowToast("排版未完成，已保留原页面")
                    return@LaunchedEffect
                } catch (e: OutOfMemoryError) {
                    android.util.Log.e("DengyeReader", "Insufficient memory for page layout", e)
                    layoutFailure = true
                    if (published == null) hasReadablePage = false
                    else onShowToast("内存不足，已保留原页面")
                    return@LaunchedEffect
                }
                if (computed.isEmpty()) { layoutFailure = true; return@LaunchedEffect }
                coroutineContext.ensureActive()
                // Re-read the *latest* logical position here, not at job creation:
                // if the user turned a page while pagination ran, follow that turn.
                val anchor = anchorCharOffset.coerceIn(0, curChapter.totalChars.coerceAtLeast(0))
                val targetPage = PageLayoutEngine.pageForAnchor(computed, anchor)
                val initialPosition = progressEndOffset < 0
                val cachedPrev = if (safeChapterIdx > 0) cachedChapter(safeChapterIdx - 1, requestConfig)?.lastOrNull() else null
                val cachedNext = if (safeChapterIdx < doc.chapters.lastIndex) cachedChapter(safeChapterIdx + 1, requestConfig)?.firstOrNull() else null
                Snapshot.withMutableSnapshot {
                    published = PublishedReaderLayout(requestedLayout, computed)
                    pageIndexInChapter = targetPage
                    // Only a newly entered chapter establishes a fresh progress
                    // span. Reflow never rewrites the stored position to the new
                    // page start, or changes percentage because page count changed.
                    if (initialPosition) {
                        anchorCharOffset = if (anchor >= curChapter.totalChars) computed[targetPage].startCharOffset else anchor
                        progressEndOffset = pageProgressEnd(computed[targetPage])
                    }
                    prevChapterLastPage = cachedPrev
                    nextChapterFirstPage = cachedNext
                    didInitialAnchor = true
                    hasReadablePage = true
                    layoutFailure = false
                    // A geometry publication invalidates an in-flight pixel-level
                    // selection gesture, not the underlying logical annotation.
                    activeSelection = activeSelection?.copy(isSweeping = false, activeDragSide = 0, fingerTipX = null, fingerTipY = null)
                    activeFootnote = null
                }
                // Publish first, then prefetch using this same matching geometry.
                suspend fun prefetch(index: Int, last: Boolean): LaidOutPage? {
                    val adjacent = doc.chapters.getOrNull(index) ?: return null
                    return try {
                        val pages = paginate(adjacent)
                        if (last) pages.lastOrNull() else pages.firstOrNull()
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { android.util.Log.w("DengyeReader", "Adjacent chapter prefetch skipped", e); null }
                    catch (e: OutOfMemoryError) { android.util.Log.w("DengyeReader", "Adjacent chapter prefetch skipped under memory pressure", e); null }
                }
                if (cachedNext == null) nextChapterFirstPage = prefetch(safeChapterIdx + 1, last = false)
                if (cachedPrev == null) prevChapterLastPage = prefetch(safeChapterIdx - 1, last = true)
            }

            val appliedLayout = published
            // Shadow the requested config only within the actual drawn page subtree:
            // ink/material changes remain instant, but glyph paint and geometry never
            // get out of sync with the immutable page list.
            val typography = requestedTypography.withLayoutFrom(appliedLayout?.config ?: requestedLayout)
            val curPages = appliedLayout?.pages.orEmpty()
            val topMetaDp = topDp(typography)
            val bottomMetaDp = bottomDp(typography)
            val topMetaPx = with(density) { topMetaDp.toPx() }
            val bottomMetaPx = with(density) { bottomMetaDp.toPx() }
            val hPadPx = hPad(typography)
            val topStagePadPx = vPad(typography)
            val pageOffsetY = topMetaPx + topStagePadPx
            val contentWidthPx = measuredWidth(typography)
            val contentHeightPx = measuredHeight(typography)
            if (layoutFailure && curPages.isEmpty()) {
                Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("无法排版当前章节", color = paper.textColor, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                    Text("请重试或返回详情。", color = paper.mutedColor, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ReaderTextAction("返回", paper, onBack)
                        ReaderTextAction("重试", paper, { layoutAttempt++ })
                    }
                }
                return@stage
            }

            val safePageIdx = pageIndexInChapter.coerceIn(0, (curPages.size - 1).coerceAtLeast(0))
            val currentPage = curPages.getOrNull(safePageIdx)
            if (currentPage == null) {
                Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = paper.titleAccentColor, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    Text("正在排版当前章节…", color = paper.mutedColor, fontSize = 14.sp)
                }
                return@stage
            }
            val batteryUsed = (typography.showHeader &&
                (typography.headerLeft == HeaderSlot.BATTERY || typography.headerRight == HeaderSlot.BATTERY)) ||
                (typography.showFooter && listOf(typography.footerLeft, typography.footerCenter, typography.footerRight)
                    .contains(FooterSlot.BATTERY))
            val batteryState = rememberReaderBatteryPercent(batteryUsed)

            val prevPage = curPages.getOrNull(safePageIdx - 1) ?: prevChapterLastPage
            val nextPage = curPages.getOrNull(safePageIdx + 1) ?: nextChapterFirstPage

            val isCurrentPageBookmarked = currentPage != null && bookBookmarks.any {
                it.chapterIndex == safeChapterIdx && abs(it.charOffset - currentPage.startCharOffset) <= 180
            }

            fun moveToPage(index: Int, anchorOverride: Int? = null, fromScroll: Boolean = false) {
                val next = curPages.getOrNull(index) ?: return
                val prior = pageIndexInChapter
                Snapshot.withMutableSnapshot {
                    pageIndexInChapter = index
                    anchorCharOffset = anchorOverride?.coerceIn(0, curChapter.totalChars.coerceAtLeast(0))
                        ?: next.startCharOffset
                    val end = pageProgressEnd(next)
                    progressEndOffset = if (anchorOverride == null && index > prior)
                        maxOf(progressEndOffset, end) else end
                    if (!fromScroll) requestedScrollJump++
                }
            }

            fun requestChapter(index: Int, anchor: Int = 0) {
                Snapshot.withMutableSnapshot {
                    chapterIndex = index.coerceIn(doc.chapters.indices)
                    anchorCharOffset = anchor
                    progressEndOffset = -1
                    pageIndexInChapter = 0
                    requestedScrollJump++
                    didInitialAnchor = false
                }
            }

            fun jumpToLocation(targetChapter: Int, targetCharOffset: Int, keepChrome: Boolean = false) {
                val safeTarget = targetChapter.coerceIn(doc.chapters.indices)
                activeSelection = null
                activeFootnote = null
                noteComposer = null
                showLibraryDrawer = false
                showSearchSheet = false
                if (!keepChrome) showChrome = false
                if (safeTarget == safeChapterIdx) {
                    moveToPage(PageLayoutEngine.pageForAnchor(curPages, targetCharOffset), anchorOverride = targetCharOffset)
                } else requestChapter(safeTarget, targetCharOffset)
            }

            val scrollPages = if (turnMode == PageTurnMode.SCROLL) key(appliedLayout?.config, safeChapterIdx) {
                rememberLazyListState(initialFirstVisibleItemIndex = safePageIdx)
            } else null
            fun readingLocation(): BookLocation {
                val page = scrollPages?.let { curPages.getOrNull(it.firstVisibleItemIndex) }
                if (page == null) return BookLocation(safeChapterIdx, anchorCharOffset)
                val top = scrollPages.firstVisibleItemScrollOffset
                val offset = if (top == 0) page.startCharOffset else
                    page.lines.firstOrNull { it.bottomY > top }?.charStartOffset ?: page.startCharOffset
                return BookLocation(page.chapterIndex, offset)
            }
            fun follow(location: BookLocation) {
                val from = readingLocation()
                if (location == returnStack.lastOrNull()) returnStack.removeLast()
                else if (from != location && from != returnStack.lastOrNull()) {
                    if (returnStack.size >= 32) returnStack.removeAt(0)
                    returnStack.add(from)
                }
                jumpToLocation(location.chapterIndex, location.charOffset)
            }
            fun returnToText() {
                val prior = returnStack.removeLastOrNull() ?: return
                jumpToLocation(prior.chapterIndex, prior.charOffset)
            }
            BackHandler(enabled = returnStack.isNotEmpty() && !showChrome && !showPanel && !showLibraryDrawer &&
                !showSearchSheet && activeSelection == null && activeFootnote == null && lightboxImage == null &&
                noteComposer == null && activeCoReadDiscussionId == null) { returnToText() }
            val openLink by rememberUpdatedState<(LaidOutPage, Float, Float) -> Boolean> { page, x, y ->
                val link = page.linkRegions.firstOrNull { it.rect.contains(x, y) }?.link
                when {
                    link == null -> false
                    link.opensContents -> {
                        originalDirectory = true
                        showLibraryDrawer = true
                        true
                    }
                    link.destination == null -> {
                        onShowToast("书内链接的目标不存在")
                        true
                    }
                    else -> {
                        if (link.missingAnchor) onShowToast("未找到小节，已定位到所在文件开头")
                        follow(link.destination)
                        true
                    }
                }
            }

            fun findHitCoRead(page: LaidOutPage, tapX: Float, localY: Float, list: List<CoReadAnnotation>): CoReadAnnotation? {
                if (list.isEmpty()) return null
                for (cr in list.asReversed()) {
                    val rects = PageLayoutEngine.computeRangeRects(page, cr.startOffset, cr.endOffset)
                    if (rects.isEmpty()) continue
                    val anchorRect = rects.firstOrNull { it.isRangeEnd } ?: rects.last()
                    val rad = 7.4f * density.density
                    val cx = (anchorRect.rect.right + rad * 0.95f).coerceAtMost(fullWidthPx - rad - 4f * density.density)
                    val cy = anchorRect.baselineY - anchorRect.fontSizePx * 0.62f
                    if (hypot(tapX - cx, localY - cy) <= 20f * density.density ||
                        hypot(tapX - (cx + rad * 2.15f), localY - cy) <= 18f * density.density
                    ) {
                        return cr
                    }
                }
                for (cr in list.asReversed()) {
                    val rects = PageLayoutEngine.computeRangeRects(page, cr.startOffset, cr.endOffset)
                    if (rects.any { lr ->
                            val padX = 5f * density.density
                            val padY = 4f * density.density
                            tapX in (lr.rect.left - padX)..(lr.rect.right + padX) &&
                                localY in (lr.lineTop - padY)..(lr.lineBottom + padY)
                        }
                    ) {
                        return cr
                    }
                }
                return null
            }

            fun findHitAnnotation(page: LaidOutPage, tapX: Float, localY: Float, list: List<BookAnnotation>): HitAnnotationResult? {
                // 优先判断「思」微气泡（点击直接打开写想法/编辑想法）
                for (ann in list.asReversed()) {
                    if (ann.noteText.isBlank()) continue
                    val rects = PageLayoutEngine.computeRangeRects(page, ann.startOffset, ann.endOffset)
                    if (rects.isEmpty()) continue
                    val anchorRect = rects.firstOrNull { it.isRangeEnd } ?: rects.last()
                    val rad = 7.2f * density.density
                    val cx = (anchorRect.rect.right + rad * 0.95f).coerceAtMost(fullWidthPx - rad - 4f * density.density)
                    val cy = anchorRect.baselineY - anchorRect.fontSizePx * 0.62f
                    if (hypot(tapX - cx, localY - cy) <= 18f * density.density) {
                        return HitAnnotationResult.ThoughtBubble(ann)
                    }
                }
                // 再判断划线正文（点击直接整句选定，随时改色/改样式/写想法/删除）
                for (ann in list.asReversed()) {
                    val rects = PageLayoutEngine.computeRangeRects(page, ann.startOffset, ann.endOffset)
                    if (rects.any { lr ->
                            val padX = 5f * density.density
                            val padY = 4f * density.density
                            tapX in (lr.rect.left - padX)..(lr.rect.right + padX) &&
                                localY in (lr.lineTop - padY)..(lr.lineBottom + padY)
                        }
                    ) {
                        return HitAnnotationResult.HighlightBody(ann)
                    }
                }
                return null
            }

            LaunchedEffect(currentPage, nextPage, prevPage, sourcePath) {
                if (currentPage == null) return@LaunchedEffect
                val nearby = listOfNotNull(currentPage, nextPage, prevPage).flatMap { it.images }
                for (img in nearby.distinctBy { it.zipEntryPath }) {
                    val cached = imageCache.remove(img.zipEntryPath)
                    if (cached != null) imageCache[img.zipEntryPath] = cached
                    else {
                        val bmp = repository.loadBookImage(
                            sourceFilePath = sourcePath,
                            entryPath = img.zipEntryPath,
                            localFilePath = img.localFilePath,
                            maxWidthPx = fullWidthPx.roundToInt()
                        )
                        if (bmp != null) {
                            imageCache[img.zipEntryPath] = bmp
                            imageRefreshTick++
                        }
                    }
                }
                val protectedImages = listOfNotNull(currentPage, prevPage, nextPage)
                    .flatMap { it.images }.mapTo(hashSetOf()) { it.zipEntryPath }
                val trimmed = trimReaderImageCache(imageCache, protectedImages)
                if (trimmed) imageRefreshTick++
            }

            val currentPct = logicalPercent(safeChapterIdx,
                progressEndOffset.takeIf { it >= 0 } ?: pageProgressEnd(currentPage))
            LaunchedEffect(safeChapterIdx, anchorCharOffset, progressEndOffset, didInitialAnchor) {
                if (!didInitialAnchor || progressEndOffset < 0) return@LaunchedEffect
                onProgressSave(safeChapterIdx, anchorCharOffset, currentPct)
            }

            fun stepPage(delta: Int) {
                activeFootnote = null
                activeSelection = null
                val nextIdx = safePageIdx + delta
                when {
                    nextIdx in curPages.indices -> moveToPage(nextIdx)
                    delta > 0 && safeChapterIdx < doc.chapters.lastIndex -> requestChapter(safeChapterIdx + 1)
                    delta < 0 && safeChapterIdx > 0 -> requestChapter(safeChapterIdx - 1,
                        doc.chapters[safeChapterIdx - 1].totalChars)
                    else -> onShowToast(if (delta > 0) "已至全书末页" else "已至全书首页")
                }
            }

            fun pagePercent(p: LaidOutPage): Float =
                if (p.chapterIndex == safeChapterIdx && p.pageIndexInChapter == safePageIdx) currentPct
                else logicalPercent(p.chapterIndex, pageProgressEnd(p))

            fun formatPageLabel(p: LaidOutPage): String = when (typography.pageNumberMode) {
                PageNumberMode.CHAPTER_TOTAL -> "${p.pageIndexInChapter + 1} / ${p.totalPagesInChapter}"
                PageNumberMode.CHAPTER_REMAINING -> {
                    val rem = (p.totalPagesInChapter - p.pageIndexInChapter - 1).coerceAtLeast(0)
                    if (rem == 0) "本章末页" else "本章余 $rem 页"
                }
                PageNumberMode.BOOK_TOTAL -> {
                    val chChars = doc.chapters.getOrNull(p.chapterIndex)?.totalChars?.coerceAtLeast(1) ?: 1
                    val avgCharsPerPage = (chChars.toFloat() / p.totalPagesInChapter.coerceAtLeast(1)).coerceAtLeast(180f)
                    val estTotal = (totalBookChars / avgCharsPerPage).roundToInt().coerceAtLeast(p.totalPagesInChapter)
                    val pctRatio = pagePercent(p) / 100f
                    val estCur = (estTotal * pctRatio).roundToInt().coerceIn(1, estTotal)
                    "$estCur / $estTotal 页"
                }
            }

            // ===== 所有动态状态通过 rememberUpdatedState 供单一手势协程永久读取（彻底根治「划一次后失效」！）=====
            val latestCurPage by rememberUpdatedState(currentPage)
            val latestPrevPage by rememberUpdatedState(prevPage)
            val latestNextPage by rememberUpdatedState(nextPage)
            val latestCurChapter by rememberUpdatedState(curChapter)
            val latestSafeChapterIdx by rememberUpdatedState(safeChapterIdx)
            val latestCurAnnotations by rememberUpdatedState(curChapterAnnotations)
            val latestCurCoRead by rememberUpdatedState(curChapterCoRead)
            val latestCoReadEnabled by rememberUpdatedState(coReadEnabled)
            val latestActiveSelection by rememberUpdatedState(activeSelection)
            val latestActiveFootnote by rememberUpdatedState(activeFootnote)
            val latestShowChrome by rememberUpdatedState(showChrome)
            val latestShowAnySubPanel by rememberUpdatedState(showPanel)
            val latestShowLibraryDrawer by rememberUpdatedState(showLibraryDrawer)
            val latestLastColor by rememberUpdatedState(lastHighlightColor)
            val latestLastStyle by rememberUpdatedState(lastHighlightStyle)
            val latestStepPage by rememberUpdatedState<(Int) -> Unit> { d -> stepPage(d) }

            val currentDisplayPct = pagePercent(currentPage)
            val showWeReadAheadBanner = !book.isPrivateImport && !dismissedWeReadHint &&
                book.wereadProgress > 0f &&
                book.wereadProgress >= currentDisplayPct + 5f &&
                !showChrome &&
                activeSelection == null &&
                noteComposer == null &&
                !showPanel &&
                !showLibraryDrawer &&
                !showSearchSheet &&
                activeCoReadDiscussionId == null
            // Reading itself does not need a retained off-screen blur layer. Keep the same
            // page/gesture subtree alive; attach only this draw modifier while an actual glass
            // consumer is visible, retaining it through the chrome's fade-out.
            val overlayNeedsGlass = showPanel || showLibraryDrawer || showSearchSheet ||
                activeSelection != null || activeFootnote != null || noteComposer != null ||
                activeCoReadDiscussionId != null || showWeReadAheadBanner
            val wantsMochiChrome = showChrome && !overlayNeedsGlass &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            val needsHaze = overlayNeedsGlass || (showChrome && !wantsMochiChrome)
            var retainPageGlass by remember { mutableStateOf(false) }
            var retainMochiChrome by remember { mutableStateOf(false) }
            LaunchedEffect(needsHaze) {
                if (needsHaze) retainPageGlass = true
                else if (retainPageGlass) { delay(300); retainPageGlass = false }
            }
            LaunchedEffect(wantsMochiChrome, overlayNeedsGlass) {
                if (wantsMochiChrome) retainMochiChrome = true
                else if (overlayNeedsGlass) retainMochiChrome = false
                else if (retainMochiChrome) { delay(220); retainMochiChrome = false }
            }
            // Mutually exclusive sources, with no off-screen capture in pure reading.
            val chromeBackdrop = if (wantsMochiChrome || (retainMochiChrome && !overlayNeedsGlass && !needsHaze))
                readerChromeBackdrop else null
            Box(modifier = Modifier.fillMaxSize()
                .then(if (chromeBackdrop != null) Modifier.mochiBackdropSource(chromeBackdrop)
                    else if (needsHaze || retainPageGlass) Modifier.hazeSource(state = readerHazeState)
                    else Modifier)
                .semantics {
                    contentDescription = "阅读正文"
                    stateDescription = "${curChapter.title}，第 ${safePageIdx + 1} 页"
                    this[ReaderPageStartKey] = currentPage.startCharOffset
                    this[ReaderPageEndKey] = currentPage.endCharOffset
                    this[ReaderLogicalAnchorKey] = anchorCharOffset
                    this[ReaderAppliedTrackingKey] = typography.effectiveLetterSpacingEm
                    this[ReaderAppliedLineHeightKey] = typography.lineHeightMultiplier
                    if (batteryUsed) this[ReaderBatteryLabelKey] = readerBatteryLabel(batteryState.value)
                }
            ) {
                if (turnMode == PageTurnMode.SIMULATION) {
                    key(fullWidthPx, fullHeightPx, requireNotNull(appliedLayout).config) {
                    val curlRenderer = remember { PageCurlRenderer() }
                    // Pointer samples update draw state synchronously; spawning paired snapTo
                    // coroutines for every touch event caused contention with the release spring.
                    var curlTouchX by remember { mutableFloatStateOf(fullWidthPx) }
                    var curlTouchY by remember { mutableFloatStateOf(fullHeightPx) }
                    val turnScope = rememberCoroutineScope()
                    suspend fun animateCurlX(target: Float, millis: Int) =
                        animate(curlTouchX, target, animationSpec = tween(millis, easing = FastOutSlowInEasing)) { value, _ ->
                            curlTouchX = value
                        }
                    suspend fun animateCurlY(target: Float, millis: Int) =
                        animate(curlTouchY, target, animationSpec = tween(millis, easing = FastOutSlowInEasing)) { value, _ ->
                            curlTouchY = value
                        }
                    var curlDirection by remember { mutableStateOf(CurlDirection.NONE) }
                    var curlCornerY by remember { mutableFloatStateOf(fullHeightPx) }
                    var clampSpineForCurl by remember { mutableStateOf(true) }
                    var isAnimatingCurl by remember { mutableStateOf(false) }

                    val wInt = fullWidthPx.roundToInt().coerceAtLeast(16)
                    val hInt = fullHeightPx.roundToInt().coerceAtLeast(16)
                    val scaledD = density.fontScale * density.density

                    var curPageBmp by remember { mutableStateOf<CachedPageBitmap?>(null) }
                    var prevPageBmp by remember { mutableStateOf<CachedPageBitmap?>(null) }
                    var nextPageBmp by remember { mutableStateOf<CachedPageBitmap?>(null) }

                    // Observe mutation of the non-state image cache, while identifying
                    // only this page's image contents for a render key.
                    @Suppress("UNUSED_EXPRESSION")
                    imageRefreshTick
                    fun bmpKey(pg: LaidOutPage?): String? {
                        if (pg == null) return null
                        val pageImageHash = pg.images.fold(1) { hash, placement ->
                            val bitmap = imageCache[placement.zipEntryPath]
                            31 * hash + (bitmap?.let { System.identityHashCode(it) + it.generationId } ?: 0)
                        }
                        val annHash = annotationsByChapter[pg.chapterIndex]?.hashCode() ?: 0
                        val crHash = if (coReadEnabled) coReadByChapter[pg.chapterIndex]?.hashCode() ?: 0 else -1
                        val bgHash = "${typography.customBgImagePath}_${typography.effectiveIsDark}_${typography.effectiveCustomBgScrimAlpha}_${customBgBitmap?.generationId}".hashCode()
                        val hfHash = "${typography.showHeader}_${typography.headerOffsetDp}_${typography.footerOffsetDp}_${typography.headerLeft}_${typography.headerRight}_${typography.showFooter}_${typography.footerLeft}_${typography.footerCenter}_${typography.footerRight}_${typography.pageNumberMode}_${typography.horizontalMarginDp}_${typography.verticalMarginDp}_${typography.paragraphSpacingDp}_${typography.customFontPath}_${typography.titleFont.key}_${typography.titleFontPath}".hashCode()
                        return "${doc.bookId}_${pg.chapterIndex}_${pg.pageIndexInChapter}_${pg.startCharOffset}_${pg.endCharOffset}_${pg.totalPagesInChapter}_${typography.fontSizeSp}_${typography.lineHeightMultiplier}_${typography.font.key}_${typography.quoteFont.key}_${paper.key}_${typography.effectiveLetterSpacingEm}_${pagePercent(pg)}_${wInt}_${hInt}_${scaledD}_${pageImageHash}_${annHash}_${coReadEnabled}_${crHash}_${bgHash}_$hfHash"
                    }

                    val curKey = bmpKey(currentPage)
                    val prevKey = bmpKey(prevPage)
                    val nextKey = bmpKey(nextPage)
                    // Hold the accepted current/target frames for the duration of a curl.
                    // Minute ticks or arriving image/annotation content cannot interrupt the
                    // gesture; after commit/cancel the exact current keys are rendered again.
                    val activeCurl = curlDirection != CurlDirection.NONE
                    val validCurBitmap = curPageBmp?.takeIf { activeCurl || it.key == curKey }
                    val validPrevBitmap = prevPageBmp?.takeIf { curlDirection == CurlDirection.PREV || it.key == prevKey }
                    val validNextBitmap = nextPageBmp?.takeIf { curlDirection == CurlDirection.NEXT || it.key == nextKey }
                    val latestCurBmp by rememberUpdatedState(validCurBitmap)
                    val latestPrevBmp by rememberUpdatedState(validPrevBitmap)
                    val latestNextBmp by rememberUpdatedState(validNextBitmap)
                    LaunchedEffect(curKey, prevKey, nextKey, activeCurl) {
                        if (activeCurl || currentPage == null || curKey == null) return@LaunchedEffect
                        // Keep only bitmaps for the three actual positions. A stale previous
                        // page bitmap must never masquerade as a newly selected current page.
                        val existing = listOfNotNull(curPageBmp, prevPageBmp, nextPageBmp)
                            .filter { it.key in listOf(curKey, prevKey, nextKey) }
                        curPageBmp = existing.firstOrNull { it.key == curKey }
                        nextPageBmp = existing.firstOrNull { it.key == nextKey }
                        prevPageBmp = existing.firstOrNull { it.key == prevKey }
                        val requiredImages = listOfNotNull(currentPage, nextPage, prevPage)
                            .flatMap { it.images }.mapTo(hashSetOf()) { it.zipEntryPath }
                        val imagesSnapshot = requiredImages.mapNotNull { path -> imageCache[path]?.let { path to it } }.toMap()

                        suspend fun ensureBmp(pg: LaidOutPage?, key: String?, existing: CachedPageBitmap?): CachedPageBitmap? {
                            if (pg == null || key == null) return null
                            if (existing?.key == key) return existing
                            return withContext(renderDispatcher) {
                                val bmp = PageSheetRenderer.renderPageToBitmap(
                                    widthPx = wInt, heightPx = hInt,
                                    topMetaPx = topMetaPx, bottomMetaPx = bottomMetaPx,
                                    topStagePadPx = topStagePadPx, horizontalPaddingPx = hPadPx,
                                    page = pg, bookTitle = doc.title,
                                    progressPercent = pagePercent(pg),
                                    pageLabel = formatPageLabel(pg),
                                    clockText = clockText, typography = typography,
                                    imageCache = imagesSnapshot, context = context,
                                    density = density.density, scaledDensity = scaledD,
                                    chapterAnnotations = annotationsByChapter[pg.chapterIndex].orEmpty(),
                                    chapterCoReadAnnotations = coReadByChapter[pg.chapterIndex].orEmpty(),
                                    coReadEnabled = coReadEnabled,
                                    customBgBitmap = customBgBitmap,
                                    liveMetadataOverlay = true
                                )
                                // Prepares native texture upload before the first animated frame.
                                bmp.prepareToDraw()
                                CachedPageBitmap(key, bmp)
                            }
                        }

                        try {
                            ensureBmp(currentPage, curKey, curPageBmp)?.let { curPageBmp = it }
                            nextPageBmp = ensureBmp(nextPage, nextKey, nextPageBmp)
                            prevPageBmp = ensureBmp(prevPage, prevKey, prevPageBmp)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            android.util.Log.e("DengyeReader", "Curl page rendering failed", e)
                            curPageBmp = null; prevPageBmp = null; nextPageBmp = null
                            curlDegraded = true
                            onShowToast("仿真翻页不可用，本次阅读暂用覆盖翻页")
                        } catch (e: OutOfMemoryError) {
                            android.util.Log.e("DengyeReader", "Insufficient memory for curl bitmaps", e)
                            curPageBmp = null; prevPageBmp = null; nextPageBmp = null
                            curlDegraded = true
                            onShowToast("设备内存不足，本次阅读暂用覆盖翻页")
                        }
                    }

                    fun commitNextSynchronously() {
                        if (latestNextBmp != null) {
                            prevPageBmp = latestCurBmp
                            curPageBmp = latestNextBmp
                            nextPageBmp = null
                        }
                        latestStepPage(1)
                        curlDirection = CurlDirection.NONE
                    }

                    fun commitPrevSynchronously() {
                        if (latestPrevBmp != null) {
                            nextPageBmp = latestCurBmp
                            curPageBmp = latestPrevBmp
                            prevPageBmp = null
                        }
                        latestStepPage(-1)
                        curlDirection = CurlDirection.NONE
                    }

                    fun animateCurlTurn(delta: Int, fromY: Float) {
                        if (isAnimatingCurl || latestCurPage == null) return
                        val hasTarget = latestCurBmp != null && if (delta > 0) (latestNextPage != null && latestNextBmp != null)
                            else (latestPrevPage != null && latestPrevBmp != null)
                        if (!hasTarget) {
                            // Prefetch/bitmap creation is optional. A quick boundary turn should
                            // request the real neighboring chapter, not claim the book has ended.
                            latestStepPage(delta)
                            return
                        }
                        isAnimatingCurl = true
                        clampSpineForCurl = false
                        val corner = if (fromY < fullHeightPx * 0.40f) 0f else fullHeightPx
                        curlCornerY = corner
                        turnScope.launch {
                            if (delta > 0) {
                                curlDirection = CurlDirection.NEXT
                                val startY = if (corner > 1f) (fullHeightPx - 36f * density.density) else (36f * density.density)
                                curlTouchX = fullWidthPx * 0.94f
                                curlTouchY = startY
                                val jobX = launch { animateCurlX(-fullWidthPx * 0.96f, 340) }
                                val midArcY = if (corner > 1f) fullHeightPx * 0.72f else fullHeightPx * 0.28f
                                animateCurlY(midArcY, 150)
                                animateCurlY(if (corner > 1f) fullHeightPx - 18f else 18f, 190)
                                jobX.join()
                                commitNextSynchronously()
                            } else {
                                curlDirection = CurlDirection.PREV
                                val startY = if (corner > 1f) fullHeightPx - 20f else 20f
                                curlTouchX = -fullWidthPx * 0.96f
                                curlTouchY = startY
                                val jobX = launch { animateCurlX(fullWidthPx, 320) }
                                val midArcY = if (corner > 1f) fullHeightPx * 0.76f else fullHeightPx * 0.24f
                                animateCurlY(midArcY, 140)
                                animateCurlY(if (corner > 1f) fullHeightPx - 12f else 12f, 180)
                                jobX.join()
                                commitPrevSynchronously()
                            }
                            isAnimatingCurl = false
                        }
                    }

                    // 永不因位图/划线/心跳重启的单一统一手势状态机！
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(fullWidthPx, fullHeightPx) {
                                val slop = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val downPos = down.position
                                    val downId = down.id

                                    if (isAnimatingCurl || latestActiveSelection != null) {
                                        return@awaitEachGesture
                                    }

                                    // 360ms 内判定：抬起 → TAP；超越 touchSlop → DRAG（翻页）；超时仍按住 → 长按自由滑动选字
                                    var outcome = 0 // 0=longpress, 1=tap, 2=drag
                                    var lastPos = downPos
                                    val earlyResult: Int? = withTimeoutOrNull(360L) {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val ch = event.changes.firstOrNull { it.id == downId } ?: return@withTimeoutOrNull 1
                                            if (!ch.pressed) return@withTimeoutOrNull 1
                                            lastPos = ch.position
                                            if (hypot(ch.position.x - downPos.x, ch.position.y - downPos.y) > slop) {
                                                return@withTimeoutOrNull 2
                                            }
                                        }
                                        1
                                    }
                                    outcome = earlyResult ?: 0

                                    when (outcome) {
                                        0 -> {
                                            // ===== 长按：只选中指尖起点的字，不抬手自由左右/上下划选！=====
                                            val pg = latestCurPage ?: return@awaitEachGesture
                                            if (openPlate(pg)) return@awaitEachGesture
                                            val anchorHit = PageLayoutEngine.hitTestChar(pg, downPos.x, downPos.y - pageOffsetY)
                                                ?: return@awaitEachGesture
                                            val anchorOff = anchorHit.charOffset
                                            var lastOff = anchorOff
                                            var lastEnd = anchorHit.charEndOffset
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            activeFootnote = null
                                            showChrome = false
                                            showPanel = false
                                            showLibraryDrawer = false
                                            activeSelection = ActiveSelectionState(
                                                chapterIndex = latestSafeChapterIdx,
                                                startOffset = anchorOff,
                                                endOffset = anchorHit.charEndOffset,
                                                color = latestLastColor,
                                                style = latestLastStyle,
                                                isSweeping = true,
                                                activeDragSide = 2,
                                                fingerTipX = downPos.x,
                                                fingerTipY = downPos.y
                                            )
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val ch = event.changes.firstOrNull { it.id == downId } ?: break
                                                if (!ch.pressed) break
                                                ch.consume()
                                                val curHit = PageLayoutEngine.hitTestChar(pg, ch.position.x, ch.position.y - pageOffsetY)
                                                val liveLast = curHit?.charOffset ?: lastOff
                                                val crossed = liveLast != lastOff
                                                if (crossed) {
                                                    lastOff = liveLast
                                                    lastEnd = curHit?.charEndOffset ?: lastEnd
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                val s = minOf(anchorOff, lastOff)
                                                val e = maxOf(anchorHit.charEndOffset, lastEnd)
                                                val side = if (lastOff < anchorOff) 1 else 2
                                                activeSelection = activeSelection?.copy(
                                                    startOffset = s,
                                                    endOffset = e,
                                                    isSweeping = true,
                                                    activeDragSide = side,
                                                    fingerTipX = ch.position.x,
                                                    fingerTipY = ch.position.y
                                                )
                                            }
                                            activeSelection = activeSelection?.copy(
                                                isSweeping = false,
                                                activeDragSide = 0,
                                                fingerTipX = null,
                                                fingerTipY = null
                                            )
                                        }

                                        1 -> {
                                            // ===== 单击 =====
                                            if (latestActiveFootnote != null) { activeFootnote = null; return@awaitEachGesture }
                                            if (latestShowAnySubPanel || latestShowLibraryDrawer) {
                                                showPanel = false; showLibraryDrawer = false; return@awaitEachGesture
                                            }
                                            if (latestShowChrome) { showChrome = false; return@awaitEachGesture }
                                            val pg = latestCurPage ?: return@awaitEachGesture
                                            val localY = downPos.y - pageOffsetY
                                            val hitFn = pg.footnotes.firstOrNull { it.hitRect.contains(downPos.x, localY) }
                                            if (hitFn != null) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                activeFootnote = ActiveFootnoteState(hitFn, pageOffsetY)
                                                return@awaitEachGesture
                                            }
                                            if (openLink(pg, downPos.x, localY)) return@awaitEachGesture
                                            val hitImg = pg.images.firstOrNull { it.destRect.contains(downPos.x, localY) }
                                            if (hitImg != null) {
                                                val bmp = imageCache[hitImg.zipEntryPath]
                                                if (bmp != null) {
                                                    lightboxImage = bmp to hitImg.caption
                                                    return@awaitEachGesture
                                                }
                                            }
                                            if (latestCoReadEnabled) {
                                                val hitCr = findHitCoRead(pg, downPos.x, localY, latestCurCoRead)
                                                if (hitCr != null) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    activeCoReadDiscussionId = hitCr.id
                                                    return@awaitEachGesture
                                                }
                                            }
                                            when (val hitAnn = findHitAnnotation(pg, downPos.x, localY, latestCurAnnotations)) {
                                                is HitAnnotationResult.ThoughtBubble -> {
                                                    val ann = hitAnn.annotation
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    noteComposer = NoteComposerState(
                                                        chapterIndex = ann.chapterIndex,
                                                        chapterTitle = ann.chapterTitle,
                                                        startOffset = ann.startOffset,
                                                        endOffset = ann.endOffset,
                                                        quoteText = ann.quoteText,
                                                        initialNote = ann.noteText,
                                                        color = ann.color,
                                                        style = ann.style,
                                                        existingId = ann.id
                                                    )
                                                    return@awaitEachGesture
                                                }
                                                is HitAnnotationResult.HighlightBody -> {
                                                    // 点击已有划线句：直接整句进入选定态！
                                                    val ann = hitAnn.annotation
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    activeSelection = ActiveSelectionState(
                                                        chapterIndex = ann.chapterIndex,
                                                        startOffset = ann.startOffset,
                                                        endOffset = ann.endOffset,
                                                        color = ann.color,
                                                        style = ann.style,
                                                        isSweeping = false,
                                                        existingAnnotationId = ann.id,
                                                        existingNoteText = ann.noteText
                                                    )
                                                    return@awaitEachGesture
                                                }
                                                null -> Unit
                                            }
                                            val ratio = downPos.x / fullWidthPx
                                            when {
                                                ratio < 0.30f -> animateCurlTurn(-1, downPos.y)
                                                ratio > 0.70f -> animateCurlTurn(1, downPos.y)
                                                else -> showChrome = true
                                            }
                                        }

                                        2 -> {
                                            try {
                                            // ===== 120Hz 真 3D 仿真拖拽翻页 =====
                                            if (latestActiveFootnote != null) activeFootnote = null
                                            if (latestShowChrome || latestShowAnySubPanel || latestShowLibraryDrawer) {
                                                showChrome = false; showPanel = false; showLibraryDrawer = false
                                            }
                                            var dragAccumX = lastPos.x - downPos.x
                                            var lastDragDx = dragAccumX
                                            var activeDir = CurlDirection.NONE
                                            val corner = if (downPos.y < fullHeightPx * 0.42f) 0f else fullHeightPx
                                            curlCornerY = corner

                                            fun updateCurl(curPos: Offset) {
                                                if (activeDir == CurlDirection.NONE && latestCurBmp != null && abs(dragAccumX) > 4f) {
                                                    if (dragAccumX < 0f && latestNextPage != null && latestNextBmp != null) {
                                                        activeDir = CurlDirection.NEXT
                                                        curlDirection = CurlDirection.NEXT
                                                        clampSpineForCurl = true
                                                    } else if (dragAccumX > 0f && latestPrevPage != null && latestPrevBmp != null) {
                                                        activeDir = CurlDirection.PREV
                                                        curlDirection = CurlDirection.PREV
                                                        clampSpineForCurl = false
                                                    }
                                                }
                                                if (activeDir == CurlDirection.NEXT) {
                                                    val targetX = if (downPos.x > fullWidthPx * 0.72f) curPos.x else (fullWidthPx + dragAccumX * 1.15f)
                                                    val targetY = curPos.y.coerceIn(14f, fullHeightPx - 14f)
                                                    curlTouchX = targetX.coerceIn(-fullWidthPx * 0.90f, fullWidthPx - 1f)
                                                    curlTouchY = targetY
                                                } else if (activeDir == CurlDirection.PREV) {
                                                    val rawTravel = if (downPos.x < fullWidthPx * 0.35f) curPos.x else dragAccumX
                                                    val progress = (rawTravel / fullWidthPx).coerceIn(0f, 1f)
                                                    val targetX = (-0.82f * fullWidthPx + 1.82f * fullWidthPx * progress).coerceIn(-0.92f * fullWidthPx, fullWidthPx - 1f)
                                                    val targetY = curPos.y.coerceIn(
                                                        if (corner > 1f) fullHeightPx * 0.48f else 14f,
                                                        if (corner > 1f) fullHeightPx - 14f else fullHeightPx * 0.52f
                                                    )
                                                    clampSpineForCurl = false
                                                    curlTouchX = targetX
                                                    curlTouchY = targetY
                                                }
                                            }
                                            updateCurl(lastPos)

                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val ch = event.changes.firstOrNull { it.id == downId } ?: break
                                                if (!ch.pressed) break
                                                val delta = ch.positionChange()
                                                ch.consume()
                                                dragAccumX += delta.x
                                                if (abs(delta.x) > 0.5f) lastDragDx = delta.x
                                                updateCurl(ch.position)
                                            }

                                            if (activeDir == CurlDirection.NONE) {
                                                curlDirection = CurlDirection.NONE
                                                val enoughLeft = dragAccumX < -fullWidthPx * .26f ||
                                                    (lastDragDx < -14f * density.density && dragAccumX < -fullWidthPx * .06f)
                                                val enoughRight = dragAccumX > fullWidthPx * .28f ||
                                                    (lastDragDx > 14f * density.density && dragAccumX > fullWidthPx * .08f)
                                                if (enoughLeft && lastDragDx <= 5f * density.density) latestStepPage(1)
                                                else if (enoughRight && lastDragDx >= -5f * density.density) latestStepPage(-1)
                                                return@awaitEachGesture
                                            }
                                            isAnimatingCurl = true
                                            clampSpineForCurl = false
                                            turnScope.launch {
                                                when (activeDir) {
                                                    CurlDirection.NEXT -> {
                                                        val fastLeftFlick = lastDragDx < -14f * density.density && dragAccumX < -fullWidthPx * 0.06f
                                                        val pullingBackRight = lastDragDx > 5f * density.density
                                                        val commit = !pullingBackRight && (dragAccumX < -fullWidthPx * 0.26f || fastLeftFlick)
                                                        if (commit && latestNextBmp != null) {
                                                            val jx = launch { animateCurlX(-0.98f * fullWidthPx, 280) }
                                                            animateCurlY(if (corner > 1f) corner - 18f else 18f, 280)
                                                            jx.join()
                                                            commitNextSynchronously()
                                                        } else {
                                                            val jx = launch { animateCurlX(fullWidthPx, 230) }
                                                            animateCurlY(corner, 230)
                                                            jx.join()
                                                            curlDirection = CurlDirection.NONE
                                                        }
                                                    }
                                                    CurlDirection.PREV -> {
                                                        val rawTravel = if (downPos.x < fullWidthPx * 0.35f) (downPos.x + dragAccumX) else dragAccumX
                                                        val progress = (rawTravel / fullWidthPx).coerceIn(0f, 1f)
                                                        val fastRightFlick = lastDragDx > 14f * density.density && progress > 0.08f
                                                        val pullingBackLeft = lastDragDx < -5f * density.density
                                                        val commit = !pullingBackLeft && (progress > 0.28f || fastRightFlick)
                                                        if (commit && latestPrevBmp != null) {
                                                            val jx = launch { animateCurlX(fullWidthPx, 260) }
                                                            animateCurlY(corner, 260)
                                                            jx.join()
                                                            commitPrevSynchronously()
                                                        } else {
                                                            val jx = launch { animateCurlX(-0.96f * fullWidthPx, 240) }
                                                            animateCurlY(if (corner > 1f) corner - 14f else 14f, 240)
                                                            jx.join()
                                                            curlDirection = CurlDirection.NONE
                                                        }
                                                    }
                                                    CurlDirection.NONE -> Unit
                                                }
                                                isAnimatingCurl = false
                                            }
                                            } finally {
                                                if (!isAnimatingCurl) curlDirection = CurlDirection.NONE
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        val cb = validCurBitmap?.bitmap
                        val nb = validNextBitmap?.bitmap
                        val pb = validPrevBitmap?.bitmap
                        if (cb != null) {
                            Canvas(modifier = Modifier.fillMaxSize().then(
                                if (batteryUsed) Modifier.semantics {
                                    batteryState.value?.let { contentDescription = readerBatteryLabel(it) }
                                } else Modifier
                            )) {
                                val nc = drawContext.canvas.nativeCanvas
                                when {
                                    curlDirection == CurlDirection.NEXT && nb != null -> {
                                        curlRenderer.drawCurledPage(nc, size.width, size.height, curlTouchX, curlTouchY, curlCornerY, cb, nb, paper, density.density, clampSpineForCurl)
                                    }
                                    curlDirection == CurlDirection.PREV && pb != null -> {
                                        curlRenderer.drawCurledPage(nc, size.width, size.height, curlTouchX, curlTouchY, curlCornerY, pb, cb, paper, density.density, clampSpineForCurl)
                                    }
                                    else -> {
                                        nc.drawBitmap(cb, 0f, 0f, null)
                                        if (currentPage?.plate == null) PageSheetRenderer.drawLiveMetadata(nc, size.width, size.height, topMetaPx,
                                            bottomMetaPx, hPadPx, clockText, batteryState.value,
                                            typography, density.density, scaledD)
                                    }
                                }
                            }
                        } else if (currentPage != null) {
                            FullVectorPageSheet(currentPage, doc.title, currentPct, formatPageLabel(currentPage), clockText, batteryState, typography, customBgBitmap, imageCache, imageRefreshTick, curChapterAnnotations, curChapterCoRead, coReadEnabled, topMetaDp, bottomMetaDp, topStagePadPx)
                        }
                    }
                    } // keyed curl render/gesture scope
                } else if (turnMode == PageTurnMode.SCROLL) {
                    key(requireNotNull(appliedLayout).config, safeChapterIdx) {
                    val listState = requireNotNull(scrollPages)
                    LaunchedEffect(requestedScrollJump) {
                        val line = currentPage?.lines?.firstOrNull { anchorCharOffset in it.charStartOffset until it.charEndOffset }
                        val shift = if (anchorCharOffset == currentPage?.startCharOffset) 0 else line?.topY?.toInt() ?: 0
                        listState.scrollToItem(safePageIdx, shift.coerceAtLeast(0))
                    }
                    LaunchedEffect(listState) {
                        snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
                            if (index in curPages.indices && index != pageIndexInChapter) moveToPage(index, fromScroll = true)
                        }
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            ReaderBackgroundDrawer.drawBackground(drawContext.canvas.nativeCanvas, size.width, size.height, typography, customBgBitmap, density.density)
                        }
                        val illustrated = currentPage?.plate != null
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (typography.showHeader && !illustrated) {
                                ReaderMetaTopRow(curChapter.title, doc.title, clockText, batteryState, typography, topMetaDp)
                            }
                            LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            userScrollEnabled = activeSelection == null,
                            contentPadding = if (illustrated) PaddingValues(0.dp) else PaddingValues(top = 6.dp, bottom = 28.dp)
                        ) {
                            itemsIndexed(curPages, key = { idx, _ -> "${safeChapterIdx}_$idx" }) { _, pg ->
                                val heightDp = with(density) { if (pg.plate != null) fullHeightPx.toDp() else (pg.usedHeightPx + 18f * density.density).toDp() }
                                var sweepAnchor by remember { mutableIntStateOf(0) }
                                var sweepLast by remember { mutableIntStateOf(0) }
                                var sweepAnchorEnd by remember { mutableIntStateOf(0) }
                                var sweepLastEnd by remember { mutableIntStateOf(0) }
                                ReaderPageCanvas(
                                    page = pg, typography = typography,
                                    imageCache = imageCache, imageRefreshTick = imageRefreshTick,
                                    chapterAnnotations = curChapterAnnotations,
                                    chapterCoReadAnnotations = curChapterCoRead,
                                    coReadEnabled = coReadEnabled,
                                    topOffsetPx = topStagePadPx,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(heightDp.coerceAtLeast(120.dp))
                                        .pointerInput(pg.chapterIndex, pg.pageIndexInChapter) {
                                            detectTapGestures { tap ->
                                                val localY = tap.y - topStagePadPx
                                                val hit = pg.footnotes.firstOrNull { it.hitRect.contains(tap.x, localY) }
                                                if (hit != null) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    activeFootnote = ActiveFootnoteState(hit, pageOffsetY)
                                                    return@detectTapGestures
                                                }
                                                if (openLink(pg, tap.x, localY)) return@detectTapGestures
                                                if (latestCoReadEnabled) {
                                                    val hitCr = findHitCoRead(pg, tap.x, localY, latestCurCoRead)
                                                    if (hitCr != null) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        activeCoReadDiscussionId = hitCr.id
                                                        return@detectTapGestures
                                                    }
                                                }
                                                when (val hitAnn = findHitAnnotation(pg, tap.x, localY, latestCurAnnotations)) {
                                                    is HitAnnotationResult.ThoughtBubble -> {
                                                        val ann = hitAnn.annotation
                                                        noteComposer = NoteComposerState(ann.chapterIndex, ann.chapterTitle, ann.startOffset, ann.endOffset, ann.quoteText, ann.noteText, ann.color, ann.style, ann.id)
                                                        return@detectTapGestures
                                                    }
                                                    is HitAnnotationResult.HighlightBody -> {
                                                        val ann = hitAnn.annotation
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        activeSelection = ActiveSelectionState(ann.chapterIndex, ann.startOffset, ann.endOffset, ann.color, ann.style, false, ann.id, ann.noteText)
                                                        return@detectTapGestures
                                                    }
                                                    null -> Unit
                                                }
                                                if (latestActiveFootnote != null) activeFootnote = null
                                                else if (latestShowAnySubPanel || latestShowLibraryDrawer) { showPanel = false; showLibraryDrawer = false }
                                                else showChrome = !latestShowChrome
                                            }
                                        }
                                        .pointerInput(pg.chapterIndex, pg.pageIndexInChapter) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { start ->
                                                    if (openPlate(pg)) return@detectDragGesturesAfterLongPress
                                                    val hit = PageLayoutEngine.hitTestChar(pg, start.x, start.y - topStagePadPx) ?: return@detectDragGesturesAfterLongPress
                                                    sweepAnchor = hit.charOffset
                                                    sweepLast = hit.charOffset
                                                    sweepAnchorEnd = hit.charEndOffset
                                                    sweepLastEnd = hit.charEndOffset
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    activeSelection = ActiveSelectionState(pg.chapterIndex, sweepAnchor, sweepAnchorEnd, latestLastColor, latestLastStyle, isSweeping = true, activeDragSide = 2, fingerTipX = start.x, fingerTipY = start.y + topMetaPx)
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val hit = PageLayoutEngine.hitTestChar(pg, change.position.x, change.position.y - topStagePadPx)
                                                    if (hit != null && hit.charOffset != sweepLast) {
                                                        sweepLast = hit.charOffset
                                                        sweepLastEnd = hit.charEndOffset
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    activeSelection = activeSelection?.copy(
                                                        startOffset = minOf(sweepAnchor, sweepLast),
                                                        endOffset = maxOf(sweepAnchorEnd, sweepLastEnd),
                                                        isSweeping = true,
                                                        activeDragSide = if (sweepLast < sweepAnchor) 1 else 2,
                                                        fingerTipX = change.position.x,
                                                        fingerTipY = change.position.y + topMetaPx
                                                    )
                                                },
                                                onDragEnd = { activeSelection = activeSelection?.copy(isSweeping = false, activeDragSide = 0, fingerTipX = null, fingerTipY = null) },
                                                onDragCancel = { activeSelection = activeSelection?.copy(isSweeping = false, activeDragSide = 0, fingerTipX = null, fingerTipY = null) }
                                            )
                                        }
                                )
                            }
                            item(key = "scroll-nav") {
                                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (safeChapterIdx > 0) {
                                        Box(
                                            modifier = Modifier.weight(1f).clip(CircleShape).background(paper.dividerColor)
                                                .tapScale { requestChapter(safeChapterIdx - 1) }
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) { Text("上一章", color = paper.textColor, fontSize = 13.sp, fontFamily = VresoSans) }
                                    }
                                    if (safeChapterIdx < doc.chapters.lastIndex) {
                                        Box(
                                            modifier = Modifier.weight(1f).clip(CircleShape).background(paper.titleAccentColor)
                                                .tapScale { requestChapter(safeChapterIdx + 1) }
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) { Text("下一章", color = Color(0xFFFFFBF5), fontSize = 13.sp, fontFamily = VresoSans, fontWeight = FontWeight.Medium) }
                                    }
                                }
                            }
                        }
                        if (typography.showFooter && currentPage != null && !illustrated) {
                            ReaderMetaBottomRow(currentPct, formatPageLabel(currentPage), clockText, batteryState, curChapter.title, typography, bottomMetaDp)
                        }
                    }
                    }
                    } // actual applied scroll layout
                } else {
                    // ===== 覆盖 / 平移 模式：统一 awaitEachGesture 状态机 + 自由滑动选字 =====
                    key(turnMode, fullWidthPx, fullHeightPx, requireNotNull(appliedLayout).config) {
                    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
                    var turnPreview by remember { mutableIntStateOf(0) }
                    var isAnimatingTurn by remember { mutableStateOf(false) }
                    val turnScope = rememberCoroutineScope()
                    suspend fun animateTurnOffset(target: Float, millis: Int) =
                        animate(dragOffsetPx, target, animationSpec = tween(millis, easing = FastOutSlowInEasing)) { value, _ ->
                            dragOffsetPx = value
                        }

                    fun animateTurn(delta: Int) {
                        if (isAnimatingTurn || latestCurPage == null) return
                        val hasTarget = if (delta > 0) latestNextPage != null else latestPrevPage != null
                        if (!hasTarget) { latestStepPage(delta); return }
                        isAnimatingTurn = true
                        turnPreview = delta
                        turnScope.launch {
                            val target = if (delta > 0) -fullWidthPx else fullWidthPx
                            animateTurnOffset(target, 230)
                            latestStepPage(delta)
                            dragOffsetPx = 0f
                            turnPreview = 0
                            isAnimatingTurn = false
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(turnMode, fullWidthPx, fullHeightPx) {
                                val slop = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val downPos = down.position
                                    val downId = down.id
                                    if (isAnimatingTurn || latestActiveSelection != null) return@awaitEachGesture

                                    var lastPos = downPos
                                    val earlyResult: Int? = withTimeoutOrNull(360L) {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val ch = event.changes.firstOrNull { it.id == downId } ?: return@withTimeoutOrNull 1
                                            if (!ch.pressed) return@withTimeoutOrNull 1
                                            lastPos = ch.position
                                            if (hypot(ch.position.x - downPos.x, ch.position.y - downPos.y) > slop) {
                                                return@withTimeoutOrNull 2
                                            }
                                        }
                                        1
                                    }
                                    when (earlyResult ?: 0) {
                                        0 -> {
                                            val pg = latestCurPage ?: return@awaitEachGesture
                                            if (openPlate(pg)) return@awaitEachGesture
                                            val anchorHit = PageLayoutEngine.hitTestChar(pg, downPos.x, downPos.y - pageOffsetY) ?: return@awaitEachGesture
                                            val anchorOff = anchorHit.charOffset
                                            var lastOff = anchorOff
                                            var lastEnd = anchorHit.charEndOffset
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            activeFootnote = null; showChrome = false; showPanel = false; showLibraryDrawer = false
                                            activeSelection = ActiveSelectionState(latestSafeChapterIdx, anchorOff, anchorHit.charEndOffset, latestLastColor, latestLastStyle, isSweeping = true, activeDragSide = 2, fingerTipX = downPos.x, fingerTipY = downPos.y)
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val ch = event.changes.firstOrNull { it.id == downId } ?: break
                                                if (!ch.pressed) break
                                                ch.consume()
                                                val curHit = PageLayoutEngine.hitTestChar(pg, ch.position.x, ch.position.y - pageOffsetY)
                                                if (curHit != null && curHit.charOffset != lastOff) {
                                                    lastOff = curHit.charOffset
                                                    lastEnd = curHit.charEndOffset
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                activeSelection = activeSelection?.copy(
                                                    startOffset = minOf(anchorOff, lastOff),
                                                    endOffset = maxOf(anchorHit.charEndOffset, lastEnd),
                                                    isSweeping = true,
                                                    activeDragSide = if (lastOff < anchorOff) 1 else 2,
                                                    fingerTipX = ch.position.x,
                                                    fingerTipY = ch.position.y
                                                )
                                            }
                                            activeSelection = activeSelection?.copy(isSweeping = false, activeDragSide = 0, fingerTipX = null, fingerTipY = null)
                                        }
                                        1 -> {
                                            if (latestActiveFootnote != null) { activeFootnote = null; return@awaitEachGesture }
                                            if (latestShowAnySubPanel || latestShowLibraryDrawer) { showPanel = false; showLibraryDrawer = false; return@awaitEachGesture }
                                            if (latestShowChrome) { showChrome = false; return@awaitEachGesture }
                                            val pg = latestCurPage ?: return@awaitEachGesture
                                            val localY = downPos.y - pageOffsetY
                                            val hitFn = pg.footnotes.firstOrNull { it.hitRect.contains(downPos.x, localY) }
                                            if (hitFn != null) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                activeFootnote = ActiveFootnoteState(hitFn, pageOffsetY)
                                                return@awaitEachGesture
                                            }
                                            if (openLink(pg, downPos.x, localY)) return@awaitEachGesture
                                            val hitImg = pg.images.firstOrNull { it.destRect.contains(downPos.x, localY) }
                                            if (hitImg != null) {
                                                val bmp = imageCache[hitImg.zipEntryPath]
                                                if (bmp != null) {
                                                    lightboxImage = bmp to hitImg.caption
                                                    return@awaitEachGesture
                                                }
                                            }
                                            if (latestCoReadEnabled) {
                                                val hitCr = findHitCoRead(pg, downPos.x, localY, latestCurCoRead)
                                                if (hitCr != null) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    activeCoReadDiscussionId = hitCr.id
                                                    return@awaitEachGesture
                                                }
                                            }
                                            when (val hitAnn = findHitAnnotation(pg, downPos.x, localY, latestCurAnnotations)) {
                                                is HitAnnotationResult.ThoughtBubble -> {
                                                    val ann = hitAnn.annotation
                                                    noteComposer = NoteComposerState(ann.chapterIndex, ann.chapterTitle, ann.startOffset, ann.endOffset, ann.quoteText, ann.noteText, ann.color, ann.style, ann.id)
                                                    return@awaitEachGesture
                                                }
                                                is HitAnnotationResult.HighlightBody -> {
                                                    val ann = hitAnn.annotation
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    activeSelection = ActiveSelectionState(ann.chapterIndex, ann.startOffset, ann.endOffset, ann.color, ann.style, false, ann.id, ann.noteText)
                                                    return@awaitEachGesture
                                                }
                                                null -> Unit
                                            }
                                            val ratio = downPos.x / fullWidthPx
                                            when {
                                                ratio < 0.30f -> animateTurn(-1)
                                                ratio > 0.70f -> animateTurn(1)
                                                else -> showChrome = true
                                            }
                                        }
                                        2 -> {
                                            try {
                                            if (latestActiveFootnote != null) activeFootnote = null
                                            if (latestShowChrome || latestShowAnySubPanel || latestShowLibraryDrawer) { showChrome = false; showPanel = false; showLibraryDrawer = false }
                                            var accum = lastPos.x - downPos.x
                                            val firstOffset = when {
                                                accum < 0f && latestNextPage == null -> accum * 0.25f
                                                accum > 0f && latestPrevPage == null -> accum * 0.25f
                                                else -> accum
                                            }.coerceIn(-fullWidthPx, fullWidthPx)
                                            turnPreview = if (firstOffset < 0f) 1 else if (firstOffset > 0f) -1 else 0
                                            dragOffsetPx = firstOffset
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val ch = event.changes.firstOrNull { it.id == downId } ?: break
                                                if (!ch.pressed) break
                                                val d = ch.positionChange()
                                                ch.consume()
                                                accum += d.x
                                                val bounded = when {
                                                    accum < 0f && latestNextPage == null -> accum * 0.25f
                                                    accum > 0f && latestPrevPage == null -> accum * 0.25f
                                                    else -> accum
                                                }.coerceIn(-fullWidthPx, fullWidthPx)
                                                turnPreview = if (bounded < 0f) 1 else if (bounded > 0f) -1 else 0
                                                dragOffsetPx = bounded
                                            }
                                            val threshold = fullWidthPx * 0.16f
                                            isAnimatingTurn = true
                                            turnScope.launch {
                                                when {
                                                    accum < -threshold && latestNextPage != null -> {
                                                        animateTurnOffset(-fullWidthPx, 220)
                                                        latestStepPage(1)
                                                        dragOffsetPx = 0f
                                                    }
                                                    accum > threshold && latestPrevPage != null -> {
                                                        animateTurnOffset(fullWidthPx, 220)
                                                        latestStepPage(-1)
                                                        dragOffsetPx = 0f
                                                    }
                                                    accum < -threshold -> {
                                                        dragOffsetPx = 0f
                                                        latestStepPage(1)
                                                    }
                                                    accum > threshold -> {
                                                        dragOffsetPx = 0f
                                                        latestStepPage(-1)
                                                    }
                                                    else -> animateTurnOffset(0f, 200)
                                                }
                                                turnPreview = 0
                                                isAnimatingTurn = false
                                            }
                                            } finally {
                                                if (!isAnimatingTurn) { dragOffsetPx = 0f; turnPreview = 0 }
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        val isCover = turnMode == PageTurnMode.COVER
                        if (nextPage != null && turnPreview > 0) {
                            Box(
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    val dx = dragOffsetPx
                                    alpha = if (dx < 0f) 1f else 0f
                                    translationX = if (isCover) 0f else fullWidthPx + dx
                                }.background(paper.bgColor)
                            ) {
                                FullVectorPageSheet(nextPage, doc.title, pagePercent(nextPage), formatPageLabel(nextPage), clockText, batteryState, typography, customBgBitmap, imageCache, imageRefreshTick, annotationsByChapter[nextPage.chapterIndex].orEmpty(), coReadByChapter[nextPage.chapterIndex].orEmpty(), coReadEnabled, topMetaDp, bottomMetaDp, topStagePadPx)
                            }
                        }
                        if (currentPage != null) {
                            Box(
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    val dx = dragOffsetPx
                                    translationX = when { dx < 0f -> dx; dx > 0f && !isCover -> dx; else -> 0f }
                                }.background(paper.bgColor)
                            ) {
                                FullVectorPageSheet(currentPage, doc.title, pagePercent(currentPage), formatPageLabel(currentPage), clockText, batteryState, typography, customBgBitmap, imageCache, imageRefreshTick, curChapterAnnotations, curChapterCoRead, coReadEnabled, topMetaDp, bottomMetaDp, topStagePadPx)
                                if (isCover) {
                                    Box(
                                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(18.dp).offset(x = 18.dp)
                                            .graphicsLayer { alpha = if (dragOffsetPx < -2f) 1f else 0f }
                                            .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = if (paper.isDark) 0.45f else 0.16f), Color.Transparent)))
                                    )
                                }
                            }
                        }
                        if (prevPage != null && turnPreview < 0) {
                            Box(
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    val dx = dragOffsetPx
                                    alpha = if (dx > 0f) 1f else 0f
                                    translationX = dx - fullWidthPx
                                }.background(paper.bgColor)
                            ) {
                                FullVectorPageSheet(prevPage, doc.title, pagePercent(prevPage), formatPageLabel(prevPage), clockText, batteryState, typography, customBgBitmap, imageCache, imageRefreshTick, annotationsByChapter[prevPage.chapterIndex].orEmpty(), coReadByChapter[prevPage.chapterIndex].orEmpty(), coReadEnabled, topMetaDp, bottomMetaDp, topStagePadPx)
                                if (isCover) {
                                    Box(
                                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(18.dp).offset(x = 18.dp)
                                            .graphicsLayer { alpha = if (dragOffsetPx > 2f) 1f else 0f }
                                            .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = if (paper.isDark) 0.45f else 0.16f), Color.Transparent)))
                                    )
                                }
                            }
                        }
                    }
                    } // keyed vector render/gesture scope
                }
            } // end hazeSource

            // ===== 选区高亮（120Hz 液态连续延长 + 实时样式预览 + 松手磁性吸附 + 放大镜胶囊）=====
            val sel = activeSelection
            if (sel != null && currentPage != null && sel.chapterIndex == safeChapterIdx) {
                val selRects = remember(currentPage, sel.startOffset, sel.endOffset) {
                    PageLayoutEngine.computeRangeRects(currentPage, sel.startOffset, sel.endOffset)
                }
                val startAnchor = remember(currentPage, sel.startOffset) {
                    PageLayoutEngine.computeHandleAnchor(currentPage, sel.startOffset, isEnd = false)
                }
                val endAnchor = remember(currentPage, sel.endOffset) {
                    PageLayoutEngine.computeHandleAnchor(currentPage, sel.endOffset, isEnd = true)
                }
                val handleColor = sel.color.color(paper.isDark)

                // 弹性入场动画 + 液态像素级连续跟手左右边缘
                val selEnter = remember(sel.existingAnnotationId ?: sel.chapterIndex) { Animatable(0f) }
                LaunchedEffect(sel.existingAnnotationId ?: sel.chapterIndex) {
                    selEnter.animateTo(1f, spring(stiffness = 560f, dampingRatio = 0.78f))
                }
                val snappedLeftX = selRects.firstOrNull()?.rect?.left ?: 0f
                val snappedRightX = selRects.lastOrNull()?.rect?.right ?: 0f
                val fluidStartX = remember { Animatable(snappedLeftX) }
                val fluidEndX = remember { Animatable(snappedRightX) }
                LaunchedEffect(snappedLeftX, snappedRightX, sel.activeDragSide, sel.fingerTipX) {
                    val tipX = sel.fingerTipX
                    if (sel.activeDragSide == 1 && tipX != null && selRects.isNotEmpty()) {
                        val firstRect = selRects.first()
                        val maxL = if (selRects.size == 1) (firstRect.rect.right - 8f * density.density) else (fullWidthPx - 18f * density.density)
                        val targetL = tipX.coerceIn(hPadPx - 6f * density.density, maxL.coerceAtLeast(hPadPx))
                        fluidStartX.snapTo(targetL)
                        fluidEndX.snapTo(snappedRightX)
                    } else if (sel.activeDragSide == 2 && tipX != null && selRects.isNotEmpty()) {
                        val lastRect = selRects.last()
                        val minR = if (selRects.size == 1) (lastRect.rect.left + 8f * density.density) else (hPadPx + 6f * density.density)
                        val targetR = tipX.coerceIn(minR, fullWidthPx - hPadPx + 8f * density.density)
                        fluidEndX.snapTo(targetR)
                        fluidStartX.snapTo(snappedLeftX)
                    } else {
                        // 松手：丝滑磁性弹簧吸附至精确字边！
                        launch { fluidStartX.animateTo(snappedLeftX, spring(stiffness = 520f, dampingRatio = 0.80f)) }
                        launch { fluidEndX.animateTo(snappedRightX, spring(stiffness = 520f, dampingRatio = 0.80f)) }
                    }
                }

                // 自由滑选期间只画实时液态高亮色块（不抢主手势层）
                val handleGestureMod = if (sel.isSweeping) {
                    Modifier
                } else {
                    Modifier.pointerInput(currentPage, pageOffsetY) {
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            val downId = down.id
                            val curS = latestActiveSelection ?: return@awaitEachGesture
                            val touchPad = 44f * density.density
                            val sAnc = PageLayoutEngine.computeHandleAnchor(currentPage, curS.startOffset, false)
                            val eAnc = PageLayoutEngine.computeHandleAnchor(currentPage, curS.endOffset, true)
                            val ds = sAnc?.let { hypot(downPos.x - it.first, downPos.y - (pageOffsetY + it.second + 10f * density.density)) } ?: Float.MAX_VALUE
                            val de = eAnc?.let { hypot(downPos.x - it.first, downPos.y - (pageOffsetY + it.second + 10f * density.density)) } ?: Float.MAX_VALUE
                            var dragging = when {
                                ds <= touchPad && ds <= de -> 1
                                de <= touchPad -> 2
                                else -> 0
                            }
                            if (dragging == 0) {
                                var moved = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val ch = event.changes.firstOrNull { it.id == downId } ?: break
                                    if (!ch.pressed) break
                                    if (hypot(ch.position.x - downPos.x, ch.position.y - downPos.y) > slop) moved = true
                                }
                                if (!moved) activeSelection = null
                                return@awaitEachGesture
                            }

                            // 拖动水滴游标（向上偏移 16dp 防遮挡 + 实时像素流动边缘）
                            while (true) {
                                val event = awaitPointerEvent()
                                val ch = event.changes.firstOrNull { it.id == downId } ?: break
                                if (!ch.pressed) break
                                ch.consume()
                                val liveSel = latestActiveSelection ?: break
                                val hit = PageLayoutEngine.hitTestChar(
                                    currentPage,
                                    ch.position.x,
                                    ch.position.y - pageOffsetY - 16f * density.density
                                )
                                if (hit != null) {
                                    val updated = if (dragging == 1) {
                                        val nextS = hit.charOffset
                                        if (nextS < liveSel.endOffset) liveSel.copy(startOffset = nextS)
                                        else liveSel.copy(startOffset = PageLayoutEngine.glyphClusterRange(currentPage, liveSel.endOffset - 1)?.first
                                            ?: (liveSel.endOffset - 1), endOffset = hit.charEndOffset).also { dragging = 2 }
                                    } else {
                                        val nextE = hit.charEndOffset
                                        if (nextE > liveSel.startOffset) liveSel.copy(endOffset = nextE)
                                        else liveSel.copy(startOffset = hit.charOffset, endOffset = PageLayoutEngine.glyphClusterRange(currentPage, liveSel.startOffset)?.second
                                            ?: (liveSel.startOffset + 1)).also { dragging = 1 }
                                    }
                                    if (updated.startOffset != liveSel.startOffset || updated.endOffset != liveSel.endOffset) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    activeSelection = updated.copy(
                                        activeDragSide = dragging,
                                        fingerTipX = ch.position.x,
                                        fingerTipY = ch.position.y - 16f * density.density
                                    )
                                } else {
                                    activeSelection = liveSel.copy(
                                        activeDragSide = dragging,
                                        fingerTipX = ch.position.x,
                                        fingerTipY = ch.position.y - 16f * density.density
                                    )
                                }
                            }
                            // 松手：磁性吸附回字边 + 若为已有划线自动落库
                            val finished = latestActiveSelection?.copy(
                                activeDragSide = 0,
                                fingerTipX = null,
                                fingerTipY = null
                            )
                            activeSelection = finished
                            if (finished != null && finished.existingAnnotationId != null) {
                                val quote = latestCurChapter.extractTextRange(finished.startOffset, finished.endOffset)
                                if (quote.isNotEmpty()) {
                                    onUpsertAnnotation(
                                        BookAnnotation(
                                            id = finished.existingAnnotationId,
                                            bookId = doc.bookId,
                                            chapterIndex = finished.chapterIndex,
                                            chapterTitle = latestCurChapter.title,
                                            startOffset = finished.startOffset,
                                            endOffset = finished.endOffset,
                                            quoteText = quote,
                                            noteText = finished.existingNoteText,
                                            style = finished.style,
                                            color = finished.color,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                Canvas(modifier = Modifier.fillMaxSize().then(handleGestureMod)) {
                    val enterAlpha = selEnter.value.coerceIn(0f, 1f)
                    val isMoving = sel.isSweeping || sel.activeDragSide != 0
                    val fillColor = handleColor.copy(alpha = (if (paper.isDark) 0.28f else 0.20f) * enterAlpha)
                    val wavePreviewPath = androidx.compose.ui.graphics.Path()

                    for ((idx, lr) in selRects.withIndex()) {
                        val drawLeft = if (idx == 0) fluidStartX.value else lr.rect.left
                        val drawRight = if (idx == selRects.lastIndex) fluidEndX.value else lr.rect.right
                        val safeLeft = minOf(drawLeft, drawRight)
                        val safeRight = maxOf(drawLeft, drawRight)
                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(safeLeft - 1f * density.density, pageOffsetY + lr.rect.top),
                            size = Size((safeRight - safeLeft) + 2f * density.density, lr.rect.height()),
                            cornerRadius = CornerRadius(4.5f * density.density)
                        )
                        // 实时预览当前选中的划线笔触（波浪 / 直线）
                        if (sel.style == HighlightStyle.UNDERLINE) {
                            val uy = pageOffsetY + lr.baselineY + 4.5f * density.density
                            drawLine(
                                color = handleColor.copy(alpha = 0.78f * enterAlpha),
                                start = Offset(safeLeft, uy),
                                end = Offset(safeRight, uy),
                                strokeWidth = 1.9f * density.density,
                                cap = androidx.compose.ui.graphics.StrokeCap.Round
                            )
                        } else if (sel.style == HighlightStyle.WAVE) {
                            val wy = pageOffsetY + lr.baselineY + 5f * density.density
                            val step = 4.5f * density.density
                            val amp = 1.6f * density.density
                            wavePreviewPath.reset()
                            var wx = safeLeft
                            wavePreviewPath.moveTo(wx, wy)
                            var dir = -1f
                            while (wx < safeRight) {
                                val nx = (wx + step).coerceAtMost(safeRight)
                                wavePreviewPath.quadraticTo((wx + nx) * 0.5f, wy + dir * amp, nx, wy)
                                wx = nx
                                dir = -dir
                            }
                            drawPath(
                                path = wavePreviewPath,
                                color = handleColor.copy(alpha = 0.78f * enterAlpha),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = 1.6f * density.density,
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                                )
                            )
                        }
                    }

                    // 延长中的柔光笔尖指示器（液态墨尖反馈）
                    if (isMoving && selRects.isNotEmpty()) {
                        val activeRect = if (sel.activeDragSide == 1) selRects.first() else selRects.last()
                        val tipEdgeX = if (sel.activeDragSide == 1) fluidStartX.value else fluidEndX.value
                        val tipCenterY = pageOffsetY + (activeRect.rect.top + activeRect.rect.bottom) * 0.5f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(handleColor.copy(alpha = 0.34f), Color.Transparent),
                                center = Offset(tipEdgeX, tipCenterY),
                                radius = 16f * density.density
                            ),
                            center = Offset(tipEdgeX, tipCenterY),
                            radius = 16f * density.density
                        )
                        drawLine(
                            color = handleColor,
                            start = Offset(tipEdgeX, pageOffsetY + activeRect.rect.top - 2f * density.density),
                            end = Offset(tipEdgeX, pageOffsetY + activeRect.rect.bottom + 2f * density.density),
                            strokeWidth = 2.6f * density.density,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                    }

                    if (!sel.isSweeping) {
                        val stemW = 2.2f * density.density
                        val dropR = 7.5f * density.density
                        startAnchor?.let { (_, ay) ->
                            val ax = fluidStartX.value
                            val topY = pageOffsetY + ay - 24f * density.density
                            val botY = pageOffsetY + ay + 2f * density.density
                            drawLine(handleColor, Offset(ax, topY), Offset(ax, botY), strokeWidth = stemW)
                            drawCircle(handleColor, radius = dropR, center = Offset(ax - dropR * 0.45f, botY + dropR * 0.7f))
                        }
                        endAnchor?.let { (_, ay) ->
                            val ax = fluidEndX.value
                            val topY = pageOffsetY + ay - 24f * density.density
                            val botY = pageOffsetY + ay + 2f * density.density
                            drawLine(handleColor, Offset(ax, topY), Offset(ax, botY), strokeWidth = stemW)
                            drawCircle(handleColor, radius = dropR, center = Offset(ax + dropR * 0.45f, botY + dropR * 0.7f))
                        }
                    }
                }

                if (!sel.isSweeping && selRects.isNotEmpty()) {
                    val selTop = pageOffsetY + selRects.minOf { it.rect.top }
                    val selBot = pageOffsetY + selRects.maxOf { it.rect.bottom }
                    val centerX = (selRects.first().rect.left + selRects.last().rect.right) * 0.5f
                    SelectionActionPopover(
                        anchorCenterX = centerX,
                        selectionTopY = selTop,
                        selectionBottomY = selBot,
                        selectedColor = sel.color,
                        selectedStyle = sel.style,
                        isExistingHighlight = sel.existingAnnotationId != null,
                        hasExistingNote = sel.existingNoteText.isNotBlank(),
                        paper = paper,
                        hazeState = readerHazeState,
                        onColorChange = { hc ->
                            lastHighlightColor = hc
                            onHighlightChoice(null, hc)
                            val nextSel = sel.copy(color = hc)
                            activeSelection = nextSel
                            if (nextSel.existingAnnotationId != null) {
                                val quote = curChapter.extractTextRange(nextSel.startOffset, nextSel.endOffset)
                                onUpsertAnnotation(
                                    BookAnnotation(
                                        id = nextSel.existingAnnotationId,
                                        bookId = doc.bookId,
                                        chapterIndex = safeChapterIdx,
                                        chapterTitle = curChapter.title,
                                        startOffset = nextSel.startOffset,
                                        endOffset = nextSel.endOffset,
                                        quoteText = quote,
                                        noteText = nextSel.existingNoteText,
                                        style = nextSel.style,
                                        color = hc,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        },
                        onStyleChange = { st ->
                            lastHighlightStyle = st
                            onHighlightChoice(st, null)
                            val nextSel = sel.copy(style = st)
                            activeSelection = nextSel
                            if (nextSel.existingAnnotationId != null) {
                                val quote = curChapter.extractTextRange(nextSel.startOffset, nextSel.endOffset)
                                onUpsertAnnotation(
                                    BookAnnotation(
                                        id = nextSel.existingAnnotationId,
                                        bookId = doc.bookId,
                                        chapterIndex = safeChapterIdx,
                                        chapterTitle = curChapter.title,
                                        startOffset = nextSel.startOffset,
                                        endOffset = nextSel.endOffset,
                                        quoteText = quote,
                                        noteText = nextSel.existingNoteText,
                                        style = st,
                                        color = nextSel.color,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        },
                        onHighlight = {
                            val quote = curChapter.extractTextRange(sel.startOffset, sel.endOffset)
                            if (quote.isNotEmpty()) {
                                onUpsertAnnotation(
                                    BookAnnotation(
                                        id = "ann_${System.currentTimeMillis()}",
                                        bookId = doc.bookId,
                                        chapterIndex = safeChapterIdx,
                                        chapterTitle = curChapter.title,
                                        startOffset = sel.startOffset,
                                        endOffset = sel.endOffset,
                                        quoteText = quote,
                                        style = sel.style,
                                        color = sel.color
                                    )
                                )
                                onShowToast("已添加${sel.color.label}${sel.style.label}划线")
                            }
                            activeSelection = null
                        },
                        onDeleteHighlight = {
                            sel.existingAnnotationId?.let(onDeleteAnnotation)
                            activeSelection = null
                        },
                        onWriteNote = {
                            val quote = curChapter.extractTextRange(sel.startOffset, sel.endOffset)
                            noteComposer = NoteComposerState(
                                chapterIndex = safeChapterIdx,
                                chapterTitle = curChapter.title,
                                startOffset = sel.startOffset,
                                endOffset = sel.endOffset,
                                quoteText = quote,
                                initialNote = sel.existingNoteText,
                                color = sel.color,
                                style = sel.style,
                                existingId = sel.existingAnnotationId
                            )
                            activeSelection = null
                        },
                        onCopy = {
                            val quote = curChapter.extractTextRange(sel.startOffset, sel.endOffset)
                            clipboard.setText(AnnotatedString(quote))
                            onShowToast("已复制选中文字")
                            activeSelection = null
                        },
                        onSearch = {
                            val quote = curChapter.extractTextRange(sel.startOffset, sel.endOffset).take(12)
                            searchQuery = quote
                            showSearchSheet = true
                            activeSelection = null
                        }
                    )
                }
            }

            // ===== 微信读书进度领先跳转悬浮胶囊 =====
            AnimatedVisibility(
                visible = showWeReadAheadBanner,
                enter = slideInVertically(spring(stiffness = 340f, dampingRatio = 0.86f)) { it / 2 } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(140)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 54.dp, start = 20.dp, end = 20.dp)
            ) {
                val pillShape = CircleShape
                val pine = if (paper.isDark) Color(0xFF6CB596) else Color(0xFF2F7D63)
                Row(
                    modifier = Modifier
                        .shadow(if (paper.isDark) 14.dp else 8.dp, pillShape, ambientColor = Color.Black.copy(alpha = if (paper.isDark) 0.45f else 0.12f))
                        .clip(pillShape)
                        .hazeEffect(
                            state = readerHazeState,
                            style = HazeStyle(
                                backgroundColor = Color.Transparent,
                                tint = HazeTint(if (paper.isDark) Color(0x88161A22) else Color(0x86FFFDF9)),
                                blurRadius = 22.dp,
                                noiseFactor = 0.02f
                            )
                        )
                        .border(0.85.dp, paper.popoverBorderColor, pillShape)
                        .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.size(6.5.dp).clip(CircleShape).background(pine))
                    Text(
                        text = "微信读书已读至 ${String.format(Locale.US, "%.1f%%", book.wereadProgress)}",
                        color = paper.textColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "跳转",
                        color = pine,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .tapScale {
                                val (targetCh, targetOff) = WeReadAnchoringEngine.matchWeReadProgressTarget(
                                    doc = doc,
                                    wereadProgressPercent = book.wereadProgress,
                                    wereadChapterTitle = book.wereadChapterTitle
                                )
                                dismissedWeReadHint = true
                                jumpToLocation(targetCh, targetOff)
                                onShowToast("已跳转至微信读书进度（第 ${targetCh + 1} 章）")
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .tapScale { dismissedWeReadHint = true },
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(tint = paper.mutedColor, size = 12.dp)
                    }
                }
            }

            // ===== 顶栏 =====
            AnimatedVisibility(
                visible = showChrome,
                enter = slideInVertically(spring(stiffness = 320f, dampingRatio = 0.86f)) { -it } + fadeIn(tween(160)),
                exit = slideOutVertically(tween(200)) { -it } + fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                ReaderGlassTopBar(
                    title = doc.title,
                    chapterTitle = curChapter.title,
                    allowCoRead = !book.isPrivateImport,
                    paper = paper,
                    isBookmarked = isCurrentPageBookmarked,
                    coReadEnabled = coReadEnabled,
                    hazeState = readerHazeState,
                    backdrop = chromeBackdrop,
                    onBack = onBack,
                    onToggleCoRead = {
                        coReadEnabled = !coReadEnabled
                        if (coReadEnabled) onRefreshCoRead()
                        onShowToast(if (coReadEnabled) "已开启书内共读层" else "已切至纯净独读")
                    },
                    onOpenSearch = { showChrome = false; showSearchSheet = true },
                    onToggleBookmark = {
                        val pg = currentPage ?: return@ReaderGlassTopBar
                        val excerpt = curChapter.extractTextRange(pg.startCharOffset, pg.endCharOffset).take(48)
                        onToggleBookmark(safeChapterIdx, curChapter.title, pg.startCharOffset, excerpt)
                    },
                )
            }

            if (layoutFailure && !showPanel && !showChrome) {
                Box(Modifier.align(Alignment.TopCenter).padding(top = topMetaDp)) {
                    ReaderTextAction("排版未更新 · 重试", paper, { layoutAttempt++ })
                }
            }

            // ===== 底部浮岛（百分比进度条 + 目录 / 统计 / 外观 / 排版 / 夜读）=====
            AnimatedVisibility(
                visible = showChrome && !showPanel && !showLibraryDrawer,
                enter = slideInVertically(spring(stiffness = 320f, dampingRatio = 0.86f)) { it } + fadeIn(tween(160)),
                exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                ReaderGlassBottomIsland(
                    progressPercent = currentPct,
                    canSeek = bookProgress.canSeek,
                    onReturn = if (returnStack.isNotEmpty()) ({ returnToText() }) else null,
                    paper = paper,
                    hazeState = readerHazeState,
                    backdrop = chromeBackdrop,
                    onSeekProgress = { target ->
                        bookProgress.positionAt(target)?.let { position ->
                            jumpToLocation(position.chapterIndex, position.charOffset, keepChrome = true)
                        }
                    },
                    onOpenToc = {
                        originalDirectory = false
                        showLibraryDrawer = true
                        onRefreshCoRead()
                    },
                    onOpenStats = { onRefreshBookStats(); openPanel(ReaderPanel.Stats) },
                    onOpenAppearance = { openPanel(ReaderPanel.Appearance) },
                    onOpenLayout = { openPanel(ReaderPanel.Layout) },
                    onToggleAppTheme = {
                        onSelectAppThemeMode(if (paper.isDark) AppThemeMode.LIGHT else AppThemeMode.DARK)
                    }
                )
            }

            // One inspector host: switching paper and layout preserves the overlay instead of
            // stacking two separately animated, touchable sheets during transitions.
            AnimatedVisibility(
                visible = showPanel,
                enter = slideInVertically(spring(stiffness = 320f, dampingRatio = .85f)) { it / 2 } + fadeIn(tween(160)),
                exit = slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                DengyeTheme(isDark = typography.effectiveIsDark, accentLamp = AccentLamp.MAPLE) {
                    when (panel) {
                        ReaderPanel.Appearance -> ReaderAppearancePanel(
                            config = requestedTypography,
                            customBgBitmap = customBgBitmap,
                            hazeState = readerHazeState,
                            onChange = onTypographyChange,
                            appThemeMode = appThemeMode,
                            onSelectAppThemeMode = onSelectAppThemeMode,
                            onPickCustomBackground = onPickCustomBackground,
                            onClearCustomBackground = { onTypographyChange(requestedTypography.copy(customBgImagePath = null)) },
                            onPickCustomFont = onPickCustomFont,
                            onSwitchToLayout = { panel = ReaderPanel.Layout },
                            onDone = { showPanel = false }
                        )
                        ReaderPanel.Layout -> ReaderLayoutPanel(
                            config = requestedTypography,
                            hazeState = readerHazeState,
                            onChange = onTypographyChange,
                            onSwitchToAppearance = { panel = ReaderPanel.Appearance },
                            onDone = { showPanel = false }
                        )
                        ReaderPanel.Stats -> ReaderStatsPanel(
                            bookTitle = doc.title,
                            summary = bookStatSummary,
                            sessionSeconds = sessionAccumSec,
                            config = typography,
                            hazeState = readerHazeState,
                            onDone = { showPanel = false }
                        )
                    }
                }
            }

            // ===== 左侧三合一毛玻璃抽屉 =====
            AnimatedVisibility(visible = showLibraryDrawer, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
                Box(
                    modifier = Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = if (paper.isDark) 0.50f else 0.28f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showLibraryDrawer = false }
                )
            }
            AnimatedVisibility(
                visible = showLibraryDrawer,
                enter = slideInHorizontally(spring(stiffness = 300f, dampingRatio = 0.86f)) { -it },
                exit = slideOutHorizontally(tween(200)) { -it },
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                ReaderLibraryDrawer(
                    doc = doc,
                    allowCoRead = !book.isPrivateImport,
                    onSearch = { showLibraryDrawer = false; showChrome = false; showSearchSheet = true },
                    currentChapterIdx = safeChapterIdx,
                    annotations = bookAnnotations,
                    coReadAnnotations = coReadAnnotations,
                    coReadEnabled = coReadEnabled,
                    bookmarks = bookBookmarks,
                    paper = paper,
                    hazeState = readerHazeState,
                    onToggleCoRead = {
                        coReadEnabled = !coReadEnabled
                        if (coReadEnabled) onRefreshCoRead()
                        onShowToast(if (coReadEnabled) "已开启书内共读层" else "已切至纯净独读")
                    },
                    onSelectChapter = { idx -> jumpToLocation(idx, 0) },
                    currentOffset = anchorCharOffset,
                    startWithOriginal = originalDirectory,
                    onReadAt = { idx, offset -> follow(BookLocation(idx, offset)) },
                    onJumpToAnnotation = { ann ->
                        if (ann.isAnchored) {
                            jumpToLocation(ann.chapterIndex, ann.startOffset)
                        } else {
                            onShowToast("该条边注未匹配到当前版本正文位置")
                        }
                    },
                    onDeleteAnnotation = onDeleteAnnotation,
                    onJumpToCoRead = { cr ->
                        if (!coReadEnabled) coReadEnabled = true
                        jumpToLocation(cr.chapterIndex, cr.startOffset)
                        activeCoReadDiscussionId = cr.id
                    },
                    onJumpToBookmark = { bm -> jumpToLocation(bm.chapterIndex, bm.charOffset) },
                    onDeleteBookmark = onDeleteBookmark,
                    onClose = { showLibraryDrawer = false }
                )
            }

            // ===== 注释气泡 =====
            activeFootnote?.let { fnState ->
                Box(
                    modifier = Modifier.fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { activeFootnote = null }
                ) {
                    FootnoteGlassPopover(fnState, paper, readerHazeState) { activeFootnote = null }
                }
            }

            // ===== 全新文艺毛玻璃写想法面板 =====
            noteComposer?.let { draft ->
                fun saveThought(noteText: String, color: HighlightColor, style: HighlightStyle, spoiler: Boolean?) {
                    val chosenStyle = style.takeIf { it != draft.style }
                    val chosenColor = color.takeIf { it != draft.color }
                    if (chosenStyle != null) lastHighlightStyle = chosenStyle
                    if (chosenColor != null) lastHighlightColor = chosenColor
                    if (chosenStyle != null || chosenColor != null) onHighlightChoice(chosenStyle, chosenColor)
                    val mark = BookAnnotation(
                        id = draft.existingId ?: "ann_${System.currentTimeMillis()}",
                        bookId = doc.bookId,
                        chapterIndex = draft.chapterIndex,
                        chapterTitle = draft.chapterTitle,
                        startOffset = draft.startOffset,
                        endOffset = draft.endOffset,
                        quoteText = draft.quoteText,
                        noteText = noteText,
                        style = style,
                        color = color,
                        updatedAt = System.currentTimeMillis()
                    )
                    onUpsertAnnotation(mark)
                    noteComposer = null
                    if (spoiler != null) {
                        coReadEnabled = true
                        onShareThought?.invoke(mark, spoiler)
                    } else onShowToast(if (noteText.isNotBlank()) "想法已保存" else "已保存划线")
                }
                NoteComposerSheet(
                    quoteText = draft.quoteText,
                    chapterTitle = draft.chapterTitle,
                    initialNote = draft.initialNote,
                    initialColor = draft.color,
                    initialStyle = draft.style,
                    isEditingExisting = draft.existingId != null,
                    paper = paper,
                    hazeState = readerHazeState,
                    onDismiss = { noteComposer = null },
                    onShare = if (onShareThought != null && draft.quoteText.isNotBlank()) {
                        { text, color, style, spoiler -> saveThought(text, color, style, spoiler) }
                    } else null,
                    onSave = { text, color, style -> saveThought(text, color, style, null) }
                )
            }

            // ===== 书友共读想法与防剧透讨论弹窗 =====
            val activeCr = activeCoReadDiscussionId?.takeUnless { book.isPrivateImport }?.let { id -> coReadAnnotations.firstOrNull { it.id == id } }
            activeCr?.let { cr ->
                val isOverlap = bookAnnotations.any { my ->
                    my.isAnchored && my.chapterIndex == cr.chapterIndex &&
                        rangesOverlap(cr.startOffset, cr.endOffset, my.startOffset, my.endOffset)
                }
                CoReadDiscussionSheet(
                    annotation = cr,
                    isOverlappedByMe = isOverlap,
                    paper = paper,
                    hazeState = readerHazeState,
                    onDismiss = { activeCoReadDiscussionId = null },
                    onHighlightSameSentence = {
                        onUpsertAnnotation(
                            BookAnnotation(
                                id = "ann_${System.currentTimeMillis()}",
                                bookId = doc.bookId,
                                chapterIndex = cr.chapterIndex,
                                chapterTitle = cr.chapterTitle,
                                startOffset = cr.startOffset,
                                endOffset = cr.endOffset,
                                quoteText = cr.quoteText,
                                style = lastHighlightStyle,
                                color = lastHighlightColor
                            )
                        )
                        onShowToast("已标记同一句 · 心有灵犀")
                    },
                    onSendReply = { content -> onAddCoReadReply(cr.id, content) },
                    onDeleteReply = { replyId -> onDeleteCoReadReply(replyId) },
                    onWithdraw = if (onShareThought != null && coReadUserId.isNotBlank() && cr.authorId == coReadUserId) {
                        { onWithdrawThought(cr.id) }
                    } else null
                )
            }

            // ===== 全书检索面板 =====
            if (showSearchSheet) {
                ReaderSearchSheet(
                    doc = doc,
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    paper = paper,
                    hazeState = readerHazeState,
                    onDismiss = { showSearchSheet = false },
                    onSelectHit = { hit -> jumpToLocation(hit.chapterIndex, hit.charOffset) }
                )
            }

            // ===== 全屏插图灯箱（双指缩放查看高清插图与图注） =====
            lightboxImage?.let { (bmp, caption) ->
                ImageLightboxOverlay(
                    bitmap = bmp,
                    caption = caption,
                    onDismiss = { lightboxImage = null }
                )
            }
        }
    }
}

@Composable
private fun FullVectorPageSheet(
    page: LaidOutPage,
    bookTitle: String,
    pct: Float,
    pageLabel: String,
    clockText: String,
    batteryState: State<Int?>,
    typography: ReaderTypographyConfig,
    customBgBitmap: Bitmap?,
    imageCache: Map<String, Bitmap>,
    imageRefreshTick: Int,
    chapterAnnotations: List<BookAnnotation>,
    chapterCoReadAnnotations: List<CoReadAnnotation>,
    coReadEnabled: Boolean,
    topMetaDp: androidx.compose.ui.unit.Dp,
    bottomMetaDp: androidx.compose.ui.unit.Dp,
    topStagePadPx: Float
) {
    val density = LocalDensity.current
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            ReaderBackgroundDrawer.drawBackground(drawContext.canvas.nativeCanvas, size.width, size.height, typography, customBgBitmap, density.density)
        }
        if (page.plate != null) {
            ReaderPageCanvas(page, typography, imageCache, imageRefreshTick, chapterAnnotations, chapterCoReadAnnotations,
                coReadEnabled, 0f, Modifier.fillMaxSize())
            return@Box
        }
        Column(modifier = Modifier.fillMaxSize()) {
            if (typography.showHeader) {
                ReaderMetaTopRow(page.chapterTitle, bookTitle, clockText, batteryState, typography, topMetaDp)
            } else {
                Spacer(modifier = Modifier.height(topMetaDp))
            }
            ReaderPageCanvas(page, typography, imageCache, imageRefreshTick, chapterAnnotations, chapterCoReadAnnotations, coReadEnabled, topStagePadPx, Modifier.weight(1f).fillMaxWidth())
            if (typography.showFooter) {
                ReaderMetaBottomRow(pct, pageLabel, clockText, batteryState, page.chapterTitle, typography, bottomMetaDp)
            } else {
                Spacer(modifier = Modifier.height(bottomMetaDp))
            }
        }
    }
}

@Composable
private fun ReaderMetaTopRow(
    chapterTitle: String,
    bookTitle: String,
    clockText: String,
    batteryState: State<Int?>,
    typography: ReaderTypographyConfig,
    height: androidx.compose.ui.unit.Dp
) {
    val density = LocalDensity.current
    val battery = batteryState.value
    fun slotLabel(slot: HeaderSlot): String? = when (slot) {
        HeaderSlot.CHAPTER -> chapterTitle
        HeaderSlot.BOOK -> bookTitle
        HeaderSlot.TIME -> clockText
        HeaderSlot.BATTERY -> battery?.let(::readerBatteryLabel)
        HeaderSlot.NONE -> null
    }
    val label = listOfNotNull(slotLabel(typography.headerLeft), slotLabel(typography.headerRight))
        .filter { it.isNotBlank() }.joinToString("，")
    Canvas(Modifier.fillMaxWidth().height(height).semantics {
        if (label.isNotEmpty()) contentDescription = label
    }) {
        PageSheetRenderer.drawHeaderMetadata(drawContext.canvas.nativeCanvas, size.width, size.height,
            typography.horizontalMarginDp.dp.toPx(), chapterTitle, bookTitle, clockText, battery,
            typography, density.density, density.density * density.fontScale)
    }
}

@Composable
private fun ReaderMetaBottomRow(
    pct: Float,
    pageLabel: String,
    clockText: String,
    batteryState: State<Int?>,
    chapterTitle: String,
    typography: ReaderTypographyConfig,
    height: androidx.compose.ui.unit.Dp
) {
    val density = LocalDensity.current
    val battery = batteryState.value
    fun slotLabel(slot: FooterSlot): String? = when (slot) {
        FooterSlot.PERCENT -> String.format(Locale.US, "%.1f%%", pct)
        FooterSlot.PAGE -> pageLabel
        FooterSlot.TIME -> clockText
        FooterSlot.BATTERY -> battery?.let(::readerBatteryLabel)
        FooterSlot.CHAPTER -> chapterTitle
        FooterSlot.NONE -> null
    }
    val label = listOfNotNull(slotLabel(typography.footerLeft), slotLabel(typography.footerCenter),
        slotLabel(typography.footerRight)).filter { it.isNotBlank() }.joinToString("，")
    Canvas(Modifier.fillMaxWidth().height(height).semantics {
        if (label.isNotEmpty()) contentDescription = label
    }) {
        PageSheetRenderer.drawFooterMetadata(drawContext.canvas.nativeCanvas, size.width, size.height, size.height,
            typography.horizontalMarginDp.dp.toPx(), chapterTitle, pct, pageLabel, clockText, battery,
            typography, density.density, density.density * density.fontScale)
    }
}

@Composable
private fun ReaderPageCanvas(
    page: LaidOutPage,
    typography: ReaderTypographyConfig,
    imageCache: Map<String, Bitmap>,
    imageRefreshTick: Int,
    chapterAnnotations: List<BookAnnotation>,
    chapterCoReadAnnotations: List<CoReadAnnotation>,
    coReadEnabled: Boolean,
    topOffsetPx: Float,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val paper = typography.effectivePaper
    val textArgb = typography.effectiveTextColor.toArgb()
    val quoteArgb = typography.effectiveQuoteColor.toArgb()

    val bodyPaint = remember(typography.font, typography.customFontPath, typography.fontSizeSp, textArgb, density.fontScale, density.density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = typography.fontSizeSp * density.fontScale * density.density
            typeface = ReaderTypefaceProvider.bodyTypeface(context, typography)
            color = textArgb
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
    }
    val titlePaint = remember(typography.titleFont, typography.titleFontPath, typography.fontSizeSp, paper.titleAccentColor, density.fontScale, density.density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = typography.fontSizeSp * 1.32f * density.fontScale * density.density
            typeface = ReaderTypefaceProvider.titleTypeface(context, typography)
            color = paper.titleAccentColor.toArgb()
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
    }
    val subHeadingPaint = remember(typography.titleFont, typography.titleFontPath, typography.fontSizeSp, textArgb, density.fontScale, density.density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = typography.fontSizeSp * 1.12f * density.fontScale * density.density
            typeface = ReaderTypefaceProvider.titleTypeface(context, typography)
            color = textArgb
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
    }
    val codePaint = remember(typography.fontSizeSp, textArgb, density.fontScale, density.density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (typography.fontSizeSp * 0.84f * density.fontScale * density.density).coerceAtLeast(11f * density.fontScale * density.density)
            typeface = ReaderTypefaceProvider.monoTypeface()
            color = typography.effectiveTextColor.copy(alpha = 0.90f).toArgb()
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
    }
    val codeBoxBgPaint = remember(paper.dividerColor, paper.isDark) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = paper.dividerColor.copy(alpha = if (paper.isDark) 0.45f else 0.36f).toArgb()
        }
    }
    // Load the multi-megabyte citation font only on pages containing citations.
    val hasQuoteLines = page.lines.any { it.kind == LineKind.QUOTE || it.kind == LineKind.ATTRIBUTION }
    val quotePaint = remember(hasQuoteLines, typography.quoteFont, typography.font, typography.customFontPath, typography.fontSizeSp, quoteArgb, density.fontScale, density.density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = typography.fontSizeSp * 0.96f * density.fontScale * density.density
            typeface = if (hasQuoteLines) ReaderTypefaceProvider.quoteTypeface(context, typography) else bodyPaint.typeface
            color = quoteArgb
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
    }
    val attrPaint = remember(hasQuoteLines, typography.quoteFont, typography.font, typography.customFontPath, typography.fontSizeSp, quoteArgb, density.fontScale, density.density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = typography.fontSizeSp * 0.93f * density.fontScale * density.density
            typeface = if (hasQuoteLines) ReaderTypefaceProvider.quoteTypeface(context, typography) else bodyPaint.typeface
            color = quoteArgb
            textLocale = Locale.SIMPLIFIED_CHINESE
        }
    }
    val badgeBgPaint = remember(paper.footnoteBgColor) { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = paper.footnoteBgColor.toArgb() } }
    val badgeTextPaint = remember(paper.footnoteTextColor) { TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = paper.footnoteTextColor.toArgb(); textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) } }
    val barPaint = remember(paper.titleAccentColor) { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = paper.titleAccentColor.copy(alpha = 0.72f).toArgb() } }
    val dividerPaint = remember(paper.dividerColor) { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f * density.density; color = paper.dividerColor.toArgb() } }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_EXPRESSION")
        imageRefreshTick

        val nc = drawContext.canvas.nativeCanvas
        nc.save()
        if (page.plate != null) {
            PageSheetRenderer.drawPlate(nc, size.width, size.height, page, imageCache, titlePaint.typeface)
            nc.restore()
            return@Canvas
        }
        nc.translate(0f, topOffsetPx)

        AnnotationCanvasDrawer.drawHighlightsBackground(nc, page, chapterAnnotations, paper, density.density, chapterCoReadAnnotations, coReadEnabled)

        for (box in page.codeBoxes) {
            val r = 8f * density.density
            nc.drawRoundRect(box.rect, r, r, codeBoxBgPaint)
        }
        for (div in page.dividers) nc.drawLine(div.startX, div.y, div.endX, div.y, dividerPaint)
        for (img in page.images) {
            val bmp = imageCache[img.zipEntryPath] ?: continue
            val scale = minOf(img.destRect.width() / bmp.width.toFloat(), img.destRect.height() / bmp.height.toFloat())
            val dw = (bmp.width * scale).roundToInt()
            val dh = (bmp.height * scale).roundToInt()
            val dx = (img.destRect.left + (img.destRect.width() - dw) / 2f).roundToInt()
            val dy = (img.destRect.top + (img.destRect.height() - dh) / 2f).roundToInt()
            drawImage(bmp.asImageBitmap(), dstOffset = IntOffset(dx, dy), dstSize = IntSize(dw, dh))
        }
        for (line in page.lines) {
            if (line.showTitleAccentBar && line.accentBarRect != null) {
                val r = 2f * density.density
                nc.drawRoundRect(line.accentBarRect, r, r, barPaint)
            }
            val paint = when (line.kind) {
                LineKind.CHAPTER_TITLE -> titlePaint
                LineKind.SUB_HEADING -> subHeadingPaint
                LineKind.BODY, LineKind.LIST_ITEM -> bodyPaint
                LineKind.QUOTE -> quotePaint
                LineKind.ATTRIBUTION -> attrPaint
                LineKind.CODE -> codePaint
            }
            val txt = line.text
            for (i in txt.indices) {
                val end = line.glyphEndAt(i)
                if (txt[i] == '\uFFFC' || end <= i) continue
                nc.drawText(txt, i, end, line.charXs[i], line.baselineY, paint)
            }
            for (badge in line.badges) {
                nc.drawCircle(badge.centerX, badge.centerY, badge.radius, badgeBgPaint)
                badgeTextPaint.textSize = badge.radius * 1.18f
                val fm = badgeTextPaint.fontMetrics
                nc.drawText("注", badge.centerX, badge.centerY - (fm.ascent + fm.descent) / 2f, badgeTextPaint)
            }
        }

        PageSheetRenderer.drawLinks(nc, page, paper.titleAccentColor.copy(alpha = .60f).toArgb(), density.density)
        AnnotationCanvasDrawer.drawHighlightsForeground(nc, page, chapterAnnotations, paper, density.density, chapterCoReadAnnotations, coReadEnabled)
        nc.restore()
    }
}

private fun createUnifiedBubbleShape(
    cornerRadiusPx: Float,
    beakWidthPx: Float,
    beakHeightPx: Float,
    beakCenterXPx: Float,
    placeBelow: Boolean
): Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val top = if (placeBelow) beakHeightPx else 0f
    val bottom = if (placeBelow) h else h - beakHeightPx
    val r = cornerRadiusPx.coerceAtMost(minOf(w, bottom - top) * 0.44f)
    val halfB = beakWidthPx * 0.5f
    val cx = beakCenterXPx.coerceIn(r + halfB + 2f, (w - r - halfB - 2f).coerceAtLeast(r + halfB + 2f))

    moveTo(r, top)
    if (placeBelow) {
        lineTo(cx - halfB, top)
        cubicTo(cx - halfB * 0.42f, top, cx - halfB * 0.28f, 0f, cx, 0f)
        cubicTo(cx + halfB * 0.28f, 0f, cx + halfB * 0.42f, top, cx + halfB, top)
    }
    lineTo(w - r, top)
    quadraticTo(w, top, w, top + r)
    lineTo(w, bottom - r)
    quadraticTo(w, bottom, w - r, bottom)
    if (!placeBelow) {
        lineTo(cx + halfB, bottom)
        cubicTo(cx + halfB * 0.42f, bottom, cx + halfB * 0.28f, h, cx, h)
        cubicTo(cx - halfB * 0.28f, h, cx - halfB * 0.42f, bottom, cx - halfB, bottom)
    }
    lineTo(r, bottom)
    quadraticTo(0f, bottom, 0f, bottom - r)
    lineTo(0f, top + r)
    quadraticTo(0f, top, r, top)
    close()
}

@Composable
private fun FootnoteGlassPopover(
    fnState: ActiveFootnoteState,
    paper: PaperTheme,
    hazeState: HazeState,
    onClose: () -> Unit
) {
    val density = LocalDensity.current
    val badge = fnState.badge
    val popAnim = remember(badge.id) { Animatable(0f) }
    LaunchedEffect(badge.id) { popAnim.animateTo(1f, spring(stiffness = 500f, dampingRatio = 0.78f)) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenWpx = with(density) { maxWidth.toPx() }
        val screenHpx = with(density) { maxHeight.toPx() }
        val anchorX = badge.centerX
        val anchorY = fnState.pageTopOffsetPx + badge.centerY
        val badgeRadiusPx = badge.radius

        val cardWidthDp = minOf((maxWidth - 36.dp).coerceAtLeast(1.dp), 320.dp)
        val cardWidthPx = with(density) { cardWidthDp.toPx() }
        val marginPx = with(density) { 18.dp.toPx() }
        val beakHdp = 10.dp
        val beakWdp = 24.dp
        val beakHPx = with(density) { beakHdp.toPx() }
        val beakWPx = with(density) { beakWdp.toPx() }
        val cornerRadiusPx = with(density) { 22.dp.toPx() }
        val gapPx = with(density) { 7.dp.toPx() }

        val cardLeftPx = (anchorX - cardWidthPx / 2f).coerceIn(marginPx, (screenWpx - cardWidthPx - marginPx).coerceAtLeast(marginPx))
        val beakCenterLocalPx = (anchorX - cardLeftPx).coerceIn(cornerRadiusPx + beakWPx * 0.55f, cardWidthPx - cornerRadiusPx - beakWPx * 0.55f)
        val placeBelow = anchorY < with(density) { 148.dp.toPx() }

        var measuredHeightPx by remember(badge.id) { mutableIntStateOf(0) }
        val effectiveH = if (measuredHeightPx > 0) measuredHeightPx.toFloat() else with(density) { 96.dp.toPx() }
        val cardTopPx = if (placeBelow) (anchorY + badgeRadiusPx + gapPx).coerceAtMost((screenHpx - effectiveH - marginPx).coerceAtLeast(marginPx))
        else (anchorY - badgeRadiusPx - gapPx - effectiveH).coerceAtLeast(marginPx)

        val bubbleShape = remember(cornerRadiusPx, beakWPx, beakHPx, beakCenterLocalPx, placeBelow) {
            createUnifiedBubbleShape(cornerRadiusPx, beakWPx, beakHPx, beakCenterLocalPx, placeBelow)
        }

        Column(
            modifier = Modifier
                .offset { IntOffset(cardLeftPx.roundToInt(), cardTopPx.roundToInt()) }
                .width(cardWidthDp)
                .heightIn(max = 230.dp)
                .onGloballyPositioned { measuredHeightPx = it.size.height }
                .graphicsLayer {
                    val p = popAnim.value
                    scaleX = 0.90f + 0.10f * p; scaleY = 0.90f + 0.10f * p; alpha = p.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin((beakCenterLocalPx / cardWidthPx).coerceIn(0.12f, 0.88f), if (placeBelow) 0f else 1f)
                }
                .readerGlass(paper, hazeState, bubbleShape).readerSurfaceInput()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = if (placeBelow) 14.dp + beakHdp else 14.dp, bottom = if (placeBelow) 14.dp else 14.dp + beakHdp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("注释", Modifier.weight(1f), color = paper.mutedColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                ReaderIconAction("关闭注释", onClose) { CloseIcon(tint = paper.mutedColor, size = 15.dp) }
            }
            Text(badge.content, color = paper.textColor, fontSize = 15.sp, lineHeight = 23.sp, fontFamily = VresoSans)
        }
    }
}

@Composable
internal fun ReaderGlassTopBar(
    title: String,
    chapterTitle: String,
    allowCoRead: Boolean,
    paper: PaperTheme,
    isBookmarked: Boolean,
    coReadEnabled: Boolean,
    hazeState: HazeState,
    backdrop: MochiBackdrop? = null,
    onBack: () -> Unit,
    onToggleCoRead: () -> Unit,
    onOpenSearch: (() -> Unit)?,
    onToggleBookmark: () -> Unit
) {
    val accent = paper.titleAccentColor
    DengyeTheme(isDark = paper.isDark, accentLamp = AccentLamp.MAPLE) {
        Row(Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ReaderOpticSurface(paper, hazeState, backdrop, Modifier.size(44.dp), radius = 22.dp) {
                ReaderIconAction("返回", onBack) { BackIcon(tint = paper.textColor, size = 18.dp) }
            }
            ReaderOpticSurface(paper, hazeState, backdrop, Modifier.weight(1f).heightIn(min = 44.dp),
                radius = 22.dp, frosted = true) {
                Row(Modifier.fillMaxWidth().padding(start = 13.dp, end = 3.dp, top = 0.dp, bottom = 0.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 3.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(title, color = paper.textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            fontFamily = VresoSans, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (chapterTitle != title) Text(chapterTitle, color = paper.mutedColor, fontSize = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (allowCoRead) ReaderIconAction(if (coReadEnabled) "关闭共读层" else "打开共读层", onToggleCoRead) {
                        Box(Modifier.size(28.dp).clip(CircleShape)
                            .background(if (coReadEnabled) accent.copy(alpha = .13f) else Color.Transparent),
                            contentAlignment = Alignment.Center) {
                            CoReadIcon(tint = if (coReadEnabled) accent else paper.textColor, active = coReadEnabled, size = 18.dp)
                        }
                    }
                    if (onOpenSearch != null) ReaderIconAction("搜索全书", onOpenSearch) { SearchIcon(tint = paper.textColor, size = 18.dp) }
                    ReaderIconAction(if (isBookmarked) "移除本页书签" else "添加本页书签", onToggleBookmark) {
                        BookmarkIcon(tint = if (isBookmarked) accent else paper.textColor, filled = isBookmarked, size = 18.dp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReaderGlassBottomIsland(
    progressPercent: Float,
    canSeek: Boolean = true,
    paper: PaperTheme,
    hazeState: HazeState,
    backdrop: MochiBackdrop? = null,
    onSeekProgress: (Float) -> Unit,
    onOpenToc: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenLayout: () -> Unit,
    onToggleAppTheme: () -> Unit,
    onReturn: (() -> Unit)? = null
) {
    val actualPercent = progressPercent.coerceIn(0f, 100f)
    var draftPercent by remember(actualPercent) { mutableStateOf<Float?>(null) }
    val shownPercent = draftPercent ?: actualPercent
    val scrubber: @Composable (Modifier) -> Unit = { sliderModifier ->
        ReaderMochiSlider(
            value = shownPercent,
            onValueChange = { draftPercent = it.coerceIn(0f, 100f) },
            onValueChangeFinished = {
                val target = draftPercent
                // After a completed gesture, show the actual loaded page-end
                // position. In-page seeks may legitimately resolve to one page.
                draftPercent = null
                if (canSeek && target != null && target != actualPercent) onSeekProgress(target)
            },
            valueRange = 0f..100f,
            enabled = canSeek,
            paper = paper,
            keyboardStep = 1f,
            modifier = sliderModifier.semantics { contentDescription = "阅读进度" }
        )
    }
    DengyeTheme(isDark = paper.isDark, accentLamp = AccentLamp.MAPLE) {
        Column(Modifier.widthIn(max = 452.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // An intentionally slim single-line glass meter. The live track and
            // its numeric readout share one baseline; no second row of empty
            // glass or misleading chapter counter competes with the text page.
            ReaderOpticSurface(paper, hazeState, backdrop, Modifier.fillMaxWidth(), radius = 23.dp, frosted = true) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (onReturn != null) ReaderTextAction("返回原处", paper, onReturn)
                    scrubber(Modifier.weight(1f).heightIn(min = 44.dp))
                    Text(if (canSeek) String.format(Locale.US, "%.1f%%", shownPercent) else "—",
                        modifier = Modifier.widthIn(min = 48.dp),
                        color = paper.titleAccentColor, fontFamily = VresoSans,
                        fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, maxLines = 1)
                }
            }
            ReaderOpticSurface(paper, hazeState, backdrop, Modifier.fillMaxWidth(), radius = 22.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    ReaderToolButton("目录", paper.textColor, onOpenToc, Modifier.weight(1f)) { TocIcon(tint = paper.textColor, size = 17.dp) }
                    ReaderToolButton("统计", paper.textColor, onOpenStats, Modifier.weight(1f)) { StatsIcon(tint = paper.textColor, size = 17.dp) }
                    ReaderToolButton("外观", paper.textColor, onOpenAppearance, Modifier.weight(1f)) { AppearanceIcon(tint = paper.textColor, size = 17.dp) }
                    ReaderToolButton("排版", paper.textColor, onOpenLayout, Modifier.weight(1f)) { LayoutTuneIcon(tint = paper.textColor, size = 17.dp) }
                    ReaderToolButton(if (paper.isDark) "浅色" else "深色", paper.textColor, onToggleAppTheme,
                        Modifier.weight(1f).semantics {
                            contentDescription = if (paper.isDark) "切换应用至浅色主题" else "切换应用至深色主题"
                        }) {
                        if (paper.isDark) SunIcon(tint = paper.textColor, size = 17.dp) else MoonIcon(tint = paper.textColor, size = 17.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderToolButton(label: String, tint: Color, onClick: () -> Unit, modifier: Modifier, icon: @Composable () -> Unit) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp).padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        icon()
        Text(label, color = tint, fontFamily = VresoSans, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium)
    }
}

private fun currentClockString(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
