package com.readingtogether.reader.data

import android.app.Application
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.readingtogether.reader.reader.engine.FooterSlot
import com.readingtogether.reader.reader.engine.HeaderSlot
import com.readingtogether.reader.reader.engine.PageNumberMode
import com.readingtogether.reader.reader.engine.PageTurnMode
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.engine.QuoteFont
import com.readingtogether.reader.reader.engine.ReaderFont
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.BookMetaOverride
import com.readingtogether.reader.reader.parser.ImportedBookMeta
import com.readingtogether.reader.reader.parser.LocalBookRepository
import com.readingtogether.reader.reader.parser.SavedBookProgress
import com.readingtogether.reader.BuildConfig
import com.readingtogether.reader.reader.sync.WeReadAnchoringEngine
import com.readingtogether.reader.ui.theme.AccentLamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

@Immutable
data class ReaderUiState(
    val activeTab: AppTab = AppTab.SHELF,
    val detailBookId: String? = null,
    val activeReaderBookId: String? = null,
    val activeReaderChapterIndex: Int? = null,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val systemDark: Boolean = false,
    val accentLamp: AccentLamp = AccentLamp.MAPLE,
    val shelfViewMode: String = "grid",
    val shelfFilter: String = "all",
    val shelfColumns: Int = 3,
    val shelfVisibleRows: Int = 3,
    val shelfSortBy: String = "recent",
    val shelfHideHero: Boolean = false,
    val shelfHideCoreadBanner: Boolean = false,
    val shelfHideCoverMeta: Boolean = false,
    val hiddenBookIds: Set<String> = emptySet(),
    val shelfGroups: List<String> = emptyList(),
    val bookShelfGroupMap: Map<String, String> = emptyMap(),
    val isManagingShelf: Boolean = false,
    val selectedShelfBookIds: Set<String> = emptySet(),
    val showMoveToGroupSheet: Boolean = false,
    val showShelfCustomizeSheet: Boolean = false,
    val libCategory: String = "全部",
    val libQuery: String = "",
    val defaultCoreadOn: Boolean = true,
    val isAdmin: Boolean = false,
    val books: List<BookItem> = emptyList(),
    val members: List<MemberItem> = emptyList(),
    val detailIntroExpanded: Boolean = false,
    val showUploadSheet: Boolean = false,
    val showRolesSheet: Boolean = false,
    val showStartCoReadSheet: Boolean = false,
    val allCoReadRounds: List<CoReadRound> = emptyList(),
    val activeBookStatSummary: BookReadingStatSummary = BookReadingStatSummary(),
    val activeBookStatBookId: String? = null,
    val activeBookStatOwnerKey: String? = null,
    val activeBookStatSourceLabel: String? = null,
    val readerTypography: ReaderTypographyConfig = ReaderTypographyConfig(),
    val activeBookAnnotations: List<BookAnnotation> = emptyList(),
    val activeBookBookmarks: List<BookBookmark> = emptyList(),
    val activeBookCoReadAnnotations: List<CoReadAnnotation> = emptyList(),
    val profileStats: ProfileReadingStats = ProfileReadingStats(),
    val isImportingBook: Boolean = false, // private shelf only
    val isPublishingBook: Boolean = false,
    val shelfImportFeedback: String? = null,
    val shelfImportedBookId: String? = null,
    val shelfImportFailed: Boolean = false,
    val stagedUploadUri: Uri? = null,
    val stagedUploadName: String? = null,
    val stagedUploadMeta: ImportedBookMeta? = null,
    val stagedScrapedCoverBytes: ByteArray? = null,
    val stagedScrapedTranslator: String = "",
    val stagedScrapedPublisher: String = "",
    val stagedScrapedWeReadBookId: String? = null,
    val wereadApiKey: String = "",
    val wereadGatewayUrl: String = StoredPrefs.DEFAULT_WEREAD_GATEWAY,
    val wereadUserName: String = "",
    val wereadLastSyncLabel: String = "尚未同步",
    val showWeReadConfigSheet: Boolean = false,
    val isTestingWeReadKey: Boolean = false,
    val wereadConfigError: String? = null,
    val syncProgressMessage: String? = null,
    val isSyncingProfile: Boolean = false,
    val isSyncingDetail: Boolean = false,
    val showScraperSheet: Boolean = false,
    val scraperTargetBookId: String? = null,
    val scraperQuery: String = "",
    val scraperResults: List<WeReadSearchBook> = emptyList(),
    val isScraping: Boolean = false,
    val isApplyingScrape: Boolean = false,
    val applyingScrapeBookId: String? = null,
    val scraperError: String? = null,
    val manageTargetBookId: String? = null,
    val stagedManageCoverBytes: ByteArray? = null,
    val isManagingBook: Boolean = false,
    val showWeReadImportSheet: Boolean = false,
    val wereadImportBookId: String? = null,
    val wereadImportQuery: String = "",
    val wereadShelfAll: List<WeReadShelfBook> = emptyList(),
    val wereadShelfCandidates: List<WeReadShelfBook> = emptyList(),
    val wereadStoreCandidates: List<WeReadSearchBook> = emptyList(),
    val isLoadingWeReadImport: Boolean = false,
    val importingWeReadId: String? = null,
    val wereadImportError: String? = null,
    val serverBaseUrl: String = StoredPrefs.DEFAULT_SERVER_BASE_URL,
    val authToken: String = "",
    val currentUserId: String = "",
    val currentUsername: String = "",
    val currentDisplayName: String = "",
    val currentMotto: String = "",
    val currentAvatarUrl: String = "",
    val localAvatarPath: String = "",
    val showAuthScreen: Boolean = false,
    val showSettingsScreen: Boolean = false,
    val showProfileEditScreen: Boolean = false,
    val pendingAvatarCropUri: Uri? = null,
    val isAuthSubmitting: Boolean = false,
    val authError: String? = null,
    val isTestingServer: Boolean = false,
    val serverHealthText: String? = null,
    val isSyncingCloud: Boolean = false,
    val adminInviteCode: String = "",
    val isSavingProfile: Boolean = false,
    val isDownloadingRemoteBook: Boolean = false,
    val preparingReaderBookId: String? = null,
    val toastMessage: String? = null
) {
    /** Effective app appearance. Reader paper uses its own independent settings. */
    val isDark: Boolean get() = themeMode.resolve(systemDark)

    val isCloudSignedIn: Boolean
        get() = serverBaseUrl.isNotBlank() && authToken.isNotBlank()

    val currentUserInitial: String
        get() = currentDisplayName.trim().ifBlank { currentUsername.ifBlank { "灯" } }.take(1).uppercase(Locale.ROOT)

    val isCurrentUserAdmin: Boolean
        get() = isAdmin || (members.firstOrNull { it.isMe }?.isAdmin == true)

    val isWeReadConnected: Boolean
        get() = wereadApiKey.isNotBlank()

    val catalogBooks: List<BookItem>
        get() = books.filterNot { it.isPrivateImport }

    val detailBook: BookItem?
        get() = detailBookId?.let { id -> books.firstOrNull { it.id == id } }

    val activeReaderBook: BookItem?
        get() = activeReaderBookId?.let { id -> books.firstOrNull { it.id == id } }

    internal fun bookStatsOwnerKey(book: BookItem): String =
        if (book.isRemoteBook && !book.isPrivateImport && isCloudSignedIn && currentUserId.isNotBlank())
            "${serverBaseUrl.length}:$serverBaseUrl$currentUserId" else "device"

    internal fun bookStatsReadyFor(book: BookItem): Boolean =
        activeBookStatBookId == book.id && activeBookStatOwnerKey == bookStatsOwnerKey(book)
}

class ReaderViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPreferences(application.applicationContext)
    val bookRepository = LocalBookRepository(application.applicationContext)
    private val annotationRepo = AnnotationRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(ReaderUiState(systemDark =
        (application.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES))
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()
    private val bookReviewCoordinator = BookDetailReviewCoordinator(application.applicationContext,
        viewModelScope, uiState, ::cloudForBook, ::keepLocalReviewBook, ::handleCloudAuthErrorIf401)
    internal val detailReviews = bookReviewCoordinator.state
    internal fun refreshReviews() = bookReviewCoordinator.refresh()
    internal fun selectReviewKind(kind: ReviewKind?) = bookReviewCoordinator.select(kind)
    internal fun loadMoreReviews() = bookReviewCoordinator.loadMore()
    internal suspend fun saveReview(id: String?, kind: ReviewKind, title: String, content: String) =
        withPreviewSensitiveWrite { bookReviewCoordinator.save(id, kind, title, content) }
    internal suspend fun deleteReview(id: String) = withPreviewSensitiveWrite { bookReviewCoordinator.delete(id) }

    private data class BookStatScope(val bookId: String, val server: String = "", val account: String = "", val token: String = "") {
        val ownerKey: String get() = if (token.isBlank()) "device" else "${server.length}:$server$account"
    }
    private var bookStatScope: BookStatScope? = null
    private var bookStatJob: Job? = null
    private var bookStatGeneration = 0L

    private val progressMap = mutableMapOf<String, SavedBookProgress>()
    private val metaOverrides = mutableMapOf<String, BookMetaOverride>()
    private var toastJob: Job? = null
    private var persistProgressJob: Job? = null
    // The installer waits for work already underway; it never creates a sync or
    // writes reading time/progress of its own.
    private val trackPreviewWrites = BuildConfig.PREVIEW_UPDATE_CHANNEL &&
        application.packageName == "com.readingtogether.reader.preview3"
    private val previewSensitiveWrites = AtomicInteger(0)
    // Initial preference/account hydration and annotation/database repair are
    // also startup work; an installer must not race either of them.
    @Volatile private var initialPreferencesReady = false
    @Volatile private var initialAnnotationsReady = false
    private val diskWrites = Mutex()
    private val pendingLegacyReviewProtection = mutableSetOf<String>()
    private val themeWrites = Mutex()
    private val cloudThemeWrites = Mutex()
    private val localRestore: Job

    private var cachedClientKey: String = ""
    private var cachedClientUrl: String = ""
    private var cachedClient: WeReadClient? = null
    private var didAutoCloudSync: Boolean = false
    private var healthProbe: Job? = null
    private var uploadInspection: Job? = null
    private var readerOpenJob: Job? = null
    private var readerOpenGeneration = 0L

    init {
        // Rebind visible reading statistics on a book or account change, and do not
        // expose time from a prior edition while the new per-book query is pending.
        viewModelScope.launch {
            uiState.map { activeStatScope(it) }.distinctUntilChanged().collect { target ->
                if (target == null) {
                    bookStatGeneration++
                    bookStatJob?.cancel()
                    bookStatScope = null
                    _uiState.update { it.copy(activeBookStatBookId = null, activeBookStatOwnerKey = null, activeBookStatSummary = BookReadingStatSummary(),
                        activeBookStatSourceLabel = null) }
                } else if (bookStatScope != target) refreshBookStats(target.bookId)
            }
        }
        localRestore = viewModelScope.launch {
            val loaded = bookRepository.loadState()
            progressMap.putAll(loaded.progressMap)
            metaOverrides.putAll(loaded.metaOverrides)
            if (loaded.localBooks.isNotEmpty() || loaded.progressMap.isNotEmpty() || loaded.metaOverrides.isNotEmpty()) {
                _uiState.update { state ->
                    val merged = (loaded.localBooks + state.books).map { b ->
                        val p = loaded.progressMap[b.id]
                        val ov = loaded.metaOverrides[b.id]
                        var next = if (p != null) {
                            b.copy(
                                currentChapter = p.chapterIndex,
                                currentCharOffset = p.charOffset,
                                progress = p.progressPercent,
                                lastRead = p.lastReadText
                            )
                        } else b
                        if (ov != null) {
                            next = applyOverride(next, ov)
                        }
                        next
                    }
                    state.copy(books = merged)
                }
            }
        }
        viewModelScope.launch {
            prefs.prefsFlow.collect { stored ->
                _uiState.update { state ->
                    state.copy(
                        themeMode = stored.themeMode,
                        accentLamp = stored.accent,
                        shelfViewMode = stored.shelfViewMode,
                        shelfColumns = stored.shelfColumns,
                        shelfVisibleRows = stored.shelfVisibleRows,
                        shelfSortBy = stored.shelfSortBy,
                        shelfHideHero = stored.shelfHideHero,
                        shelfHideCoreadBanner = stored.shelfHideCoreadBanner,
                        shelfHideCoverMeta = stored.shelfHideCoverMeta,
                        hiddenBookIds = stored.hiddenBookIds,
                        shelfGroups = stored.shelfGroups,
                        bookShelfGroupMap = stored.bookShelfGroupMap,
                        defaultCoreadOn = stored.defaultCoreadOn,
                        isAdmin = stored.isAdmin,
                        readerTypography = ReaderTypographyConfig(
                            fontSizeSp = stored.readerFontSizeSp,
                            lineHeightMultiplier = stored.readerLineHeight,
                            paragraphSpacingDp = stored.readerParagraphSpacingDp,
                            horizontalMarginDp = stored.readerHorizontalMarginDp,
                            verticalMarginDp = stored.readerVerticalMarginDp,
                            font = ReaderFont.fromKey(stored.readerFontKey),
                            quoteFont = QuoteFont.fromKey(stored.readerQuoteFontKey),
                            customFontPath = stored.readerCustomFontPath,
                            customFontName = stored.readerCustomFontName,
                            paper = PaperTheme.fromKey(stored.readerPaperKey),
                            customBgImagePath = stored.readerCustomBgPath,
                            customBgDarkMode = stored.readerCustomBgDarkMode,
                            customBgScrimAlpha = stored.readerCustomBgScrimAlpha,
                            turnMode = PageTurnMode.fromKey(stored.readerTurnMode),
                            showHeader = stored.readerShowHeader,
                            headerLeft = HeaderSlot.fromKey(stored.readerHeaderLeft, HeaderSlot.CHAPTER),
                            headerRight = HeaderSlot.fromKey(stored.readerHeaderRight, HeaderSlot.BOOK),
                            showFooter = stored.readerShowFooter,
                            footerLeft = FooterSlot.fromKey(stored.readerFooterLeft, FooterSlot.PERCENT),
                            footerCenter = FooterSlot.fromKey(stored.readerFooterCenter, FooterSlot.PAGE),
                            footerRight = FooterSlot.fromKey(stored.readerFooterRight, FooterSlot.TIME),
                            pageNumberMode = PageNumberMode.fromKey(stored.readerPageNumberMode)
                        ),
                        members = state.members.map { m ->
                            if (m.isMe) {
                                m.copy(
                                    name = stored.currentDisplayName,
                                    initial = stored.currentDisplayName.trim().ifBlank { "D" }.take(1).uppercase(Locale.ROOT),
                                    motto = stored.currentMotto,
                                    username = stored.currentUsername,
                                    avatarUrl = stored.currentAvatarUrl.takeIf { it.isNotBlank() },
                                    localAvatarPath = stored.localAvatarPath.takeIf { it.isNotBlank() },
                                    isAdmin = stored.isAdmin
                                )
                            } else m
                        },
                        wereadApiKey = stored.wereadApiKey,
                        wereadGatewayUrl = stored.wereadGatewayUrl,
                        wereadUserName = stored.wereadUserName,
                        wereadLastSyncLabel = stored.wereadLastSyncLabel,
                        serverBaseUrl = stored.serverBaseUrl,
                        authToken = stored.authToken,
                        currentUserId = stored.currentUserId,
                        currentUsername = stored.currentUsername,
                        currentDisplayName = stored.currentDisplayName,
                        currentMotto = stored.currentMotto,
                        currentAvatarUrl = stored.currentAvatarUrl,
                        localAvatarPath = stored.localAvatarPath
                    )
                }
                if (!didAutoCloudSync && stored.serverBaseUrl.isNotBlank() && stored.authToken.isNotBlank()) {
                    didAutoCloudSync = true
                    syncWithCloudServer(silent = true)
                }
                initialPreferencesReady = true
            }
        }
        viewModelScope.launch {
            annotationRepo.purgeLegacyDemoData()
            refreshCoReadRounds()
            refreshProfileStats()
            initialAnnotationsReady = true
        }
    }

    private fun applyOverride(book: BookItem, ov: BookMetaOverride): BookItem = book.copy(
        title = ov.title ?: book.title,
        displayTitle = ov.title ?: book.displayTitle,
        author = ov.author ?: book.author,
        translator = ov.translator ?: book.translator,
        publisher = ov.publisher ?: book.publisher,
        words = ov.words ?: book.words,
        category = ov.category ?: book.category,
        intro = ov.intro ?: book.intro,
        coverImagePath = ov.coverImagePath ?: book.coverImagePath,
        wereadBookId = ov.wereadBookId ?: book.wereadBookId,
        wereadProgress = ov.wereadProgress ?: book.wereadProgress,
        wereadSyncAt = ov.wereadSyncAt ?: book.wereadSyncAt,
        wereadChapterTitle = ov.wereadChapterTitle ?: book.wereadChapterTitle,
        coread = ov.coread ?: book.coread
    )

    private fun getWeReadClient(): WeReadClient? {
        val state = _uiState.value
        val key = state.wereadApiKey.trim()
        val url = state.wereadGatewayUrl.trim().ifBlank { StoredPrefs.DEFAULT_WEREAD_GATEWAY }
        if (key.isEmpty()) return null
        if (cachedClient == null || cachedClientKey != key || cachedClientUrl != url) {
            cachedClientKey = key
            cachedClientUrl = url
            cachedClient = WeReadClient(apiKey = key, gatewayUrl = url)
        }
        return cachedClient
    }

    private fun getCloudClient(): DengyeApiClient? {
        val state = _uiState.value
        if (!state.isCloudSignedIn) return null
        return DengyeApiClient(baseUrl = state.serverBaseUrl, token = state.authToken)
    }

    // A local path does not prove publication (a cached cloud edition also has one).
    // Only an actual server book may send per-book IDs, text, annotations or reading statistics.
    private fun cloudForBook(bookId: String?): DengyeApiClient? {
        val book = _uiState.value.books.firstOrNull { it.id == bookId } ?: return null
        return if (book.isRemoteBook && !book.isPrivateImport) getCloudClient() else null
    }

    private fun cloudForRound(roundId: String): DengyeApiClient? =
        cloudForBook(_uiState.value.allCoReadRounds.firstOrNull { it.id == roundId }?.bookId)

    private fun handleCloudAuthErrorIf401(err: Throwable): Boolean {
        val apiErr = err as? DengyeApiException ?: return false
        if (apiErr.statusCode == 401) {
            viewModelScope.launch {
                prefs.clearAuthSession()
                _uiState.update { it.copy(authToken = "", currentUserId = "") }
                showToast("云端登录已过期，请重新登录")
            }
            return true
        }
        return false
    }

    private suspend fun refreshProfileStats() {
        val stats = annotationRepo.loadProfileStats()
        _uiState.update { it.copy(profileStats = stats) }
    }

    private suspend fun refreshCoReadRounds() {
        val rounds = annotationRepo.getAllCoReadRounds()
        _uiState.update { it.copy(allCoReadRounds = rounds) }
    }

    private fun activeStatScope(state: ReaderUiState): BookStatScope? {
        val id = state.activeReaderBookId ?: state.detailBookId ?: return null
        val book = state.books.firstOrNull { it.id == id } ?: return null
        return if (book.isRemoteBook && !book.isPrivateImport && state.isCloudSignedIn && state.currentUserId.isNotBlank())
            BookStatScope(id, state.serverBaseUrl, state.currentUserId, state.authToken)
        else BookStatScope(id)
    }

    fun refreshBookStats(bookId: String) {
        val target = activeStatScope(_uiState.value)?.takeIf { it.bookId == bookId } ?: return
        val previousScope = bookStatScope
        bookStatScope = target
        val request = ++bookStatGeneration
        bookStatJob?.cancel()
        if (previousScope != target) _uiState.update { it.copy(activeBookStatBookId = null, activeBookStatOwnerKey = null,
            activeBookStatSummary = BookReadingStatSummary(), activeBookStatSourceLabel = null) }
        bookStatJob = viewModelScope.launch {
            fun current() = request == bookStatGeneration && activeStatScope(_uiState.value) == target
            val local = try { annotationRepo.loadBookReadingStatSummary(bookId) }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) {
                if (current() && _uiState.value.activeBookStatBookId != bookId)
                    _uiState.update { it.copy(activeBookStatSourceLabel = "读取失败") }
                return@launch
            }
            if (!current()) return@launch
            _uiState.update { state ->
                val sameVerifiedCloud = state.activeBookStatBookId == bookId && state.activeBookStatOwnerKey == target.ownerKey &&
                    state.activeBookStatSourceLabel == "本机及云端记录"
                val shown = if (sameVerifiedCloud) local.mergeVerifiedReadingTime(BookReadingTime(
                    state.activeBookStatSummary.bookLocalSeconds, state.activeBookStatSummary.bookWeReadSeconds)) else local
                state.copy(activeBookStatBookId = bookId, activeBookStatOwnerKey = target.ownerKey, activeBookStatSummary = shown,
                    activeBookStatSourceLabel = if (sameVerifiedCloud) "本机及云端记录" else "本机及已导入记录")
            }
            if (target.token.isBlank()) return@launch
            val cloud = cloudForBook(bookId) ?: return@launch
            try {
                val remote = cloud.fetchBookReadingStats(bookId)
                if (current()) _uiState.update { state ->
                    val latest = state.activeBookStatSummary.takeIf { state.activeBookStatBookId == bookId } ?: local
                    state.copy(activeBookStatBookId = bookId, activeBookStatOwnerKey = target.ownerKey,
                        activeBookStatSummary = latest.mergeVerifiedReadingTime(remote),
                        activeBookStatSourceLabel = "本机及云端记录")
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                // Older servers or offline mode retain the honest known local buckets.
                if (current()) handleCloudAuthErrorIf401(failure)
            }
        }
    }

    private fun currentAccentArgb(): Long {
        val meColor = _uiState.value.accentLamp.lightColor
        return (
            ((meColor.alpha * 255).toInt() and 0xFF).toLong() shl 24
        ) or (
            ((meColor.red * 255).toInt() and 0xFF).toLong() shl 16
        ) or (
            ((meColor.green * 255).toInt() and 0xFF).toLong() shl 8
        ) or (
            ((meColor.blue * 255).toInt() and 0xFF).toLong()
        )
    }

    private fun loadBookExtras(bookId: String) {
        // Independent of annotations/co-read and available before opening the body.
        refreshBookStats(bookId)
        viewModelScope.launch {
            try {
                val anns = annotationRepo.getAnnotationsForBook(bookId)
                val bms = annotationRepo.getBookmarksForBook(bookId)
                val localCoRead = annotationRepo.getCoReadAnnotationsForBook(bookId)
                _uiState.update {
                    if (it.activeReaderBookId == bookId || it.detailBookId == bookId) {
                        it.copy(
                            activeBookAnnotations = anns,
                            activeBookBookmarks = bms,
                            activeBookCoReadAnnotations = localCoRead
                        )
                    } else it
                }
                // 云端已登录时异步刷新本书真实共读想法、回复与头像
                val cloud = cloudForBook(bookId)
                if (cloud != null) {
                    runCatching { cloud.fetchCoRead(bookId) }
                        .onSuccess { remoteItems ->
                            val myLocalAvatar = _uiState.value.localAvatarPath.takeIf { it.isNotBlank() }
                            val dir = File(getApplication<Application>().filesDir, "dengye_avatar").apply { mkdirs() }
                            suspend fun resolveAv(url: String?): String? {
                                if (url.isNullOrBlank()) return null
                                val safe = "cloud_" + url.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                val f = File(dir, safe)
                                if (f.exists() && f.length() > 0L) return f.absolutePath
                                val bytes = runCatching { cloud.downloadBytes(url) }.getOrNull() ?: return null
                                if (bytes.isNotEmpty()) {
                                    withContext(Dispatchers.IO) { f.writeBytes(bytes) }
                                    return f.absolutePath
                                }
                                return null
                            }
                            val avMap = mutableMapOf<String, String>()
                            remoteItems.forEach { item ->
                                item.authorAvatarUrl?.let { u ->
                                    if (u !in avMap) resolveAv(u)?.let { avMap[u] = it }
                                }
                                item.replies.forEach { r ->
                                    r.authorAvatarUrl?.let { u ->
                                        if (u !in avMap) resolveAv(u)?.let { avMap[u] = it }
                                    }
                                }
                            }
                            val mappedRemote = remoteItems.map { item ->
                                val isAuthorMe = item.authorId == _uiState.value.currentUserId && item.authorId.isNotBlank()
                                CoReadAnnotation(
                                    id = item.id,
                                    bookId = item.bookId,
                                    authorId = item.authorId,
                                    authorName = item.authorName,
                                    authorInitial = item.authorInitial,
                                    authorColorArgb = accentKeyToArgb(item.authorAccentLamp),
                                    chapterIndex = item.chapterIndex,
                                    chapterTitle = item.chapterTitle,
                                    startOffset = item.startOffset,
                                    endOffset = item.endOffset,
                                    quoteText = item.quoteText,
                                    thoughtText = item.thoughtText,
                                    isSpoiler = item.isSpoiler,
                                    createdAt = item.createdAt,
                                    authorAvatarUrl = item.authorAvatarUrl,
                                    authorLocalAvatarPath = if (isAuthorMe) myLocalAvatar else item.authorAvatarUrl?.let { avMap[it] },
                                    replies = item.replies.map { r ->
                                        CoReadReply(
                                            id = r.id,
                                            annotationId = r.annotationId,
                                            authorName = r.authorName,
                                            authorInitial = r.authorInitial,
                                            authorColorArgb = accentKeyToArgb(r.authorAccentLamp),
                                            isMe = r.isMe,
                                            content = r.content,
                                            createdAt = r.createdAt,
                                            authorAvatarUrl = r.authorAvatarUrl,
                                            authorLocalAvatarPath = if (r.isMe) myLocalAvatar else r.authorAvatarUrl?.let { avMap[it] }
                                        )
                                    }
                                )
                            }
                            val mergedIds = mappedRemote.map { it.id }.toSet()
                            val merged = mappedRemote + localCoRead.filter { it.id !in mergedIds }
                            _uiState.update {
                                if (it.activeReaderBookId == bookId || it.detailBookId == bookId) {
                                    it.copy(activeBookCoReadAnnotations = merged)
                                } else it
                            }
                        }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (_uiState.value.activeReaderBookId == bookId || _uiState.value.detailBookId == bookId) {
                    showToast("阅读记录暂时无法载入，正文不受影响")
                }
            }
        }
    }

    fun addCoReadReply(bookId: String, annotationId: String, content: String) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        launchPreviewSensitiveWrite {
            val meColor = _uiState.value.accentLamp.lightColor
            val argb = (
                ((meColor.alpha * 255).toInt() and 0xFF).toLong() shl 24
            ) or (
                ((meColor.red * 255).toInt() and 0xFF).toLong() shl 16
            ) or (
                ((meColor.green * 255).toInt() and 0xFF).toLong() shl 8
            ) or (
                ((meColor.blue * 255).toInt() and 0xFF).toLong()
            )
            val meName = _uiState.value.currentDisplayName
            val meInitial = _uiState.value.currentUserInitial
            val meAvatarUrl = _uiState.value.currentAvatarUrl.takeIf { it.isNotBlank() }
            val meLocalAvatar = _uiState.value.localAvatarPath.takeIf { it.isNotBlank() }
            val localReply = CoReadReply(
                id = "cr_r_${System.currentTimeMillis()}",
                annotationId = annotationId,
                authorName = meName,
                authorInitial = meInitial,
                authorColorArgb = argb,
                isMe = true,
                content = clean,
                authorAvatarUrl = meAvatarUrl,
                authorLocalAvatarPath = meLocalAvatar
            )
            annotationRepo.addCoReadReply(localReply)
            _uiState.update { state ->
                state.copy(
                    activeBookCoReadAnnotations = state.activeBookCoReadAnnotations.map { cr ->
                        if (cr.id == annotationId) cr.copy(replies = cr.replies + localReply) else cr
                    }
                )
            }
            cloudForBook(bookId)?.let { client ->
                runCatching { client.createCoReadReply(annotationId, clean) }
            }
            showToast("已回复书友")
        }
    }

    fun deleteCoReadReply(bookId: String, replyId: String) {
        launchPreviewSensitiveWrite {
            annotationRepo.deleteCoReadReply(replyId)
            val coRead = annotationRepo.getCoReadAnnotationsForBook(bookId)
            _uiState.update { it.copy(activeBookCoReadAnnotations = coRead) }
            cloudForBook(bookId)?.let { client ->
                runCatching { client.deleteCoReadReply(replyId) }
            }
            showToast("已删除回复")
        }
    }

    fun toggleBookCoRead(bookId: String) {
        val target = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        val next = !target.coread
        val existingOv = metaOverrides[bookId] ?: BookMetaOverride()
        metaOverrides[bookId] = existingOv.copy(coread = next)
        _uiState.update { state ->
            state.copy(
                books = state.books.map { b ->
                    if (b.id == bookId) {
                        b.copy(
                            coread = next,
                            coreadDay = if (next && b.coreadDay <= 0) 1 else b.coreadDay
                        )
                    } else b
                }
            )
        }
        viewModelScope.launch { persistAll() }
        showToast(if (next) "已为《${target.title}》开启书友共读" else "已切换为单人阅读")
    }

    /** New private imports already have this marker. A legacy offline edition
     * receiving local reviews must also retain its identity across catalog sync.
     * Refuse only during an in-flight legacy merge; preserve the writer's draft. */
    private suspend fun keepLocalReviewBook(book: BookItem): BookItem {
        val current = _uiState.value.books.firstOrNull { it.id == book.id }
            ?: throw LocalReviewAccessException("本机书籍已移除，请返回书架。")
        if (current.isRemoteBook && !current.isPrivateImport)
            throw LocalReviewAccessException("这本书的来源已变化，请重新打开书目。")
        if (current.isPrivateImport) {
            if (current.id in pendingLegacyReviewProtection) {
                persistAll()
                pendingLegacyReviewProtection -= current.id
            }
            return current
        }
        if (_uiState.value.isSyncingCloud)
            throw LocalReviewAccessException("书库正在同步，请稍后重试；草稿不会丢失。")
        val protectedBook = current.copy(isPrivateImport = true, coread = false)
        pendingLegacyReviewProtection += protectedBook.id
        _uiState.update { state -> state.copy(books = state.books.map { if (it.id == protectedBook.id) protectedBook else it }) }
        persistAll()
        pendingLegacyReviewProtection -= protectedBook.id
        return protectedBook
    }

    private suspend fun <T> withPreviewSensitiveWrite(operation: suspend () -> T): T {
        if (!trackPreviewWrites) return operation()
        previewSensitiveWrites.incrementAndGet()
        try { return operation() } finally { previewSensitiveWrites.decrementAndGet() }
    }

    private fun launchPreviewSensitiveWrite(block: suspend CoroutineScope.() -> Unit): Job {
        if (!trackPreviewWrites) return viewModelScope.launch(block = block)
        previewSensitiveWrites.incrementAndGet()
        val job = viewModelScope.launch(block = block)
        job.invokeOnCompletion { previewSensitiveWrites.decrementAndGet() }
        return job
    }

    /** Called by the final synchronous installer guard as well as by idle preparation. */
    internal fun previewLocalWritesPending(): Boolean =
        previewSensitiveWrites.get() != 0 || !initialPreferencesReady ||
            !initialAnnotationsReady || !localRestore.isCompleted || localRestore.isCancelled ||
            persistProgressJob?.isActive == true || diskWrites.isLocked ||
            themeWrites.isLocked || cloudThemeWrites.isLocked

    /** Await existing operations only; timeout keeps the installer idle, not the reader. */
    internal suspend fun awaitPreviewLocalIdle(): Boolean = withTimeoutOrNull(5000L) {
        localRestore.join()
        while (previewLocalWritesPending()) delay(80L)
        true
    } ?: false

    private suspend fun persistAll() {
        localRestore.join()
        diskWrites.withLock {
            bookRepository.saveState(_uiState.value.books, progressMap.toMap(), metaOverrides.toMap())
        }
    }

    fun upsertAnnotation(annotation: BookAnnotation) {
        launchPreviewSensitiveWrite {
            annotationRepo.upsertAnnotation(annotation)
            val anns = annotationRepo.getAnnotationsForBook(annotation.bookId)
            _uiState.update { it.copy(activeBookAnnotations = anns) }
            refreshProfileStats()
            cloudForBook(annotation.bookId)?.let { client ->
                runCatching { client.upsertAnnotations(annotation.bookId, listOf(annotation)) }
            }
        }
    }

    fun deleteAnnotation(bookId: String, id: String) {
        launchPreviewSensitiveWrite {
            annotationRepo.deleteAnnotation(id)
            val anns = annotationRepo.getAnnotationsForBook(bookId)
            _uiState.update { it.copy(activeBookAnnotations = anns) }
            refreshProfileStats()
            cloudForBook(bookId)?.let { client ->
                runCatching { client.deleteAnnotation(bookId, id) }
            }
            showToast("已删除划线")
        }
    }

    fun toggleBookmark(
        bookId: String,
        chapterIndex: Int,
        chapterTitle: String,
        charOffset: Int,
        excerpt: String
    ) {
        launchPreviewSensitiveWrite {
            val existing = _uiState.value.activeBookBookmarks.firstOrNull {
                it.chapterIndex == chapterIndex && kotlin.math.abs(it.charOffset - charOffset) <= 180
            }
            if (existing != null) {
                annotationRepo.deleteBookmark(existing.id)
                cloudForBook(bookId)?.let { client ->
                    runCatching { client.deleteBookmark(bookId, existing.id) }
                }
                showToast("已移除本章此页书签")
            } else {
                val bm = BookBookmark(
                    id = "bm_${System.currentTimeMillis()}",
                    bookId = bookId,
                    chapterIndex = chapterIndex,
                    chapterTitle = chapterTitle,
                    charOffset = charOffset,
                    excerpt = excerpt.ifBlank { chapterTitle }
                )
                annotationRepo.addBookmark(bm)
                cloudForBook(bookId)?.let { client ->
                    runCatching { client.createBookmark(bm) }
                }
                showToast("已添加书签")
            }
            val bms = annotationRepo.getBookmarksForBook(bookId)
            _uiState.update { it.copy(activeBookBookmarks = bms) }
        }
    }

    fun deleteBookmark(bookId: String, id: String) {
        launchPreviewSensitiveWrite {
            annotationRepo.deleteBookmark(id)
            val bms = annotationRepo.getBookmarksForBook(bookId)
            _uiState.update { it.copy(activeBookBookmarks = bms) }
            cloudForBook(bookId)?.let { client ->
                runCatching { client.deleteBookmark(bookId, id) }
            }
            showToast("已删除书签")
        }
    }

    fun recordReadingSeconds(bookId: String, seconds: Int) {
        if (seconds <= 0) return
        launchPreviewSensitiveWrite {
            try {
                annotationRepo.recordReadingSeconds(bookId, seconds)
                refreshProfileStats()
                val statScope = activeStatScope(_uiState.value)
                if (statScope?.bookId == bookId) {
                    val summary = annotationRepo.loadBookReadingStatSummary(bookId)
                    _uiState.update { state ->
                        if (activeStatScope(state) != statScope) state else {
                            val hadCloud = bookStatScope == statScope && state.activeBookStatBookId == bookId &&
                                state.activeBookStatSourceLabel == "本机及云端记录"
                            val merged = if (hadCloud) summary.mergeVerifiedReadingTime(BookReadingTime(
                                state.activeBookStatSummary.bookLocalSeconds, state.activeBookStatSummary.bookWeReadSeconds)) else summary
                            state.copy(activeBookStatBookId = bookId, activeBookStatOwnerKey = statScope.ownerKey, activeBookStatSummary = merged,
                                activeBookStatSourceLabel = if (hadCloud) "本机及云端记录" else "本机及已导入记录")
                        }
                    }
                }
                cloudForBook(bookId)?.let { client ->
                    runCatching { client.recordReadingStats(bookId = bookId, readerDeltaSeconds = seconds) }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                showToast("本次阅读时长未能保存")
            }
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(2600)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    fun selectTab(tab: AppTab) {
        cancelPendingReaderOpen()
        _uiState.update { it.copy(activeTab = tab, detailBookId = null) }
    }

    fun openDetail(bookId: String) {
        if (_uiState.value.preparingReaderBookId != bookId) cancelPendingReaderOpen()
        _uiState.update { it.copy(detailBookId = bookId, detailIntroExpanded = false) }
        loadBookExtras(bookId)
    }

    fun closeDetail() {
        cancelPendingReaderOpen()
        _uiState.update { it.copy(detailBookId = null) }
    }

    private fun cancelPendingReaderOpen() {
        readerOpenGeneration++
        readerOpenJob?.cancel()
        readerOpenJob = null
        if (_uiState.value.activeReaderBookId == null) ReaderCrashReceipt.markBrowsing()
        _uiState.update { it.copy(preparingReaderBookId = null, isDownloadingRemoteBook = false) }
    }

    private suspend fun prepareBookBody(book: BookItem, client: DengyeApiClient?): BookItem {
        val downloader: (suspend (File) -> File)? = if (client == null) null else {
            { dest -> client.downloadBookFile(book.id, dest) }
        }
        return bookRepository.prepareReadableBook(book, downloader)
    }

    fun openReader(bookId: String, chapterIndex: Int? = null) {
        val session = _uiState.value
        val book = session.books.firstOrNull { it.id == bookId } ?: return
        if (session.preparingReaderBookId == bookId) return
        cancelPendingReaderOpen()
        val client = cloudForBook(bookId)
        val generation = readerOpenGeneration
        ReaderCrashReceipt.markPreparing()
        _uiState.update { it.copy(preparingReaderBookId = bookId,
            isDownloadingRemoteBook = book.isRemoteBook && book.localFilePath == null) }
        readerOpenJob = viewModelScope.launch {
            try {
                val prepared = prepareBookBody(book, client)
                // An obsolete response must not open or rewrite a book after leaving its screen,
                // deleting the book, signing out or changing the server while it downloaded.
                val current = _uiState.value
                if (readerOpenGeneration != generation || current.preparingReaderBookId != bookId || current.books.none { it.id == bookId } ||
                    (client != null && (current.serverBaseUrl != session.serverBaseUrl || current.authToken != session.authToken))) {
                    return@launch
                }
                ReaderCrashReceipt.markReading()
                _uiState.update { state ->
                    state.copy(
                        books = state.books.map { existing ->
                            if (existing.id == bookId) existing.copy(
                                localFilePath = prepared.localFilePath, chapterCount = prepared.chapterCount
                            ) else existing
                        },
                        activeReaderBookId = bookId,
                        activeReaderChapterIndex = chapterIndex
                    )
                }
                // The body is already validated; never let a failing index persist abort navigation.
                try { persistAll() } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { showToast("正文已就绪，但保存离线索引失败") }
                loadBookExtras(bookId)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Exception) {
                if (readerOpenGeneration == generation && _uiState.value.preparingReaderBookId == bookId && !handleCloudAuthErrorIf401(err)) {
                    val message = (err as? DengyeApiException)?.friendlyMessage
                        ?: err.message ?: "请检查网络或重新导入文件"
                    showToast("无法打开正文：$message")
                }
            } finally {
                _uiState.update { state ->
                    if (readerOpenGeneration == generation && state.preparingReaderBookId == bookId) {
                        if (state.activeReaderBookId == null) ReaderCrashReceipt.markBrowsing()
                        state.copy(preparingReaderBookId = null, isDownloadingRemoteBook = false)
                    } else state
                }
            }
        }
    }

    fun closeReader() {
        ReaderCrashReceipt.markBrowsing()
        cancelPendingReaderOpen()
        _uiState.update {
            it.copy(
                activeReaderBookId = null,
                activeReaderChapterIndex = null
            )
        }
        launchPreviewSensitiveWrite {
            try {
                persistAll()
                refreshProfileStats()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                showToast("阅读记录暂未保存，请稍后重试")
            }
        }
    }

    fun updateReaderTypography(config: ReaderTypographyConfig) {
        _uiState.update { it.copy(readerTypography = config) }
        launchPreviewSensitiveWrite {
            prefs.saveReaderTypography(config)
        }
    }

    fun importCustomReaderBackground(uri: Uri) {
        showToast("正在导入背景图片…")
        viewModelScope.launch {
            bookRepository.importCustomBackgroundImage(uri)
                .onSuccess { path ->
                    val next = _uiState.value.readerTypography.copy(customBgImagePath = path)
                    _uiState.update { it.copy(readerTypography = next) }
                    prefs.saveReaderTypography(next)
                    showToast("已应用自定义背景图")
                }
                .onFailure { err ->
                    showToast("背景导入失败：${err.message ?: "请重试"}")
                }
        }
    }

    fun importCustomReaderFont(uri: Uri) {
        showToast("正在导入自定义字体…")
        viewModelScope.launch {
            bookRepository.importCustomFontFile(uri)
                .onSuccess { (path, name) ->
                    val next = _uiState.value.readerTypography.copy(
                        font = ReaderFont.CUSTOM,
                        customFontPath = path,
                        customFontName = name
                    )
                    _uiState.update { it.copy(readerTypography = next) }
                    prefs.saveReaderTypography(next)
                    showToast("已应用字体：$name")
                }
                .onFailure { err ->
                    showToast("字体导入失败：${err.message ?: "请选择 .ttf/.otf 文件"}")
                }
        }
    }

    fun setShowStartCoReadSheet(show: Boolean) {
        _uiState.update { it.copy(showStartCoReadSheet = show) }
    }

    fun createCoReadRound(bookId: String, title: String) {
        val book = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        val meName = _uiState.value.currentDisplayName
        val meInitial = _uiState.value.currentUserInitial
        viewModelScope.launch {
            val cloud = cloudForBook(bookId)
            val round = if (cloud != null) {
                runCatching { cloud.createCoReadRound(bookId, title) }.getOrNull()?.let { sr ->
                    mapServerRound(sr)
                }
            } else null

            val createdRound = round ?: annotationRepo.createCoReadRound(
                bookId = bookId,
                title = title,
                initiatorName = meName,
                initiatorInitial = meInitial,
                initiatorColorArgb = currentAccentArgb(),
                initiatorProgress = book.progress
            )
            val existingOv = metaOverrides[bookId] ?: BookMetaOverride()
            metaOverrides[bookId] = existingOv.copy(coread = true)
            _uiState.update { state ->
                state.copy(
                    showStartCoReadSheet = false,
                    allCoReadRounds = if (round != null) listOf(createdRound) + state.allCoReadRounds else state.allCoReadRounds,
                    books = state.books.map { b ->
                        if (b.id == bookId) b.copy(coread = true, coreadDay = if (b.coreadDay <= 0) 1 else b.coreadDay) else b
                    }
                )
            }
            if (round == null) refreshCoReadRounds()
            persistAll()
            showToast("已发起第 ${createdRound.roundNumber} 次共读，书友可一键加入")
        }
    }

    fun joinCoReadRound(roundId: String) {
        val round = _uiState.value.allCoReadRounds.firstOrNull { it.id == roundId } ?: return
        val book = _uiState.value.books.firstOrNull { it.id == round.bookId }
        val meName = _uiState.value.currentDisplayName
        val meInitial = _uiState.value.currentUserInitial
        viewModelScope.launch {
            val cloud = cloudForRound(roundId)
            if (cloud != null) {
                runCatching { cloud.joinCoReadRound(roundId) }
                    .onSuccess { syncRoundsFromCloud(cloud) }
                    .onFailure { if (!handleCloudAuthErrorIf401(it)) showToast(it.message ?: "加入失败") }
            } else {
                annotationRepo.joinCoReadRound(
                    roundId = roundId,
                    name = meName,
                    initial = meInitial,
                    colorArgb = currentAccentArgb(),
                    progress = book?.progress ?: 0f
                )
                refreshCoReadRounds()
            }
            if (book != null && !book.coread) {
                val existingOv = metaOverrides[book.id] ?: BookMetaOverride()
                metaOverrides[book.id] = existingOv.copy(coread = true)
                _uiState.update { state ->
                    state.copy(books = state.books.map { if (it.id == book.id) it.copy(coread = true) else it })
                }
                persistAll()
            }
            showToast("已加入本次共读")
        }
    }

    fun leaveCoReadRound(roundId: String) {
        viewModelScope.launch {
            val cloud = cloudForRound(roundId)
            if (cloud != null) {
                runCatching { cloud.leaveCoReadRound(roundId) }
                    .onSuccess { syncRoundsFromCloud(cloud) }
            } else {
                annotationRepo.leaveCoReadRound(roundId)
                refreshCoReadRounds()
            }
            showToast("已退出本轮共读")
        }
    }

    fun finishCoReadRound(roundId: String) {
        viewModelScope.launch {
            val cloud = cloudForRound(roundId)
            if (cloud != null) {
                runCatching { cloud.finishCoReadRound(roundId) }
                    .onSuccess { syncRoundsFromCloud(cloud) }
                    .onFailure { if (!handleCloudAuthErrorIf401(it)) showToast(it.message ?: "操作失败") }
            } else {
                annotationRepo.finishCoReadRound(roundId)
                refreshCoReadRounds()
            }
            showToast("本轮共读已结营归档")
        }
    }

    fun setShowShelfCustomizeSheet(show: Boolean) {
        _uiState.update { it.copy(showShelfCustomizeSheet = show) }
    }

    fun updateShelfCustomization(
        columns: Int,
        visibleRows: Int,
        sortBy: String,
        hideHero: Boolean,
        hideCoreadBanner: Boolean,
        hideCoverMeta: Boolean
    ) {
        val safeCols = columns.coerceIn(2, 5)
        val safeRows = visibleRows.coerceIn(2, 4)
        _uiState.update {
            it.copy(
                shelfColumns = safeCols,
                shelfVisibleRows = safeRows,
                shelfSortBy = sortBy,
                shelfHideHero = hideHero,
                shelfHideCoreadBanner = hideCoreadBanner,
                shelfHideCoverMeta = hideCoverMeta
            )
        }
        viewModelScope.launch {
            prefs.saveShelfLayout(safeCols, safeRows, sortBy, hideHero, hideCoreadBanner, hideCoverMeta)
        }
    }

    fun toggleHideBook(bookId: String) {
        val target = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        val current = _uiState.value.hiddenBookIds
        val hiding = bookId !in current
        val next = if (hiding) current + bookId else current - bookId
        _uiState.update { it.copy(hiddenBookIds = next) }
        viewModelScope.launch {
            prefs.setHiddenBookIds(next)
        }
        showToast(
            if (hiding) "已隐藏《${target.title}》，可在书架顶部「隐藏」中查看或恢复"
            else "已恢复显示《${target.title}》"
        )
    }

    // ==================== 书架多选管理 / 自定义分组 / 批量隐藏与删除 ====================

    fun enterShelfManageMode(initialBookId: String? = null) {
        _uiState.update { state ->
            state.copy(
                isManagingShelf = true,
                selectedShelfBookIds = if (initialBookId != null) setOf(initialBookId) else emptySet()
            )
        }
    }

    fun exitShelfManageMode() {
        _uiState.update {
            it.copy(
                isManagingShelf = false,
                selectedShelfBookIds = emptySet(),
                showMoveToGroupSheet = false
            )
        }
    }

    fun toggleShelfBookSelection(bookId: String) {
        _uiState.update { state ->
            val next = if (bookId in state.selectedShelfBookIds) {
                state.selectedShelfBookIds - bookId
            } else {
                state.selectedShelfBookIds + bookId
            }
            state.copy(selectedShelfBookIds = next)
        }
    }

    fun toggleSelectAllShelfBooks(visibleIds: List<String>) {
        if (visibleIds.isEmpty()) return
        _uiState.update { state ->
            val allSelected = visibleIds.all { it in state.selectedShelfBookIds }
            state.copy(
                selectedShelfBookIds = if (allSelected) emptySet() else visibleIds.toSet()
            )
        }
    }

    fun openMoveToGroupSheet() {
        if (_uiState.value.selectedShelfBookIds.isEmpty()) {
            showToast("请先勾选至少一本书")
            return
        }
        _uiState.update { it.copy(showMoveToGroupSheet = true) }
    }

    fun closeMoveToGroupSheet() {
        _uiState.update { it.copy(showMoveToGroupSheet = false) }
    }

    fun createShelfGroupAndMoveSelected(rawName: String) {
        val clean = rawName.trim().take(18)
        if (clean.isEmpty()) {
            showToast("请输入分组名称")
            return
        }
        val selected = _uiState.value.selectedShelfBookIds
        val nextGroups = (_uiState.value.shelfGroups + clean).distinct()
        val nextMap = _uiState.value.bookShelfGroupMap.toMutableMap()
        selected.forEach { id -> nextMap[id] = clean }
        _uiState.update {
            it.copy(
                shelfGroups = nextGroups,
                bookShelfGroupMap = nextMap,
                showMoveToGroupSheet = false,
                isManagingShelf = false,
                selectedShelfBookIds = emptySet()
            )
        }
        viewModelScope.launch { prefs.saveShelfGroups(nextGroups, nextMap) }
        showToast("已新建「$clean」并移入 ${selected.size} 本书")
    }

    fun moveSelectedBooksToGroup(groupName: String?) {
        val selected = _uiState.value.selectedShelfBookIds
        if (selected.isEmpty()) return
        val nextMap = _uiState.value.bookShelfGroupMap.toMutableMap()
        if (groupName.isNullOrBlank()) {
            selected.forEach { id -> nextMap.remove(id) }
        } else {
            selected.forEach { id -> nextMap[id] = groupName }
        }
        val groups = _uiState.value.shelfGroups
        _uiState.update {
            it.copy(
                bookShelfGroupMap = nextMap,
                showMoveToGroupSheet = false,
                isManagingShelf = false,
                selectedShelfBookIds = emptySet()
            )
        }
        viewModelScope.launch { prefs.saveShelfGroups(groups, nextMap) }
        showToast(
            if (groupName.isNullOrBlank()) "已将 ${selected.size} 本书移回未分组"
            else "已将 ${selected.size} 本书移至「$groupName」"
        )
    }

    fun deleteShelfGroup(groupName: String) {
        val nextGroups = _uiState.value.shelfGroups.filterNot { it == groupName }
        val nextMap = _uiState.value.bookShelfGroupMap.filterValues { it != groupName }
        _uiState.update { state ->
            state.copy(
                shelfGroups = nextGroups,
                bookShelfGroupMap = nextMap,
                shelfFilter = if (state.shelfFilter == "group:$groupName") "all" else state.shelfFilter
            )
        }
        viewModelScope.launch { prefs.saveShelfGroups(nextGroups, nextMap) }
        showToast("已删除分组「$groupName」（书籍保留在书架）")
    }

    fun hideSelectedShelfBooks(hide: Boolean) {
        val selected = _uiState.value.selectedShelfBookIds
        if (selected.isEmpty()) return
        val nextHidden = if (hide) _uiState.value.hiddenBookIds + selected else _uiState.value.hiddenBookIds - selected
        _uiState.update {
            it.copy(
                hiddenBookIds = nextHidden,
                isManagingShelf = false,
                selectedShelfBookIds = emptySet(),
                shelfFilter = if (!hide && nextHidden.isEmpty() && it.shelfFilter == "hidden") "all" else it.shelfFilter
            )
        }
        viewModelScope.launch { prefs.setHiddenBookIds(nextHidden) }
        showToast(
            if (hide) "已隐藏 ${selected.size} 本书，可在顶部「隐藏」随时查看"
            else "已恢复显示 ${selected.size} 本书"
        )
    }

    fun removeSelectedFromShelf() {
        val selected = _uiState.value.selectedShelfBookIds
        if (selected.isEmpty()) return
        val nextHidden = _uiState.value.hiddenBookIds - selected
        val nextMap = _uiState.value.bookShelfGroupMap - selected
        val groups = _uiState.value.shelfGroups
        _uiState.update { state ->
            state.copy(
                books = state.books.map { b -> if (b.id in selected) b.copy(inShelf = false) else b },
                hiddenBookIds = nextHidden,
                bookShelfGroupMap = nextMap,
                isManagingShelf = false,
                selectedShelfBookIds = emptySet()
            )
        }
        viewModelScope.launch {
            prefs.setHiddenBookIds(nextHidden)
            prefs.saveShelfGroups(groups, nextMap)
            persistAll()
            selected.forEach { id ->
                cloudForBook(id)?.let { cloud -> runCatching { cloud.updateShelf(id, false) } }
            }
        }
        showToast("已将 ${selected.size} 本书移出书架")
    }

    fun deleteSelectedShelfBooks() {
        val selected = _uiState.value.selectedShelfBookIds.toList()
        if (selected.isEmpty()) return
        val targets = _uiState.value.books.filter { it.id in selected }
        val isAdmin = _uiState.value.isCurrentUserAdmin
        viewModelScope.launch {
            val cloud = getCloudClient()
            val actuallyRemovedIds = mutableSetOf<String>()
            val removedFromShelfOnly = mutableSetOf<String>()

            for (book in targets) {
                if (book.isRemoteBook && cloud != null && isAdmin) {
                    runCatching { cloud.deleteBook(book.id) }
                    bookRepository.deleteLocalBookFiles(book.id)
                    annotationRepo.deleteAllDataForBook(book.id)
                    progressMap.remove(book.id)
                    metaOverrides.remove(book.id)
                    actuallyRemovedIds.add(book.id)
                } else if (book.isRemoteBook) {
                    bookRepository.deleteLocalBookFiles(book.id)
                    if (cloud != null) runCatching { cloud.updateShelf(book.id, false) }
                    removedFromShelfOnly.add(book.id)
                } else {
                    bookRepository.deleteLocalBookFiles(book.id)
                    annotationRepo.deleteAllDataForBook(book.id)
                    progressMap.remove(book.id)
                    metaOverrides.remove(book.id)
                    actuallyRemovedIds.add(book.id)
                }
            }

            val nextHidden = _uiState.value.hiddenBookIds - actuallyRemovedIds - removedFromShelfOnly
            val nextMap = _uiState.value.bookShelfGroupMap - actuallyRemovedIds - removedFromShelfOnly
            val groups = _uiState.value.shelfGroups

            _uiState.update { state ->
                state.copy(
                    books = state.books
                        .filterNot { it.id in actuallyRemovedIds }
                        .map { b -> if (b.id in removedFromShelfOnly) b.copy(inShelf = false, localFilePath = null) else b },
                    allCoReadRounds = state.allCoReadRounds.filterNot { it.bookId in actuallyRemovedIds },
                    hiddenBookIds = nextHidden,
                    bookShelfGroupMap = nextMap,
                    isManagingShelf = false,
                    selectedShelfBookIds = emptySet()
                )
            }
            prefs.setHiddenBookIds(nextHidden)
            prefs.saveShelfGroups(groups, nextMap)
            persistAll()
            refreshProfileStats()
            showToast(
                when {
                    removedFromShelfOnly.isNotEmpty() && actuallyRemovedIds.isEmpty() -> "已清理本地文件并移出书架（${removedFromShelfOnly.size} 本）"
                    else -> "已删除 ${actuallyRemovedIds.size + removedFromShelfOnly.size} 本书"
                }
            )
        }
    }

    fun saveBookProgress(bookId: String, chapterIndex: Int, charOffset: Int, percent: Float) {
        if (!percent.isFinite() || chapterIndex < 0 || charOffset < 0 ||
            _uiState.value.books.none { it.id == bookId }) return
        val label = bookRepository.formatNowLabel()
        progressMap[bookId] = SavedBookProgress(chapterIndex, charOffset, percent, label)
        _uiState.update { state ->
            state.copy(
                books = state.books.map { b ->
                    if (b.id == bookId) {
                        b.copy(
                            currentChapter = chapterIndex,
                            currentCharOffset = charOffset,
                            progress = percent,
                            lastRead = label
                        )
                    } else b
                }
            )
        }
        persistProgressJob?.cancel()
        persistProgressJob = viewModelScope.launch {
            delay(500)
            try {
                persistAll()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                showToast("阅读进度暂未保存，请稍后重试")
                return@launch
            }
            cloudForBook(bookId)?.let { client ->
                runCatching { client.updateProgress(bookId, chapterIndex, charOffset, percent) }
            }
        }
    }

    fun clearShelfImportFeedback() {
        _uiState.update { it.copy(shelfImportFeedback = null, shelfImportedBookId = null, shelfImportFailed = false) }
    }

    fun importLocalBookFromUri(uri: Uri, openImmediately: Boolean = false) {
        if (_uiState.value.isImportingBook) return
        _uiState.update { it.copy(isImportingBook = true, shelfImportFeedback = null, shelfImportedBookId = null, shelfImportFailed = false) }
        if (openImmediately) showToast("正在读取本地电子书…")
        viewModelScope.launch {
            try {
                localRestore.join() // ACTION_VIEW may arrive before the disk index is restored.
                val snapshot = _uiState.value.books
                val incoming = bookRepository.importPrivateFromUri(uri, snapshot).getOrThrow()
                val duplicate = snapshot.any { it.id == incoming.id }
                try {
                    diskWrites.withLock {
                        fun merge(books: List<BookItem>): List<BookItem> {
                            val latest = books.firstOrNull { it.id == incoming.id }
                            check(!duplicate || latest != null) { "原有副本已被移除，请重新导入" }
                            // Reimporting must not reset a bookmark/position edited while the file was read.
                            val book = latest?.copy(inShelf = true, contentSha256 = incoming.contentSha256) ?: incoming
                            return listOf(book) + books.filterNot { it.id == incoming.id }
                        }
                        bookRepository.saveState(merge(_uiState.value.books), progressMap.toMap(), metaOverrides.toMap())
                        _uiState.update { it.copy(books = merge(it.books), shelfFilter = "all") }
                    }
                } catch (err: Exception) {
                    if (!duplicate) bookRepository.deleteLocalBookFiles(incoming.id)
                    throw err
                }
                if (incoming.id in _uiState.value.hiddenBookIds) {
                    val hidden = _uiState.value.hiddenBookIds - incoming.id
                    _uiState.update { it.copy(hiddenBookIds = hidden) }
                    prefs.setHiddenBookIds(hidden)
                }
                val message = if (duplicate) "《${incoming.title}》已在本机书架，阅读进度已保留"
                    else "《${incoming.title}》已加入书架，仅保存在本机"
                if (openImmediately) {
                    openReader(incoming.id)
                    showToast(message)
                } else {
                    _uiState.update { it.copy(shelfImportFeedback = message, shelfImportedBookId = incoming.id) }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                val reason = when (err) {
                    is java.util.zip.ZipException -> "这不是可读取的 EPUB 文件"
                    is SecurityException, is java.io.FileNotFoundException -> "无法读取所选文件，请重新选择"
                    else -> err.message ?: "不支持的电子书"
                }
                val message = "导入失败：$reason"
                _uiState.update { it.copy(shelfImportFeedback = message, shelfImportFailed = true) }
                if (openImmediately) showToast(message)
            } finally {
                _uiState.update { it.copy(isImportingBook = false) }
            }
        }
    }

    fun stageUploadFile(uri: Uri) {
        if (_uiState.value.isPublishingBook) return
        clearStagedUpload()
        showToast("正在读取电子书元信息…")
        uploadInspection = viewModelScope.launch {
            val res = bookRepository.inspectUri(uri)
            res.onSuccess { (meta, name) ->
                _uiState.update {
                    it.copy(
                        stagedUploadUri = uri,
                        stagedUploadName = name,
                        stagedUploadMeta = meta,
                        stagedScrapedCoverBytes = null,
                        stagedScrapedTranslator = "",
                        stagedScrapedPublisher = "",
                        stagedScrapedWeReadBookId = null
                    )
                }
                showToast("已读取：${meta.title}（${meta.wordCountText}）")
            }.onFailure { err ->
                showToast("解析失败：${err.message ?: "文件损坏"}")
            }
        }
    }

    fun clearStagedUpload() {
        if (_uiState.value.isPublishingBook) return
        uploadInspection?.cancel()
        _uiState.update {
            it.copy(
                stagedUploadUri = null,
                stagedUploadName = null,
                stagedUploadMeta = null,
                stagedScrapedCoverBytes = null,
                stagedScrapedTranslator = "",
                stagedScrapedPublisher = "",
                stagedScrapedWeReadBookId = null
            )
        }
    }

    fun setShelfMode(mode: String) {
        _uiState.update { it.copy(shelfViewMode = mode) }
        viewModelScope.launch { prefs.setShelfMode(mode) }
    }

    fun setShelfFilter(filter: String) {
        _uiState.update { it.copy(shelfFilter = filter) }
    }

    fun setLibCategory(cat: String) {
        _uiState.update { it.copy(libCategory = cat) }
    }

    fun setLibQuery(query: String) {
        _uiState.update { it.copy(libQuery = query) }
    }

    fun toggleBookInShelf(bookId: String) {
        val target = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        val next = !target.inShelf
        _uiState.update { state ->
            state.copy(
                books = state.books.map { b ->
                    if (b.id == bookId) b.copy(inShelf = next) else b
                }
            )
        }
        viewModelScope.launch {
            persistAll()
            cloudForBook(bookId)?.let { client ->
                runCatching { client.updateShelf(bookId, next) }
            }
        }
        showToast(if (next) "已将《${target.title}》加入书架" else "已从书架移出《${target.title}》")
    }

    fun toggleDetailIntro() {
        _uiState.update { it.copy(detailIntroExpanded = !it.detailIntroExpanded) }
    }

    /** Configuration changes are transient input, not a preference mutation or API call. */
    fun onSystemDarkChanged(dark: Boolean) {
        _uiState.update { state -> if (state.systemDark == dark) state else state.copy(systemDark = dark) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        val sessionAtChoice = _uiState.value
        viewModelScope.launch {
            themeWrites.withLock {
                prefs.setThemeMode(mode)
                _uiState.update { it.copy(themeMode = mode) }
            }
            publishThemeMode(mode, sessionAtChoice)
        }
    }

    private suspend fun publishThemeMode(mode: AppThemeMode, session: ReaderUiState) {
        if (!session.isCloudSignedIn) return
        // Serialize profile requests; the last selected mode wins even with slow responses.
        cloudThemeWrites.withLock {
            val current = _uiState.value
            if (current.themeMode != mode || current.authToken != session.authToken ||
                current.serverBaseUrl != session.serverBaseUrl || !current.isCloudSignedIn) return@withLock
            val client = DengyeApiClient(baseUrl = session.serverBaseUrl, token = session.authToken)
            runCatching { client.updateProfile(themeMode = mode.wireKey) }
        }
    }

    fun setAccent(lamp: AccentLamp) {
        _uiState.update { it.copy(accentLamp = lamp) }
        viewModelScope.launch {
            prefs.setAccent(lamp)
            getCloudClient()?.let { client ->
                runCatching { client.updateProfile(accentLamp = lamp.key) }
            }
        }
        showToast("已切换主题色标：${lamp.label}")
    }

    fun toggleDefaultCoread() {
        val next = !_uiState.value.defaultCoreadOn
        _uiState.update { it.copy(defaultCoreadOn = next) }
        viewModelScope.launch {
            prefs.setDefaultCoreadOn(next)
            getCloudClient()?.let { client ->
                runCatching { client.updateProfile(defaultCoreadOn = next) }
            }
        }
        showToast(if (next) "阅读时默认显示共读层" else "阅读时默认纯净独读")
    }

    private fun ReaderUiState.closedPublicDraft() = copy(
        showUploadSheet = false, stagedUploadUri = null, stagedUploadName = null, stagedUploadMeta = null,
        stagedScrapedCoverBytes = null, stagedScrapedTranslator = "", stagedScrapedPublisher = "",
        stagedScrapedWeReadBookId = null
    )

    fun setShowUploadSheet(show: Boolean) {
        if (_uiState.value.isPublishingBook) return
        if (!show) uploadInspection?.cancel()
        _uiState.update { if (show) it.copy(showUploadSheet = true) else it.closedPublicDraft() }
    }

    fun setShowRolesSheet(show: Boolean) {
        _uiState.update { it.copy(showRolesSheet = show) }
    }

    fun toggleMemberAdmin(memberId: String) {
        val target = _uiState.value.members.firstOrNull { it.id == memberId } ?: return
        val next = !target.isAdmin
        viewModelScope.launch {
            val cloud = getCloudClient()
            if (cloud != null) {
                runCatching { cloud.updateMemberRole(memberId, next) }
                    .onFailure { err ->
                        if (!handleCloudAuthErrorIf401(err)) showToast(err.message ?: "权限修改失败")
                        return@launch
                    }
            }
            _uiState.update { state ->
                state.copy(
                    members = state.members.map { m ->
                        if (m.id == memberId) m.copy(isAdmin = next) else m
                    }
                )
            }
            if (target.isMe) prefs.setAdmin(next)
            showToast("${target.name} 已${if (next) "设为管理员" else "取消管理员权限"}")
        }
    }

    fun publishUploadedBook(
        title: String,
        author: String,
        category: String,
        intro: String,
        coreadFeatured: Boolean
    ) {
        val draft = _uiState.value
        if (draft.isPublishingBook) return
        val uri = draft.stagedUploadUri ?: return showToast("请先选择要共享的 EPUB 或 TXT 文件")
        val cloud = getCloudClient() ?: return showToast("共享书库需要先登录；仅在本机阅读请从书架导入")
        if (!draft.isCurrentUserAdmin) return showToast("只有管理员可以上传至共享书库")
        _uiState.update { it.copy(isPublishingBook = true) }
        viewModelScope.launch {
            var staged: BookItem? = null
            var accepted = false
            try {
                localRestore.join()
                val book = bookRepository.preparePublishedBook(
                    uri, title, author, draft.stagedScrapedTranslator, draft.stagedScrapedPublisher,
                    category, intro, draft.stagedScrapedCoverBytes, draft.stagedScrapedWeReadBookId, coreadFeatured
                ).getOrThrow()
                staged = book
                val coverBytes = withContext(Dispatchers.IO) {
                    draft.stagedScrapedCoverBytes ?: book.coverImagePath?.let { File(it).readBytes() }
                }
                check(_uiState.value.authToken == draft.authToken && _uiState.value.serverBaseUrl == draft.serverBaseUrl) {
                    "账号已更改，请重新确认上传"
                }
                val remote = cloud.createBookMultipart(
                    title = book.title, author = book.author, translator = book.translator, publisher = book.publisher,
                    words = book.words, category = book.category, intro = book.intro, format = book.format,
                    chapterCount = book.chapterCount, coreadFeatured = book.coread, wereadBookId = book.wereadBookId,
                    bookFile = File(requireNotNull(book.localFilePath)),
                    bookFileName = "book.${book.format.lowercase(Locale.ROOT)}", coverBytes = coverBytes
                )
                // Only a positive server acknowledgement creates a catalog record. Keep the draft
                // available for retry after a rejection and never present it as a local shelf import.
                accepted = true
                _uiState.update { it.closedPublicDraft() }
                val (file, cover) = bookRepository.migrateLocalBookId(book.id, remote.id)
                val confirmed = book.copy(id = remote.id, localFilePath = file ?: book.localFilePath,
                    coverImagePath = cover ?: book.coverImagePath, remoteCoverUrl = remote.coverUrl,
                    remoteFileUrl = remote.fileUrl, isRemoteBook = true)
                _uiState.update { state ->
                    state.copy(books = listOf(confirmed) + state.books.filterNot { it.id == confirmed.id })
                }
                persistAll()
                showToast("已上传《${book.title}》至共享书库")
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                if (accepted) showToast("已上传至共享书库，本地缓存未保存，请刷新书库")
                else if (!handleCloudAuthErrorIf401(err)) showToast("未上传：${err.message ?: "请重试"}")
            } finally {
                if (!accepted) staged?.let { bookRepository.deleteLocalBookFiles(it.id) }
                _uiState.update { it.copy(isPublishingBook = false) }
            }
        }
    }

    // ==================== 阶段 4：微信读书配置与单向同步 ====================

    fun openWeReadConfigSheet() {
        _uiState.update {
            it.copy(showWeReadConfigSheet = true, wereadConfigError = null)
        }
    }

    fun closeWeReadConfigSheet() {
        _uiState.update {
            it.copy(showWeReadConfigSheet = false, wereadConfigError = null, isTestingWeReadKey = false)
        }
    }

    fun saveAndTestWeReadConfig(apiKey: String, gatewayUrl: String) {
        val cleanKey = apiKey.trim()
        val cleanUrl = gatewayUrl.trim().ifBlank { StoredPrefs.DEFAULT_WEREAD_GATEWAY }
        if (cleanKey.isEmpty()) {
            _uiState.update { it.copy(wereadConfigError = "请输入微信读书 API Key") }
            return
        }
        _uiState.update { it.copy(isTestingWeReadKey = true, wereadConfigError = null) }
        viewModelScope.launch {
            runCatching {
                WeReadClient(apiKey = cleanKey, gatewayUrl = cleanUrl).fetchUser()
            }.onSuccess { user ->
                cachedClient = null
                prefs.setWeReadConfig(cleanKey, cleanUrl, user.name)
                _uiState.update {
                    it.copy(
                        isTestingWeReadKey = false,
                        showWeReadConfigSheet = false,
                        wereadConfigError = null,
                        wereadApiKey = cleanKey,
                        wereadGatewayUrl = cleanUrl,
                        wereadUserName = user.name
                    )
                }
                getCloudClient()?.let { cloud ->
                    runCatching { cloud.saveWeReadConfig(cleanKey, cleanUrl, user.name) }
                }
                showToast("已连接微信读书：${user.name}")
            }.onFailure { err ->
                val msg = (err as? WeReadApiException)?.friendlyMessage ?: "连接失败，请检查网络或 API Key"
                _uiState.update {
                    it.copy(isTestingWeReadKey = false, wereadConfigError = msg)
                }
            }
        }
    }

    fun disconnectWeRead() {
        viewModelScope.launch {
            cachedClient = null
            prefs.clearWeReadConfig()
            getCloudClient()?.let { cloud ->
                runCatching { cloud.deleteWeReadConfig() }
            }
            _uiState.update {
                it.copy(
                    showWeReadConfigSheet = false,
                    wereadApiKey = "",
                    wereadUserName = "",
                    wereadLastSyncLabel = "尚未同步",
                    wereadConfigError = null
                )
            }
            showToast("已断开微信读书连接")
        }
    }

    fun syncWeReadFromProfile() {
        val client = getWeReadClient()
        if (client == null) {
            openWeReadConfigSheet()
            showToast("请先配置微信读书 API Key")
            return
        }
        if (_uiState.value.isSyncingProfile) return
        _uiState.update { it.copy(isSyncingProfile = true, syncProgressMessage = "正在拉取微信读书书架…") }
        viewModelScope.launch {
            runCatching {
                val shelf = client.fetchShelf()
                val candidates = _uiState.value.books.filter { !it.isPrivateImport || it.wereadBookId != null }
                var syncedBooks = 0
                var totalAnchored = 0
                var totalUnmatched = 0

                for (book in candidates) {
                    val wrBookId = book.wereadBookId
                        ?: WeReadAnchoringEngine.findBestWeReadShelfMatch(book.title, book.author, shelf)?.bookId
                        ?: continue
                    _uiState.update { it.copy(syncProgressMessage = "正在同步《${book.title}》…") }
                    val summary = syncSingleBookInternal(client, book, wrBookId)
                    syncedBooks++
                    totalAnchored += summary.first
                    totalUnmatched += summary.second
                }

                val label = bookRepository.formatNowLabel()
                val statusLabel = if (syncedBooks > 0) {
                    "$label · 已同步 $syncedBooks 本"
                } else {
                    "$label · 暂无匹配书目"
                }
                prefs.setWeReadLastSyncLabel(statusLabel)
                persistAll()
                refreshProfileStats()
                _uiState.value.activeReaderBookId?.let { loadBookExtras(it) }
                _uiState.value.detailBookId?.let { loadBookExtras(it) }

                Triple(syncedBooks, totalAnchored, totalUnmatched)
            }.onSuccess { (booksCount, anchored, unmatched) ->
                _uiState.update { it.copy(isSyncingProfile = false, syncProgressMessage = null) }
                val tip = when {
                    booksCount == 0 -> "书架中暂未匹配到微信读书在读书籍"
                    unmatched > 0 -> "已同步 $booksCount 本书 · $anchored 条锚定，$unmatched 条归入边注"
                    else -> "已同步 $booksCount 本书 · $anchored 条划线已入书"
                }
                showToast(tip)
            }.onFailure { err ->
                val msg = (err as? WeReadApiException)?.friendlyMessage ?: "微信读书同步失败，请稍后重试"
                _uiState.update { it.copy(isSyncingProfile = false, syncProgressMessage = null) }
                showToast(msg)
            }
        }
    }

    fun syncWeReadFromDetail(bookId: String) {
        val client = getWeReadClient()
        if (client == null) {
            openWeReadConfigSheet()
            showToast("请先配置微信读书 API Key")
            return
        }
        val book = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        if (_uiState.value.isSyncingDetail) return
        _uiState.update { it.copy(isSyncingDetail = true) }
        viewModelScope.launch {
            runCatching {
                var wrBookId = book.wereadBookId
                var shelfMatch: WeReadShelfBook? = null
                if (wrBookId.isNullOrBlank()) {
                    val fetchedShelf = runCatching { client.fetchShelf() }.getOrDefault(emptyList())
                    shelfMatch = WeReadAnchoringEngine.findBestWeReadShelfMatch(book.title, book.author, fetchedShelf)
                    wrBookId = shelfMatch?.bookId
                }
                if (wrBookId.isNullOrBlank()) {
                    val searchHits = runCatching { client.searchStore(book.title) }.getOrDefault(emptyList())
                    wrBookId = searchHits.firstOrNull()?.bookId
                }
                if (wrBookId.isNullOrBlank()) {
                    throw WeReadApiException(
                        WeReadErrorKind.API,
                        "未自动匹配到《${book.title}》，请点击「按书名导入微信记录」手动选择"
                    )
                }
                var summary = syncSingleBookInternal(client, book, wrBookId, shelfMatch?.finishReading ?: 0)
                // 若先前绑定的是书城空版本导致读时/划线全为 0，自动到用户书架按书名再尝试匹配真实版本
                if (summary.first == 0 && summary.second == 0 && summary.third == 0L) {
                    val fetchedShelf = runCatching { client.fetchShelf() }.getOrDefault(emptyList())
                    val fallbackMatch = WeReadAnchoringEngine.findBestWeReadShelfMatch(book.title, book.author, fetchedShelf)
                    if (fallbackMatch != null && fallbackMatch.bookId != wrBookId) {
                        summary = syncSingleBookInternal(client, book, fallbackMatch.bookId, fallbackMatch.finishReading)
                    }
                }
                persistAll()
                refreshProfileStats()
                loadBookExtras(bookId)
                summary
            }.onSuccess { (anchored, unmatched, totalSecs) ->
                _uiState.update { it.copy(isSyncingDetail = false) }
                val durText = formatDurationBrief(totalSecs)
                val tip = when {
                    anchored == 0 && unmatched == 0 && totalSecs == 0L -> "未拉取到记录，可点「按书名导入微信记录」选书架版本"
                    unmatched > 0 -> "已导入：读时 $durText · $anchored 条入书，$unmatched 条边注"
                    else -> "已导入：读时 $durText · $anchored 条划线与想法"
                }
                showToast(tip)
            }.onFailure { err ->
                val msg = (err as? WeReadApiException)?.friendlyMessage ?: "同步失败，请稍后重试"
                _uiState.update { it.copy(isSyncingDetail = false) }
                showToast(msg)
            }
        }
    }

    private suspend fun syncSingleBookInternal(
        client: WeReadClient,
        book: BookItem,
        wereadBookId: String,
        shelfFinishReading: Int = 0
    ): Triple<Int, Int, Long> {
        val workingBook = try {
            prepareBookBody(book, cloudForBook(book.id))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Keep external notes as unmatched when the actual edition is unavailable.
            book
        }

        val progress = runCatching { client.fetchProgress(wereadBookId) }.getOrNull()
        val readInfo = runCatching { client.fetchReadInfo(wereadBookId) }.getOrNull()
        val bookmarks = runCatching { client.fetchBookmarks(wereadBookId) }.getOrDefault(emptyList())
        val thoughts = runCatching { client.fetchAllThoughts(wereadBookId) }.getOrDefault(emptyList())

        val doc = try {
            bookRepository.loadDocument(workingBook)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            com.readingtogether.reader.reader.parser.ReaderDocument(
                workingBook.id, workingBook.title, workingBook.author, emptyList()
            )
        }
        val anchorSummary = WeReadAnchoringEngine.anchorNotesToDocument(
            bookId = workingBook.id,
            doc = doc,
            bookmarks = bookmarks,
            thoughts = thoughts
        )
        annotationRepo.replaceWeReadAnnotationsForBook(workingBook.id, anchorSummary.annotations)

        val totalWeReadSecs = maxOf(
            readInfo?.totalReadingTime ?: 0L,
            progress?.recordReadingTime ?: 0L,
            progress?.readingTime ?: 0L
        )
        val dailyMap = readInfo?.dailyEntries?.associate { it.dateKey to it.readSeconds }.orEmpty()
        annotationRepo.upsertWeReadBookStats(workingBook.id, totalWeReadSecs, dailyMap)

        val chapterTitle = progress?.chapterUid?.let { uid ->
            bookmarks.firstOrNull { it.chapterUid == uid && !it.chapterTitle.isNullOrBlank() }?.chapterTitle
                ?: thoughts.firstOrNull { it.chapterUid == uid && !it.chapterName.isNullOrBlank() }?.chapterName
        }
        val syncLabel = bookRepository.formatNowLabel()
        val isFinished = shelfFinishReading != 0 ||
            (readInfo?.finishedDate ?: 0L) > 0L ||
            (progress?.finishTime ?: 0L) > 0L
        val nextWeReadProg = when {
            isFinished -> 100f
            progress != null -> progress.progress
            else -> workingBook.wereadProgress
        }

        val existingOv = metaOverrides[workingBook.id] ?: BookMetaOverride()
        metaOverrides[workingBook.id] = existingOv.copy(
            wereadBookId = wereadBookId,
            wereadProgress = nextWeReadProg,
            wereadSyncAt = syncLabel,
            wereadChapterTitle = chapterTitle ?: existingOv.wereadChapterTitle
        )

        _uiState.update { state ->
            state.copy(
                books = state.books.map { b ->
                    if (b.id == workingBook.id) {
                        b.copy(
                            localFilePath = workingBook.localFilePath ?: b.localFilePath,
                            wereadBookId = wereadBookId,
                            wereadProgress = nextWeReadProg,
                            wereadSyncAt = syncLabel,
                            wereadChapterTitle = chapterTitle ?: b.wereadChapterTitle
                        )
                    } else b
                }
            )
        }

        // 已登录云端时同步回推微信划线、双源读时与进度，避免后续云端同步覆盖归零
        cloudForBook(workingBook.id)?.let { cloud ->
            runCatching {
                cloud.upsertAnnotations(workingBook.id, anchorSummary.annotations, replaceWeRead = true)
            }
            runCatching {
                cloud.recordReadingStats(
                    bookId = workingBook.id,
                    totalWeReadSeconds = totalWeReadSecs,
                    wereadDailyMap = dailyMap
                )
            }
            runCatching {
                cloud.updateProgress(
                    bookId = workingBook.id,
                    currentChapter = workingBook.currentChapter,
                    currentCharOffset = workingBook.currentCharOffset,
                    progress = workingBook.progress,
                    wereadProgress = nextWeReadProg,
                    wereadChapterTitle = chapterTitle,
                    wereadSyncAt = syncLabel
                )
            }
        }

        return Triple(anchorSummary.anchoredCount, anchorSummary.unmatchedCount, totalWeReadSecs)
    }

    private fun formatDurationBrief(seconds: Long): String = when {
        seconds >= 3600L -> {
            val h = seconds / 3600L
            val m = (seconds % 3600L) / 60L
            if (m > 0L) "${h}h${m}m" else "${h}h"
        }
        seconds >= 60L -> "${seconds / 60L}m"
        seconds > 0L -> "${seconds}s"
        else -> "0m"
    }

    // ==================== 按书名匹配导入微信读书历史记录 ====================

    fun openWeReadRecordImport(bookId: String) {
        val book = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        _uiState.update {
            it.copy(
                showWeReadImportSheet = true,
                wereadImportBookId = bookId,
                wereadImportQuery = book.title,
                wereadShelfCandidates = emptyList(),
                wereadStoreCandidates = emptyList(),
                wereadImportError = null,
                isLoadingWeReadImport = false
            )
        }
        val client = getWeReadClient() ?: return
        _uiState.update { it.copy(isLoadingWeReadImport = true) }
        viewModelScope.launch {
            runCatching { client.fetchShelf() }
                .onSuccess { shelf ->
                    val ranked = WeReadAnchoringEngine.rankWeReadShelfMatches(
                        localTitle = book.title,
                        localAuthor = book.author,
                        shelf = shelf,
                        filterQuery = book.title
                    )
                    val displayList = if (ranked.isNotEmpty()) ranked else shelf.sortedByDescending { it.readUpdateTime }
                    _uiState.update {
                        it.copy(
                            isLoadingWeReadImport = false,
                            wereadShelfAll = shelf,
                            wereadShelfCandidates = displayList
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingWeReadImport = false,
                            wereadImportError = (err as? WeReadApiException)?.friendlyMessage ?: "读取微信书架失败"
                        )
                    }
                }
        }
    }

    fun closeWeReadRecordImport() {
        _uiState.update {
            it.copy(
                showWeReadImportSheet = false,
                wereadImportBookId = null,
                importingWeReadId = null,
                wereadImportError = null
            )
        }
    }

    fun filterWeReadImportCandidates(query: String) {
        val bookId = _uiState.value.wereadImportBookId
        val book = _uiState.value.books.firstOrNull { it.id == bookId }
        val all = _uiState.value.wereadShelfAll
        val ranked = WeReadAnchoringEngine.rankWeReadShelfMatches(
            localTitle = book?.title.orEmpty(),
            localAuthor = book?.author.orEmpty(),
            shelf = all,
            filterQuery = query
        )
        _uiState.update { it.copy(wereadImportQuery = query, wereadShelfCandidates = ranked) }
    }

    fun searchWeReadStoreForImport(query: String) {
        val client = getWeReadClient() ?: run {
            openWeReadConfigSheet()
            return
        }
        val clean = query.trim()
        if (clean.isEmpty()) return
        _uiState.update { it.copy(isLoadingWeReadImport = true, wereadImportError = null, wereadImportQuery = clean) }
        viewModelScope.launch {
            runCatching { client.searchStore(clean) }
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            isLoadingWeReadImport = false,
                            wereadStoreCandidates = list,
                            wereadImportError = if (list.isEmpty() && it.wereadShelfCandidates.isEmpty()) "未检索到匹配书目" else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingWeReadImport = false,
                            wereadImportError = (err as? WeReadApiException)?.friendlyMessage ?: "搜书城失败"
                        )
                    }
                }
        }
    }

    fun importWeReadRecordForBook(wereadBookId: String, finishReading: Int) {
        val localBookId = _uiState.value.wereadImportBookId ?: return
        val book = _uiState.value.books.firstOrNull { it.id == localBookId } ?: return
        val client = getWeReadClient() ?: run {
            openWeReadConfigSheet()
            return
        }
        if (_uiState.value.importingWeReadId != null) return
        _uiState.update { it.copy(importingWeReadId = wereadBookId, wereadImportError = null) }
        viewModelScope.launch {
            runCatching {
                val summary = syncSingleBookInternal(client, book, wereadBookId, finishReading)
                persistAll()
                refreshProfileStats()
                loadBookExtras(localBookId)
                summary
            }.onSuccess { (anchored, unmatched, totalSecs) ->
                _uiState.update { it.copy(importingWeReadId = null, showWeReadImportSheet = false) }
                val durText = formatDurationBrief(totalSecs)
                showToast("已导入：读时 $durText · ${anchored + unmatched} 条划线（$anchored 入书，$unmatched 边注）")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        importingWeReadId = null,
                        wereadImportError = (err as? WeReadApiException)?.friendlyMessage ?: "导入失败"
                    )
                }
            }
        }
    }

    // ==================== 管理员书库管理（编辑 / 换封面 / 删除） ====================

    fun openAdminBookManage(bookId: String) {
        _uiState.update {
            it.copy(
                manageTargetBookId = bookId,
                stagedManageCoverBytes = null,
                isManagingBook = false
            )
        }
    }

    fun closeAdminBookManage() {
        _uiState.update {
            it.copy(
                manageTargetBookId = null,
                stagedManageCoverBytes = null,
                isManagingBook = false
            )
        }
    }

    fun stageManageCoverUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            withContext(Dispatchers.Main) {
                if (bytes != null && bytes.isNotEmpty()) {
                    _uiState.update { it.copy(stagedManageCoverBytes = bytes) }
                    showToast("已选取新封面，点击「保存修改」生效")
                } else {
                    showToast("无法读取所选封面图片")
                }
            }
        }
    }

    fun saveAdminBookChanges(
        bookId: String,
        title: String,
        author: String,
        translator: String,
        publisher: String,
        category: String,
        intro: String,
        coread: Boolean
    ) {
        val target = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        val cleanTitle = title.trim().ifBlank { target.title }
        val cleanAuthor = author.trim().ifBlank { target.author }
        val cleanTranslator = translator.trim()
        val cleanPublisher = publisher.trim()
        val cleanIntro = intro.trim()
        val newCoverBytes = _uiState.value.stagedManageCoverBytes

        _uiState.update { it.copy(isManagingBook = true) }
        viewModelScope.launch {
            val savedCoverPath = newCoverBytes?.let { bookRepository.saveScrapedCover(bookId, it) }
            val cloud = cloudForBook(bookId)
            if (cloud != null && target.isRemoteBook) {
                val fields = linkedMapOf(
                    "title" to cleanTitle,
                    "author" to cleanAuthor,
                    "translator" to cleanTranslator,
                    "publisher" to cleanPublisher,
                    "category" to category,
                    "intro" to cleanIntro,
                    "coreadFeatured" to if (coread) "true" else "false"
                )
                runCatching { cloud.updateBookMultipart(bookId, fields, newCoverBytes) }
                    .onFailure { err ->
                        _uiState.update { it.copy(isManagingBook = false) }
                        if (!handleCloudAuthErrorIf401(err)) showToast("云端保存失败：${err.message}")
                        return@launch
                    }
            }

            val existingOv = metaOverrides[bookId] ?: BookMetaOverride()
            metaOverrides[bookId] = existingOv.copy(
                title = cleanTitle,
                author = cleanAuthor,
                translator = cleanTranslator,
                publisher = cleanPublisher.ifBlank { null },
                category = category,
                intro = cleanIntro.ifBlank { null },
                coverImagePath = savedCoverPath ?: existingOv.coverImagePath,
                coread = coread
            )
            _uiState.update { state ->
                state.copy(
                    isManagingBook = false,
                    manageTargetBookId = null,
                    stagedManageCoverBytes = null,
                    books = state.books.map { b ->
                        if (b.id == bookId) {
                            b.copy(
                                title = cleanTitle,
                                displayTitle = cleanTitle,
                                author = cleanAuthor,
                                translator = cleanTranslator,
                                publisher = cleanPublisher,
                                category = category,
                                intro = cleanIntro,
                                coverImagePath = savedCoverPath ?: b.coverImagePath,
                                coread = coread
                            )
                        } else b
                    }
                )
            }
            persistAll()
            showToast("已保存《$cleanTitle》的修改")
        }
    }

    fun deleteBookAsAdmin(bookId: String) {
        val target = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        _uiState.update { it.copy(isManagingBook = true) }
        viewModelScope.launch {
            val cloud = cloudForBook(bookId)
            if (cloud != null && target.isRemoteBook) {
                runCatching { cloud.deleteBook(bookId) }
                    .onFailure { err ->
                        _uiState.update { it.copy(isManagingBook = false) }
                        if (!handleCloudAuthErrorIf401(err)) showToast("云端删除失败：${err.message}")
                        return@launch
                    }
            }
            bookRepository.deleteLocalBookFiles(bookId)
            annotationRepo.deleteAllDataForBook(bookId)
            progressMap.remove(bookId)
            metaOverrides.remove(bookId)
            _uiState.update { state ->
                state.copy(
                    isManagingBook = false,
                    manageTargetBookId = null,
                    stagedManageCoverBytes = null,
                    detailBookId = if (state.detailBookId == bookId) null else state.detailBookId,
                    activeReaderBookId = if (state.activeReaderBookId == bookId) null else state.activeReaderBookId,
                    books = state.books.filterNot { it.id == bookId },
                    allCoReadRounds = state.allCoReadRounds.filterNot { it.bookId == bookId }
                )
            }
            persistAll()
            refreshProfileStats()
            showToast("已永久删除《${target.title}》")
        }
    }

    // ==================== 阶段 4：TMDB 式图书信息刮削 ====================

    fun openMetadataScraper(bookId: String?, initialQuery: String) {
        val cleanQuery = initialQuery.trim()
        _uiState.update {
            it.copy(
                showScraperSheet = true,
                scraperTargetBookId = bookId,
                scraperQuery = cleanQuery,
                scraperResults = emptyList(),
                scraperError = null,
                isScraping = false,
                isApplyingScrape = false,
                applyingScrapeBookId = null
            )
        }
        if (_uiState.value.isWeReadConnected && cleanQuery.isNotEmpty()) {
            searchBookMetadata(cleanQuery)
        }
    }

    fun closeMetadataScraper() {
        _uiState.update {
            it.copy(
                showScraperSheet = false,
                scraperError = null,
                isScraping = false,
                isApplyingScrape = false,
                applyingScrapeBookId = null
            )
        }
    }

    fun searchBookMetadata(query: String) {
        val clean = query.trim()
        _uiState.update { it.copy(scraperQuery = clean, scraperError = null) }
        val client = getWeReadClient()
        if (client == null) {
            _uiState.update { it.copy(scraperError = "刮削书城信息需先配置微信读书 API Key") }
            return
        }
        if (clean.isEmpty()) {
            _uiState.update { it.copy(scraperError = "请输入书名或作者关键词") }
            return
        }
        _uiState.update { it.copy(isScraping = true, scraperError = null) }
        viewModelScope.launch {
            runCatching { client.searchStore(clean) }
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            isScraping = false,
                            scraperResults = list,
                            scraperError = if (list.isEmpty()) "未检索到匹配版本，可尝试精简关键词" else null
                        )
                    }
                }
                .onFailure { err ->
                    val msg = (err as? WeReadApiException)?.friendlyMessage ?: "检索失败，请稍后重试"
                    _uiState.update { it.copy(isScraping = false, scraperError = msg) }
                }
        }
    }

    fun applyScrapedBook(candidate: WeReadSearchBook, options: MetadataScrapeOptions = MetadataScrapeOptions()) {
        if (_uiState.value.isApplyingScrape) return
        val client = getWeReadClient() ?: run {
            openWeReadConfigSheet()
            return
        }
        val targetBookId = _uiState.value.scraperTargetBookId
        _uiState.update {
            it.copy(isApplyingScrape = true, applyingScrapeBookId = candidate.bookId, scraperError = null)
        }
        viewModelScope.launch {
            val detail = runCatching { client.fetchBookInfo(candidate.bookId) }.getOrNull()
            val scrapedTitle = detail?.title?.takeIf { it.isNotBlank() } ?: candidate.title
            val scrapedAuthor = detail?.author?.takeIf { it.isNotBlank() } ?: candidate.author
            val scrapedTranslator = detail?.translator?.takeIf { it.isNotBlank() } ?: candidate.translator
            val scrapedPublisher = detail?.publisher?.takeIf { it.isNotBlank() } ?: candidate.publisher
            val scrapedIntro = detail?.intro?.takeIf { it.isNotBlank() } ?: candidate.intro
            val coverUrl = detail?.cover?.takeIf { it.isNotBlank() } ?: candidate.cover
            val wordText = detail?.wordCount?.takeIf { it > 0L }?.let { formatWordCount(it) }
            val coverBytes = if (options.applyCover) WeReadClient.downloadCoverBytes(coverUrl, preferHighRes = true) else null

            if (targetBookId != null) {
                val target = _uiState.value.books.firstOrNull { it.id == targetBookId }
                val savedCoverPath = if (options.applyCover) {
                    coverBytes?.let { bookRepository.saveScrapedCover(targetBookId, it) }
                } else null
                val existingOv = metaOverrides[targetBookId] ?: BookMetaOverride()
                val nextTitle = if (options.applyTitle && scrapedTitle.isNotBlank()) scrapedTitle else target?.title
                val nextAuthor = if (options.applyAuthor && scrapedAuthor.isNotBlank()) scrapedAuthor else target?.author
                val nextTranslator = if (options.applyAuthor) scrapedTranslator else target?.translator.orEmpty()
                val nextPublisher = if (options.applyPublisher && scrapedPublisher.isNotBlank()) scrapedPublisher else target?.publisher
                val nextIntro = if (options.applyIntro && scrapedIntro.isNotBlank()) scrapedIntro else target?.intro
                val nextWeReadId = if (options.bindWeReadId) candidate.bookId else target?.wereadBookId

                metaOverrides[targetBookId] = existingOv.copy(
                    title = nextTitle,
                    author = nextAuthor,
                    translator = nextTranslator,
                    publisher = nextPublisher,
                    words = wordText ?: existingOv.words,
                    intro = nextIntro,
                    coverImagePath = savedCoverPath ?: existingOv.coverImagePath,
                    wereadBookId = nextWeReadId
                )
                _uiState.update { state ->
                    state.copy(
                        isApplyingScrape = false,
                        applyingScrapeBookId = null,
                        showScraperSheet = false,
                        books = state.books.map { b ->
                            if (b.id == targetBookId) {
                                b.copy(
                                    title = nextTitle ?: b.title,
                                    displayTitle = nextTitle ?: b.displayTitle,
                                    author = nextAuthor ?: b.author,
                                    translator = nextTranslator,
                                    publisher = nextPublisher ?: b.publisher,
                                    words = wordText ?: b.words,
                                    intro = nextIntro ?: b.intro,
                                    coverImagePath = savedCoverPath ?: b.coverImagePath,
                                    wereadBookId = nextWeReadId
                                )
                            } else b
                        }
                    )
                }
                persistAll()
                val cloud = getCloudClient()
                if (cloud != null && target?.isRemoteBook == true && _uiState.value.isCurrentUserAdmin) {
                    val fields = linkedMapOf<String, String>()
                    if (options.applyTitle && !nextTitle.isNullOrBlank()) fields["title"] = nextTitle
                    if (options.applyAuthor && !nextAuthor.isNullOrBlank()) {
                        fields["author"] = nextAuthor
                        fields["translator"] = nextTranslator
                    }
                    if (options.applyPublisher && !nextPublisher.isNullOrBlank()) fields["publisher"] = nextPublisher
                    if (options.applyIntro && !nextIntro.isNullOrBlank()) fields["intro"] = nextIntro
                    if (options.bindWeReadId && !nextWeReadId.isNullOrBlank()) fields["wereadBookId"] = nextWeReadId
                    if (fields.isNotEmpty() || coverBytes != null) {
                        runCatching { cloud.updateBookMultipart(targetBookId, fields, coverBytes) }
                    }
                }
                showToast("已按所选字段更新《${nextTitle ?: candidate.title}》")
            } else {
                // 来自管理员「上传至书库」弹窗：严格按 options 决定是否覆盖原封面/原简介
                val currentMeta = _uiState.value.stagedUploadMeta
                val nextMeta = ImportedBookMeta(
                    title = if (options.applyTitle && scrapedTitle.isNotBlank()) scrapedTitle else currentMeta?.title.orEmpty(),
                    author = if (options.applyAuthor && scrapedAuthor.isNotBlank()) scrapedAuthor else currentMeta?.author ?: "佚名",
                    publisher = if (options.applyPublisher && scrapedPublisher.isNotBlank()) scrapedPublisher else currentMeta?.publisher ?: "书库上传",
                    intro = if (options.applyIntro && scrapedIntro.isNotBlank()) scrapedIntro else currentMeta?.intro.orEmpty(),
                    wordCountText = wordText ?: currentMeta?.wordCountText ?: "—",
                    chapterCount = currentMeta?.chapterCount ?: 1,
                    format = currentMeta?.format ?: "EPUB",
                    coverBytes = if (options.applyCover && coverBytes != null) coverBytes else currentMeta?.coverBytes
                )
                _uiState.update {
                    it.copy(
                        isApplyingScrape = false,
                        applyingScrapeBookId = null,
                        showScraperSheet = false,
                        stagedUploadMeta = nextMeta,
                        stagedScrapedCoverBytes = if (options.applyCover) coverBytes else it.stagedScrapedCoverBytes,
                        stagedScrapedTranslator = if (options.applyAuthor) scrapedTranslator else it.stagedScrapedTranslator,
                        stagedScrapedPublisher = if (options.applyPublisher) scrapedPublisher else it.stagedScrapedPublisher,
                        stagedScrapedWeReadBookId = if (options.bindWeReadId) candidate.bookId else it.stagedScrapedWeReadBookId
                    )
                }
                showToast("已按所选字段回填《${nextMeta.title}》")
            }
        }
    }

    private fun formatWordCount(count: Long): String = when {
        count >= 10_000L -> String.format(Locale.US, "%.1f 万字", count / 10_000f)
        count > 0L -> "$count 字"
        else -> "—"
    }

    // ==================== 云端账号、独立设置、头像裁剪与同步 ====================

    fun openAuthScreen() {
        _uiState.update { it.copy(showAuthScreen = true, authError = null) }
    }

    fun closeAuthScreen() {
        _uiState.update { it.copy(showAuthScreen = false, authError = null, isAuthSubmitting = false) }
    }

    fun openSettingsScreen() {
        _uiState.update { it.copy(showSettingsScreen = true) }
    }

    fun closeSettingsScreen() {
        _uiState.update { it.copy(showSettingsScreen = false) }
    }

    fun openProfileEditScreen() {
        _uiState.update { it.copy(showProfileEditScreen = true) }
    }

    fun closeProfileEditScreen() {
        _uiState.update { it.copy(showProfileEditScreen = false) }
    }

    fun startAvatarCrop(uri: Uri) {
        _uiState.update { it.copy(pendingAvatarCropUri = uri) }
    }

    fun cancelAvatarCrop() {
        _uiState.update { it.copy(pendingAvatarCropUri = null) }
    }

    fun saveCroppedAvatar(jpegBytes: ByteArray) {
        _uiState.update { it.copy(pendingAvatarCropUri = null) }
        viewModelScope.launch {
            val dir = File(getApplication<Application>().filesDir, "dengye_avatar").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val dest = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
            withContext(Dispatchers.IO) { dest.writeBytes(jpegBytes) }
            prefs.updateCachedProfile(localAvatarPath = dest.absolutePath)
            _uiState.update { it.copy(localAvatarPath = dest.absolutePath) }

            val cloud = getCloudClient()
            if (cloud != null) {
                runCatching { cloud.uploadAvatar(jpegBytes, "avatar.jpg") }
                    .onSuccess { user ->
                        prefs.updateCachedProfile(avatarUrl = user.avatarUrl.orEmpty())
                        _uiState.update { it.copy(currentAvatarUrl = user.avatarUrl.orEmpty()) }
                        showToast("头像已裁剪并同步到云端")
                    }
                    .onFailure { err ->
                        if (!handleCloudAuthErrorIf401(err)) {
                            showToast("头像已存本地，云端上传失败：${err.message}")
                        }
                    }
            } else {
                showToast("头像已裁剪并保存至本地档案")
            }
        }
    }

    fun removeAvatar() {
        viewModelScope.launch {
            val dir = File(getApplication<Application>().filesDir, "dengye_avatar")
            dir.listFiles()?.forEach { it.delete() }
            prefs.updateCachedProfile(avatarUrl = "", localAvatarPath = "")
            _uiState.update { it.copy(localAvatarPath = "", currentAvatarUrl = "") }
            getCloudClient()?.let { client ->
                runCatching { client.deleteAvatar() }
            }
            showToast("已移除头像")
        }
    }

    fun saveServerBaseUrl(rawUrl: String) {
        val normalized = DengyeApiClient.normalizeBaseUrl(rawUrl)
        viewModelScope.launch {
            if (prefs.setServerBaseUrl(normalized)) {
                // prefsFlow publishes the saved endpoint and credentials together.
                _uiState.update { it.copy(authError = null) }
            } else {
                val message = "更换或清除服务器地址前，请先退出当前账号"
                _uiState.update { it.copy(authError = message) }
                showToast(message)
            }
        }
    }

    fun testServerConnection(rawUrl: String) {
        healthProbe?.cancel()
        val normalized = DengyeApiClient.normalizeBaseUrl(rawUrl)
        if (normalized.isBlank()) {
            _uiState.update { it.copy(isTestingServer = false, authError = "请输入服务器地址", serverHealthText = null) }
            return
        }
        _uiState.update { it.copy(isTestingServer = true, authError = null, serverHealthText = null) }
        healthProbe = viewModelScope.launch {
            // Anonymous probe only. Testing never switches the current account or saves the candidate.
            runCatching {
                DengyeApiClient.checkHealth(normalized).also {
                    if (!it.ok) throw DengyeApiException(0, "not_ready", "该地址未返回有效的书房健康状态")
                }
            }
                .onSuccess { h ->
                    _uiState.update {
                        it.copy(
                            isTestingServer = false,
                            serverHealthText = "OK v${h.version} · ${h.usersCount}人/${h.booksCount}书"
                        )
                    }
                    showToast("已连通服务器（${h.usersCount} 位成员 · ${h.booksCount} 本书）")
                }
                .onFailure { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    val msg = (err as? DengyeApiException)?.friendlyMessage ?: "无法连接该服务器地址"
                    _uiState.update { it.copy(isTestingServer = false, authError = msg, serverHealthText = null) }
                    showToast(msg)
                }
        }
    }

    fun loginToServer(rawUrl: String, username: String, password: String) {
        val normalized = DengyeApiClient.normalizeBaseUrl(rawUrl)
        if (!ServerAddressPolicy.canSaveAddress(_uiState.value.serverBaseUrl, _uiState.value.authToken.isNotBlank(), normalized)) {
            _uiState.update { it.copy(authError = "更换服务器前，请先退出当前账号") }
            return
        }
        _uiState.update { it.copy(isAuthSubmitting = true, authError = null) }
        viewModelScope.launch {
            runCatching {
                DengyeApiClient(normalized, "").login(username.trim(), password, "Android ${android.os.Build.MODEL}")
            }.onSuccess { result ->
                if (!applyAuthSession(normalized, result)) {
                    _uiState.update { it.copy(isAuthSubmitting = false, authError = "账号已更改，请重新登录") }
                    return@onSuccess
                }
                _uiState.update { it.copy(isAuthSubmitting = false, showAuthScreen = false, authError = null) }
                showToast("欢迎回来，${result.user.displayName}")
                syncWithCloudServer(silent = true)
            }.onFailure { err ->
                val msg = (err as? DengyeApiException)?.friendlyMessage ?: "登录失败，请检查账号密码与网络"
                _uiState.update { it.copy(isAuthSubmitting = false, authError = msg) }
            }
        }
    }

    fun registerOnServer(
        rawUrl: String,
        username: String,
        password: String,
        displayName: String,
        inviteCode: String
    ) {
        val normalized = DengyeApiClient.normalizeBaseUrl(rawUrl)
        if (!ServerAddressPolicy.canSaveAddress(_uiState.value.serverBaseUrl, _uiState.value.authToken.isNotBlank(), normalized)) {
            _uiState.update { it.copy(authError = "更换服务器前，请先退出当前账号") }
            return
        }
        _uiState.update { it.copy(isAuthSubmitting = true, authError = null) }
        viewModelScope.launch {
            runCatching {
                DengyeApiClient(normalized, "").register(
                    username = username.trim(),
                    password = password,
                    displayName = displayName.trim().ifBlank { username.trim() },
                    inviteCode = inviteCode.trim(),
                    deviceName = "Android ${android.os.Build.MODEL}"
                )
            }.onSuccess { result ->
                if (!applyAuthSession(normalized, result, registering = true)) {
                    _uiState.update { it.copy(isAuthSubmitting = false, authError = "账号已更改，请重新登录") }
                    return@onSuccess
                }
                _uiState.update { it.copy(isAuthSubmitting = false, showAuthScreen = false, authError = null) }
                showToast(
                    if (result.user.isAdmin) "注册成功，你已作为首位成员成为管理员"
                    else "注册成功，欢迎来到 Vreso 云端书房"
                )
                syncWithCloudServer(silent = true)
            }.onFailure { err ->
                val msg = (err as? DengyeApiException)?.friendlyMessage ?: "注册失败，请重试"
                _uiState.update { it.copy(isAuthSubmitting = false, authError = msg) }
            }
        }
    }

    private suspend fun applyAuthSession(serverUrl: String, result: ServerAuthResult, registering: Boolean = false): Boolean {
        val saved = prefs.saveAuthSession(
            serverUrl = serverUrl,
            token = result.token,
            userId = result.user.id,
            username = result.user.username,
            displayName = result.user.displayName,
            motto = result.user.motto,
            avatarUrl = result.user.avatarUrl.orEmpty(),
            isAdmin = result.user.isAdmin
        )
        if (!saved) return false
        prefs.setAccent(AccentLamp.fromKey(result.user.accentLamp))
        themeWrites.withLock {
            val chosen = prefs.adoptAccountTheme(result.user.themeMode, registering)
            _uiState.update { it.copy(themeMode = chosen) }
        }
        prefs.setDefaultCoreadOn(result.user.defaultCoreadOn)
        _uiState.update {
            it.copy(
                serverBaseUrl = serverUrl,
                authToken = result.token,
                currentUserId = result.user.id,
                currentUsername = result.user.username,
                currentDisplayName = result.user.displayName,
                currentMotto = result.user.motto,
                currentAvatarUrl = result.user.avatarUrl.orEmpty(),
                accentLamp = AccentLamp.fromKey(result.user.accentLamp),
                defaultCoreadOn = result.user.defaultCoreadOn,
                isAdmin = result.user.isAdmin
            )
        }
        val newSession = _uiState.value
        if (registering && AppThemeMode.fromWireKey(result.user.themeMode) != newSession.themeMode) {
            viewModelScope.launch { publishThemeMode(newSession.themeMode, newSession) }
        }
        return true
    }

    fun logoutFromServer() {
        viewModelScope.launch {
            getCloudClient()?.logout()
            prefs.clearAuthSession()
            prefs.setAdmin(false)
            _uiState.update { state ->
                state.copy(
                    authToken = "",
                    currentUserId = "",
                    currentUsername = "",
                    currentDisplayName = "",
                    currentMotto = "",
                    currentAvatarUrl = "",
                    isAdmin = false,
                    adminInviteCode = "",
                    members = emptyList(),
                    allCoReadRounds = emptyList(),
                    books = state.books.filter { it.localFilePath != null && !it.isRemoteBook }
                )
            }
            persistAll()
            showToast("已退出云端账号，切换回本地离线书架")
        }
    }

    fun updateUserProfile(displayName: String, motto: String) {
        val cleanName = displayName.trim().ifBlank { _uiState.value.currentDisplayName }
        val cleanMotto = motto.trim()
        _uiState.update { it.copy(isSavingProfile = true) }
        viewModelScope.launch {
            prefs.updateCachedProfile(displayName = cleanName, motto = cleanMotto)
            _uiState.update { it.copy(currentDisplayName = cleanName, currentMotto = cleanMotto) }
            val cloud = getCloudClient()
            if (cloud != null) {
                runCatching { cloud.updateProfile(displayName = cleanName, motto = cleanMotto) }
                    .onSuccess {
                        _uiState.update { it.copy(isSavingProfile = false) }
                        showToast("个人资料已同步到云端")
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(isSavingProfile = false) }
                        if (!handleCloudAuthErrorIf401(err)) showToast("已保存在本地，云端同步失败")
                    }
            } else {
                _uiState.update { it.copy(isSavingProfile = false) }
                showToast("个人资料已更新")
            }
        }
    }

    fun changePassword(currentPassword: String, newPassword: String) {
        val cloud = getCloudClient() ?: run {
            showToast("请先登录云端账号")
            return
        }
        if (currentPassword.isBlank() || newPassword.length < 6) {
            showToast("请输入当前密码及至少 6 位新密码")
            return
        }
        viewModelScope.launch {
            runCatching { cloud.changePassword(currentPassword, newPassword) }
                .onSuccess { showToast("密码已更新，其他设备会话已注销") }
                .onFailure { err ->
                    if (!handleCloudAuthErrorIf401(err)) {
                        showToast((err as? DengyeApiException)?.friendlyMessage ?: "修改密码失败")
                    }
                }
        }
    }

    fun loadAdminInviteCode() {
        val cloud = getCloudClient() ?: return
        viewModelScope.launch {
            runCatching { cloud.fetchInviteCode() }
                .onSuccess { code -> _uiState.update { it.copy(adminInviteCode = code) } }
        }
    }

    fun saveAdminInviteCode(code: String) {
        val cloud = getCloudClient() ?: return
        viewModelScope.launch {
            runCatching { cloud.updateInviteCode(code) }
                .onSuccess { saved ->
                    _uiState.update { it.copy(adminInviteCode = saved) }
                    showToast(if (saved.isBlank()) "已切换为开放注册" else "已更新注册邀请码：$saved")
                }
                .onFailure { err ->
                    if (!handleCloudAuthErrorIf401(err)) showToast(err.message ?: "保存邀请码失败")
                }
        }
    }

    fun clearLocalMediaCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val cacheDirs = listOf(
                File(getApplication<Application>().cacheDir, "dengye_covers")
            )
            cacheDirs.forEach { d -> if (d.exists()) d.deleteRecursively() }
            withContext(Dispatchers.Main) {
                showToast("已清理临时图片缓存")
            }
        }
    }

    fun syncWithCloudServer(silent: Boolean = false) {
        val cloud = getCloudClient() ?: run {
            if (!silent) openAuthScreen()
            return
        }
        if (_uiState.value.isSyncingCloud) return
        val session = _uiState.value
        _uiState.update { it.copy(isSyncingCloud = true) }
        viewModelScope.launch {
            runCatching {
                localRestore.join()
                val me = cloud.fetchMe()
                var avatarLocal = _uiState.value.localAvatarPath
                if (!me.avatarUrl.isNullOrBlank()) {
                    val bytes = cloud.downloadBytes(me.avatarUrl)
                    if (bytes != null && bytes.isNotEmpty()) {
                        val dir = File(getApplication<Application>().filesDir, "dengye_avatar").apply { mkdirs() }
                        val f = File(dir, "cloud_${me.avatarUrl.substringAfterLast('/')}")
                        if (!f.exists()) withContext(Dispatchers.IO) { f.writeBytes(bytes) }
                        avatarLocal = f.absolutePath
                    }
                }
                val sameSession = prefs.saveAuthSession(
                    expectedToken = session.authToken,
                    serverUrl = session.serverBaseUrl,
                    token = session.authToken,
                    userId = me.id,
                    username = me.username,
                    displayName = me.displayName,
                    motto = me.motto,
                    avatarUrl = me.avatarUrl.orEmpty(),
                    isAdmin = me.isAdmin
                )
                if (!sameSession) {
                    _uiState.update { it.copy(isSyncingCloud = false) }
                    return@runCatching
                }
                prefs.updateCachedProfile(localAvatarPath = avatarLocal)

                val remoteBooks = cloud.fetchBooks()
                val remoteMembers = cloud.fetchMembers()
                val remoteStats = cloud.fetchProfileStats()
                val remoteRounds = cloud.fetchAllCoReadRounds()

                val existingList = _uiState.value.books
                val existingMap = existingList.filterNot { it.isPrivateImport }.associateBy { it.id }
                val dupKey = { title: String, author: String ->
                    title.trim().lowercase(Locale.ROOT) + "||" + author.trim().lowercase(Locale.ROOT)
                }
                val localByKey = existingList.filter { !it.isRemoteBook && !it.isPrivateImport }.groupBy { dupKey(it.title, it.author) }
                val consumedDuplicateLocalIds = mutableSetOf<String>()

                val palettePool = listOf(
                    Triple(Color(0xFF1D40A8), Color(0xFF122668), Color(0xFF4C7BFF)),
                    Triple(Color(0xFF9C3022), Color(0xFF621B12), Color(0xFFE85A3F)),
                    Triple(Color(0xFF16181E), Color(0xFF0A0B0E), Color(0xFF5B87FF)),
                    Triple(Color(0xFF1F332C), Color(0xFF111C18), Color(0xFF45A17D)),
                    Triple(Color(0xFF343842), Color(0xFF1E2128), Color(0xFF8C96AA))
                )
                val mergedBooks = mutableListOf<BookItem>()
                for ((idx, rb) in remoteBooks.withIndex()) {
                    val dupLocal = if (existingMap[rb.id] == null) {
                        localByKey[dupKey(rb.title, rb.author)]?.firstOrNull { it.id !in consumedDuplicateLocalIds }
                    } else null
                    if (dupLocal != null) {
                        consumedDuplicateLocalIds.add(dupLocal.id)
                    }
                    val prev = existingMap[rb.id] ?: dupLocal
                    val pal = palettePool[idx % palettePool.size]
                    var coverPath = prev?.coverImagePath
                    if (!rb.coverUrl.isNullOrBlank() && coverPath == null) {
                        val cBytes = cloud.downloadBytes(rb.coverUrl)
                        if (cBytes != null && cBytes.isNotEmpty()) {
                            coverPath = bookRepository.saveScrapedCover(rb.id, cBytes)
                        }
                    }
                    val resolvedLocalFile = if (dupLocal != null) {
                        val (migFile, migCov) = bookRepository.migrateLocalBookId(dupLocal.id, rb.id)
                        if (migCov != null) coverPath = migCov
                        migFile ?: dupLocal.localFilePath
                    } else prev?.localFilePath

                    val mergedProgress = if (rb.progress > 0f) rb.progress else (prev?.progress ?: 0f)
                    mergedBooks.add(
                        BookItem(
                            id = rb.id,
                            title = rb.title,
                            author = rb.author,
                            translator = rb.translator,
                            publisher = rb.publisher,
                            words = rb.words,
                            category = rb.category,
                            kicker = rb.kicker,
                            bgTop = prev?.bgTop ?: pal.first,
                            bgBottom = prev?.bgBottom ?: pal.second,
                            spineBg = prev?.spineBg ?: pal.first,
                            aura = prev?.aura ?: pal.third,
                            motif = prev?.motif ?: CoverMotif.entries[idx % CoverMotif.entries.size],
                            inShelf = rb.inShelf || (dupLocal?.inShelf == true),
                            progress = mergedProgress,
                            lastRead = if (mergedProgress > 0f) "已读 ${mergedProgress.toInt()}%" else "未读",
                            currentChapter = if (rb.progress > 0f) rb.currentChapter else (prev?.currentChapter ?: rb.currentChapter),
                            currentCharOffset = if (rb.progress > 0f) rb.currentCharOffset else (prev?.currentCharOffset ?: rb.currentCharOffset),
                            coread = rb.coreadFeatured,
                            wereadProgress = maxOf(rb.wereadProgress, prev?.wereadProgress ?: 0f),
                            wereadSyncAt = rb.wereadSyncAt ?: prev?.wereadSyncAt ?: "未同步",
                            wereadChapterTitle = rb.wereadChapterTitle ?: prev?.wereadChapterTitle,
                            wereadBookId = rb.wereadBookId ?: prev?.wereadBookId,
                            intro = rb.intro,
                            format = rb.format,
                            chapterCount = rb.chapterCount,
                            localFilePath = resolvedLocalFile,
                            coverImagePath = coverPath,
                            remoteCoverUrl = rb.coverUrl,
                            remoteFileUrl = rb.fileUrl,
                            isRemoteBook = true
                        )
                    )
                }
                val remoteIds = remoteBooks.map { it.id }.toSet()

                val avatarCache = mutableMapOf<String, String>()
                if (!me.avatarUrl.isNullOrBlank() && avatarLocal.isNotBlank()) {
                    avatarCache[me.avatarUrl] = avatarLocal
                }
                suspend fun resolveRemoteAvatar(url: String?): String? {
                    if (url.isNullOrBlank()) return null
                    avatarCache[url]?.let { return it }
                    val dir = File(getApplication<Application>().filesDir, "dengye_avatar").apply { mkdirs() }
                    val safeName = "cloud_" + url.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val cached = File(dir, safeName)
                    if (cached.exists() && cached.length() > 0L) {
                        avatarCache[url] = cached.absolutePath
                        return cached.absolutePath
                    }
                    val bytes = runCatching { cloud.downloadBytes(url) }.getOrNull() ?: return null
                    if (bytes.isNotEmpty()) {
                        withContext(Dispatchers.IO) { cached.writeBytes(bytes) }
                        avatarCache[url] = cached.absolutePath
                        return cached.absolutePath
                    }
                    return null
                }

                val mappedMembers = remoteMembers.map { m ->
                    val localPath = if (m.isMe) avatarLocal.takeIf { it.isNotBlank() } else resolveRemoteAvatar(m.avatarUrl)
                    MemberItem(
                        id = m.id,
                        name = m.displayName,
                        initial = m.initial,
                        color = Color(accentKeyToArgb(m.accentLamp)),
                        motto = m.motto,
                        isAdmin = m.isAdmin,
                        isMe = m.isMe,
                        username = m.username,
                        avatarUrl = m.avatarUrl,
                        localAvatarPath = localPath
                    )
                }
                // 预缓存所有共读参与者的远端头像
                remoteRounds.forEach { r ->
                    r.participants.forEach { p ->
                        if (!p.isMe) resolveRemoteAvatar(p.avatarUrl)
                    }
                }
                val mappedRounds = remoteRounds.map { r ->
                    val base = mapServerRound(r)
                    val filledParts = base.participants.map { p ->
                        if (p.localAvatarPath.isNullOrBlank() && !p.avatarUrl.isNullOrBlank()) {
                            p.copy(localAvatarPath = avatarCache[p.avatarUrl])
                        } else p
                    }
                    val initLocal = base.initiatorLocalAvatarPath
                        ?: base.initiatorAvatarUrl?.let { avatarCache[it] }
                    base.copy(participants = filledParts, initiatorLocalAvatarPath = initLocal)
                }

                _uiState.update { state ->
                    if (state.authToken != session.authToken || state.serverBaseUrl != session.serverBaseUrl)
                        return@update state.copy(isSyncingCloud = false)
                    val privateIds = state.books.filter { it.isPrivateImport }.mapTo(hashSetOf()) { it.id }
                    state.copy(
                        isSyncingCloud = false,
                        currentDisplayName = me.displayName,
                        currentMotto = me.motto,
                        currentAvatarUrl = me.avatarUrl.orEmpty(),
                        localAvatarPath = avatarLocal,
                        isAdmin = me.isAdmin,
                        // The HTTP work above suspends. Preserve editions imported/removed
                        // (and local progress changes) while the catalog was in flight.
                        books = mergedBooks.filterNot { it.id in privateIds }.map { merged ->
                            val latest = state.books.firstOrNull { it.id == merged.id }
                            val previous = existingMap[merged.id]
                            var next = merged
                            if (latest != null && latest.localFilePath != previous?.localFilePath && latest.localFilePath != null) {
                                next = next.copy(localFilePath = latest.localFilePath, chapterCount = latest.chapterCount)
                            }
                            if (latest != null && previous != null &&
                                (latest.currentChapter != previous.currentChapter || latest.currentCharOffset != previous.currentCharOffset || latest.progress != previous.progress)) {
                                next = next.copy(currentChapter = latest.currentChapter, currentCharOffset = latest.currentCharOffset,
                                    progress = latest.progress, lastRead = latest.lastRead)
                            }
                            next
                        } + state.books.filter { it.isPrivateImport || (it.id !in remoteIds && it.id !in consumedDuplicateLocalIds) },
                        members = mappedMembers,
                        allCoReadRounds = mappedRounds,
                        profileStats = ProfileReadingStats(
                            localSeconds = remoteStats.localSeconds,
                            wereadSeconds = remoteStats.wereadSeconds,
                            todayLocalSeconds = remoteStats.todayLocalSeconds,
                            streakDays = remoteStats.streakDays,
                            totalAnnotations = remoteStats.totalAnnotations,
                            totalNotes = remoteStats.totalNotes,
                            heatmapLevels = remoteStats.heatmapLevels
                        )
                    )
                }
                persistAll()
            }.onSuccess {
                if (!silent) showToast("已与云端书房完成同步")
            }.onFailure { err ->
                _uiState.update { it.copy(isSyncingCloud = false) }
                if (!handleCloudAuthErrorIf401(err) && !silent) {
                    showToast((err as? DengyeApiException)?.friendlyMessage ?: "云端同步失败")
                }
            }
        }
    }

    private suspend fun syncRoundsFromCloud(cloud: DengyeApiClient) {
        runCatching { cloud.fetchAllCoReadRounds() }
            .onSuccess { list ->
                _uiState.update { it.copy(allCoReadRounds = list.map { r -> mapServerRound(r) }) }
            }
    }

    private fun mapServerRound(r: ServerCoReadRoundDto): CoReadRound {
        val myLocalAvatar = _uiState.value.localAvatarPath.takeIf { it.isNotBlank() }
        val mappedParts = r.participants.map { p ->
            CoReadRoundParticipant(
                userId = p.userId,
                name = p.name,
                initial = p.initial,
                colorArgb = accentKeyToArgb(p.accentLamp),
                progress = p.progress,
                isMe = p.isMe,
                avatarUrl = p.avatarUrl,
                localAvatarPath = if (p.isMe) myLocalAvatar else null
            )
        }
        val initiatorMatch = mappedParts.firstOrNull { it.name == r.initiatorName && it.initial == r.initiatorInitial }
            ?: mappedParts.firstOrNull { it.name == r.initiatorName }
        return CoReadRound(
            id = r.id,
            bookId = r.bookId,
            roundNumber = r.roundNumber,
            title = r.title,
            initiatorName = r.initiatorName,
            initiatorInitial = r.initiatorInitial,
            status = r.status,
            startedAt = r.startedAt,
            finishedAt = r.finishedAt,
            noteCount = r.noteCount,
            participants = mappedParts,
            initiatorAvatarUrl = initiatorMatch?.avatarUrl,
            initiatorLocalAvatarPath = initiatorMatch?.localAvatarPath
        )
    }

    private fun accentKeyToArgb(key: String?): Long {
        val c = AccentLamp.fromKey(key).lightColor
        return (
            ((c.alpha * 255).toInt() and 0xFF).toLong() shl 24
        ) or (
            ((c.red * 255).toInt() and 0xFF).toLong() shl 16
        ) or (
            ((c.green * 255).toInt() and 0xFF).toLong() shl 8
        ) or (
            ((c.blue * 255).toInt() and 0xFF).toLong()
        )
    }
}
