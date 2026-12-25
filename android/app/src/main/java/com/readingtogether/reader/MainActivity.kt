package com.readingtogether.reader

import com.readingtogether.reader.ui.theme.VresoSans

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.readingtogether.reader.ui.components.AmbientBackdrop
import com.readingtogether.reader.ui.components.DengyeSplashOverlay
import com.readingtogether.reader.ui.components.FloatingGlassHeader
import com.readingtogether.reader.ui.components.FloatingGlassTabBar
import com.readingtogether.reader.ui.components.GlassToast
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.MoonIcon
import com.readingtogether.reader.ui.components.PlusIcon
import com.readingtogether.reader.ui.components.SettingsIcon
import com.readingtogether.reader.ui.components.SunIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.screens.AdminBookManageSheet
import com.readingtogether.reader.ui.screens.AuthScreen
import com.readingtogether.reader.ui.screens.AvatarCropperOverlay
import androidx.compose.runtime.CompositionLocalProvider
import com.readingtogether.reader.ui.screens.BookDetailScreen
import com.readingtogether.reader.ui.screens.CoReadRoundDetailDrawer
import com.readingtogether.reader.ui.screens.ProfileEditScreen
import com.readingtogether.reader.ui.theme.DengyeAvatarAuth
import com.readingtogether.reader.ui.theme.LocalDengyeAvatarAuth
import com.readingtogether.reader.ui.screens.BookMetadataScraperSheet
import com.readingtogether.reader.ui.screens.LibraryScreen
import com.readingtogether.reader.ui.screens.MoveToShelfGroupSheet
import com.readingtogether.reader.ui.screens.ProfileScreen
import com.readingtogether.reader.ui.screens.ReaderScreen
import com.readingtogether.reader.ui.screens.RolesManageSheet
import com.readingtogether.reader.ui.screens.SettingsScreen
import com.readingtogether.reader.ui.screens.ShelfCustomizeSheet
import com.readingtogether.reader.ui.screens.ShelfManageBottomBar
import com.readingtogether.reader.ui.screens.ShelfScreen
import com.readingtogether.reader.ui.screens.StartCoReadSheet
import com.readingtogether.reader.ui.screens.UploadBookSheet
import com.readingtogether.reader.ui.screens.WeReadConfigSheet
import com.readingtogether.reader.ui.screens.WeReadRecordImportSheet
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
                state.readerTypography.effectiveIsDark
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
    val pickCustomBgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomReaderBackground(uri)
        }
    }
    val pickCustomFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomReaderFont(uri)
        }
    }
    val pickAvatarLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.startAvatarCrop(uri)
        }
    }
    val pickManageCoverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.stageManageCoverUri(uri)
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
            state.pendingAvatarCropUri != null ||
                state.showAuthScreen ||
                state.showMoveToGroupSheet ||
                state.manageTargetBookId != null ||
                state.showWeReadImportSheet ||
                state.showWeReadConfigSheet ||
                state.showScraperSheet ||
                state.showStartCoReadSheet ||
                state.showShelfCustomizeSheet ||
                state.showUploadSheet ||
                state.showRolesSheet ||
                state.showSettingsScreen ||
                state.showProfileEditScreen ||
                state.isManagingShelf ||
                isDetailOpen
            )
    ) {
        when {
            state.pendingAvatarCropUri != null -> viewModel.cancelAvatarCrop()
            state.showAuthScreen -> viewModel.closeAuthScreen()
            state.showMoveToGroupSheet -> viewModel.closeMoveToGroupSheet()
            state.manageTargetBookId != null -> viewModel.closeAdminBookManage()
            state.showWeReadImportSheet -> viewModel.closeWeReadRecordImport()
            state.showWeReadConfigSheet -> viewModel.closeWeReadConfigSheet()
            state.showScraperSheet -> viewModel.closeMetadataScraper()
            state.showStartCoReadSheet -> viewModel.setShowStartCoReadSheet(false)
            state.showShelfCustomizeSheet -> viewModel.setShowShelfCustomizeSheet(false)
            state.showUploadSheet -> viewModel.setShowUploadSheet(false)
            state.showRolesSheet -> viewModel.setShowRolesSheet(false)
            state.showProfileEditScreen -> viewModel.closeProfileEditScreen()
            state.showSettingsScreen -> viewModel.closeSettingsScreen()
            state.isManagingShelf -> viewModel.exitShelfManageMode()
            isDetailOpen -> viewModel.closeDetail()
        }
    }

    // 全屏共读轮次侧栏选中 ID
    var selectedCoReadRoundId by remember(state.detailBookId) { mutableStateOf<String?>(null) }

    // 动态读取详情页真实多级目录树与各章批注/共读数量
    var detailChaptersRaw by remember(state.detailBookId) { mutableStateOf<List<ChapterPreview>>(emptyList()) }
    LaunchedEffect(state.detailBookId) {
        val book = state.detailBook ?: return@LaunchedEffect
        val doc = viewModel.bookRepository.loadDocument(book)
        detailChaptersRaw = doc.resolvedTocNodes().map { node ->
            ChapterPreview(
                title = node.title,
                noteCount = 0,
                depth = node.depth,
                chapterIndex = node.chapterIndex,
                isSectionOnly = node.isSectionOnly
            )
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
        detailChaptersRaw.map { ch ->
            ch.copy(noteCount = if (ch.isSectionOnly) 0 else (counts[ch.chapterIndex] ?: 0))
        }
    }

    CompositionLocalProvider(
        LocalDengyeAvatarAuth provides DengyeAvatarAuth(
            serverBaseUrl = state.serverBaseUrl,
            authToken = state.authToken
        )
    ) {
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
                        },
                        onOpenCustomize = { viewModel.setShowShelfCustomizeSheet(true) },
                        onEnterManage = viewModel::enterShelfManageMode,
                        onExitManage = viewModel::exitShelfManageMode,
                        onToggleSelectBook = viewModel::toggleShelfBookSelection,
                        onToggleSelectAll = viewModel::toggleSelectAllShelfBooks,
                        onOpenAuth = viewModel::openAuthScreen
                    )
                    AppTab.LIBRARY -> LibraryScreen(
                        state = state,
                        onQueryChange = viewModel::setLibQuery,
                        onSelectCategory = viewModel::setLibCategory,
                        onOpenDetail = viewModel::openDetail,
                        onToggleShelf = viewModel::toggleBookInShelf,
                        onJoinCoReadRound = viewModel::joinCoReadRound,
                        onOpenAuth = viewModel::openAuthScreen,
                        onOpenUpload = { viewModel.setShowUploadSheet(true) },
                        onManageBook = viewModel::openAdminBookManage
                    )
                    AppTab.PROFILE -> ProfileScreen(
                        state = state,
                        onOpenAuth = viewModel::openAuthScreen,
                        onOpenSettings = viewModel::openSettingsScreen,
                        onPickAvatar = viewModel::openProfileEditScreen,
                        onSyncCloud = { viewModel.syncWithCloudServer(silent = false) },
                        onSyncWeRead = viewModel::syncWeReadFromProfile,
                        onOpenWeReadConfig = viewModel::openWeReadConfigSheet,
                        onReplaySplash = {
                            splashExitProgress = 0f
                            showSplash = true
                        }
                    )
                }
            }
        }

        // ===== 悬浮顶部超通透毛玻璃导航条（现代主义等宽索引） =====
        AnimatedVisibility(
            visible = !isDetailOpen && !isReaderOpen && !state.showSettingsScreen && !state.showProfileEditScreen && !state.showAuthScreen,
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
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = VresoSans,
                            letterSpacing = (-0.4).sp
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = when (tab) {
                                AppTab.SHELF -> "SHELF"
                                AppTab.LIBRARY -> "LIBRARY"
                                AppTab.PROFILE -> "PROFILE"
                            },
                            color = colors.text3,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = VresoSans,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }

                when (activeTab) {
                    AppTab.SHELF -> MacSegmentedControl(
                        options = listOf("封面", "书脊"),
                        selectedIndex = if (state.shelfViewMode == "grid") 0 else 1,
                        onSelect = { viewModel.setShelfMode(if (it == 0) "grid" else "spine") },
                        modifier = Modifier.width(110.dp)
                    )
                    AppTab.LIBRARY -> if (state.isCurrentUserAdmin) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.glassPill)
                                .border(0.8.dp, colors.glassBorder, CircleShape)
                                .tapScale { viewModel.setShowUploadSheet(true) }
                                .padding(horizontal = 14.dp, vertical = 7.5.dp),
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
                    AppTab.PROFILE -> Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.glassPill)
                                .border(0.8.dp, colors.glassBorder, CircleShape)
                                .tapScale(viewModel::toggleDark),
                            contentAlignment = Alignment.Center
                        ) {
                            if (colors.isDark) SunIcon(tint = colors.text, size = 16.dp)
                            else MoonIcon(tint = colors.text, size = 16.dp)
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.glassPill)
                                .border(0.8.dp, colors.glassBorder, CircleShape)
                                .tapScale(viewModel::openSettingsScreen),
                            contentAlignment = Alignment.Center
                        ) {
                            SettingsIcon(tint = colors.text, size = 16.dp)
                        }
                    }
                }
            }
        }

        // ===== 悬浮底部水晶胶囊 Tab Bar =====
        AnimatedVisibility(
            visible = !isDetailOpen && !isReaderOpen && !state.showSettingsScreen && !state.showProfileEditScreen && !state.showAuthScreen && !state.isManagingShelf,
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

        // ===== 书架多选管理底部操作栏 =====
        AnimatedVisibility(
            visible = state.isManagingShelf && !isDetailOpen && !isReaderOpen && !state.showSettingsScreen && !state.showAuthScreen,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ShelfManageBottomBar(
                selectedCount = state.selectedShelfBookIds.size,
                isHiddenView = state.shelfFilter == "hidden",
                hazeState = rootHazeState,
                onMoveToGroup = viewModel::openMoveToGroupSheet,
                onToggleHide = { viewModel.hideSelectedShelfBooks(hide = state.shelfFilter != "hidden") },
                onRemoveFromShelf = viewModel::removeSelectedFromShelf,
                onDeleteSelected = viewModel::deleteSelectedShelfBooks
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
                    coReadRounds = state.allCoReadRounds.filter { it.bookId == book.id },
                    bookStatSummary = state.activeBookStatSummary,
                    isAdmin = state.isCurrentUserAdmin,
                    isHiddenFromShelf = book.id in state.hiddenBookIds,
                    onBack = viewModel::closeDetail,
                    onToggleIntro = viewModel::toggleDetailIntro,
                    onToggleShelf = { viewModel.toggleBookInShelf(book.id) },
                    onToggleHideBook = { viewModel.toggleHideBook(book.id) },
                    onToggleBookCoRead = { viewModel.toggleBookCoRead(book.id) },
                    onOpenStartCoRead = { viewModel.setShowStartCoReadSheet(true) },
                    onOpenRoundDetail = { rid -> selectedCoReadRoundId = rid },
                    onJoinCoReadRound = viewModel::joinCoReadRound,
                    onLeaveCoReadRound = viewModel::leaveCoReadRound,
                    onFinishCoReadRound = viewModel::finishCoReadRound,
                    onSyncWeRead = { viewModel.syncWeReadFromDetail(book.id) },
                    onOpenWeReadImport = { viewModel.openWeReadRecordImport(book.id) },
                    onOpenScraper = { viewModel.openMetadataScraper(book.id, book.title) },
                    onOpenAdminManage = { viewModel.openAdminBookManage(book.id) },
                    onStartRead = { chapterIdx -> viewModel.openReader(book.id, chapterIdx) },
                    onMore = viewModel::showToast
                )
            }
        }

        // ===== 独立设置页 =====
        AnimatedVisibility(
            visible = state.showSettingsScreen && !isReaderOpen && !state.showAuthScreen,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.90f, stiffness = 260f),
                initialOffsetX = { it }
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 320f),
                targetOffsetX = { it }
            ) + fadeOut(tween(160))
        ) {
            SettingsScreen(
                state = state,
                onBack = viewModel::closeSettingsScreen,
                onOpenAuth = viewModel::openAuthScreen,
                onLogout = viewModel::logoutFromServer,
                onPickAvatar = { pickAvatarLauncher.launch(arrayOf("image/*")) },
                onRemoveAvatar = viewModel::removeAvatar,
                onSaveProfile = viewModel::updateUserProfile,
                onChangePassword = viewModel::changePassword,
                onTestServer = viewModel::testServerConnection,
                onSaveServerUrl = viewModel::saveServerBaseUrl,
                onSyncCloud = { viewModel.syncWithCloudServer(silent = false) },
                onOpenWeReadConfig = viewModel::openWeReadConfigSheet,
                onSyncWeRead = viewModel::syncWeReadFromProfile,
                onToggleDark = viewModel::toggleDark,
                onSelectAccent = viewModel::setAccent,
                onToggleDefaultCoread = viewModel::toggleDefaultCoread,
                onReplaySplash = {
                    splashExitProgress = 0f
                    showSplash = true
                },
                onOpenRoles = { viewModel.setShowRolesSheet(true) },
                onLoadInviteCode = viewModel::loadAdminInviteCode,
                onSaveInviteCode = viewModel::saveAdminInviteCode,
                onClearCache = viewModel::clearLocalMediaCache,
                onSetShelfViewMode = viewModel::setShelfMode,
                onSetShelfColumns = { col ->
                    viewModel.updateShelfCustomization(
                        columns = col,
                        visibleRows = state.shelfVisibleRows,
                        sortBy = state.shelfSortBy,
                        hideHero = state.shelfHideHero,
                        hideCoreadBanner = state.shelfHideCoreadBanner,
                        hideCoverMeta = state.shelfHideCoverMeta
                    )
                },
                onSetShelfVisibleRows = { rows ->
                    viewModel.updateShelfCustomization(
                        columns = state.shelfColumns,
                        visibleRows = rows,
                        sortBy = state.shelfSortBy,
                        hideHero = state.shelfHideHero,
                        hideCoreadBanner = state.shelfHideCoreadBanner,
                        hideCoverMeta = state.shelfHideCoverMeta
                    )
                },
                onToggleShelfHideFocusCard = {
                    viewModel.updateShelfCustomization(
                        columns = state.shelfColumns,
                        visibleRows = state.shelfVisibleRows,
                        sortBy = state.shelfSortBy,
                        hideHero = !state.shelfHideHero,
                        hideCoreadBanner = state.shelfHideCoreadBanner,
                        hideCoverMeta = state.shelfHideCoverMeta
                    )
                },
                onToggleShelfHideCoverMeta = {
                    viewModel.updateShelfCustomization(
                        columns = state.shelfColumns,
                        visibleRows = state.shelfVisibleRows,
                        sortBy = state.shelfSortBy,
                        hideHero = state.shelfHideHero,
                        hideCoreadBanner = state.shelfHideCoreadBanner,
                        hideCoverMeta = !state.shelfHideCoverMeta
                    )
                },
                onToggleShelfHideCoreadBanner = {
                    viewModel.updateShelfCustomization(
                        columns = state.shelfColumns,
                        visibleRows = state.shelfVisibleRows,
                        sortBy = state.shelfSortBy,
                        hideHero = state.shelfHideHero,
                        hideCoreadBanner = !state.shelfHideCoreadBanner,
                        hideCoverMeta = state.shelfHideCoverMeta
                    )
                }
            )
        }

        // ===== 全屏共读轮次详情侧栏（自书籍详情页右侧滑出） =====
        CoReadRoundDetailDrawer(
            visible = selectedCoReadRoundId != null && isDetailOpen && !isReaderOpen,
            book = state.detailBook,
            allRounds = state.detailBook?.let { b -> state.allCoReadRounds.filter { it.bookId == b.id } }.orEmpty(),
            selectedRoundId = selectedCoReadRoundId,
            coReadAnnotations = state.detailBook?.let { b -> state.activeBookCoReadAnnotations.filter { it.bookId == b.id } }.orEmpty(),
            personalAnnotations = state.detailBook?.let { b -> state.activeBookAnnotations.filter { it.bookId == b.id } }.orEmpty(),
            onSelectRound = { rid -> selectedCoReadRoundId = rid },
            onJoinRound = viewModel::joinCoReadRound,
            onLeaveRound = viewModel::leaveCoReadRound,
            onFinishRound = viewModel::finishCoReadRound,
            onStartRead = { chapterIdx ->
                val book = state.detailBook
                selectedCoReadRoundId = null
                if (book != null) viewModel.openReader(book.id, chapterIdx)
            },
            onDismiss = { selectedCoReadRoundId = null }
        )

        // ===== 个人信息与账号设置独立页（点击头像进入） =====
        ProfileEditScreen(
            visible = state.showProfileEditScreen && !isReaderOpen && !state.showAuthScreen,
            state = state,
            onDismiss = viewModel::closeProfileEditScreen,
            onPickAvatar = { pickAvatarLauncher.launch(arrayOf("image/*")) },
            onClearAvatar = viewModel::removeAvatar,
            onSaveProfile = viewModel::updateUserProfile,
            onChangePassword = viewModel::changePassword,
            onOpenAuth = viewModel::openAuthScreen,
            onSignOut = viewModel::logoutFromServer
        )

        // ===== 登录 / 注册页 =====
        AnimatedVisibility(
            visible = state.showAuthScreen && !isReaderOpen,
            enter = fadeIn(tween(200)) + scaleIn(spring(stiffness = 320f, dampingRatio = 0.9f), initialScale = 0.97f),
            exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.97f)
        ) {
            AuthScreen(
                initialServerUrl = state.serverBaseUrl,
                isSubmitting = state.isAuthSubmitting,
                isTestingServer = state.isTestingServer,
                serverHealthText = state.serverHealthText,
                errorMessage = state.authError,
                onTestServer = viewModel::testServerConnection,
                onLogin = viewModel::loginToServer,
                onRegister = viewModel::registerOnServer,
                onDismiss = viewModel::closeAuthScreen
            )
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

        val scraperHasCover = if (state.scraperTargetBookId == null) {
            state.stagedUploadMeta?.coverBytes != null
        } else {
            state.books.firstOrNull { it.id == state.scraperTargetBookId }?.coverImagePath != null
        }
        val scraperHasIntro = if (state.scraperTargetBookId == null) {
            val raw = state.stagedUploadMeta?.intro.orEmpty()
            raw.length >= 15 && !raw.startsWith("从本地导入")
        } else {
            val raw = state.books.firstOrNull { it.id == state.scraperTargetBookId }?.intro.orEmpty()
            raw.length >= 15 && !raw.startsWith("从本地导入") && !raw.startsWith("由管理员新近上传")
        }

        BookMetadataScraperSheet(
            visible = state.showScraperSheet && !isReaderOpen,
            initialQuery = state.scraperQuery,
            isWeReadConnected = state.isWeReadConnected,
            hasExistingCover = scraperHasCover,
            hasExistingIntro = scraperHasIntro,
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

        AdminBookManageSheet(
            visible = state.manageTargetBookId != null && !isReaderOpen,
            book = state.manageTargetBookId?.let { id -> state.books.firstOrNull { it.id == id } },
            stagedCoverBytes = state.stagedManageCoverBytes,
            isBusy = state.isManagingBook,
            hazeState = rootHazeState,
            onPickCover = { pickManageCoverLauncher.launch(arrayOf("image/*")) },
            onDismiss = viewModel::closeAdminBookManage,
            onSave = { title, author, translator, publisher, category, intro, coread ->
                state.manageTargetBookId?.let { id ->
                    viewModel.saveAdminBookChanges(id, title, author, translator, publisher, category, intro, coread)
                }
            },
            onDelete = viewModel::deleteBookAsAdmin
        )

        WeReadRecordImportSheet(
            visible = state.showWeReadImportSheet && !isReaderOpen,
            initialQuery = state.wereadImportQuery,
            isWeReadConnected = state.isWeReadConnected,
            isLoading = state.isLoadingWeReadImport,
            importingId = state.importingWeReadId,
            shelfCandidates = state.wereadShelfCandidates,
            storeCandidates = state.wereadStoreCandidates,
            errorMessage = state.wereadImportError,
            hazeState = rootHazeState,
            onDismiss = viewModel::closeWeReadRecordImport,
            onFilterQuery = viewModel::filterWeReadImportCandidates,
            onSearchStore = viewModel::searchWeReadStoreForImport,
            onImport = viewModel::importWeReadRecordForBook,
            onOpenWeReadConfig = viewModel::openWeReadConfigSheet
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

        ShelfCustomizeSheet(
            visible = state.showShelfCustomizeSheet && !isReaderOpen,
            columns = state.shelfColumns,
            visibleRows = state.shelfVisibleRows,
            sortBy = state.shelfSortBy,
            hideHero = state.shelfHideHero,
            hideCoreadBanner = state.shelfHideCoreadBanner,
            hideCoverMeta = state.shelfHideCoverMeta,
            hiddenBooks = state.books.filter { it.id in state.hiddenBookIds },
            hazeState = rootHazeState,
            onDismiss = { viewModel.setShowShelfCustomizeSheet(false) },
            onChangeLayout = viewModel::updateShelfCustomization,
            onRestoreBook = viewModel::toggleHideBook
        )

        MoveToShelfGroupSheet(
            visible = state.showMoveToGroupSheet && !isReaderOpen,
            selectedCount = state.selectedShelfBookIds.size,
            groups = state.shelfGroups,
            groupCounts = state.shelfGroups.associateWith { grp ->
                state.books.count { it.inShelf && it.id !in state.hiddenBookIds && state.bookShelfGroupMap[it.id] == grp }
            },
            hazeState = rootHazeState,
            onDismiss = viewModel::closeMoveToGroupSheet,
            onCreateAndMove = viewModel::createShelfGroupAndMoveSelected,
            onMoveToGroup = viewModel::moveSelectedBooksToGroup,
            onDeleteGroup = viewModel::deleteShelfGroup
        )

        state.detailBook?.let { detailBook ->
            val nextRound = (state.allCoReadRounds.filter { it.bookId == detailBook.id }.maxOfOrNull { it.roundNumber } ?: 0) + 1
            StartCoReadSheet(
                visible = state.showStartCoReadSheet && !isReaderOpen,
                bookTitle = detailBook.title,
                nextRoundNumber = nextRound,
                hazeState = rootHazeState,
                onDismiss = { viewModel.setShowStartCoReadSheet(false) },
                onConfirm = { title -> viewModel.createCoReadRound(detailBook.id, title) }
            )
        }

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
                    bookStatSummary = state.activeBookStatSummary,
                    onRefreshBookStats = { viewModel.refreshBookStats(book.id) },
                    onPickCustomBackground = { pickCustomBgLauncher.launch(arrayOf("image/*")) },
                    onPickCustomFont = { pickCustomFontLauncher.launch(arrayOf("*/*")) },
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

        // ===== 最高层级：全屏头像手势选区裁剪工作台 =====
        AvatarCropperOverlay(
            sourceUri = state.pendingAvatarCropUri,
            onCancel = viewModel::cancelAvatarCrop,
            onConfirm = viewModel::saveCroppedAvatar
        )
    }
    }

    if (showSplash) {
        DengyeSplashOverlay(
            isDark = state.isDark,
            onProgressChanged = { splashExitProgress = it },
            onFinished = {
                splashExitProgress = 1f
                showSplash = false
            }
        )
    }
}
