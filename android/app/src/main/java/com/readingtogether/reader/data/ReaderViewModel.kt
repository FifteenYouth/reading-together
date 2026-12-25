package com.readingtogether.reader.data

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    val libCategory: String = "全部",
    val libQuery: String = "",
    val defaultCoreadOn: Boolean = true,
    val books: List<BookItem> = SeedData.books,
    val members: List<MemberItem> = SeedData.members,
    val detailIntroExpanded: Boolean = false,
    val showUploadSheet: Boolean = false,
    val showRolesSheet: Boolean = false,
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
    val toastMessage: String? = null
) {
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
                        defaultCoreadOn = stored.defaultCoreadOn,
                        readerTypography = ReaderTypographyConfig(
                            fontSizeSp = stored.readerFontSizeSp,
                            lineHeightMultiplier = stored.readerLineHeight,
                            font = ReaderFont.fromKey(stored.readerFontKey),
                            quoteFont = QuoteFont.fromKey(stored.readerQuoteFontKey),
                            paper = PaperTheme.fromKey(stored.readerPaperKey),
                            turnMode = PageTurnMode.fromKey(stored.readerTurnMode)
                        ),
                        members = state.members.map { m ->
                            if (m.isMe) m.copy(isAdmin = stored.isAdmin) else m
                        },
                        wereadApiKey = stored.wereadApiKey,
                        wereadGatewayUrl = stored.wereadGatewayUrl,
                        wereadUserName = stored.wereadUserName,
                        wereadLastSyncLabel = stored.wereadLastSyncLabel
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

    private suspend fun refreshProfileStats() {
        val stats = annotationRepo.loadProfileStats()
        _uiState.update { it.copy(profileStats = stats) }
    }

    private fun loadBookExtras(bookId: String) {
        viewModelScope.launch {
            val anns = annotationRepo.getAnnotationsForBook(bookId)
            val bms = annotationRepo.getBookmarksForBook(bookId)
            val coRead = annotationRepo.getCoReadAnnotationsForBook(bookId)
            _uiState.update {
                if (it.activeReaderBookId == bookId || it.detailBookId == bookId) {
                    it.copy(
                        activeBookAnnotations = anns,
                        activeBookBookmarks = bms,
                        activeBookCoReadAnnotations = coRead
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
            annotationRepo.addCoReadReply(
                CoReadReply(
                    id = "cr_r_${System.currentTimeMillis()}",
                    annotationId = annotationId,
                    authorName = "周远",
                    authorInitial = "周",
                    authorColorArgb = argb,
                    isMe = true,
                    content = clean
                )
            )
            val coRead = annotationRepo.getCoReadAnnotationsForBook(bookId)
            _uiState.update { it.copy(activeBookCoReadAnnotations = coRead) }
            showToast("已回复书友")
        }
    }

    fun deleteCoReadReply(bookId: String, replyId: String) {
        viewModelScope.launch {
            annotationRepo.deleteCoReadReply(replyId)
            val coRead = annotationRepo.getCoReadAnnotationsForBook(bookId)
            _uiState.update { it.copy(activeBookCoReadAnnotations = coRead) }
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
        }
    }

    fun deleteAnnotation(bookId: String, id: String) {
        viewModelScope.launch {
            annotationRepo.deleteAnnotation(id)
            val anns = annotationRepo.getAnnotationsForBook(bookId)
            _uiState.update { it.copy(activeBookAnnotations = anns) }
            refreshProfileStats()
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
                showToast("已移除本章此页书签")
            } else {
                annotationRepo.addBookmark(
                    BookBookmark(
                        id = "bm_${System.currentTimeMillis()}",
                        bookId = bookId,
                        chapterIndex = chapterIndex,
                        chapterTitle = chapterTitle,
                        charOffset = charOffset,
                        excerpt = excerpt.ifBlank { chapterTitle }
                    )
                )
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
            showToast("已删除书签")
        }
    }

    fun recordReadingSeconds(bookId: String, seconds: Int) {
        if (seconds <= 0) return
        viewModelScope.launch {
            annotationRepo.recordReadingSeconds(bookId, seconds)
            refreshProfileStats()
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
            prefs.setReaderFontSize(config.fontSizeSp)
            prefs.setReaderLineHeight(config.lineHeightMultiplier)
            prefs.setReaderFontKey(config.font.key)
            prefs.setReaderQuoteFontKey(config.quoteFont.key)
            prefs.setReaderPaperKey(config.paper.key)
            prefs.setReaderTurnMode(config.turnMode.key)
        }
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
        viewModelScope.launch { persistAll() }
        showToast(if (next) "已将《${target.title}》加入书架" else "已从书架移出《${target.title}》")
    }

    fun toggleDetailIntro() {
        _uiState.update { it.copy(detailIntroExpanded = !it.detailIntroExpanded) }
    }

    fun toggleDark() {
        val next = !_uiState.value.isDark
        _uiState.update { it.copy(isDark = next) }
        viewModelScope.launch { prefs.setDark(next) }
    }

    fun setAccent(lamp: AccentLamp) {
        _uiState.update { it.copy(accentLamp = lamp) }
        viewModelScope.launch { prefs.setAccent(lamp) }
        showToast("已切换灯火色：${lamp.label}")
    }

    fun toggleDefaultCoread() {
        val next = !_uiState.value.defaultCoreadOn
        _uiState.update { it.copy(defaultCoreadOn = next) }
        viewModelScope.launch { prefs.setDefaultCoreadOn(next) }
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
        _uiState.update { state ->
            state.copy(
                members = state.members.map { m ->
                    if (m.id == memberId) m.copy(isAdmin = next) else m
                }
            )
        }
        if (target.isMe) {
            viewModelScope.launch { prefs.setAdmin(next) }
        }
        showToast("${target.name} 已${if (next) "设为管理员" else "取消管理员权限"}")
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
                    showToast("已发布《${newBook.title}》至书库并加入书架")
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
                publisher = stateSnap.stagedScrapedPublisher.ifEmpty { "馆藏上传" },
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
                    publisher = finalPublisher.ifBlank { currentMeta?.publisher ?: "馆藏上传" },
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
}
