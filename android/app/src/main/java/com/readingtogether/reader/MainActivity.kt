package com.readingtogether.reader

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.ChapterPreview
import com.readingtogether.reader.data.ReaderViewModel
import com.readingtogether.reader.data.SeedData
import com.readingtogether.reader.ui.components.AmbientBackdrop
import com.readingtogether.reader.ui.components.DengyeSplashOverlay
import com.readingtogether.reader.ui.components.FloatingGlassHeader
import com.readingtogether.reader.ui.components.FloatingGlassTabBar
import com.readingtogether.reader.ui.components.GlassToast
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.MoonIcon
import com.readingtogether.reader.ui.components.PlusIcon
import com.readingtogether.reader.ui.components.SunIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.screens.BookDetailScreen
import com.readingtogether.reader.ui.screens.BookMetadataScraperSheet
import com.readingtogether.reader.ui.screens.LibraryScreen
import com.readingtogether.reader.ui.screens.ProfileScreen
import com.readingtogether.reader.ui.screens.ReaderScreen
import com.readingtogether.reader.ui.screens.RolesManageSheet
import com.readingtogether.reader.ui.screens.ShelfScreen
import com.readingtogether.reader.ui.screens.UploadBookSheet
import com.readingtogether.reader.ui.screens.WeReadConfigSheet
import com.readingtogether.reader.ui.theme.DengyeTheme
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: ReaderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestHighRefreshRate()
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val effectiveDarkBars = if (state.activeReaderBook != null) {
                state.readerTypography.paper.isDark
            } else {
                state.isDark
            }

            SideEffect {
                val style = if (effectiveDarkBars) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            DengyeTheme(isDark = state.isDark, accentLamp = state.accentLamp) {
                DengyeApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            viewModel.importLocalBookFromUri(uri, openImmediately = true)
            intent.data = null
        }
    }

    override fun onResume() {
        super.onResume()
        requestHighRefreshRate()
    }

    private fun requestHighRefreshRate() {
        val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return

        val currentMode = currentDisplay.mode
        val bestMode = currentDisplay.supportedModes
            .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
            .maxByOrNull { it.refreshRate }
            ?: return

        val params = window.attributes
        params.preferredDisplayModeId = bestMode.modeId
        params.preferredRefreshRate = bestMode.refreshRate
        window.attributes = params
    }
}

@Composable
private fun DengyeApp(viewModel: ReaderViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDengyeColors.current
    val tabs = AppTab.entries
    val pagerState = rememberPagerState(initialPage = tabs.indexOf(state.activeTab)) { tabs.size }
    val scope = rememberCoroutineScope()

    // Android SAF 本地电子书选择器（书架快捷导入 & 管理员上传复用）
    val directImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalBookFromUri(uri, openImmediately = true)
        }
    }
    val uploadStageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.stageUploadFile(uri)
        }
    }

    // 全应用唯一 HazeState（0 嵌套模糊，极速丝滑 + 极透采样）
    val rootHazeState = remember { HazeState() }

    // 开屏动画状态（冷启动播一次，结束后彻底卸载零开销；点「我的」头像可重播验收）
    var showSplash by remember { mutableStateOf(true) }
    var splashExitProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pagerState.settledPage) {
        val tab = tabs[pagerState.settledPage]
        if (state.activeTab != tab && state.detailBookId == null) {
            viewModel.selectTab(tab)
        }
    }

    val isDetailOpen = state.detailBook != null
    val isReaderOpen = state.activeReaderBook != null
    val detailDepth by animateFloatAsState(
        targetValue = if (isDetailOpen && !isReaderOpen) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.90f, stiffness = 260f),
        label = "detailDepth"
    )

    BackHandler(
        enabled = !isReaderOpen && (
            state.showWeReadConfigSheet ||
                state.showScraperSheet ||
                state.showUploadSheet ||
                state.showRolesSheet ||
                isDetailOpen
            )
    ) {
        when {
            state.showWeReadConfigSheet -> viewModel.closeWeReadConfigSheet()
            state.showScraperSheet -> viewModel.closeMetadataScraper()
            state.showUploadSheet -> viewModel.setShowUploadSheet(false)
            state.showRolesSheet -> viewModel.setShowRolesSheet(false)
            isDetailOpen -> viewModel.closeDetail()
        }
    }

    // 动态读取详情页真实章节列表与各章批注/共读数量
    var detailChaptersRaw by remember(state.detailBookId) { mutableStateOf(SeedData.chapters) }
    LaunchedEffect(state.detailBookId) {
        val book = state.detailBook ?: return@LaunchedEffect
        val doc = viewModel.bookRepository.loadDocument(book)
        detailChaptersRaw = doc.chapters.take(40).map { ch ->
            ChapterPreview(title = ch.title, noteCount = 0)
        }
    }
    val detailChapters = remember(detailChaptersRaw, state.activeBookAnnotations, state.activeBookCoReadAnnotations, state.detailBookId) {
        val counts = mutableMapOf<Int, Int>()
        state.activeBookAnnotations.filter { it.bookId == state.detailBookId && it.isAnchored }.forEach {
            counts[it.chapterIndex] = (counts[it.chapterIndex] ?: 0) + 1
        }
        state.activeBookCoReadAnnotations.filter { it.bookId == state.detailBookId && it.isAnchored }.forEach {
            counts[it.chapterIndex] = (counts[it.chapterIndex] ?: 0) + 1
        }
        detailChaptersRaw.mapIndexed { idx, ch -> ch.copy(noteCount = counts[idx] ?: 0) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (showSplash) {
                    val s = 0.972f + 0.028f * splashExitProgress
                    scaleX = s
                    scaleY = s
                }
            }
    ) {
        // ===== 唯一 Haze Source 层：环境底光 + 常驻 HorizontalPager =====
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = rootHazeState)
        ) {
            AmbientBackdrop()

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 2,
                userScrollEnabled = !isDetailOpen && !isReaderOpen,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = -32.dp.toPx() * detailDepth
                        val s = 1f - 0.055f * detailDepth
                        scaleX = s
                        scaleY = s
                        alpha = 1f - 0.16f * detailDepth
                    }
            ) { page ->
                when (tabs[page]) {
                    AppTab.SHELF -> ShelfScreen(
                        state = state,
                        onSetFilter = viewModel::setShelfFilter,
                        onOpenDetail = viewModel::openDetail,
                        onQuickRead = { book -> viewModel.openReader(book.id) },
                        onImportLocalBook = {
                            directImportLauncher.launch(arrayOf("application/epub+zip", "text/plain", "application/octet-stream"))
                        }
                    )
                    AppTab.LIBRARY -> LibraryScreen(
                        state = state,
                        onQueryChange = viewModel::setLibQuery,
                        onSelectCategory = viewModel::setLibCategory,
                        onOpenDetail = viewModel::openDetail,
                        onToggleShelf = viewModel::toggleBookInShelf
                    )
                    AppTab.PROFILE -> ProfileScreen(
                        state = state,
                        onSelectAccent = viewModel::setAccent,
                        onToggleDefaultCoread = viewModel::toggleDefaultCoread,
                        onSyncWeRead = viewModel::syncWeReadFromProfile,
                        onOpenWeReadConfig = viewModel::openWeReadConfigSheet,
                        onOpenRoles = { viewModel.setShowRolesSheet(true) },
                        onReplaySplash = {
                            splashExitProgress = 0f
                            showSplash = true
                        }
                    )
                }
            }
        }

        // ===== 悬浮顶部超通透毛玻璃导航条 =====
        AnimatedVisibility(
            visible = !isDetailOpen && !isReaderOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            FloatingGlassHeader(hazeState = rootHazeState) {
                val activeTab = tabs[pagerState.settledPage]
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                    label = "headerTitle"
                ) { tab ->
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = tab.label,
                            color = colors.text,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Serif,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (tab) {
                                AppTab.SHELF -> "Shelf"
                                AppTab.LIBRARY -> "Library"
                                AppTab.PROFILE -> "Profile"
                            },
                            color = colors.text3,
                            fontSize = 13.sp,
                            fontStyle = FontStyle.Italic,
                            fontFamily = FontFamily.Serif,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }

                when (activeTab) {
                    AppTab.SHELF -> MacSegmentedControl(
                        options = listOf("封面", "书脊"),
                        selectedIndex = if (state.shelfViewMode == "grid") 0 else 1,
                        onSelect = { viewModel.setShelfMode(if (it == 0) "grid" else "spine") },
                        modifier = Modifier.width(104.dp)
                    )
                    AppTab.LIBRARY -> if (state.isCurrentUserAdmin) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.glass)
                                .border(0.8.dp, colors.glassBorder, CircleShape)
                                .tapScale { viewModel.setShowUploadSheet(true) }
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlusIcon(tint = colors.text, size = 14.dp)
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "上传电子书",
                                color = colors.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    AppTab.PROFILE -> Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.glass)
                            .border(0.8.dp, colors.glassBorder, CircleShape)
                            .tapScale(viewModel::toggleDark),
                        contentAlignment = Alignment.Center
                    ) {
                        if (colors.isDark) SunIcon(tint = colors.text, size = 18.dp)
                        else MoonIcon(tint = colors.text, size = 18.dp)
                    }
                }
            }
        }

        // ===== 悬浮底部水晶胶囊 Tab Bar =====
        AnimatedVisibility(
            visible = !isDetailOpen && !isReaderOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            FloatingGlassTabBar(
                settledTab = tabs[pagerState.settledPage],
                pagerProgressProvider = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                hazeState = rootHazeState,
                onSelect = { target ->
                    val idx = tabs.indexOf(target)
                    viewModel.selectTab(target)
                    scope.launch {
                        pagerState.animateScrollToPage(
                            page = idx,
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 280f)
                        )
                    }
                }
            )
        }

        // ===== 书籍详情页 =====
        AnimatedVisibility(
            visible = isDetailOpen && !isReaderOpen,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.90f, stiffness = 260f),
                initialOffsetX = { it }
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 320f),
                targetOffsetX = { it }
            ) + fadeOut(tween(160))
        ) {
            state.detailBook?.let { book ->
                BookDetailScreen(
                    book = book,
                    introExpanded = state.detailIntroExpanded,
                    isSyncing = state.isSyncingDetail,
                    chaptersPreview = detailChapters,
                    coReadAnnotations = state.activeBookCoReadAnnotations.filter { it.bookId == book.id },
                    personalAnnotations = state.activeBookAnnotations.filter { it.bookId == book.id },
                    onBack = viewModel::closeDetail,
                    onToggleIntro = viewModel::toggleDetailIntro,
                    onToggleShelf = { viewModel.toggleBookInShelf(book.id) },
                    onToggleBookCoRead = { viewModel.toggleBookCoRead(book.id) },
                    onSyncWeRead = { viewModel.syncWeReadFromDetail(book.id) },
                    onOpenScraper = { viewModel.openMetadataScraper(book.id, book.title) },
                    onStartRead = { chapterIdx -> viewModel.openReader(book.id, chapterIdx) },
                    onMore = viewModel::showToast
                )
            }
        }

        // ===== 弹窗 =====
        UploadBookSheet(
            visible = state.showUploadSheet && !isReaderOpen,
            hazeState = rootHazeState,
            stagedName = state.stagedUploadName,
            stagedMeta = state.stagedUploadMeta,
            onPickFile = {
                uploadStageLauncher.launch(arrayOf("application/epub+zip", "text/plain", "application/octet-stream"))
            },
            onScrapeInfo = { query -> viewModel.openMetadataScraper(null, query) },
            onDismiss = { viewModel.setShowUploadSheet(false) },
            onPublish = viewModel::publishUploadedBook
        )

        RolesManageSheet(
            visible = state.showRolesSheet && !isReaderOpen,
            members = state.members,
            hazeState = rootHazeState,
            onDismiss = { viewModel.setShowRolesSheet(false) },
            onToggleAdmin = viewModel::toggleMemberAdmin
        )

        BookMetadataScraperSheet(
            visible = state.showScraperSheet && !isReaderOpen,
            initialQuery = state.scraperQuery,
            isWeReadConnected = state.isWeReadConnected,
            results = state.scraperResults,
            isSearching = state.isScraping,
            applyingBookId = state.applyingScrapeBookId,
            errorMessage = state.scraperError,
            hazeState = rootHazeState,
            onDismiss = viewModel::closeMetadataScraper,
            onSearch = viewModel::searchBookMetadata,
            onApply = viewModel::applyScrapedBook,
            onOpenWeReadConfig = {
                viewModel.openWeReadConfigSheet()
            }
        )

        WeReadConfigSheet(
            visible = state.showWeReadConfigSheet && !isReaderOpen,
            initialApiKey = state.wereadApiKey,
            initialGatewayUrl = state.wereadGatewayUrl,
            isConnected = state.isWeReadConnected,
            isTesting = state.isTestingWeReadKey,
            errorMessage = state.wereadConfigError,
            hazeState = rootHazeState,
            onDismiss = viewModel::closeWeReadConfigSheet,
            onSaveAndTest = viewModel::saveAndTestWeReadConfig,
            onDisconnect = viewModel::disconnectWeRead
        )

        // ===== 原生 Canvas 正文阅读器 =====
        AnimatedVisibility(
            visible = isReaderOpen,
            enter = fadeIn(tween(220)) + scaleIn(spring(stiffness = 320f, dampingRatio = 0.88f), initialScale = 0.96f),
            exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f)
        ) {
            state.activeReaderBook?.let { book ->
                ReaderScreen(
                    book = book,
                    initialChapterIndex = state.activeReaderChapterIndex,
                    typography = state.readerTypography,
                    repository = viewModel.bookRepository,
                    bookAnnotations = state.activeBookAnnotations,
                    bookBookmarks = state.activeBookBookmarks,
                    coReadAnnotations = state.activeBookCoReadAnnotations.filter { it.bookId == book.id },
                    initialCoReadEnabled = state.defaultCoreadOn,
                    onTypographyChange = viewModel::updateReaderTypography,
                    onProgressSave = { ch, off, pct -> viewModel.saveBookProgress(book.id, ch, off, pct) },
                    onUpsertAnnotation = viewModel::upsertAnnotation,
                    onDeleteAnnotation = { id -> viewModel.deleteAnnotation(book.id, id) },
                    onToggleBookmark = { ch, title, off, excerpt ->
                        viewModel.toggleBookmark(book.id, ch, title, off, excerpt)
                    },
                    onDeleteBookmark = { id -> viewModel.deleteBookmark(book.id, id) },
                    onAddCoReadReply = { annId, content -> viewModel.addCoReadReply(book.id, annId, content) },
                    onDeleteCoReadReply = { replyId -> viewModel.deleteCoReadReply(book.id, replyId) },
                    onRecordReadingSeconds = { secs -> viewModel.recordReadingSeconds(book.id, secs) },
                    onBack = viewModel::closeReader,
                    onShowToast = viewModel::showToast
                )
            }
        }

        GlassToast(
            message = state.toastMessage,
            hazeState = rootHazeState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showSplash) {
        DengyeSplashOverlay(
            onProgressChanged = { splashExitProgress = it },
            onFinished = {
                splashExitProgress = 1f
                showSplash = false
            }
        )
    }
}
