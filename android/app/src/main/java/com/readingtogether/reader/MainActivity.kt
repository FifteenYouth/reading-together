package com.readingtogether.reader


import android.content.Intent
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.animation.ValueAnimator
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.MotionEvent
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.ChapterPreview
import com.readingtogether.reader.data.ReaderViewModel
import com.readingtogether.reader.reader.parser.BookFormatRegistry
import com.readingtogether.reader.data.ReaderCrashReceipt
import com.readingtogether.reader.ui.components.DengyeSplashOverlay
import com.readingtogether.reader.ui.components.shouldPlayBrandLaunch
import com.readingtogether.reader.ui.components.FloatingGlassTabBar
import com.readingtogether.reader.ui.components.GlassToast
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
import com.readingtogether.reader.ui.screens.FriendMessagesSheet
import com.readingtogether.reader.ui.screens.ReadingHistoryScreen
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
import com.readingtogether.reader.ui.screens.previewUpdateUiIsIdle
import com.readingtogether.reader.updates.PreviewUpdater
import com.readingtogether.reader.ui.theme.DengyeTheme
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import ui.feice.mochi.effect.glass.rememberMochiBackdrop

class MainActivity : ComponentActivity() {
    private val viewModel: ReaderViewModel by viewModels()

    // Initialize the optional updater at most once, after Activity creation. A
    // platform/installer error must not retry on every focus or input event.
    private var previewUpdater by mutableStateOf<PreviewUpdater?>(null)

    private fun abandonPreviewForThisActivity(failure: Throwable) {
        val failed = previewUpdater
        previewUpdater = null // The live commit barrier closes before any cleanup.
        Log.w("VresoPreview", "Update controller unavailable: ${failure.javaClass.simpleName}")
        if (failed != null) {
            tryPreviewOperation({}, { failed.setCommitGuard(null) })
            tryPreviewOperation({}, { failed.setEnvironment(foreground = false, safeIdle = false) })
        }
    }

    private fun withPreviewUpdater(action: (PreviewUpdater) -> Unit) {
        previewUpdater?.let { updater ->
            tryPreviewOperation(::abandonPreviewForThisActivity) { action(updater) }
        }
    }

    private var previewResumed by mutableStateOf(false)
    private var previewFocused by mutableStateOf(false)
    private var previewTouchDown by mutableStateOf(false)
    private var previewKeyDown by mutableStateOf(false)
    private var previewInteractionEpoch by mutableIntStateOf(0)

    private fun previewRuntimeReady(): Boolean =
        previewUpdater != null && previewResumed && previewFocused && !previewTouchDown && !previewKeyDown && hasWindowFocus()

    private fun closePreviewIdleGate() {
        withPreviewUpdater { it.setEnvironment(foreground = previewResumed, safeIdle = false) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (previewUpdater != null) {
            previewFocused = hasFocus
            if (!hasFocus) closePreviewIdleGate()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (previewUpdater != null) when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Close the gate before the click can open a book, menu or picker.
                previewTouchDown = true
                closePreviewIdleGate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                previewTouchDown = false
                previewInteractionEpoch++
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (previewUpdater != null) when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                previewKeyDown = true
                closePreviewIdleGate()
            }
            KeyEvent.ACTION_UP -> {
                previewKeyDown = false
                previewInteractionEpoch++
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReaderCrashReceipt.install(applicationContext)
        if (BuildConfig.PREVIEW_UPDATE_CHANNEL && packageName == "com.readingtogether.reader.preview3") {
            previewUpdater = tryPreviewOperation(::abandonPreviewForThisActivity) {
                PreviewUpdater.get(applicationContext).takeIf { it.state.value.eligible }
            }
        }
        val previousError = ReaderCrashReceipt.read(applicationContext)
        enableEdgeToEdge()
        // Keep the branded motion for real cold launches only. Opening a book
        // from a file manager or restoring an Activity does not show it again.
        val animateLaunch = shouldPlayBrandLaunch(
            restored = savedInstanceState != null,
            externalOpen = intent?.action == Intent.ACTION_VIEW,
            hasCrashReceipt = previousError != null,
            motionEnabled = ValueAnimator.areAnimatorsEnabled(),
            enabled = viewModel.uiState.value.launchAnimationEnabled
        )
        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val appDark = state.themeMode.resolve(systemDark)
            LaunchedEffect(systemDark) { viewModel.onSystemDarkChanged(systemDark) }
            // Reader paper follows the same live app appearance, including system
            // theme changes. The device-resolved value is never persisted as a
            // separate reader night-mode preference.
            val effectiveDarkBars = appDark

            LaunchedEffect(effectiveDarkBars) {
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

            DengyeTheme(isDark = appDark, accentLamp = state.accentLamp) {
                var receipt by remember { mutableStateOf(previousError) }
                DengyeApp(
                    viewModel = viewModel, animateLaunch = animateLaunch,
                    previewUpdater = previewUpdater,
                    previewResumed = previewResumed,
                    previewReady = previewRuntimeReady(),
                    previewInteractionEpoch = previewInteractionEpoch,
                    previewRuntimeGuard = ::previewRuntimeReady,
                    onPreviewFailure = ::abandonPreviewForThisActivity,
                    outsideDialogOpen = receipt != null
                )
                if (receipt != null) {
                    AlertDialog(
                        onDismissRequest = { receipt = null },
                        title = { Text("上次异常退出") },
                        text = { Text("可复制一份仅保存在本机的技术报告，帮助排查闪退。报告不含书籍内容、文件路径、服务器地址或账号，不会自动上传。") },
                        confirmButton = {
                            TextButton(onClick = {
                                val clipboard = getSystemService(ClipboardManager::class.java)
                                val report = receipt
                                if (clipboard != null && report != null) {
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Verso 异常报告", report))
                                    ReaderCrashReceipt.clear(applicationContext)
                                    receipt = null
                                }
                            }) { Text("复制报告") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                ReaderCrashReceipt.clear(applicationContext)
                                receipt = null
                            }) { Text("忽略") }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (previewUpdater != null) {
            closePreviewIdleGate()
            previewInteractionEpoch++
        }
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
        if (previewUpdater != null) {
            previewResumed = true
            previewFocused = hasWindowFocus()
            previewTouchDown = false
            previewKeyDown = false
            closePreviewIdleGate()
        }
        requestHighRefreshRate()
    }

    override fun onPause() {
        previewResumed = false
        previewTouchDown = false
        previewKeyDown = false
        withPreviewUpdater { it.setEnvironment(foreground = false, safeIdle = false) }
        super.onPause()
    }

    override fun onDestroy() {
        val updater = previewUpdater
        previewUpdater = null
        if (updater != null) {
            tryPreviewOperation(::abandonPreviewForThisActivity) { updater.setCommitGuard(null) }
            tryPreviewOperation(::abandonPreviewForThisActivity) { updater.setEnvironment(foreground = false, safeIdle = false) }
        }
        super.onDestroy()
    }

    private fun requestHighRefreshRate() {
        // A preferred refresh rate is a hint, not a startup requirement.
        // Display association can be absent during Activity/window creation or
        // on virtual/secondary displays, including the test platform.
        try {
            val activityDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try { display } catch (_: UnsupportedOperationException) { null }
            } else null
            @Suppress("DEPRECATION")
            val currentDisplay = activityDisplay ?: windowManager.defaultDisplay ?: return
            val currentMode = currentDisplay.mode
            val bestMode = currentDisplay.supportedModes
                .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
                .maxByOrNull { it.refreshRate }
                ?: return

            val params = window.attributes
            params.preferredDisplayModeId = bestMode.modeId
            params.preferredRefreshRate = bestMode.refreshRate
            window.attributes = params
        } catch (failure: RuntimeException) {
            Log.w("VresoDisplay", "Preferred refresh-rate hint unavailable: ${failure.javaClass.simpleName}")
        }
    }
}

/** Only failures of the optional updater are isolated, never the reader or UI. */
internal fun <T> tryPreviewOperation(onFailure: (Throwable) -> Unit, action: () -> T): T? {
    return try { action() }
    catch (cancelled: CancellationException) { throw cancelled }
    catch (failure: Exception) { onFailure(failure); null }
    catch (failure: LinkageError) { onFailure(failure); null }
}

@Composable
private fun DengyeApp(
    viewModel: ReaderViewModel,
    animateLaunch: Boolean,
    previewUpdater: PreviewUpdater?,
    previewResumed: Boolean,
    previewReady: Boolean,
    previewInteractionEpoch: Int,
    previewRuntimeGuard: () -> Boolean,
    onPreviewFailure: (Throwable) -> Unit,
    outsideDialogOpen: Boolean
) {
    val state by viewModel.uiState.collectAsState()
    val selectShelfFilter = rememberShelfFilter(viewModel, state.shelfFilter == "hidden")
    val reviewState by viewModel.detailReviews.collectAsStateWithLifecycle()
    val colors = LocalDengyeColors.current
    val tabs = AppTab.entries
    val pagerState = rememberPagerState(initialPage = tabs.indexOf(state.activeTab)) { tabs.size }
    val scope = rememberCoroutineScope()

    // Shelf picker stays private; only the separate admin picker stages a catalog upload.
    val directImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> viewModel.importLocalBooks(uris) }
    val uploadStageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> viewModel.stageUploadFiles(uris) }
    val pickCustomBgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomReaderBackground(uri)
        }
    }
    var importingTitleFont by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val pickCustomFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importCustomReaderFonts(uris, importingTitleFont)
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
    val browseState = rememberSaveableStateHolder()
    var showSplash by remember { mutableStateOf(animateLaunch) }
    var splashRevealing by remember { mutableStateOf(false) }
    var updatePageVisible by remember { mutableStateOf(false) }
    val transientTabUi = remember { mutableStateListOf(false, false, false) }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // Direct ViewModel snapshot in the final guard, not the last recomposed
    // ReaderUiState. A new reader/open transition invalidates approval even
    // if it races the next Compose frame.
    val previewUiGuard by rememberUpdatedState {
        previewRuntimeGuard() && !showSplash && !outsideDialogOpen &&
            !pagerState.isScrollInProgress && !keyboardVisible && transientTabUi.none { it } &&
            previewUpdateUiIsIdle(viewModel.uiState.value, updatePageVisible)
    }
    val eligibleNow = previewUpdater != null && previewReady && !showSplash &&
        !outsideDialogOpen && !pagerState.isScrollInProgress && !keyboardVisible && transientTabUi.none { it } &&
        previewUpdateUiIsIdle(state, updatePageVisible)

    DisposableEffect(previewUpdater) {
        tryPreviewOperation(onPreviewFailure) {
            previewUpdater?.setCommitGuard {
                previewUiGuard() && !viewModel.previewLocalWritesPending()
            }
        }
        onDispose {
            tryPreviewOperation(onPreviewFailure) {
                previewUpdater?.setCommitGuard(null)
            }
            tryPreviewOperation(onPreviewFailure) {
                previewUpdater?.setEnvironment(foreground = false, safeIdle = false)
            }
        }
    }
    val lastCandidate = remember { booleanArrayOf(false) }
    SideEffect {
        // Close immediately on an eligibility transition; never pump the
        // update controller on each progress/frame recomposition while reading.
        if (lastCandidate[0] && !eligibleNow) {
            tryPreviewOperation(onPreviewFailure) {
                previewUpdater?.setEnvironment(foreground = previewResumed, safeIdle = false)
            }
        }
        lastCandidate[0] = eligibleNow
    }
    LaunchedEffect(previewUpdater, previewResumed, eligibleNow, previewInteractionEpoch) {
        val updater = previewUpdater ?: return@LaunchedEffect
        if (tryPreviewOperation(onPreviewFailure) {
            updater.setEnvironment(foreground = previewResumed, safeIdle = false)
        } == null || !eligibleNow) return@LaunchedEffect
        var safe = false
        while (previewUiGuard()) {
            if (!safe || viewModel.previewLocalWritesPending()) {
                if (safe) {
                    if (tryPreviewOperation(onPreviewFailure) {
                        updater.setEnvironment(foreground = true, safeIdle = false)
                    } == null) return@LaunchedEffect
                    safe = false
                }
                // A quiet window first; then wait only on writes already underway.
                delay(1600L)
                if (!previewUiGuard()) break
                if (viewModel.awaitPreviewLocalIdle() && previewUiGuard() &&
                    !viewModel.previewLocalWritesPending()) {
                    if (tryPreviewOperation(onPreviewFailure) {
                        updater.setEnvironment(foreground = true, safeIdle = true)
                    } == null) return@LaunchedEffect
                    safe = true
                }
            }
            delay(1000L)
        }
        if (safe) tryPreviewOperation(onPreviewFailure) {
            updater.setEnvironment(foreground = previewResumed, safeIdle = false)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        val tab = tabs[pagerState.settledPage]
        if (state.activeTab != tab && state.detailBookId == null) {
            viewModel.selectTab(tab)
        }
    }

    val isDetailOpen = state.detailBook != null
    val isReaderOpen = state.activeReaderBook != null
    // Stacked destinations must not leave stale, invisible tab actions in TalkBack.
    val baseCovered = isDetailOpen || isReaderOpen || state.showSettingsScreen || state.showProfileEditScreen ||
        state.showReadingHistoryScreen || state.showAuthScreen
    val shelfBackdrop = rememberMochiBackdrop(colors.bg)
    val libraryBackdrop = rememberMochiBackdrop(colors.bg)
    val profileBackdrop = rememberMochiBackdrop(colors.bg)
    val pageBackdrops = remember(shelfBackdrop, libraryBackdrop, profileBackdrop) {
        listOf(shelfBackdrop, libraryBackdrop, profileBackdrop)
    }
    val activeBackdrop = pageBackdrops[pagerState.currentPage.coerceIn(pageBackdrops.indices)]
    val captureEnabled = (!showSplash || splashRevealing) && !baseCovered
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
                state.directMessagePeerId != null ||
                state.showSettingsScreen ||
                state.showProfileEditScreen ||
                state.showReadingHistoryScreen ||
                state.isManagingShelf ||
                isDetailOpen || state.shelfFilter == "hidden"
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
            state.showUploadSheet -> if (!state.isPublishingBook) viewModel.setShowUploadSheet(false) else Unit
            state.showRolesSheet -> viewModel.setShowRolesSheet(false)
            state.directMessagePeerId != null -> viewModel.closeFriendMessages()
            state.showProfileEditScreen -> viewModel.closeProfileEditScreen()
            state.showReadingHistoryScreen -> viewModel.closeReadingHistoryScreen()
            state.showSettingsScreen -> viewModel.closeSettingsScreen()
            state.isManagingShelf -> viewModel.exitShelfManageMode()
            isDetailOpen -> viewModel.closeDetail()
            state.shelfFilter == "hidden" -> viewModel.lockHiddenShelf()
        }
    }

    // 全屏共读轮次侧栏选中 ID
    var selectedCoReadRoundId by remember(state.detailBookId) { mutableStateOf<String?>(null) }

    // 动态读取详情页真实多级目录树与各章批注/共读数量
    val detailPath = state.detailBook?.localFilePath
    var detailChaptersRaw by remember(state.detailBookId, detailPath) { mutableStateOf<List<ChapterPreview>>(emptyList()) }
    var documentUnavailable by remember(state.detailBookId, detailPath) { mutableStateOf(false) }
    var isLoadingChapters by remember(state.detailBookId, detailPath) { mutableStateOf(!detailPath.isNullOrBlank()) }
    LaunchedEffect(state.detailBookId, detailPath, isReaderOpen) {
        // Remote catalogue metadata is not a parsed book. Never open a placeholder
        // document or parse a second copy behind the full-screen reader.
        if (isReaderOpen) return@LaunchedEffect
        val book = state.detailBook
        detailChaptersRaw = emptyList()
        documentUnavailable = false
        if (book == null || detailPath.isNullOrBlank()) {
            isLoadingChapters = false
            return@LaunchedEffect
        }
        isLoadingChapters = true
        try {
            val doc = viewModel.bookRepository.loadDocument(book)
            detailChaptersRaw = doc.resolvedTocNodes().map { node ->
                ChapterPreview(
                    title = node.title,
                    noteCount = 0,
                    depth = node.depth,
                    chapterIndex = node.chapterIndex,
                    isSectionOnly = node.isSectionOnly, charOffset = node.charOffset
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            documentUnavailable = true
        } finally {
            isLoadingChapters = false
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
            authToken = state.authToken,
            accountId = state.currentUserId
        )
    ) {
    Box(Modifier.fillMaxSize()) {
        // Dispose the browse GPU capture layers and invisible pages while reading.
        // Retain saveable UI (scroll, filters, expanded groups) but not page bitmaps.
        if (!isReaderOpen) browseState.SaveableStateProvider("browse") {
        // Each visible tab owns one shared scrolling backdrop; no second full-pager capture.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (baseCovered) Modifier.clearAndSetSemantics {} else Modifier)
        ) {
            Box(Modifier.fillMaxSize().background(colors.bg))

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 0,
                userScrollEnabled = !baseCovered && !state.isManagingShelf,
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
                        sharedBackdrop = shelfBackdrop,
                        captureBackdrop = captureEnabled && pagerState.currentPage == page,
                        movingInPager = pagerState.isScrollInProgress,
                        onTransientMenuVisibility = { transientTabUi[AppTab.SHELF.ordinal] = it },
                        onSetFilter = selectShelfFilter,
                        onOpenDetail = viewModel::openDetail,
                        onQuickRead = { book -> viewModel.openReader(book.id, if (book.progress >= 100f) 0 else null) },
                        onSetShelfMode = viewModel::setShelfMode,
                        onDismissImportFeedback = viewModel::clearShelfImportFeedback,
                        onShelfSort = { sort -> viewModel.updateShelfCustomization(
                            state.shelfColumns, state.shelfVisibleRows, sort, state.shelfHideHero,
                            state.shelfHideCoreadBanner, state.shelfHideCoverMeta
                        ) },
                        onImportLocalBook = {
                            viewModel.clearShelfImportFeedback()
                            directImportLauncher.launch(BookFormatRegistry.PICKER_MIME_TYPES)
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
                        sharedBackdrop = libraryBackdrop,
                        captureBackdrop = captureEnabled && pagerState.currentPage == page,
                        movingInPager = pagerState.isScrollInProgress,
                        onTransientMenuVisibility = { transientTabUi[AppTab.LIBRARY.ordinal] = it },
                        onQueryChange = viewModel::setLibQuery,
                        onRefreshCatalog = { viewModel.syncWithCloudServer(silent = false) },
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
                        sharedBackdrop = profileBackdrop,
                        captureBackdrop = captureEnabled && pagerState.currentPage == page,
                        onTransientMenuVisibility = { transientTabUi[AppTab.PROFILE.ordinal] = it },
                        onOpenAuth = viewModel::openAuthScreen,
                        onOpenSettings = viewModel::openSettingsScreen,
                        onOpenReadingHistory = viewModel::openReadingHistoryScreen,
                        onPickAvatar = viewModel::openProfileEditScreen,
                        onSyncCloud = { viewModel.syncWithCloudServer(silent = false) },
                        onSyncWeRead = viewModel::syncWeReadFromProfile,
                        onOpenWeReadConfig = viewModel::openWeReadConfigSheet,
                        onSelectThemeMode = viewModel::setThemeMode,
                        onOpenFriendMessages = viewModel::openFriendMessages,
                        onSetMessageDraft = viewModel::setDirectMessageDraft,
                        onSendMessage = viewModel::sendFriendMessage,
                        onOpenRoles = { viewModel.setShowRolesSheet(true) },
                        onToggleLaunchAnimation = viewModel::toggleLaunchAnimation
                    )
                }
            }
        }

        // ===== 悬浮底部水晶胶囊 Tab Bar =====
        AnimatedVisibility(
            visible = !baseCovered && !state.isManagingShelf,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            FloatingGlassTabBar(
                settledTab = tabs[pagerState.settledPage],
                pagerProgressProvider = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                backdrop = activeBackdrop,
                pagerIsMoving = { pagerState.isScrollInProgress },
                onSelect = { target ->
                    val idx = tabs.indexOf(target)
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
            visible = state.isManagingShelf && !baseCovered,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ShelfManageBottomBar(
                selectedCount = state.selectedShelfBookIds.size,
                isHiddenView = state.shelfFilter == "hidden",
                hazeState = rootHazeState,
                backdrop = shelfBackdrop,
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
                val reviews = reviewState.forBook(book, state)
                BookDetailScreen(
                    book = book,
                    introExpanded = state.detailIntroExpanded,
                    isSyncing = state.isSyncingDetail,
                    chaptersPreview = detailChapters,
                    documentUnavailable = documentUnavailable,
                    isLoadingChapters = isLoadingChapters,
                    isPreparingBook = state.preparingReaderBookId == book.id,
                    coReadAnnotations = state.activeBookCoReadAnnotations.filter { it.bookId == book.id },
                    personalAnnotations = state.activeBookAnnotations.filter { it.bookId == book.id },
                    coReadRounds = state.allCoReadRounds.filter { it.bookId == book.id },
                    bookStatSummary = state.activeBookStatSummary,
                    bookStatsReady = state.bookStatsReadyFor(book),
                    bookStatsSourceLabel = state.activeBookStatSourceLabel,
                    reviewScopeIdentity = reviews.scope?.let { if (it.local) "本机" else "${it.server}|${it.account}" },
                    reviewPage = reviews.page,
                    reviewLoading = reviews.loading,
                    reviewError = reviews.error,
                    reviewsUnsupported = reviews.unsupported,
                    reviewsCanWrite = reviews.scope != null,
                    reviewKind = reviews.kind,
                    onSelectReviewKind = viewModel::selectReviewKind,
                    onRefreshReviews = viewModel::refreshReviews,
                    onLoadMoreReviews = viewModel::loadMoreReviews,
                    onSaveReview = viewModel::saveReview,
                    onDeleteReview = viewModel::deleteReview,
                    onReviewLogin = viewModel::openAuthScreen,
                    canEditMetadata = state.canEditBook(book),
                    isHiddenFromShelf = book.id in state.hiddenBookIds,
                    onBack = viewModel::closeDetail,
                    onToggleIntro = viewModel::toggleDetailIntro,
                    onToggleShelf = { viewModel.toggleBookInShelf(book.id) },
                    onToggleHideBook = { viewModel.toggleHideBook(book.id) },
                    onOpenStartCoRead = { viewModel.setShowStartCoReadSheet(true) },
                    onOpenRoundDetail = { rid ->
                        selectedCoReadRoundId = rid
                        viewModel.refreshCoRead(book.id)
                    },
                    onJoinCoReadRound = viewModel::joinCoReadRound,
                    onSyncWeRead = { viewModel.syncWeReadFromDetail(book.id) },
                    onOpenWeReadImport = { viewModel.openWeReadRecordImport(book.id) },
                    onOpenScraper = { viewModel.openMetadataScraper(book.id, book.title) },
                    onOpenAdminManage = { viewModel.openAdminBookManage(book.id) },
                    onReadAt = { index, offset -> viewModel.openReader(book.id, index, offset) },
                    onStartRead = { chapterIdx -> viewModel.openReader(book.id, chapterIdx) }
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
                previewUpdater = previewUpdater,
                onPreviewUpdatePageVisibility = { updatePageVisible = it },
                onBack = viewModel::closeSettingsScreen,
                onOpenProfile = viewModel::openProfileEditScreen,
                onOpenAuth = viewModel::openAuthScreen,
                onTestServer = viewModel::testServerConnection,
                onSaveServerUrl = viewModel::saveServerBaseUrl,
                onSyncCloud = { viewModel.syncWithCloudServer(silent = false) },
                onOpenWeReadConfig = viewModel::openWeReadConfigSheet,
                onSyncWeRead = viewModel::syncWeReadFromProfile,
                onSelectThemeMode = viewModel::setThemeMode,
                onSelectAccent = viewModel::setAccent,
                onToggleDefaultCoread = viewModel::toggleDefaultCoread,
                onToggleLaunchAnimation = viewModel::toggleLaunchAnimation,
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

        // ===== 累计阅读 → 独立逐日阅读记录 =====
        // No live browser capture behind the history page: it is a new full
        // screen with its own scroll/body and independent chrome, not a modal.
        AnimatedVisibility(
            visible = state.showReadingHistoryScreen && !isReaderOpen && !state.showAuthScreen,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.90f, stiffness = 260f),
                initialOffsetX = { it }
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 320f),
                targetOffsetX = { it }
            ) + fadeOut(tween(160))
        ) {
            ReadingHistoryScreen(
                history = state.readingHistory,
                books = state.books.filterNot { it.id in state.hiddenBookIds },
                loading = state.isLoadingReadingHistory,
                errorMessage = state.readingHistoryError,
                onBack = viewModel::closeReadingHistoryScreen,
                onRetry = viewModel::refreshReadingHistory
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
                verifiedServer = state.serverBaseUrl.takeIf { state.serverVerified || state.isCloudSignedIn }.orEmpty(),
                testedServer = state.testedServerUrl,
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
            isPublishing = state.isPublishingBook,
            hazeState = rootHazeState,
            batch = state.uploadBatch,
            status = state.uploadStatus,
            stagedName = state.stagedUploadName,
            stagedMeta = state.stagedUploadMeta,
            onPickFile = {
                uploadStageLauncher.launch(BookFormatRegistry.PICKER_MIME_TYPES)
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
            onToggleAdmin = viewModel::toggleMemberAdmin,
            isSuperAdmin = state.isCurrentUserSuperAdmin,
            onDeleteMember = viewModel::deleteMember,
            onSetRole = viewModel::setMemberRole
        )
        FriendMessagesSheet(
            visible = state.directMessagePeerId != null && !isReaderOpen,
            state = state,
            hazeState = rootHazeState,
            onDismiss = viewModel::closeFriendMessages,
            onSelectPeer = viewModel::loadFriendMessages,
            onDraft = viewModel::setDirectMessageDraft,
            onSend = viewModel::sendFriendMessage,
            onSetPolling = viewModel::setFriendMessagesPolling,
            onToggleBlock = viewModel::setFriendBlocked,
            onRefreshFriends = viewModel::refreshMembers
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
            canManage = state.books.firstOrNull { it.id == state.manageTargetBookId }?.let(state::canManageBook) == true,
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
            linkedId = state.books.firstOrNull { it.id == state.wereadImportBookId }?.wereadBookId,
            onImport = { id, finish -> viewModel.importWeReadRecordForBook(id, finish) },
            onSwitch = viewModel::importWeReadRecordForBook,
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
            hazeState = rootHazeState,
            onDismiss = { viewModel.setShowShelfCustomizeSheet(false) },
            onChangeLayout = viewModel::updateShelfCustomization,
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

        } // End saved browse surfaces; active reader gets its own independent capture.

        // ===== 原生 Canvas 正文阅读器 =====
        AnimatedVisibility(
            visible = isReaderOpen,
            enter = fadeIn(tween(220)) + scaleIn(spring(stiffness = 320f, dampingRatio = 0.88f), initialScale = 0.96f),
            exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f)
        ) {
            state.activeReaderBook?.let { book ->
                // Capture the verified reader session owner, not the owner of a
                // later login. The final disposal heartbeat still counts locally.
                val readingSessionOwner = remember(book.id) { state.statsOwnerForBook(book) }
                ReaderScreen(
                    book = book,
                    initialChapterIndex = state.activeReaderChapterIndex,
                    initialCharOffset = state.activeReaderOffset,
                    typography = state.readerTypography.copy(appAppearanceDark = colors.isDark),
                    appThemeMode = state.themeMode,
                    onSelectAppThemeMode = viewModel::setThemeMode,
                    repository = viewModel.bookRepository,
                    bookAnnotations = state.activeBookAnnotations.filter { it.bookId == book.id },
                    bookBookmarks = state.activeBookBookmarks.filter { it.bookId == book.id },
                    coReadAnnotations = state.activeBookCoReadAnnotations.filter { it.bookId == book.id },
                    initialCoReadEnabled = state.defaultCoreadOn,
                    onRefreshCoRead = { viewModel.refreshCoRead(book.id) },
                    coReadUserId = state.currentUserId,
                    onWithdrawThought = { viewModel.withdrawThought(book.id, it) },
                    onShareThought = if (book.isRemoteBook && !book.isPrivateImport && book.id !in state.hiddenBookIds &&
                        state.isCloudSignedIn && state.readingOwnerKey != null && state.readingOwnerKey == state.cloudShelfOwnerKey
                    ) viewModel::shareThought else null,
                    bookStatSummary = if (state.bookStatsReadyFor(book)) state.activeBookStatSummary else com.readingtogether.reader.data.BookReadingStatSummary(),
                    onRefreshBookStats = { viewModel.refreshBookStats(book.id) },
                    onPickCustomBackground = { pickCustomBgLauncher.launch(arrayOf("image/*")) },
                    onPickCustomFont = { forTitle ->
                        importingTitleFont = forTitle
                        pickCustomFontLauncher.launch(arrayOf("*/*"))
                    },
                    onTypographyChange = viewModel::updateReaderTypography,
                    onProgressSave = { ch, off, pct -> viewModel.saveBookProgress(book.id, ch, off, pct) },
                    highlightPreferences = state.highlightPreferences,
                    onHighlightChoice = viewModel::setHighlightPreferences,
                    onUpsertAnnotation = viewModel::upsertAnnotation,
                    onDeleteAnnotation = { id -> viewModel.deleteAnnotation(book.id, id) },
                    onToggleBookmark = { ch, title, off, excerpt ->
                        viewModel.toggleBookmark(book.id, ch, title, off, excerpt)
                    },
                    onDeleteBookmark = { id -> viewModel.deleteBookmark(book.id, id) },
                    onAddCoReadReply = { annId, content -> viewModel.addCoReadReply(book.id, annId, content) },
                    onDeleteCoReadReply = { replyId -> viewModel.deleteCoReadReply(book.id, replyId) },
                    onRecordReadingSeconds = { secs -> viewModel.recordReadingSeconds(book.id, secs, readingSessionOwner) },
                    trackReadingTime = book.id !in state.hiddenBookIds,
                    onRecordReadingSecondsByDate = { secs, dateKey ->
                        viewModel.recordReadingSeconds(book.id, secs, readingSessionOwner, dateKey)
                    },
                    onBack = viewModel::closeReader,
                    onShowToast = viewModel::showToast
                )
            }
        }

        GlassToast(
            message = state.toastMessage,
            hazeState = rootHazeState,
            modifier = Modifier.align(Alignment.TopCenter),
            backdrop = activeBackdrop.takeIf {
                captureEnabled && !state.isManagingShelf &&
                    previewUpdateUiIsIdle(state, updatePage = false)
            }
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
        BackHandler { showSplash = false }
        DengyeSplashOverlay(
            isDark = state.isDark,
            onProgressChanged = { if (it > 0f && !splashRevealing) splashRevealing = true },
            onFinished = { showSplash = false; splashRevealing = false }
        )
    }
}
