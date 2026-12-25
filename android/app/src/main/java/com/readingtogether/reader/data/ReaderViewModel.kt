package com.readingtogether.reader.data

import android.app.Application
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
import com.readingtogether.reader.reader.sync.WeReadAnchoringEngine
import com.readingtogether.reader.ui.theme.AccentLamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Immutable
data class ReaderUiState(
    val activeTab: AppTab = AppTab.SHELF,
    val detailBookId: String? = null,
    val activeReaderBookId: String? = null,
    val activeReaderChapterIndex: Int? = null,
    val isDark: Boolean = false,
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
    val showShelfCustomizeSheet: Boolean = false,
    val libCategory: String = "全部",
    val libQuery: String = "",
    val defaultCoreadOn: Boolean = true,
    val books: List<BookItem> = SeedData.books,
    val members: List<MemberItem> = SeedData.members,
    val detailIntroExpanded: Boolean = false,
    val showUploadSheet: Boolean = false,
    val showRolesSheet: Boolean = false,
    val showStartCoReadSheet: Boolean = false,
    val allCoReadRounds: List<CoReadRound> = emptyList(),
    val activeBookStatSummary: BookReadingStatSummary = BookReadingStatSummary(),
    val readerTypography: ReaderTypographyConfig = ReaderTypographyConfig(),
    val activeBookAnnotations: List<BookAnnotation> = emptyList(),
    val activeBookBookmarks: List<BookBookmark> = emptyList(),
    val activeBookCoReadAnnotations: List<CoReadAnnotation> = emptyList(),
    val profileStats: ProfileReadingStats = ProfileReadingStats(),
    val isImportingBook: Boolean = false,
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
    val serverBaseUrl: String = "",
    val authToken: String = "",
    val currentUserId: String = "",
    val currentUsername: String = "",
    val currentDisplayName: String = "周远",
    val currentMotto: String = "阅读是对时间的重新切割。",
    val currentAvatarUrl: String = "",
    val localAvatarPath: String = "",
    val showAuthScreen: Boolean = false,
    val showSettingsScreen: Boolean = false,
    val pendingAvatarCropUri: Uri? = null,
    val isAuthSubmitting: Boolean = false,
    val authError: String? = null,
    val isTestingServer: Boolean = false,
    val serverHealthText: String? = null,
    val isSyncingCloud: Boolean = false,
    val adminInviteCode: String = "",
    val isSavingProfile: Boolean = false,
    val isDownloadingRemoteBook: Boolean = false,
    val toastMessage: String? = null
) {
    val isCloudSignedIn: Boolean
        get() = serverBaseUrl.isNotBlank() && authToken.isNotBlank()

    val currentUserInitial: String
        get() = currentDisplayName.trim().ifBlank { currentUsername.ifBlank { "D" } }.take(1).uppercase(Locale.ROOT)

    val isCurrentUserAdmin: Boolean
        get() = members.firstOrNull { it.isMe }?.isAdmin ?: false

    val isWeReadConnected: Boolean
        get() = wereadApiKey.isNotBlank()

    val detailBook: BookItem?
        get() = detailBookId?.let { id -> books.firstOrNull { it.id == id } }

    val activeReaderBook: BookItem?
        get() = activeReaderBookId?.let { id -> books.firstOrNull { it.id == id } }
}

class ReaderViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPreferences(application.applicationContext)
    val bookRepository = LocalBookRepository(application.applicationContext)
    private val annotationRepo = AnnotationRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val progressMap = mutableMapOf<String, SavedBookProgress>()
    private val metaOverrides = mutableMapOf<String, BookMetaOverride>()
    private var toastJob: Job? = null
    private var persistProgressJob: Job? = null

    private var cachedClientKey: String = ""
    private var cachedClientUrl: String = ""
    private var cachedClient: WeReadClient? = null

    init {
        viewModelScope.launch {
            prefs.prefsFlow.collect { stored ->
                _uiState.update { state ->
                    state.copy(
                        isDark = stored.isDark,
                        accentLamp = stored.accent,
                        shelfViewMode = stored.shelfViewMode,
                        shelfColumns = stored.shelfColumns,
                        shelfVisibleRows = stored.shelfVisibleRows,
                        shelfSortBy = stored.shelfSortBy,
                        shelfHideHero = stored.shelfHideHero,
                        shelfHideCoreadBanner = stored.shelfHideCoreadBanner,
                        shelfHideCoverMeta = stored.shelfHideCoverMeta,
                        hiddenBookIds = stored.hiddenBookIds,
                        defaultCoreadOn = stored.defaultCoreadOn,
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
            }
        }
        viewModelScope.launch {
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
            val siddhartha = _uiState.value.books.firstOrNull { it.id == "siddhartha" }
            val invCities = _uiState.value.books.firstOrNull { it.id == "invisible-cities" }
            if (siddhartha != null) {
                val sidDoc = com.readingtogether.reader.reader.parser.BuiltinDemoBooks.documentFor(siddhartha)
                val icDoc = invCities?.let { com.readingtogether.reader.reader.parser.BuiltinDemoBooks.documentFor(it) }
                annotationRepo.seedInitialCoReadIfNeeded(sidDoc, icDoc)
            }
            annotationRepo.seedInitialCoReadRoundsIfNeeded()
            refreshCoReadRounds()
            refreshProfileStats()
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

    fun refreshBookStats(bookId: String) {
        viewModelScope.launch {
            val summary = annotationRepo.loadBookReadingStatSummary(bookId)
            _uiState.update {
                if (it.activeReaderBookId == bookId || it.detailBookId == bookId) {
                    it.copy(activeBookStatSummary = summary)
                } else it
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
        viewModelScope.launch {
            val anns = annotationRepo.getAnnotationsForBook(bookId)
            val bms = annotationRepo.getBookmarksForBook(bookId)
            val coRead = annotationRepo.getCoReadAnnotationsForBook(bookId)
            val statSummary = annotationRepo.loadBookReadingStatSummary(bookId)
            _uiState.update {
                if (it.activeReaderBookId == bookId || it.detailBookId == bookId) {
                    it.copy(
                        activeBookAnnotations = anns,
                        activeBookBookmarks = bms,
                        activeBookCoReadAnnotations = coRead,
                        activeBookStatSummary = statSummary
                    )
                } else it
            }
        }
    }

    fun addCoReadReply(bookId: String, annotationId: String, content: String) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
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
            annotationRepo.addCoReadReply(
                CoReadReply(
                    id = "cr_r_${System.currentTimeMillis()}",
                    annotationId = annotationId,
                    authorName = meName,
                    authorInitial = meInitial,
                    authorColorArgb = argb,
                    isMe = true,
                    content = clean
                )
            )
            val coRead = annotationRepo.getCoReadAnnotationsForBook(bookId)
            _uiState.update { it.copy(activeBookCoReadAnnotations = coRead) }
            getCloudClient()?.let { client ->
                runCatching { client.createCoReadReply(annotationId, clean) }
            }
            showToast("已回复书友")
        }
    }

    fun deleteCoReadReply(bookId: String, replyId: String) {
        viewModelScope.launch {
            annotationRepo.deleteCoReadReply(replyId)
            val coRead = annotationRepo.getCoReadAnnotationsForBook(bookId)
            _uiState.update { it.copy(activeBookCoReadAnnotations = coRead) }
            getCloudClient()?.let { client ->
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
                            coreadDay = if (next && b.coreadDay <= 0) 1 else b.coreadDay,
                            friendName = if (next && b.friendName.isBlank()) "林屿" else b.friendName,
                            friendInitial = if (next && b.friendInitial.isBlank()) "林" else b.friendInitial
                        )
                    } else b
                }
            )
        }
        viewModelScope.launch { persistAll() }
        showToast(if (next) "已为《${target.title}》开启书友共读" else "已切换为单人阅读")
    }

    private suspend fun persistAll() {
        bookRepository.saveState(_uiState.value.books, progressMap, metaOverrides)
    }

    fun upsertAnnotation(annotation: BookAnnotation) {
        viewModelScope.launch {
            annotationRepo.upsertAnnotation(annotation)
            val anns = annotationRepo.getAnnotationsForBook(annotation.bookId)
            _uiState.update { it.copy(activeBookAnnotations = anns) }
            refreshProfileStats()
            getCloudClient()?.let { client ->
                runCatching { client.upsertAnnotations(annotation.bookId, listOf(annotation)) }
            }
        }
    }

    fun deleteAnnotation(bookId: String, id: String) {
        viewModelScope.launch {
            annotationRepo.deleteAnnotation(id)
            val anns = annotationRepo.getAnnotationsForBook(bookId)
            _uiState.update { it.copy(activeBookAnnotations = anns) }
            refreshProfileStats()
            getCloudClient()?.let { client ->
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
        viewModelScope.launch {
            val existing = _uiState.value.activeBookBookmarks.firstOrNull {
                it.chapterIndex == chapterIndex && kotlin.math.abs(it.charOffset - charOffset) <= 180
            }
            if (existing != null) {
                annotationRepo.deleteBookmark(existing.id)
                getCloudClient()?.let { client ->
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
                getCloudClient()?.let { client ->
                    runCatching { client.createBookmark(bm) }
                }
                showToast("已添加书签")
            }
            val bms = annotationRepo.getBookmarksForBook(bookId)
            _uiState.update { it.copy(activeBookBookmarks = bms) }
        }
    }

    fun deleteBookmark(bookId: String, id: String) {
        viewModelScope.launch {
            annotationRepo.deleteBookmark(id)
            val bms = annotationRepo.getBookmarksForBook(bookId)
            _uiState.update { it.copy(activeBookBookmarks = bms) }
            getCloudClient()?.let { client ->
                runCatching { client.deleteBookmark(bookId, id) }
            }
            showToast("已删除书签")
        }
    }

    fun recordReadingSeconds(bookId: String, seconds: Int) {
        if (seconds <= 0) return
        viewModelScope.launch {
            annotationRepo.recordReadingSeconds(bookId, seconds)
            refreshProfileStats()
            if (_uiState.value.activeReaderBookId == bookId || _uiState.value.detailBookId == bookId) {
                val summary = annotationRepo.loadBookReadingStatSummary(bookId)
                _uiState.update { it.copy(activeBookStatSummary = summary) }
            }
            getCloudClient()?.let { client ->
                runCatching { client.recordReadingStats(bookId = bookId, readerDeltaSeconds = seconds) }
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
        _uiState.update { it.copy(activeTab = tab, detailBookId = null) }
    }

    fun openDetail(bookId: String) {
        _uiState.update { it.copy(detailBookId = bookId, detailIntroExpanded = false) }
        loadBookExtras(bookId)
    }

    fun closeDetail() {
        _uiState.update { it.copy(detailBookId = null) }
    }

    fun openReader(bookId: String, chapterIndex: Int? = null) {
        val book = _uiState.value.books.firstOrNull { it.id == bookId }
        val needsDownload = book != null && book.isRemoteBook && book.localFilePath == null && !book.remoteFileUrl.isNullOrBlank()
        if (needsDownload && book != null) {
            val client = getCloudClient()
            if (client == null) {
                showToast("请先登录云端以下载此书")
                return
            }
            if (_uiState.value.isDownloadingRemoteBook) return
            _uiState.update { it.copy(isDownloadingRemoteBook = true) }
            showToast("正在从云端书房下载《${book.title}》…")
            viewModelScope.launch {
                val ext = if (book.format.equals("TXT", true)) "txt" else "epub"
                val dest = File(getApplication<Application>().filesDir, "dengye_books/${book.id}/book.$ext")
                runCatching { client.downloadBookFile(book.id, dest) }
                    .onSuccess { file ->
                        _uiState.update { state ->
                            state.copy(
                                isDownloadingRemoteBook = false,
                                books = state.books.map {
                                    if (it.id == bookId) it.copy(localFilePath = file.absolutePath) else it
                                },
                                activeReaderBookId = bookId,
                                activeReaderChapterIndex = chapterIndex
                            )
                        }
                        persistAll()
                        loadBookExtras(bookId)
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(isDownloadingRemoteBook = false) }
                        if (!handleCloudAuthErrorIf401(err)) {
                            showToast("下载失败：${err.message ?: "请检查网络"}")
                        }
                    }
            }
            return
        }
        _uiState.update {
            it.copy(
                activeReaderBookId = bookId,
                activeReaderChapterIndex = chapterIndex
            )
        }
        loadBookExtras(bookId)
    }

    fun closeReader() {
        _uiState.update {
            it.copy(
                activeReaderBookId = null,
                activeReaderChapterIndex = null
            )
        }
        viewModelScope.launch {
            persistAll()
            refreshProfileStats()
        }
    }

    fun updateReaderTypography(config: ReaderTypographyConfig) {
        _uiState.update { it.copy(readerTypography = config) }
        viewModelScope.launch {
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
            val cloud = getCloudClient()
            val round = if (cloud != null) {
                runCatching { cloud.createCoReadRound(bookId, title) }.getOrNull()?.let { sr ->
                    CoReadRound(
                        id = sr.id,
                        bookId = sr.bookId,
                        roundNumber = sr.roundNumber,
                        title = sr.title,
                        initiatorName = sr.initiatorName,
                        initiatorInitial = sr.initiatorInitial,
                        status = sr.status,
                        startedAt = sr.startedAt,
                        finishedAt = sr.finishedAt,
                        noteCount = sr.noteCount,
                        participants = sr.participants.map { p ->
                            CoReadRoundParticipant(
                                userId = p.userId,
                                name = p.name,
                                initial = p.initial,
                                colorArgb = accentKeyToArgb(p.accentLamp),
                                progress = p.progress,
                                isMe = p.isMe
                            )
                        }
                    )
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
            val cloud = getCloudClient()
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
            val cloud = getCloudClient()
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
            val cloud = getCloudClient()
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
            if (hiding) "已隐藏《${target.title}》，可在「排版」或「已隐藏」恢复"
            else "已恢复显示《${target.title}》"
        )
    }

    fun saveBookProgress(bookId: String, chapterIndex: Int, charOffset: Int, percent: Float) {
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
            persistAll()
            getCloudClient()?.let { client ->
                runCatching { client.updateProgress(bookId, chapterIndex, charOffset, percent) }
            }
        }
    }

    fun importLocalBookFromUri(uri: Uri, openImmediately: Boolean = true) {
        if (_uiState.value.isImportingBook) return
        _uiState.update { it.copy(isImportingBook = true) }
        showToast("正在解析电子书…")
        viewModelScope.launch {
            val result = bookRepository.importFromUri(uri = uri, inShelf = true)
            _uiState.update { it.copy(isImportingBook = false) }
            result.onSuccess { book ->
                _uiState.update { state ->
                    state.copy(books = listOf(book) + state.books)
                }
                persistAll()
                showToast("已导入《${book.title}》")
                if (openImmediately) {
                    openReader(book.id, chapterIndex = 0)
                }
            }.onFailure { err ->
                showToast("导入失败：${err.message ?: "不支持的格式"}")
            }
        }
    }

    fun stageUploadFile(uri: Uri) {
        showToast("正在读取电子书元信息…")
        viewModelScope.launch {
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
            getCloudClient()?.let { client ->
                runCatching { client.updateShelf(bookId, next) }
            }
        }
        showToast(if (next) "已将《${target.title}》加入书架" else "已从书架移出《${target.title}》")
    }

    fun toggleDetailIntro() {
        _uiState.update { it.copy(detailIntroExpanded = !it.detailIntroExpanded) }
    }

    fun toggleDark() {
        val next = !_uiState.value.isDark
        _uiState.update { it.copy(isDark = next) }
        viewModelScope.launch {
            prefs.setDark(next)
            getCloudClient()?.let { client ->
                runCatching { client.updateProfile(themeMode = if (next) "dark" else "light") }
            }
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

    fun setShowUploadSheet(show: Boolean) {
        _uiState.update {
            if (!show) {
                it.copy(
                    showUploadSheet = false,
                    stagedUploadUri = null,
                    stagedUploadName = null,
                    stagedUploadMeta = null,
                    stagedScrapedCoverBytes = null,
                    stagedScrapedTranslator = "",
                    stagedScrapedPublisher = "",
                    stagedScrapedWeReadBookId = null
                )
            } else it.copy(showUploadSheet = true)
        }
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
        val stateSnap = _uiState.value
        val stagedUri = stateSnap.stagedUploadUri
        val cleanTitle = title.trim()
        if (stagedUri != null) {
            _uiState.update { it.copy(isImportingBook = true) }
            viewModelScope.launch {
                val res = bookRepository.importFromUri(
                    uri = stagedUri,
                    overrideTitle = cleanTitle.ifEmpty { null },
                    overrideAuthor = author.trim().ifEmpty { null },
                    overrideTranslator = stateSnap.stagedScrapedTranslator.ifEmpty { null },
                    overridePublisher = stateSnap.stagedScrapedPublisher.ifEmpty { null },
                    category = category,
                    overrideIntro = intro.trim().ifEmpty { null },
                    overrideCoverBytes = stateSnap.stagedScrapedCoverBytes,
                    wereadBookId = stateSnap.stagedScrapedWeReadBookId,
                    coread = coreadFeatured,
                    inShelf = true
                )
                _uiState.update { it.copy(isImportingBook = false) }
                res.onSuccess { newBook ->
                    _uiState.update { state ->
                        state.copy(
                            books = listOf(newBook) + state.books,
                            showUploadSheet = false,
                            stagedUploadUri = null,
                            stagedUploadName = null,
                            stagedUploadMeta = null,
                            stagedScrapedCoverBytes = null,
                            stagedScrapedTranslator = "",
                            stagedScrapedPublisher = "",
                            stagedScrapedWeReadBookId = null
                        )
                    }
                    persistAll()
                    val cloud = getCloudClient()
                    if (cloud != null) {
                        val bookBytes = withContext(Dispatchers.IO) {
                            newBook.localFilePath?.let { p -> runCatching { File(p).readBytes() }.getOrNull() }
                        }
                        val coverBytes = withContext(Dispatchers.IO) {
                            stateSnap.stagedScrapedCoverBytes
                                ?: newBook.coverImagePath?.let { p -> runCatching { File(p).readBytes() }.getOrNull() }
                        }
                        val ext = if (newBook.format.equals("TXT", true)) "txt" else "epub"
                        runCatching {
                            cloud.createBookMultipart(
                                title = newBook.title,
                                author = newBook.author,
                                translator = newBook.translator,
                                publisher = newBook.publisher,
                                words = newBook.words,
                                category = newBook.category,
                                intro = newBook.intro,
                                format = newBook.format,
                                chapterCount = newBook.chapterCount,
                                coreadFeatured = newBook.coread,
                                wereadBookId = newBook.wereadBookId,
                                bookBytes = bookBytes,
                                bookFileName = "book.$ext",
                                coverBytes = coverBytes
                            )
                        }.onSuccess {
                            showToast("已发布《${newBook.title}》并上传至云端书库")
                        }.onFailure { err ->
                            if (!handleCloudAuthErrorIf401(err)) {
                                showToast("已加入本地书库，云端上传失败：${err.message}")
                            }
                        }
                    } else {
                        showToast("已发布《${newBook.title}》至书库并加入书架")
                    }
                }.onFailure { err ->
                    showToast("发布失败：${err.message ?: "请重试"}")
                }
            }
            return
        }

        if (cleanTitle.isEmpty()) {
            showToast("请先选取电子书或填写书名")
            return
        }
        val bookId = "book-${System.currentTimeMillis()}"
        viewModelScope.launch {
            val coverPath = stateSnap.stagedScrapedCoverBytes?.let { bytes ->
                bookRepository.saveScrapedCover(bookId, bytes)
            }
            val newBook = BookItem(
                id = bookId,
                title = cleanTitle,
                author = author.trim().ifEmpty { "佚名" },
                translator = stateSnap.stagedScrapedTranslator,
                publisher = stateSnap.stagedScrapedPublisher.ifEmpty { "书库上传" },
                words = "6.2 万字",
                category = category,
                kicker = "NEW EDITION",
                bgTop = Color(0xFF2F4F5A),
                bgBottom = Color(0xFF1B3038),
                spineBg = Color(0xFF2F4F5A),
                aura = Color(0xFF4E8294),
                motif = CoverMotif.MOON,
                inShelf = false,
                progress = 0f,
                lastRead = "未读",
                coread = coreadFeatured,
                intro = intro.trim().ifEmpty { "由管理员新近上传至公共书库。" },
                coverImagePath = coverPath,
                wereadBookId = stateSnap.stagedScrapedWeReadBookId
            )
            _uiState.update { state ->
                state.copy(
                    books = listOf(newBook) + state.books,
                    showUploadSheet = false,
                    stagedScrapedCoverBytes = null,
                    stagedScrapedTranslator = "",
                    stagedScrapedPublisher = "",
                    stagedScrapedWeReadBookId = null
                )
            }
            showToast("已发布《$cleanTitle》至公共书库")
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
                val candidates = _uiState.value.books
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
                if (wrBookId.isNullOrBlank()) {
                    val shelf = runCatching { client.fetchShelf() }.getOrDefault(emptyList())
                    wrBookId = WeReadAnchoringEngine.findBestWeReadShelfMatch(book.title, book.author, shelf)?.bookId
                }
                if (wrBookId.isNullOrBlank()) {
                    val searchHits = runCatching { client.searchStore(book.title) }.getOrDefault(emptyList())
                    wrBookId = searchHits.firstOrNull()?.bookId
                }
                if (wrBookId.isNullOrBlank()) {
                    throw WeReadApiException(
                        WeReadErrorKind.API,
                        "未在微信读书找到《${book.title}》，请先点「刮削信息」手动绑定"
                    )
                }
                val summary = syncSingleBookInternal(client, book, wrBookId)
                persistAll()
                refreshProfileStats()
                loadBookExtras(bookId)
                summary
            }.onSuccess { (anchored, unmatched) ->
                _uiState.update { it.copy(isSyncingDetail = false) }
                val tip = if (unmatched > 0) {
                    "同步完成：$anchored 条已锚定入书，$unmatched 条归入边注"
                } else {
                    "同步完成：$anchored 条划线与想法已更新"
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
        wereadBookId: String
    ): Pair<Int, Int> {
        val progress = runCatching { client.fetchProgress(wereadBookId) }.getOrNull()
        val readInfo = runCatching { client.fetchReadInfo(wereadBookId) }.getOrNull()
        val bookmarks = runCatching { client.fetchBookmarks(wereadBookId) }.getOrDefault(emptyList())
        val thoughts = runCatching { client.fetchAllThoughts(wereadBookId) }.getOrDefault(emptyList())

        val doc = bookRepository.loadDocument(book)
        val anchorSummary = WeReadAnchoringEngine.anchorNotesToDocument(
            bookId = book.id,
            doc = doc,
            bookmarks = bookmarks,
            thoughts = thoughts
        )
        annotationRepo.replaceWeReadAnnotationsForBook(book.id, anchorSummary.annotations)

        val totalWeReadSecs = maxOf(
            readInfo?.totalReadingTime ?: 0L,
            progress?.recordReadingTime ?: 0L,
            progress?.readingTime ?: 0L
        )
        val dailyMap = readInfo?.dailyEntries?.associate { it.dateKey to it.readSeconds }.orEmpty()
        annotationRepo.upsertWeReadBookStats(book.id, totalWeReadSecs, dailyMap)

        val chapterTitle = progress?.chapterUid?.let { uid ->
            bookmarks.firstOrNull { it.chapterUid == uid && !it.chapterTitle.isNullOrBlank() }?.chapterTitle
                ?: thoughts.firstOrNull { it.chapterUid == uid && !it.chapterName.isNullOrBlank() }?.chapterName
        }
        val syncLabel = bookRepository.formatNowLabel()
        val nextWeReadProg = progress?.progress ?: book.wereadProgress

        val existingOv = metaOverrides[book.id] ?: BookMetaOverride()
        metaOverrides[book.id] = existingOv.copy(
            wereadBookId = wereadBookId,
            wereadProgress = nextWeReadProg,
            wereadSyncAt = syncLabel,
            wereadChapterTitle = chapterTitle ?: existingOv.wereadChapterTitle
        )

        _uiState.update { state ->
            state.copy(
                books = state.books.map { b ->
                    if (b.id == book.id) {
                        b.copy(
                            wereadBookId = wereadBookId,
                            wereadProgress = nextWeReadProg,
                            wereadSyncAt = syncLabel,
                            wereadChapterTitle = chapterTitle ?: b.wereadChapterTitle
                        )
                    } else b
                }
            )
        }
        return anchorSummary.anchoredCount to anchorSummary.unmatchedCount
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

    fun applyScrapedBook(candidate: WeReadSearchBook) {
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
            val finalTitle = detail?.title?.takeIf { it.isNotBlank() } ?: candidate.title
            val finalAuthor = detail?.author?.takeIf { it.isNotBlank() } ?: candidate.author
            val finalTranslator = detail?.translator?.takeIf { it.isNotBlank() } ?: candidate.translator
            val finalPublisher = detail?.publisher?.takeIf { it.isNotBlank() } ?: candidate.publisher
            val finalIntro = detail?.intro?.takeIf { it.isNotBlank() } ?: candidate.intro
            val coverUrl = detail?.cover?.takeIf { it.isNotBlank() } ?: candidate.cover
            val wordText = detail?.wordCount?.takeIf { it > 0L }?.let { formatWordCount(it) }
            val coverBytes = WeReadClient.downloadCoverBytes(coverUrl, preferHighRes = true)

            if (targetBookId != null) {
                val savedCoverPath = coverBytes?.let { bookRepository.saveScrapedCover(targetBookId, it) }
                val existingOv = metaOverrides[targetBookId] ?: BookMetaOverride()
                metaOverrides[targetBookId] = existingOv.copy(
                    title = finalTitle.takeIf { it.isNotBlank() },
                    author = finalAuthor.takeIf { it.isNotBlank() },
                    translator = finalTranslator,
                    publisher = finalPublisher.takeIf { it.isNotBlank() },
                    words = wordText ?: existingOv.words,
                    intro = finalIntro.takeIf { it.isNotBlank() },
                    coverImagePath = savedCoverPath ?: existingOv.coverImagePath,
                    wereadBookId = candidate.bookId
                )
                _uiState.update { state ->
                    state.copy(
                        isApplyingScrape = false,
                        applyingScrapeBookId = null,
                        showScraperSheet = false,
                        books = state.books.map { b ->
                            if (b.id == targetBookId) {
                                b.copy(
                                    title = finalTitle.ifBlank { b.title },
                                    displayTitle = finalTitle.ifBlank { b.displayTitle },
                                    author = finalAuthor.ifBlank { b.author },
                                    translator = finalTranslator,
                                    publisher = finalPublisher.ifBlank { b.publisher },
                                    words = wordText ?: b.words,
                                    intro = finalIntro.ifBlank { b.intro },
                                    coverImagePath = savedCoverPath ?: b.coverImagePath,
                                    wereadBookId = candidate.bookId
                                )
                            } else b
                        }
                    )
                }
                persistAll()
                showToast("已刮削并更新《${finalTitle.ifBlank { candidate.title }}》")
            } else {
                // 来自管理员「上传至书库」弹窗：回填表单 + 暂存高清封面与绑定ID
                val currentMeta = _uiState.value.stagedUploadMeta
                val nextMeta = ImportedBookMeta(
                    title = finalTitle.ifBlank { currentMeta?.title.orEmpty() },
                    author = finalAuthor.ifBlank { currentMeta?.author ?: "佚名" },
                    publisher = finalPublisher.ifBlank { currentMeta?.publisher ?: "书库上传" },
                    intro = finalIntro.ifBlank { currentMeta?.intro.orEmpty() },
                    wordCountText = wordText ?: currentMeta?.wordCountText ?: "—",
                    chapterCount = currentMeta?.chapterCount ?: 1,
                    format = currentMeta?.format ?: "EPUB",
                    coverBytes = coverBytes ?: currentMeta?.coverBytes
                )
                _uiState.update {
                    it.copy(
                        isApplyingScrape = false,
                        applyingScrapeBookId = null,
                        showScraperSheet = false,
                        stagedUploadMeta = nextMeta,
                        stagedScrapedCoverBytes = coverBytes,
                        stagedScrapedTranslator = finalTranslator,
                        stagedScrapedPublisher = finalPublisher,
                        stagedScrapedWeReadBookId = candidate.bookId
                    )
                }
                showToast("已回填《${nextMeta.title}》书目信息与封面")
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
            prefs.setServerBaseUrl(normalized)
            _uiState.update { it.copy(serverBaseUrl = normalized) }
        }
    }

    fun testServerConnection(rawUrl: String) {
        val normalized = DengyeApiClient.normalizeBaseUrl(rawUrl)
        if (normalized.isBlank()) {
            _uiState.update { it.copy(authError = "请输入服务器地址", serverHealthText = null) }
            return
        }
        _uiState.update { it.copy(isTestingServer = true, authError = null, serverHealthText = null) }
        viewModelScope.launch {
            runCatching { DengyeApiClient.checkHealth(normalized) }
                .onSuccess { h ->
                    prefs.setServerBaseUrl(normalized)
                    _uiState.update {
                        it.copy(
                            isTestingServer = false,
                            serverBaseUrl = normalized,
                            serverHealthText = "OK v${h.version} · ${h.usersCount}人/${h.booksCount}书"
                        )
                    }
                    showToast("已连通服务器（${h.usersCount} 位成员 · ${h.booksCount} 本书）")
                }
                .onFailure { err ->
                    val msg = (err as? DengyeApiException)?.friendlyMessage ?: "无法连接该服务器地址"
                    _uiState.update { it.copy(isTestingServer = false, authError = msg, serverHealthText = null) }
                    showToast(msg)
                }
        }
    }

    fun loginToServer(rawUrl: String, username: String, password: String) {
        val normalized = DengyeApiClient.normalizeBaseUrl(rawUrl)
        _uiState.update { it.copy(isAuthSubmitting = true, authError = null) }
        viewModelScope.launch {
            runCatching {
                DengyeApiClient(normalized, "").login(username.trim(), password, "Android ${android.os.Build.MODEL}")
            }.onSuccess { result ->
                applyAuthSession(normalized, result)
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
                applyAuthSession(normalized, result)
                _uiState.update { it.copy(isAuthSubmitting = false, showAuthScreen = false, authError = null) }
                showToast(
                    if (result.user.isAdmin) "注册成功，你已作为首位成员成为管理员"
                    else "注册成功，欢迎来到灯页云端书房"
                )
                syncWithCloudServer(silent = true)
            }.onFailure { err ->
                val msg = (err as? DengyeApiException)?.friendlyMessage ?: "注册失败，请重试"
                _uiState.update { it.copy(isAuthSubmitting = false, authError = msg) }
            }
        }
    }

    private suspend fun applyAuthSession(serverUrl: String, result: ServerAuthResult) {
        prefs.setServerBaseUrl(serverUrl)
        prefs.saveAuthSession(
            token = result.token,
            userId = result.user.id,
            username = result.user.username,
            displayName = result.user.displayName,
            motto = result.user.motto,
            avatarUrl = result.user.avatarUrl.orEmpty(),
            isAdmin = result.user.isAdmin
        )
        prefs.setAccent(AccentLamp.fromKey(result.user.accentLamp))
        prefs.setDark(result.user.themeMode == "dark")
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
                isDark = result.user.themeMode == "dark",
                defaultCoreadOn = result.user.defaultCoreadOn
            )
        }
    }

    fun logoutFromServer() {
        viewModelScope.launch {
            getCloudClient()?.logout()
            prefs.clearAuthSession()
            _uiState.update {
                it.copy(
                    authToken = "",
                    currentUserId = "",
                    currentUsername = "",
                    currentAvatarUrl = "",
                    adminInviteCode = ""
                )
            }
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
        _uiState.update { it.copy(isSyncingCloud = true) }
        viewModelScope.launch {
            runCatching {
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
                prefs.saveAuthSession(
                    token = _uiState.value.authToken,
                    userId = me.id,
                    username = me.username,
                    displayName = me.displayName,
                    motto = me.motto,
                    avatarUrl = me.avatarUrl.orEmpty(),
                    isAdmin = me.isAdmin
                )
                prefs.updateCachedProfile(localAvatarPath = avatarLocal)

                val remoteBooks = cloud.fetchBooks()
                val remoteMembers = cloud.fetchMembers()
                val remoteStats = cloud.fetchProfileStats()
                val remoteRounds = cloud.fetchAllCoReadRounds()

                val existingMap = _uiState.value.books.associateBy { it.id }
                val palettePool = listOf(
                    Triple(Color(0xFF1D40A8), Color(0xFF122668), Color(0xFF4C7BFF)),
                    Triple(Color(0xFF9C3022), Color(0xFF621B12), Color(0xFFE85A3F)),
                    Triple(Color(0xFF16181E), Color(0xFF0A0B0E), Color(0xFF5B87FF)),
                    Triple(Color(0xFF1F332C), Color(0xFF111C18), Color(0xFF45A17D)),
                    Triple(Color(0xFF343842), Color(0xFF1E2128), Color(0xFF8C96AA))
                )
                val mergedBooks = mutableListOf<BookItem>()
                for ((idx, rb) in remoteBooks.withIndex()) {
                    val prev = existingMap[rb.id]
                    val pal = palettePool[idx % palettePool.size]
                    var coverPath = prev?.coverImagePath
                    if (!rb.coverUrl.isNullOrBlank() && coverPath == null) {
                        val cBytes = cloud.downloadBytes(rb.coverUrl)
                        if (cBytes != null && cBytes.isNotEmpty()) {
                            coverPath = bookRepository.saveScrapedCover(rb.id, cBytes)
                        }
                    }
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
                            inShelf = rb.inShelf,
                            progress = rb.progress,
                            lastRead = if (rb.progress > 0f) "已读 ${rb.progress.toInt()}%" else "未读",
                            currentChapter = rb.currentChapter,
                            currentCharOffset = rb.currentCharOffset,
                            coread = rb.coreadFeatured,
                            wereadProgress = rb.wereadProgress,
                            wereadSyncAt = rb.wereadSyncAt ?: "未同步",
                            wereadChapterTitle = rb.wereadChapterTitle,
                            wereadBookId = rb.wereadBookId,
                            intro = rb.intro,
                            format = rb.format,
                            chapterCount = rb.chapterCount,
                            localFilePath = prev?.localFilePath,
                            coverImagePath = coverPath,
                            remoteCoverUrl = rb.coverUrl,
                            remoteFileUrl = rb.fileUrl,
                            isRemoteBook = true
                        )
                    )
                }
                val remoteIds = remoteBooks.map { it.id }.toSet()
                val localOnly = _uiState.value.books.filter { it.id !in remoteIds }

                val mappedMembers = remoteMembers.map { m ->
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
                        localAvatarPath = if (m.isMe) avatarLocal.takeIf { it.isNotBlank() } else null
                    )
                }
                val mappedRounds = remoteRounds.map { r -> mapServerRound(r) }

                _uiState.update { state ->
                    state.copy(
                        isSyncingCloud = false,
                        currentDisplayName = me.displayName,
                        currentMotto = me.motto,
                        currentAvatarUrl = me.avatarUrl.orEmpty(),
                        localAvatarPath = avatarLocal,
                        books = mergedBooks + localOnly,
                        members = if (mappedMembers.isNotEmpty()) mappedMembers else state.members,
                        allCoReadRounds = if (mappedRounds.isNotEmpty()) mappedRounds else state.allCoReadRounds,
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

    private fun mapServerRound(r: ServerCoReadRoundDto): CoReadRound = CoReadRound(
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
        participants = r.participants.map { p ->
            CoReadRoundParticipant(
                userId = p.userId,
                name = p.name,
                initial = p.initial,
                colorArgb = accentKeyToArgb(p.accentLamp),
                progress = p.progress,
                isMe = p.isMe
            )
        }
    )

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
