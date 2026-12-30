package com.readingtogether.reader.data

import android.app.Application
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.readingtogether.reader.reader.engine.ReaderFont
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.BookMetaOverride
import com.readingtogether.reader.reader.parser.CloudShelfSnapshot
import com.readingtogether.reader.reader.parser.ImportedBookMeta
import com.readingtogether.reader.reader.parser.LocalBookRepository
import com.readingtogether.reader.reader.parser.SavedBookProgress
import com.readingtogether.reader.BuildConfig
import com.readingtogether.reader.reader.sync.WeReadAnchoringEngine
import com.readingtogether.reader.ui.theme.AccentLamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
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
data class UploadFile(val uri: Uri, val name: String, val error: String? = null)

@Immutable
data class ReaderUiState(
    val activeTab: AppTab = AppTab.SHELF,
    val detailBookId: String? = null,
    val activeReaderBookId: String? = null,
    val activeReaderChapterIndex: Int? = null,
    val activeReaderOffset: Int = 0,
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
    val isSuperAdmin: Boolean = false,
    val books: List<BookItem> = emptyList(),
    val cloudShelfOwnerKey: String? = null,
    val pendingCloudShelfChanges: Map<String, Boolean> = emptyMap(),
    val members: List<MemberItem> = emptyList(),
    val directMessagePeerId: String? = null,
    val directMessages: List<DirectMessageDto> = emptyList(),
    val directMessageDraft: String = "",
    val isLoadingDirectMessages: Boolean = false,
    val detailIntroExpanded: Boolean = false,
    val showUploadSheet: Boolean = false,
    val showRolesSheet: Boolean = false,
    val showStartCoReadSheet: Boolean = false,
    val allCoReadRounds: List<CoReadRound> = emptyList(),
    val activeBookStatSummary: BookReadingStatSummary = BookReadingStatSummary(),
    val activeBookStatBookId: String? = null,
    val activeBookStatOwnerKey: String? = null,
    val activeBookStatSourceLabel: String? = null,
    val highlightPreferences: HighlightPreferences = HighlightPreferences(),
    val readerTypography: ReaderTypographyConfig = ReaderTypographyConfig(),
    val activeBookAnnotations: List<BookAnnotation> = emptyList(),
    val activeBookBookmarks: List<BookBookmark> = emptyList(),
    val activeBookCoReadAnnotations: List<CoReadAnnotation> = emptyList(),
    val profileDeviceHistory: ProfileReadingStats = ProfileReadingStats(),
    val profileDeviceBookTimes: Map<String, BookReadingTime> = emptyMap(),
    val profileCloudHistory: ProfileReadingStats? = null,
    val profileCloudBookTimes: Map<String, BookReadingTime> = emptyMap(),
    val profileCloudOwnerKey: String? = null,
    val profileCloudAnnotationReportOwner: String? = null,
    val profileCloudReportedUnderlines: Int? = null,
    val profileCloudReportedLegacyAnnotations: Int? = null,
    val profileCloudReportedNotes: Int? = null,
    val profileCloudAnnotationFetchIncomplete: Boolean = false,
    val profileDeviceReadingHistory: ReadingHistory = ReadingHistory(),
    val profileCloudReadingHistory: ReadingHistory? = null,
    val showReadingHistoryScreen: Boolean = false,
    val isLoadingReadingHistory: Boolean = false,
    val readingHistoryError: String? = null,
    val isImportingBook: Boolean = false, // private shelf only
    val isPublishingBook: Boolean = false,
    val shelfImportFeedback: String? = null,
    val shelfImportedBookId: String? = null,
    val shelfImportFailed: Boolean = false,
    val uploadBatch: List<UploadFile> = emptyList(),
    val uploadStatus: String? = null,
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
    val serverBaseUrl: String = "",
    val serverVerified: Boolean = false,
    val testedServerUrl: String = "",
    val launchAnimationEnabled: Boolean = true,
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
    /** Effective app appearance; reader paper receives this resolved value at runtime. */
    val isDark: Boolean get() = themeMode.resolve(systemDark)

    val isCloudSignedIn: Boolean
        get() = serverBaseUrl.isNotBlank() && authToken.isNotBlank()

    fun shouldMaskServer(address: String): Boolean {
        val candidate = DengyeApiClient.normalizeBaseUrl(address)
        return candidate.isNotBlank() && (candidate == testedServerUrl ||
            ((isCloudSignedIn || serverVerified) && candidate == DengyeApiClient.normalizeBaseUrl(serverBaseUrl)))
    }

    val currentUserInitial: String
        get() = currentDisplayName.trim().ifBlank { currentUsername.ifBlank { "灯" } }.take(1).uppercase(Locale.ROOT)

    val isCurrentUserAdmin: Boolean
        get() = isAdmin || (members.firstOrNull { it.isMe }?.isAdmin == true)
    val isCurrentUserSuperAdmin: Boolean
        get() = isSuperAdmin || members.firstOrNull { it.isMe }?.isSuperAdmin == true

    private fun ownsUpload(book: BookItem) = currentUserId.isNotBlank() && book.uploadedBy == currentUserId

    fun canEditBook(book: BookItem): Boolean = canAccess(book.id) && (book.isPrivateImport ||
        (isCloudSignedIn && book.isRemoteBook && (isCurrentUserSuperAdmin || ownsUpload(book))))

    // Editing metadata never grants permission to delete or feature a shared book.
    fun canManageBook(book: BookItem): Boolean = book.isRemoteBook && !book.isPrivateImport &&
        isCloudSignedIn && (isCurrentUserSuperAdmin || (isCurrentUserAdmin && ownsUpload(book)))

    val isWeReadConnected: Boolean
        get() = wereadApiKey.isNotBlank()

    val catalogBooks: List<BookItem>
        get() = books.filterNot { it.isPrivateImport || it.id in hiddenBookIds }

    internal fun canAccess(id: String) = id !in hiddenBookIds || shelfFilter == "hidden"

    val detailBook: BookItem?
        get() = detailBookId?.takeIf(::canAccess)?.let { id -> books.firstOrNull { it.id == id } }

    val activeReaderBook: BookItem?
        get() = activeReaderBookId?.takeIf(::canAccess)?.let { id -> books.firstOrNull { it.id == id } }

    internal val readingOwnerKey: String?
        get() = if (isCloudSignedIn) readingStatsOwnerKey(serverBaseUrl, currentUserId) else null

    internal fun statsOwnerForBook(book: BookItem): String? =
        if (book.isRemoteBook && !book.isPrivateImport) {
            readingOwnerKey?.takeIf { cloudShelfOwnerKey == it } ?: UNASSIGNED_REMOTE_STATS_OWNER
        } else null

    internal fun bookStatsOwnerKey(book: BookItem): String = statsOwnerForBook(book) ?: "device"

    /** Imported totals are a projection of actual shelf membership, not an
     * accumulated counter. Private shelf activity is excluded. The map
     * includes removed books so removal/re-add changes the total immediately,
     * even offline. */
    internal val profileShelfBooks: List<BookItem>
        get() = books.filter { it.inShelf && it.id !in hiddenBookIds }.distinctBy { it.id }

    private val hasCurrentProfileCloudSnapshot: Boolean
        get() = readingOwnerKey != null && profileCloudOwnerKey == readingOwnerKey &&
            cloudShelfOwnerKey == readingOwnerKey

    val profileCloudNotesPending: Boolean
        get() {
            val owner = readingOwnerKey ?: return false
            if (hiddenBookIds.isNotEmpty()) return profileCloudAnnotationFetchIncomplete
            if (profileCloudAnnotationReportOwner != owner || cloudShelfOwnerKey != owner) return false
            val scoped = profileCloudHistory.takeIf { profileCloudOwnerKey == owner }
            val knownUnderlines = ((scoped?.totalAnnotations ?: 0) - profileDeviceHistory.totalAnnotations).coerceAtLeast(0)
            val knownNotes = ((scoped?.totalNotes ?: 0) - profileDeviceHistory.totalNotes).coerceAtLeast(0)
            return profileCloudAnnotationFetchIncomplete ||
                (profileCloudReportedUnderlines?.let { it > knownUnderlines } ?: false) ||
                (profileCloudReportedUnderlines == null && (profileCloudReportedLegacyAnnotations ?: 0).toLong() >
                    knownUnderlines.toLong() + knownNotes.toLong()) ||
                (profileCloudReportedNotes ?: 0) > knownNotes
        }

    val readingHistory: ReadingHistory
        get() = if (hasCurrentProfileCloudSnapshot) profileCloudReadingHistory ?: profileDeviceReadingHistory
            else profileDeviceReadingHistory

    private fun profileBookTime(book: BookItem): BookReadingTime? =
        if (book.isRemoteBook && !book.isPrivateImport) {
            if (hasCurrentProfileCloudSnapshot) profileCloudBookTimes[book.id] else null
        } else profileDeviceBookTimes[book.id]

    val profileVerifiedImportedBookCount: Int
        get() = profileShelfBooks.count { (profileBookTime(it)?.wereadSeconds ?: 0L) > 0L }

    val profileStats: ProfileReadingStats
        get() {
            val history = if (hasCurrentProfileCloudSnapshot) profileCloudHistory ?: profileDeviceHistory else profileDeviceHistory
            // One WeRead edition may be linked to multiple local copies. Never
            // count the same known imported source twice. A missing ID cannot
            // establish identity: use the actual local book ID in that case.
            val importedByEdition = mutableMapOf<String, Long>()
            for (book in profileShelfBooks) {
                val time = profileBookTime(book)?.wereadSeconds?.coerceAtLeast(0L) ?: continue
                val edition = book.wereadBookId?.takeIf(String::isNotBlank)?.let { "weread:$it" } ?: "book:${book.id}"
                importedByEdition[edition] = maxOf(importedByEdition[edition] ?: 0L, time)
            }
            val imported = importedByEdition.values.fold(0L) { a, b -> a + b.coerceAtMost(Long.MAX_VALUE - a) }
            return history.copy(localSeconds = profileDeviceHistory.localSeconds,
                todayLocalSeconds = profileDeviceHistory.todayLocalSeconds, wereadSeconds = imported)
        }

    internal fun bookStatsReadyFor(book: BookItem): Boolean =
        activeBookStatBookId == book.id && activeBookStatOwnerKey == bookStatsOwnerKey(book)
}

class ReaderViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPreferences(application.applicationContext)
    val bookRepository = LocalBookRepository(application.applicationContext)
    private val annotationRepo = AnnotationRepository(application.applicationContext)

    // The launch decision must be available before Compose draws its first frame.
    private val launchPrefs = application.getSharedPreferences("reader_launch", android.content.Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(ReaderUiState(
        launchAnimationEnabled = launchPrefs.getBoolean("animation", true), systemDark =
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

    private data class BookStatScope(val bookId: String, val statsOwner: String? = null,
        val server: String = "", val account: String = "", val token: String = "") {
        val ownerKey: String get() = statsOwner ?: "device"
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
    private val cloudShelfRestore = Mutex()
    private val cloudShelfWrites = Mutex()
    private val cloudSyncMutex = Mutex()
    private val readingUploadMutex = Mutex()
    private val shelfVersions = mutableMapOf<String, Long>()
    private var shelfVersion = 0L
    // Preserve legacy unscoped downloaded metadata on disk, but do not show
    // another person's cloud shelf before authenticating an exact owner.
    private var legacyCloudBooks: List<BookItem> = emptyList()
    private val profileStatsRead = Mutex()
    private val privacyReady = CompletableDeferred<Unit>()
    private data class ProfileScope(val localIds: Set<String>, val sharedIds: Set<String>, val owner: String?, val hidden: Set<String>)
    private fun profileScope(state: ReaderUiState): ProfileScope = ProfileScope(
        state.books.filter { !it.isRemoteBook || it.isPrivateImport }.mapTo(hashSetOf()) { it.id },
        state.books.filter { it.isRemoteBook && !it.isPrivateImport }.mapTo(hashSetOf()) { it.id },
        state.readingOwnerKey, state.hiddenBookIds
    )
    private val pendingLegacyReviewProtection = mutableSetOf<String>()
    private val themeWrites = Mutex()
    private val readerTypographyWrites = Mutex()
    private var readerTypographyRevision = 0L
    private var highlightRevision = 0L
    private val highlightWrites = Mutex()
    private var lastStoredReaderTypography = ReaderTypographyConfig()
    private val cloudThemeWrites = Mutex()
    private val localRestore: Job

    private var cachedClientKey: String = ""
    private var cachedClientUrl: String = ""
    private var cachedClient: WeReadClient? = null
    private var weReadPickerGeneration = 0L
    private var weReadStoreSearchGeneration = 0L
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
        viewModelScope.launch {
            // A new catalogue/account or private import changes which exact
            // per-book records must be available. Shelf membership and hiding
            // themselves are projected synchronously by ReaderUiState.
            uiState.map(::profileScope).distinctUntilChanged().collect {
                try { refreshProfileStats() }
                catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { /* Keep the last verified local snapshot. */ }
            }
        }
        localRestore = viewModelScope.launch {
            val loaded = bookRepository.loadState()
            privacyReady.await()
            legacyCloudBooks = loaded.localBooks.filter { it.isRemoteBook && !it.isPrivateImport }
            progressMap.putAll(loaded.progressMap)
            metaOverrides.putAll(loaded.metaOverrides)
            if (loaded.localBooks.isNotEmpty() || loaded.progressMap.isNotEmpty() || loaded.metaOverrides.isNotEmpty()) {
                _uiState.update { state ->
                    val merged = (loaded.localBooks.filter { !it.isRemoteBook || it.isPrivateImport } + state.books)
                        .distinctBy { it.id }.map { b ->
                        val p = loaded.progressMap[b.id].takeUnless { b.isRemoteBook && !b.isPrivateImport }
                        val ov = loaded.metaOverrides[b.id].takeUnless { b.isRemoteBook && !b.isPrivateImport }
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
            uiState.map { it.readingOwnerKey }.distinctUntilChanged().collect { owner ->
                restoreCloudShelf(owner)
            }
        }
        viewModelScope.launch {
            prefs.prefsFlow.collect { stored ->
                val restoredTypography = stored.toReaderTypographyConfig()
                lastStoredReaderTypography = restoredTypography
                val nextOwner = if (stored.authToken.isNotBlank())
                    readingStatsOwnerKey(stored.serverBaseUrl, stored.currentUserId) else null
                _uiState.update { state ->
                    val changedOwner = state.cloudShelfOwnerKey != nextOwner
                    val changedPickerScope = state.readingOwnerKey != nextOwner ||
                        state.wereadApiKey != stored.wereadApiKey || state.wereadGatewayUrl != stored.wereadGatewayUrl
                    if (changedPickerScope) { weReadPickerGeneration++; weReadStoreSearchGeneration++ }
                    state.copy(
                        showWeReadImportSheet = if (changedPickerScope) false else state.showWeReadImportSheet,
                        wereadImportBookId = if (changedPickerScope) null else state.wereadImportBookId,
                        wereadShelfAll = if (changedPickerScope) emptyList() else state.wereadShelfAll,
                        wereadShelfCandidates = if (changedPickerScope) emptyList() else state.wereadShelfCandidates,
                        wereadStoreCandidates = if (changedPickerScope) emptyList() else state.wereadStoreCandidates,
                        isLoadingWeReadImport = if (changedPickerScope) false else state.isLoadingWeReadImport,
                        importingWeReadId = if (changedPickerScope) null else state.importingWeReadId,
                        wereadImportError = if (changedPickerScope) null else state.wereadImportError,
                        books = if (changedOwner) state.books.filter { !it.isRemoteBook || it.isPrivateImport } else state.books,
                        cloudShelfOwnerKey = if (changedOwner) null else state.cloudShelfOwnerKey,
                        pendingCloudShelfChanges = if (changedOwner) emptyMap() else state.pendingCloudShelfChanges,
                        activeBookAnnotations = if (state.readingOwnerKey != nextOwner) emptyList() else state.activeBookAnnotations,
                        isSyncingCloud = if (state.readingOwnerKey != nextOwner) false else state.isSyncingCloud,
                        themeMode = stored.themeMode,
                        accentLamp = stored.accent,
                        shelfViewMode = stored.shelfViewMode,
                        shelfColumns = stored.shelfColumns,
                        shelfVisibleRows = stored.shelfVisibleRows,
                        shelfSortBy = stored.shelfSortBy,
                        shelfHideHero = stored.shelfHideHero,
                        shelfHideCoreadBanner = stored.shelfHideCoreadBanner,
                        shelfHideCoverMeta = stored.shelfHideCoverMeta,
                        hiddenBookIds = if (privacyReady.isCompleted) state.hiddenBookIds else stored.hiddenBookIds,
                        shelfGroups = stored.shelfGroups,
                        bookShelfGroupMap = stored.bookShelfGroupMap,
                        defaultCoreadOn = stored.defaultCoreadOn,
                        isAdmin = stored.isAdmin,
                        isSuperAdmin = stored.isSuperAdmin,
                        // All reader-typography writes go through this VM. Once
                        // user edits begin, old/intermediate DataStore emissions
                        // must not roll back the optimistic current layout.
                        highlightPreferences = if (highlightRevision == 0L) stored.highlightPreferences else state.highlightPreferences,
                        readerTypography = if (readerTypographyRevision == 0L) restoredTypography else state.readerTypography,
                        members = state.members.map { m ->
                            if (m.isMe) {
                                m.copy(
                                    name = stored.currentDisplayName,
                                    initial = stored.currentDisplayName.trim().ifBlank { "D" }.take(1).uppercase(Locale.ROOT),
                                    motto = stored.currentMotto,
                                    username = stored.currentUsername,
                                    avatarUrl = stored.currentAvatarUrl.takeIf { it.isNotBlank() },
                                    localAvatarPath = stored.localAvatarPath.takeIf { it.isNotBlank() },
                                    isAdmin = stored.isAdmin,
                                    isSuperAdmin = stored.isSuperAdmin
                                )
                            } else m
                        },
                        wereadApiKey = stored.wereadApiKey,
                        wereadGatewayUrl = stored.wereadGatewayUrl,
                        wereadUserName = stored.wereadUserName,
                        wereadLastSyncLabel = stored.wereadLastSyncLabel,
                        serverBaseUrl = stored.serverBaseUrl,
                        serverVerified = stored.serverVerified,
                        authToken = stored.authToken,
                        currentUserId = stored.currentUserId,
                        currentUsername = stored.currentUsername,
                        currentDisplayName = stored.currentDisplayName,
                        currentMotto = stored.currentMotto,
                        currentAvatarUrl = stored.currentAvatarUrl,
                        localAvatarPath = stored.localAvatarPath
                    )
                }
                privacyReady.complete(Unit)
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
        val state = _uiState.value
        return if (book.isRemoteBook && !book.isPrivateImport &&
            state.readingOwnerKey != null && state.cloudShelfOwnerKey == state.readingOwnerKey) getCloudClient() else null
    }

    // Local marks still work during a private visit. Ordinary reconciliation
    // can resume only after the user explicitly restores the book.
    private fun activitySyncClient(bookId: String): DengyeApiClient? =
        if (bookId in _uiState.value.hiddenBookIds) null else cloudForBook(bookId)

    private fun cloudForRound(roundId: String): DengyeApiClient? =
        cloudForBook(_uiState.value.allCoReadRounds.firstOrNull { it.id == roundId }?.bookId)

    private fun handleCloudAuthErrorIf401(err: Throwable): Boolean {
        val apiErr = err as? DengyeApiException ?: return false
        if (apiErr.statusCode == 401) {
            viewModelScope.launch {
                prefs.clearAuthSession()
                prefs.setAdmin(false)
                prefs.setSuperAdmin(false)
                _uiState.update { it.copy(authToken = "", currentUserId = "",
                    isAdmin = false, isSuperAdmin = false) }
                showToast("云端登录已过期，请重新登录")
            }
            return true
        }
        return false
    }

    private suspend fun refreshProfileStats() = profileStatsRead.withLock {
        privacyReady.await()
        val snapshot = _uiState.value
        val scope = profileScope(snapshot)
        val localBooks = snapshot.books.filter { !it.isRemoteBook || it.isPrivateImport }
        val sharedBooks = snapshot.books.filter { it.isRemoteBook && !it.isPrivateImport }
        val deviceTimes = annotationRepo.loadShelfBookTimes(scope.localIds, emptySet(), null)
        val deviceHistory = annotationRepo.loadProfileStats(emptySet(), null, scope.hidden)
        val cloudHistory = scope.owner?.let { annotationRepo.loadProfileStats(emptySet(), it, scope.hidden) }
        val cloudTimes = scope.owner?.let { annotationRepo.loadShelfBookTimes(emptySet(), scope.sharedIds, it) }.orEmpty()
        val deviceReading = annotationRepo.loadReadingHistory(localBooks, emptyList(), null, excludedIds = scope.hidden)
        val cloudReading = scope.owner?.let { annotationRepo.loadReadingHistory(localBooks, sharedBooks, it, excludedIds = scope.hidden) }
        _uiState.update { state ->
            if (profileScope(state) != scope) state else state.copy(
                profileDeviceHistory = deviceHistory,
                profileDeviceBookTimes = deviceTimes,
                profileCloudHistory = cloudHistory,
                profileCloudBookTimes = cloudTimes,
                profileCloudOwnerKey = scope.owner,
                profileDeviceReadingHistory = deviceReading,
                profileCloudReadingHistory = cloudReading
            )
        }
    }

    fun openReadingHistoryScreen() {
        _uiState.update { it.copy(showReadingHistoryScreen = true, readingHistoryError = null) }
        refreshReadingHistory()
    }

    fun closeReadingHistoryScreen() {
        _uiState.update { it.copy(showReadingHistoryScreen = false) }
    }

    fun refreshReadingHistory() {
        if (_uiState.value.isLoadingReadingHistory) return
        _uiState.update { it.copy(isLoadingReadingHistory = true, readingHistoryError = null) }
        val origin = _uiState.value
        val owner = origin.readingOwnerKey?.takeIf { it == origin.cloudShelfOwnerKey }
        val cloud = if (owner != null) getCloudClient() else null
        viewModelScope.launch {
            try {
                refreshProfileStats()
                if (owner != null && cloud != null) {
                    val profile = cloud.fetchProfileStats()
                    profile.dailyHistory?.let { annotationRepo.cacheVerifiedCloudDailyHistory(owner, it) }
                    if (_uiState.value.readingOwnerKey == owner) refreshProfileStats()
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) {
                if (_uiState.value.readingOwnerKey == origin.readingOwnerKey)
                    _uiState.update { it.copy(readingHistoryError = "历史读时暂时无法更新，已保留已知记录") }
            } finally { _uiState.update { it.copy(isLoadingReadingHistory = false) } }
        }
    }

    private suspend fun refreshCoReadRounds() {
        val rounds = annotationRepo.getAllCoReadRounds()
        _uiState.update { it.copy(allCoReadRounds = rounds) }
    }

    private fun activeStatScope(state: ReaderUiState): BookStatScope? {
        val id = state.activeReaderBookId ?: state.detailBookId ?: return null
        val book = state.books.firstOrNull { it.id == id } ?: return null
        val statsOwner = state.statsOwnerForBook(book)
        return if (book.isRemoteBook && !book.isPrivateImport && state.readingOwnerKey != null)
            BookStatScope(id, statsOwner, state.serverBaseUrl, state.currentUserId, state.authToken)
        else BookStatScope(id, statsOwner)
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
            val local = try { annotationRepo.loadBookReadingStatSummary(bookId, target.statsOwner, _uiState.value.hiddenBookIds) }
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
            val cloud = activitySyncClient(bookId) ?: return@launch
            try {
                val remote = cloud.fetchBookReadingStats(bookId)
                target.statsOwner?.let { annotationRepo.cacheVerifiedCloudBookTimes(it, mapOf(bookId to remote)) }
                val verified = annotationRepo.loadBookReadingStatSummary(bookId, target.statsOwner, _uiState.value.hiddenBookIds)
                refreshProfileStats()
                if (current()) _uiState.update { state ->
                    state.copy(activeBookStatBookId = bookId, activeBookStatOwnerKey = target.ownerKey,
                        activeBookStatSummary = verified,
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
        val origin = _uiState.value
        val book = origin.books.firstOrNull { it.id == bookId } ?: return
        val owner = origin.statsOwnerForBook(book)
        val scopedOwner = owner?.takeIf { it != UNASSIGNED_REMOTE_STATS_OWNER }
        val cloud = activitySyncClient(bookId)
        refreshCoRead(bookId)
        fun currentScope(state: ReaderUiState): Boolean = state.books.firstOrNull { it.id == bookId }?.let {
            state.statsOwnerForBook(it) == owner && (state.activeReaderBookId == bookId || state.detailBookId == bookId)
        } == true
        viewModelScope.launch {
            try {
                val anns = annotationRepo.getAnnotationsForBook(bookId, owner)
                val bms = annotationRepo.getBookmarksForBook(bookId, scopedOwner)
                _uiState.update {
                    if (currentScope(it)) {
                        it.copy(
                            activeBookAnnotations = anns,
                            activeBookBookmarks = bms
                        )
                    } else it
                }
                if (cloud != null && owner != null && owner != UNASSIGNED_REMOTE_STATS_OWNER) {
                    // A prior upload/other device may have real personal notes
                    // even when this device only has a cached reading-time row.
                    // Never turn a malformed/empty remote reply into deletion.
                    try {
                        reconcileCloudAnnotations(bookId, owner, cloud)
                        val own = annotationRepo.getAnnotationsForBook(bookId, owner)
                        _uiState.update { state -> if (currentScope(state)) state.copy(activeBookAnnotations = own) else state }
                        refreshProfileStats()
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { /* Keep locally verified personal notes. */ }
                    try {
                        val mergedBms = reconcileCloudBookmarks(bookId, owner, cloud)
                        _uiState.update { state -> if (currentScope(state)) state.copy(activeBookBookmarks = mergedBms) else state }
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { /* Keep local bookmarks. */ }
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

    private var coReadFetch: Job? = null

    fun refreshCoRead(bookId: String) {
        val origin = _uiState.value
        val cloud = activitySyncClient(bookId)
        fun current(state: ReaderUiState) = state.readingOwnerKey == origin.readingOwnerKey &&
            state.cloudShelfOwnerKey == origin.cloudShelfOwnerKey &&
            (state.activeReaderBookId ?: state.detailBookId) == bookId &&
            (bookId in state.hiddenBookIds) == (bookId in origin.hiddenBookIds)
        if (!current(origin)) return
        coReadFetch?.cancel()
        coReadFetch = viewModelScope.launch {
            try {
                val localCoRead = annotationRepo.getCoReadAnnotationsForBook(bookId)
                if (cloud == null) {
                    _uiState.update { if (current(it)) it.copy(activeBookCoReadAnnotations = localCoRead) else it }
                    return@launch
                }
                val remoteItems = cloud.fetchCoRead(bookId).filter { it.bookId == bookId }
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
                suspend fun displayNotes() {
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
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    _uiState.update { if (current(it)) it.copy(activeBookCoReadAnnotations = merged) else it }
                }
                // A slow avatar download must not hold back the discussion.
                displayNotes()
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
                if (avMap.isNotEmpty()) displayNotes()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (current(_uiState.value)) showToast("共读想法加载失败，请重新打开共读层")
            }
        }
    }

    internal fun shareThought(mark: BookAnnotation, spoiler: Boolean) {
        val state = _uiState.value
        val bookId = mark.bookId
        val cloud = activitySyncClient(bookId)
        if (cloud == null || state.activeReaderBookId != bookId || !mark.isAnchored ||
            mark.quoteText.isBlank() || mark.noteText.isBlank() || mark.source != "LOCAL") {
            showToast("未分享，请在登录后打开公共书库的书籍")
            return
        }
        val owner = state.readingOwnerKey
        launchPreviewSensitiveWrite {
            try {
                cloud.createCoRead(bookId, mark.chapterIndex, mark.chapterTitle, mark.startOffset,
                    mark.endOffset, mark.quoteText, mark.noteText, spoiler)
                if (_uiState.value.readingOwnerKey == owner) {
                    showToast("已分享到共读")
                    refreshCoRead(bookId)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (_uiState.value.readingOwnerKey == owner) showToast("未能确认分享，请在共读列表核对后重试")
            }
        }
    }

    internal fun withdrawThought(bookId: String, id: String) {
        val state = _uiState.value
        if (state.activeReaderBookId != bookId || state.activeBookCoReadAnnotations.none {
                it.bookId == bookId && it.id == id && it.authorId == state.currentUserId
            }) return
        val client = activitySyncClient(bookId) ?: return
        launchPreviewSensitiveWrite {
            try {
                client.deleteCoRead(bookId, id)
                if (_uiState.value.readingOwnerKey == state.readingOwnerKey) {
                    coReadFetch?.takeIf { _uiState.value.activeReaderBookId == bookId }?.cancel()
                    _uiState.update { ui -> ui.copy(activeBookCoReadAnnotations =
                        ui.activeBookCoReadAnnotations.filterNot { it.bookId == bookId && it.id == id }) }
                    showToast("已撤回分享，个人笔记保留")
                    refreshCoRead(bookId)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                showToast("撤回失败，请刷新共读列表后重试")
            }
        }
    }

    fun addCoReadReply(bookId: String, annotationId: String, content: String) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        launchPreviewSensitiveWrite {
            activitySyncClient(bookId)?.let { client ->
                try {
                    client.createCoReadReply(annotationId, clean)
                    refreshCoRead(bookId)
                    showToast("已回复书友")
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    showToast("回复未能发送，请刷新共读列表后重试")
                }
                return@launchPreviewSensitiveWrite
            }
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
            showToast("已回复书友")
        }
    }

    fun deleteCoReadReply(bookId: String, replyId: String) {
        launchPreviewSensitiveWrite {
            try {
                val client = activitySyncClient(bookId)
                if (client != null) client.deleteCoReadReply(replyId)
                else annotationRepo.deleteCoReadReply(replyId)
                refreshCoRead(bookId)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                showToast("删除回复失败，请刷新共读列表后重试")
                return@launchPreviewSensitiveWrite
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
            themeWrites.isLocked || cloudThemeWrites.isLocked || readerTypographyWrites.isLocked || highlightWrites.isLocked

    /** Await existing operations only; timeout keeps the installer idle, not the reader. */
    internal suspend fun awaitPreviewLocalIdle(): Boolean = withTimeoutOrNull(5000L) {
        localRestore.join()
        while (previewLocalWritesPending()) delay(80L)
        true
    } ?: false

    private suspend fun persistAll() {
        localRestore.join()
        diskWrites.withLock { persistStateWhileLocked(_uiState.value) }
    }

    private suspend fun persistStateWhileLocked(state: ReaderUiState) {
        val local = state.books.filter { !it.isRemoteBook || it.isPrivateImport }
        val localIds = local.mapTo(hashSetOf()) { it.id }
        // Unattributed historical cached rows are archived in the existing index
        // until a verified source can re-import them. Never overwrite owner A's
        // scoped catalogue with owner B's books or with signed-out state.
        bookRepository.saveState(local + legacyCloudBooks, progressMap.filterKeys { it in localIds }, metaOverrides.toMap())
        state.cloudShelfOwnerKey?.takeIf { it == state.readingOwnerKey }?.let { owner ->
            val dirtyProgress = progressMap.filter { (id, p) ->
                val book = state.books.firstOrNull { it.id == id }
                p.updatedAt > 0L && book != null && book.isRemoteBook && !book.isPrivateImport &&
                    book.progressUpdatedAt <= p.updatedAt
            }
            bookRepository.saveCloudShelfSnapshot(owner, CloudShelfSnapshot(
                state.books.filter { it.isRemoteBook && !it.isPrivateImport }, state.pendingCloudShelfChanges, dirtyProgress))
        }
    }

    private suspend fun restoreCloudShelf(owner: String?) = cloudShelfRestore.withLock {
        if (_uiState.value.readingOwnerKey != owner) return@withLock
        if (_uiState.value.cloudShelfOwnerKey == owner) return@withLock
        val previousRemoteIds = _uiState.value.books.filter { it.isRemoteBook && !it.isPrivateImport }.map { it.id }
        progressMap.keys.retainAll { it !in previousRemoteIds }
        _uiState.update { state ->
            if (state.readingOwnerKey != owner) state else state.copy(
                books = state.books.filter { !it.isRemoteBook || it.isPrivateImport },
                cloudShelfOwnerKey = null, pendingCloudShelfChanges = emptyMap())
        }
        if (owner == null) return@withLock
        val cached = bookRepository.loadCloudShelfSnapshot(owner)
        progressMap.putAll(cached.dirtyProgress)
        _uiState.update { state ->
            if (state.readingOwnerKey != owner || state.cloudShelfOwnerKey == owner) state else {
                val local = state.books.filter { !it.isRemoteBook || it.isPrivateImport }
                val localIds = local.mapTo(hashSetOf()) { it.id }
                val restored = cached.books.filterNot { it.id in localIds }.map { book ->
                    val dirty = cached.dirtyProgress[book.id]
                    if (dirty != null) book.copy(currentChapter = dirty.chapterIndex,
                        currentCharOffset = dirty.charOffset, progress = dirty.progressPercent,
                        lastRead = dirty.lastReadText, progressUpdatedAt = dirty.updatedAt) else book
                }
                state.copy(books = local + restored,
                    cloudShelfOwnerKey = owner, pendingCloudShelfChanges = cached.pending)
            }
        }
    }

    private suspend fun pushDirtyProgress(owner: String, client: DengyeApiClient) {
        val candidates = progressMap.toMap().filter { (id, p) ->
            val book = _uiState.value.books.firstOrNull { it.id == id }
            book != null && book.isRemoteBook && !book.isPrivateImport && p.updatedAt > 0L &&
                p.updatedAt > book.progressUpdatedAt
        }
        for ((id, p) in candidates) {
            if (_uiState.value.readingOwnerKey != owner) return
            if (id in _uiState.value.hiddenBookIds) continue
            val book = _uiState.value.books.firstOrNull { it.id == id } ?: continue
            try {
                client.updateProgress(id, p.chapterIndex, p.charOffset, p.progressPercent, updatedAt = p.updatedAt)
                _uiState.update { s -> s.copy(books = s.books.map { b ->
                    if (b.id == id && progressMap[id]?.updatedAt == p.updatedAt)
                        b.copy(progressUpdatedAt = p.updatedAt) else b
                }) }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { /* Kept in the owner-scoped shelf snapshot. */ }
        }
    }

    private suspend fun flushPendingReadingUploads(owner: String, client: DengyeApiClient) {
        if (owner.isBlank() || owner == UNASSIGNED_REMOTE_STATS_OWNER) return
        readingUploadMutex.withLock {
            while (_uiState.value.readingOwnerKey == owner && _uiState.value.authToken.isNotBlank()) {
                val batch = annotationRepo.pendingReadingUploads(owner, 200)
                if (batch.isEmpty()) break
                val acked = mutableListOf<String>()
                var shouldStop = false
                for (item in batch) {
                    if (item.bookId in _uiState.value.hiddenBookIds) continue
                    if (_uiState.value.readingOwnerKey != owner) { shouldStop = true; break }
                    try {
                        client.recordReadingStats(
                            bookId = item.bookId,
                            readerDeltaSeconds = item.seconds,
                            dateKey = item.dateKey,
                            operationId = item.operationId
                        )
                        acked.add(item.operationId)
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (err: Exception) {
                        handleCloudAuthErrorIf401(err)
                        // 404 (book removed) or 4xx (invalid) must not stall later
                        // batches forever. Only network/5xx leave the row queued.
                        val status = (err as? DengyeApiException)?.statusCode
                        if (status != null && status in 400..499) acked.add(item.operationId)
                        else { shouldStop = true; break }
                    }
                }
                annotationRepo.acknowledgeReadingUploads(acked)
                if (shouldStop || acked.size < batch.size) break
            }
        }
    }

    /** Bidirectional owner-scoped merge. Local edits newer than the server are
     * pushed, tombstones are deleted remotely, and verified server rows are
     * cached locally. Never passes replaceWeRead=true here. */
    private suspend fun reconcileCloudAnnotations(
        bookId: String,
        owner: String,
        cloud: DengyeApiClient
    ) {
        if (bookId in _uiState.value.hiddenBookIds) return
        val remote = cloud.fetchAnnotations(bookId)
        val remoteById = remote.associateBy { it.id }
        annotationRepo.cacheVerifiedCloudAnnotations(owner, bookId, remote)
        val merged = annotationRepo.getAnnotationsForBook(bookId, owner).associateBy { it.id }
        val tombstones = annotationRepo.annotationTombstones(owner, bookId)
        val deletedSynced = mutableListOf<String>()
        for (id in tombstones) {
            try {
                cloud.deleteAnnotation(bookId, id)
                deletedSynced.add(id)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { /* Keep tombstone for the next sync. */ }
        }
        annotationRepo.clearAnnotationTombstones(owner, bookId, deletedSynced)
        val toPush = merged.values.filter { local ->
            val r = remoteById[local.id]
            local.id !in tombstones && (r == null || local.updatedAt > r.updatedAt)
        }
        if (toPush.isNotEmpty() && bookId !in _uiState.value.hiddenBookIds) {
            cloud.upsertAnnotations(bookId, toPush, replaceWeRead = false)
            annotationRepo.cacheVerifiedCloudAnnotations(owner, bookId, cloud.fetchAnnotations(bookId))
        }
        updateOwnAnnotationsIfCurrent(bookId, owner, annotationRepo.getAnnotationsForBook(bookId, owner))
    }

    private suspend fun reconcileCloudBookmarks(
        bookId: String,
        owner: String,
        cloud: DengyeApiClient
    ): List<BookBookmark> {
        if (bookId in _uiState.value.hiddenBookIds) return annotationRepo.getBookmarksForBook(bookId, owner)
        val remote = cloud.fetchBookmarks(bookId)
        val (missingRemote, _) = annotationRepo.reconcileCloudBookmarks(bookId, owner, remote)
        for (bm in missingRemote) {
            try { cloud.createBookmark(bm) } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { /* Kept locally for the next sync. */ }
        }
        return annotationRepo.getBookmarksForBook(bookId, owner)
    }

    private fun updateShelfMembership(changes: Map<String, Boolean>) {
        if (changes.isEmpty()) return
        changes.keys.forEach { shelfVersions[it] = ++shelfVersion }
        _uiState.update { state ->
            val pending = if (state.readingOwnerKey != null && state.cloudShelfOwnerKey == state.readingOwnerKey)
                changes.filterKeys { id -> state.books.any { it.id == id && it.isRemoteBook && !it.isPrivateImport } }
                else emptyMap()
            state.copy(books = state.books.map { book -> changes[book.id]?.let { book.copy(inShelf = it) } ?: book },
                pendingCloudShelfChanges = state.pendingCloudShelfChanges + pending)
        }
    }

    private suspend fun flushPendingShelfChanges() = cloudShelfWrites.withLock {
        val origin = _uiState.value
        val owner = origin.readingOwnerKey ?: return@withLock
        if (origin.cloudShelfOwnerKey != owner) return@withLock
        val cloud = getCloudClient() ?: return@withLock
        val pending = origin.pendingCloudShelfChanges
        if (pending.isEmpty()) return@withLock
        for ((id, value) in pending) {
            if (_uiState.value.readingOwnerKey != owner ||
                _uiState.value.pendingCloudShelfChanges[id] != value) continue
            val version = shelfVersions[id]
            try {
                cloud.updateShelf(id, value)
                _uiState.update { state ->
                    if (state.readingOwnerKey == owner && state.pendingCloudShelfChanges[id] == value &&
                        shelfVersions[id] == version)
                        state.copy(pendingCloudShelfChanges = state.pendingCloudShelfChanges - id)
                    else state
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { /* Persisted intent retries on the next actual sync. */ }
        }
        persistAll()
    }

    fun upsertAnnotation(annotation: BookAnnotation) {
        val state = _uiState.value
        val book = state.books.firstOrNull { it.id == annotation.bookId } ?: return
        val owner = state.statsOwnerForBook(book)
        val cloud = activitySyncClient(book.id)
        launchPreviewSensitiveWrite {
            annotationRepo.upsertAnnotation(annotation, owner)
            val anns = annotationRepo.getAnnotationsForBook(book.id, owner)
            updateOwnAnnotationsIfCurrent(book.id, owner, anns)
            refreshProfileStats()
            if (owner == _uiState.value.readingOwnerKey && owner == _uiState.value.cloudShelfOwnerKey)
            cloud?.let { c -> runCatching { c.upsertAnnotations(book.id, listOf(annotation)) } }
        }
    }

    fun deleteAnnotation(bookId: String, id: String) {
        val state = _uiState.value
        val book = state.books.firstOrNull { it.id == bookId } ?: return
        val owner = state.statsOwnerForBook(book)
        val cloud = activitySyncClient(bookId)
        launchPreviewSensitiveWrite {
            annotationRepo.deleteAnnotation(id, owner, bookId)
            val anns = annotationRepo.getAnnotationsForBook(bookId, owner)
            updateOwnAnnotationsIfCurrent(bookId, owner, anns)
            refreshProfileStats()
            if (owner == _uiState.value.readingOwnerKey && owner == _uiState.value.cloudShelfOwnerKey)
                cloud?.let { runCatching { it.deleteAnnotation(bookId, id) } }
            // Non-acknowledged remote rows remain on server and are cleaned up
            // by the tombstone reconciler on the next successful sync.
            showToast("已删除划线")
        }
    }

    private fun updateOwnAnnotationsIfCurrent(bookId: String, owner: String?, annotations: List<BookAnnotation>) {
        _uiState.update { state ->
            val book = state.books.firstOrNull { it.id == bookId }
            if (book != null && state.statsOwnerForBook(book) == owner &&
                (state.activeReaderBookId == bookId || state.detailBookId == bookId))
                state.copy(activeBookAnnotations = annotations) else state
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
                it.bookId == bookId && it.chapterIndex == chapterIndex && kotlin.math.abs(it.charOffset - charOffset) <= 180
            }
            val owner = _uiState.value.books.firstOrNull { it.id == bookId }
                ?.let { _uiState.value.statsOwnerForBook(it) }?.takeIf { it != UNASSIGNED_REMOTE_STATS_OWNER }
            if (existing != null) {
                annotationRepo.deleteBookmark(existing.id, owner, bookId)
                activitySyncClient(bookId)?.let { client ->
                    runCatching { client.deleteBookmark(bookId, existing.id) }.onFailure {
                        handleCloudAuthErrorIf401(it)
                    }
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
                annotationRepo.addBookmark(bm, owner)
                activitySyncClient(bookId)?.let { client ->
                    runCatching { client.createBookmark(bm) }.onFailure { handleCloudAuthErrorIf401(it) }
                }
                showToast("已添加书签")
            }
            val bms = annotationRepo.getBookmarksForBook(bookId, owner)
            _uiState.update { it.copy(activeBookBookmarks = bms) }
        }
    }

    fun deleteBookmark(bookId: String, id: String) {
        launchPreviewSensitiveWrite {
            val owner = _uiState.value.books.firstOrNull { it.id == bookId }
                ?.let { _uiState.value.statsOwnerForBook(it) }?.takeIf { it != UNASSIGNED_REMOTE_STATS_OWNER }
            annotationRepo.deleteBookmark(id, owner, bookId)
            val bms = annotationRepo.getBookmarksForBook(bookId, owner)
            _uiState.update { it.copy(activeBookBookmarks = bms) }
            activitySyncClient(bookId)?.let { client ->
                runCatching { client.deleteBookmark(bookId, id) }.onFailure { handleCloudAuthErrorIf401(it) }
            }
            showToast("已删除书签")
        }
    }

    fun recordReadingSeconds(bookId: String, seconds: Int) {
        val origin = _uiState.value
        val book = origin.books.firstOrNull { it.id == bookId }
        // The final reader disposal may occur after the book was removed from
        // the active catalogue. Device lifetime must not disappear with it.
        val owner = if (book == null) UNASSIGNED_REMOTE_STATS_OWNER else origin.statsOwnerForBook(book)
        recordReadingSeconds(bookId, seconds, owner)
    }

    internal fun recordReadingSeconds(bookId: String, seconds: Int, owner: String?, dateKey: String = readingDateKey()) {
        if (seconds <= 0 || bookId in _uiState.value.hiddenBookIds) return
        if (!isReadingDateKey(dateKey)) {
            showToast("本次读时日期无效，未保存")
            return
        }
        val origin = _uiState.value
        val book = origin.books.firstOrNull { it.id == bookId }
        val client = if (owner != null && owner != UNASSIGNED_REMOTE_STATS_OWNER &&
            owner == origin.readingOwnerKey && owner == origin.cloudShelfOwnerKey &&
            book != null && origin.statsOwnerForBook(book) == owner) cloudForBook(bookId) else null
        launchPreviewSensitiveWrite {
            try {
                val exactBook = book?.takeIf { origin.statsOwnerForBook(it) == owner }
                annotationRepo.recordReadingSeconds(bookId, seconds, owner,
                    bookTitle = exactBook?.title, dateKey = dateKey, bookAuthor = exactBook?.author)
                refreshProfileStats()
                val statScope = activeStatScope(_uiState.value)
                if (statScope?.bookId == bookId && statScope.statsOwner == owner) {
                    val summary = annotationRepo.loadBookReadingStatSummary(bookId, owner, _uiState.value.hiddenBookIds)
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
                if (owner != null && _uiState.value.readingOwnerKey == owner && _uiState.value.cloudShelfOwnerKey == owner)
                    client?.let { flushPendingReadingUploads(owner, it) }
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
        if (tab != AppTab.SHELF) lockHiddenShelf()
        cancelPendingReaderOpen()
        _uiState.update { it.copy(activeTab = tab, detailBookId = null) }
    }

    fun openDetail(bookId: String) {
        if (!_uiState.value.canAccess(bookId)) return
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

    fun openReader(bookId: String, chapterIndex: Int? = null, charOffset: Int = 0) {
        val session = _uiState.value
        val book = session.books.firstOrNull { it.id == bookId } ?: return
        if (!session.canAccess(bookId) || session.preparingReaderBookId == bookId) return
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
                if (!current.canAccess(bookId) || readerOpenGeneration != generation || current.preparingReaderBookId != bookId || current.books.none { it.id == bookId } ||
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
                        activeReaderChapterIndex = chapterIndex, activeReaderOffset = charOffset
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

    fun setHighlightPreferences(style: HighlightStyle?, color: HighlightColor?) {
        val current = _uiState.value.highlightPreferences
        val next = HighlightPreferences(style ?: current.style, color ?: current.color)
        if (next == current) return
        val revision = ++highlightRevision
        _uiState.update { it.copy(highlightPreferences = next) }
        launchPreviewSensitiveWrite {
            try {
                highlightWrites.withLock {
                    if (revision == highlightRevision) prefs.saveHighlightPreferences(next)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (revision == highlightRevision) showToast("划线偏好暂未保存，请重试")
            }
        }
    }

    fun updateReaderTypography(config: ReaderTypographyConfig) {
        // The reader receives the current resolved App theme as transient input.
        // Only paper preferences and typography belong in the durable config.
        val saved = config.copy(appAppearanceDark = null,
            letterSpacingEm = config.effectiveLetterSpacingEm)
        if (saved == _uiState.value.readerTypography) return
        val revision = ++readerTypographyRevision
        _uiState.update { it.copy(readerTypography = saved) }
        launchPreviewSensitiveWrite {
            try {
                readerTypographyWrites.withLock {
                    // A superseded queued write cannot overwrite a newer edit.
                    if (revision == readerTypographyRevision) {
                        val removed = lastStoredReaderTypography.importedFonts.keys - saved.importedFonts.keys
                        prefs.saveReaderTypography(saved)
                        lastStoredReaderTypography = saved
                        removed.forEach { bookRepository.deleteImportedFont(it) }
                    }
                }
                // Keep cloud backup roughly in step with local edits so a new
                // phone or re-login restores the same reader appearance.
                delay(1200L)
                val cloud = getCloudClient()
                if (cloud != null && revision == readerTypographyRevision) {
                    runCatching { cloud.updateProfile(readerPrefs = saved.toJson()) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (revision == readerTypographyRevision) {
                    _uiState.update { it.copy(readerTypography = lastStoredReaderTypography) }
                    showToast("排版设置暂未保存，请重试")
                }
            }
        }
    }

    fun importCustomReaderBackground(uri: Uri) {
        showToast("正在导入背景图片…")
        viewModelScope.launch {
            bookRepository.importCustomBackgroundImage(uri)
                .onSuccess { path ->
                    val next = _uiState.value.readerTypography.copy(customBgImagePath = path)
                    updateReaderTypography(next)
                    showToast("已应用自定义背景图")
                }
                .onFailure { err ->
                    showToast("背景导入失败：${err.message ?: "请重试"}")
                }
        }
    }

    fun importCustomReaderFonts(uris: List<Uri>, forTitle: Boolean = false) {
        showToast("正在导入自定义字体…")
        viewModelScope.launch {
            val selected = uris.distinct()
            val added = selected.mapNotNull { bookRepository.importCustomFontFile(it).getOrNull() }
            if (added.isEmpty()) {
                showToast("导入失败，请选择有效的 TTF、OTF 或 TTC 字体")
                return@launch
            }
            val current = _uiState.value.readerTypography
            val next = current.copy(importedFonts = current.importedFonts + added)
            updateReaderTypography(next.selectImportedFont(added.last().first, forTitle))
            val failed = selected.size - added.size
            showToast(if (failed > 0) "已导入 ${added.size} 款字体，$failed 个文件失败"
                else "已导入 ${added.size} 款字体")
        }
    }

    fun setShowStartCoReadSheet(show: Boolean) {
        _uiState.update { it.copy(showStartCoReadSheet = show) }
    }

    fun createCoReadRound(bookId: String, title: String) {
        val book = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        val isRemote = book.isRemoteBook && !book.isPrivateImport
        val meName = _uiState.value.currentDisplayName
        val meInitial = _uiState.value.currentUserInitial
        viewModelScope.launch {
            val cloud = cloudForBook(bookId)
            val round: CoReadRound? = if (cloud != null) {
                try {
                    mapServerRound(cloud.createCoReadRound(bookId, title))
                } catch (cancel: CancellationException) { throw cancel }
                catch (err: Exception) {
                    if (!handleCloudAuthErrorIf401(err)) showToast("发起共读失败：${err.message ?: "请检查网络"}")
                    return@launch
                }
            } else if (isRemote) {
                showToast("发起共读需要先登录云端书房")
                return@launch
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
                try {
                    cloud.joinCoReadRound(roundId)
                    syncRoundsFromCloud(cloud)
                } catch (cancel: CancellationException) { throw cancel }
                catch (err: Exception) {
                    if (!handleCloudAuthErrorIf401(err)) showToast("加入失败：${err.message ?: "请检查网络"}")
                    return@launch
                }
            } else if (book?.isRemoteBook == true && !book.isPrivateImport) {
                showToast("加入共读需要先登录云端书房")
                return@launch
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
            val book = _uiState.value.allCoReadRounds.firstOrNull { it.id == roundId }
                ?.let { r -> _uiState.value.books.firstOrNull { it.id == r.bookId } }
            if (cloud != null) {
                try {
                    cloud.leaveCoReadRound(roundId)
                    syncRoundsFromCloud(cloud)
                } catch (cancel: CancellationException) { throw cancel }
                catch (err: Exception) {
                    if (!handleCloudAuthErrorIf401(err)) showToast("退出失败：${err.message ?: "请检查网络"}")
                    return@launch
                }
            } else if (book?.isRemoteBook == true && !book.isPrivateImport) {
                showToast("退出共读需要先登录云端书房")
                return@launch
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
            val book = _uiState.value.allCoReadRounds.firstOrNull { it.id == roundId }
                ?.let { r -> _uiState.value.books.firstOrNull { it.id == r.bookId } }
            if (cloud != null) {
                try {
                    cloud.finishCoReadRound(roundId)
                    syncRoundsFromCloud(cloud)
                } catch (cancel: CancellationException) { throw cancel }
                catch (err: Exception) {
                    if (!handleCloudAuthErrorIf401(err)) showToast("结营失败：${err.message ?: "请检查网络"}")
                    return@launch
                }
            } else if (book?.isRemoteBook == true && !book.isPrivateImport) {
                showToast("结营需要先登录云端书房")
                return@launch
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
        if (!_uiState.value.canAccess(bookId)) return
        val hiding = bookId !in current
        val next = if (hiding) current + bookId else current - bookId
        if (hiding) cancelPendingReaderOpen()
        _uiState.update { it.copy(hiddenBookIds = next,
            detailBookId = it.detailBookId?.takeUnless { id -> hiding && id == bookId },
            shelfImportFeedback = null, shelfImportedBookId = null,
            profileDeviceReadingHistory = ReadingHistory(), profileCloudReadingHistory = null) }
        viewModelScope.launch {
            prefs.setHiddenBookIds(next)
        }
        showToast(
            if (hiding) "已隐藏，阅读时长和记录将不计入统计"
            else "已恢复显示《${target.title}》"
        )
    }

    // ==================== 书架多选管理 / 自定义分组 / 批量隐藏与删除 ====================

    fun enterShelfManageMode(initialBookId: String? = null) {
        if (initialBookId != null && !_uiState.value.canAccess(initialBookId)) return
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
        if (!_uiState.value.canAccess(bookId)) return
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
        if (visibleIds.isEmpty() || visibleIds.any { !_uiState.value.canAccess(it) }) return
        _uiState.update { state ->
            val allSelected = visibleIds.all { it in state.selectedShelfBookIds }
            state.copy(
                selectedShelfBookIds = if (allSelected) state.selectedShelfBookIds - visibleIds.toSet()
                    else state.selectedShelfBookIds + visibleIds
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
        if (!hide && _uiState.value.shelfFilter != "hidden") return
        val selected = _uiState.value.selectedShelfBookIds
        if (selected.isEmpty()) return
        val nextHidden = if (hide) _uiState.value.hiddenBookIds + selected else _uiState.value.hiddenBookIds - selected
        _uiState.update {
            it.copy(
                hiddenBookIds = nextHidden,
                profileDeviceReadingHistory = ReadingHistory(), profileCloudReadingHistory = null,
                shelfImportFeedback = null, shelfImportedBookId = null,
                isManagingShelf = false,
                selectedShelfBookIds = emptySet(),
                shelfFilter = if (!hide && nextHidden.isEmpty() && it.shelfFilter == "hidden") "all" else it.shelfFilter
            )
        }
        viewModelScope.launch { prefs.setHiddenBookIds(nextHidden) }
        showToast(
            if (hide) "已隐藏 ${selected.size} 本书，阅读时长和记录将不计入统计"
            else "已恢复显示 ${selected.size} 本书"
        )
    }

    fun removeSelectedFromShelf() {
        val selected = _uiState.value.selectedShelfBookIds
        if (selected.isEmpty()) return
        val nextHidden = _uiState.value.hiddenBookIds - selected
        val nextMap = _uiState.value.bookShelfGroupMap - selected
        val groups = _uiState.value.shelfGroups
        updateShelfMembership(selected.associateWith { false })
        _uiState.update { state ->
            state.copy(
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
            flushPendingShelfChanges()
        }
        showToast("已将 ${selected.size} 本书移出书架")
    }

    fun deleteSelectedShelfBooks() {
        val selected = _uiState.value.selectedShelfBookIds.toList()
        if (selected.isEmpty()) return
        val targets = _uiState.value.books.filter { it.id in selected }
        viewModelScope.launch {
            val cloud = getCloudClient()
            val actuallyRemovedIds = mutableSetOf<String>()
            val removedFromShelfOnly = mutableSetOf<String>()

            for (book in targets) {
                if (book.isRemoteBook && cloud != null && _uiState.value.canManageBook(book)) {
                    if (!runCatching { cloud.deleteBook(book.id) }.isSuccess) { removedFromShelfOnly.add(book.id); continue }
                    bookRepository.deleteLocalBookFiles(book.id)
                    annotationRepo.deleteAllDataForBook(book.id)
                    progressMap.remove(book.id)
                    metaOverrides.remove(book.id)
                    actuallyRemovedIds.add(book.id)
                } else if (book.isRemoteBook) {
                    bookRepository.deleteLocalBookFiles(book.id)
                    removedFromShelfOnly.add(book.id)
                } else {
                    if (book.isPrivateImport) book.contentSha256?.let { sha ->
                        annotationRepo.archivePrivateImportReadingTime(sha, book.id, book.wereadBookId)
                    }
                    bookRepository.deleteLocalBookFiles(book.id)
                    annotationRepo.deleteAllDataForBook(book.id)
                    progressMap.remove(book.id)
                    metaOverrides.remove(book.id)
                    actuallyRemovedIds.add(book.id)
                }
            }

            updateShelfMembership(removedFromShelfOnly.associateWith { false })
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
            flushPendingShelfChanges()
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
        val hidden = bookId in _uiState.value.hiddenBookIds
        val existing = _uiState.value.books.first { it.id == bookId }
        val label = if (hidden) existing.lastRead else bookRepository.formatNowLabel()
        val now = if (hidden) 0L else System.currentTimeMillis()
        progressMap[bookId] = SavedBookProgress(chapterIndex, charOffset, percent, label, now)
        _uiState.update { state ->
            state.copy(
                books = state.books.map { b ->
                    if (b.id == bookId) {
                        b.copy(
                            currentChapter = chapterIndex,
                            currentCharOffset = charOffset,
                            progress = percent,
                            lastRead = label,
                            progressUpdatedAt = if (hidden) b.progressUpdatedAt else now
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
            if (hidden || bookId in _uiState.value.hiddenBookIds) return@launch
            cloudForBook(bookId)?.let { client ->
                runCatching {
                    val ts = progressMap[bookId]?.updatedAt ?: now
                    client.updateProgress(bookId, chapterIndex, charOffset, percent, updatedAt = ts)
                    if (progressMap[bookId]?.updatedAt == ts) {
                        _uiState.update { s -> s.copy(books = s.books.map { b ->
                            if (b.id == bookId) b.copy(progressUpdatedAt = ts) else b
                        }) }
                    }
                }.onFailure { handleCloudAuthErrorIf401(it) }
            }
        }
    }

    fun clearShelfImportFeedback() {
        _uiState.update { it.copy(shelfImportFeedback = null, shelfImportedBookId = null, shelfImportFailed = false) }
    }

    fun importLocalBookFromUri(uri: Uri, openImmediately: Boolean = false) =
        importLocalBooks(listOf(uri), openImmediately)

    fun importLocalBooks(uris: List<Uri>, openImmediately: Boolean = false) {
        val files = uris.distinct()
        if (_uiState.value.isImportingBook || files.isEmpty()) return
        val batch = files.size > 1
        _uiState.update { it.copy(isImportingBook = true, shelfImportFeedback = null,
            shelfImportedBookId = null, shelfImportFailed = false) }
        if (openImmediately) showToast("正在读取本地电子书…")
        viewModelScope.launch {
            try {
                localRestore.join()
                var added = 0
                var existing = 0
                var skipped = 0
                val failures = mutableListOf<String>()
                for ((index, uri) in files.withIndex()) {
                    if (batch) _uiState.update {
                        it.copy(shelfImportFeedback = "正在导入第 ${index + 1} / ${files.size} 本…")
                    }
                    try {
                        val result = importPrivateBook(uri)
                        if (result == null) {
                            skipped++
                            if (!batch) showToast("请先在「已隐藏」中解锁并打开")
                            continue
                        }
                        val (book, duplicate) = result
                        if (duplicate) existing++ else added++
                        if (batch) continue
                        val message = if (duplicate) "《${book.title}》已在本机书架，阅读进度已保留"
                            else "《${book.title}》已加入书架，仅保存在本机"
                        if (openImmediately) {
                            openReader(book.id)
                            showToast(message)
                        } else _uiState.update { it.copy(shelfImportFeedback = message, shelfImportedBookId = book.id) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (err: Exception) {
                        val reason = importFailureReason(err)
                        if (batch) {
                            val name = bookRepository.fileLabel(uri)
                            failures.add("$name（$reason）")
                        } else {
                            val message = "导入失败：$reason"
                            _uiState.update { it.copy(shelfImportFeedback = message, shelfImportFailed = true) }
                            if (openImmediately) showToast(message)
                        }
                    }
                }
                if (batch) {
                    val message = buildString {
                        append("已导入 $added 本")
                        if (existing > 0) append("，已有 $existing 本")
                        if (skipped > 0) append("，跳过 $skipped 本")
                        if (failures.isNotEmpty()) {
                            append("，失败 ${failures.size} 本\n")
                            append(failures.joinToString("\n", limit = 4, truncated = "…"))
                        }
                    }
                    _uiState.update { it.copy(shelfImportFeedback = message, shelfImportFailed = failures.isNotEmpty()) }
                }
            } finally {
                _uiState.update { it.copy(isImportingBook = false) }
            }
        }
    }

    private fun importFailureReason(err: Exception): String = when (err) {
        is java.util.zip.ZipException -> "这不是可读取的压缩电子书或文档文件"
        is SecurityException, is java.io.FileNotFoundException -> "无法读取所选文件，请重新选择"
        else -> err.message ?: "不支持的电子书"
    }

    private suspend fun importPrivateBook(uri: Uri): Pair<BookItem, Boolean>? {
        val snapshot = _uiState.value.books
        var incoming = bookRepository.importPrivateFromUri(uri, snapshot).getOrThrow()
        if (incoming.id in _uiState.value.hiddenBookIds) {
            return null
        }
        val duplicate = snapshot.any { it.id == incoming.id }
        try {
            // A byte-identical reimport after permanent deletion receives
            // a fresh book ID, but can recover a prior verified imported
            // lifetime receipt. Never restore deleted annotations/progress.
            if (!duplicate) incoming.contentSha256?.let { sha ->
                annotationRepo.restorePrivateImportReadingTime(sha, incoming.id)?.let { sourceId ->
                    incoming = incoming.copy(wereadBookId = sourceId)
                }
            }
            diskWrites.withLock {
                fun merge(books: List<BookItem>): List<BookItem> {
                    val latest = books.firstOrNull { it.id == incoming.id }
                    check(!duplicate || latest != null) { "原有副本已被移除，请重新导入" }
                    // Reimporting must not reset a bookmark/position edited while the file was read.
                    val book = latest?.copy(inShelf = true, contentSha256 = incoming.contentSha256) ?: incoming
                    return listOf(book) + books.filterNot { it.id == incoming.id }
                }
                persistStateWhileLocked(_uiState.value.copy(books = merge(_uiState.value.books)))
                _uiState.update { it.copy(books = merge(it.books), shelfFilter = "all") }
            }
        } catch (err: Exception) {
            if (!duplicate) bookRepository.deleteLocalBookFiles(incoming.id)
            throw err
        }
        return incoming to duplicate
    }

    fun stageUploadFiles(uris: List<Uri>) {
        val files = uris.distinct()
        if (files.isEmpty() || _uiState.value.isPublishingBook) return
        if (files.size == 1) return stageUploadFile(files.single())
        clearStagedUpload()
        _uiState.update { it.copy(uploadStatus = "正在读取 ${files.size} 个文件名…") }
        uploadInspection = viewModelScope.launch {
            val batch = files.map { UploadFile(it, bookRepository.fileLabel(it)) }
            _uiState.update { state -> if (!state.showUploadSheet) state else state.copy(uploadBatch = batch, uploadStatus = null) }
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
                val message = "解析失败：${err.message ?: "文件损坏"}"
                _uiState.update { it.copy(uploadStatus = message) }
                showToast(message)
            }
        }
    }

    fun clearStagedUpload() {
        if (_uiState.value.isPublishingBook) return
        uploadInspection?.cancel()
        _uiState.update {
            it.copy(
                uploadBatch = emptyList(), uploadStatus = null,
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

    internal fun unlockHiddenShelf() {
        _uiState.update {
            if (it.activeTab != AppTab.SHELF || it.activeReaderBookId != null || it.detailBookId != null) it
            else it.copy(shelfFilter = "hidden", isManagingShelf = false, selectedShelfBookIds = emptySet())
        }
    }

    internal fun onShelfStopped(screenOff: Boolean) {
        val state = _uiState.value
        // Keep this authenticated reader visit only through display sleep.
        if (screenOff && state.activeReaderBookId in state.hiddenBookIds) return
        lockHiddenShelf()
    }

    fun lockHiddenShelf() {
        if (_uiState.value.shelfFilter != "hidden") return
        if (_uiState.value.activeReaderBookId != null) closeReader() else cancelPendingReaderOpen()
        _uiState.update { it.copy(shelfFilter = "all", detailBookId = null,
            isManagingShelf = false, selectedShelfBookIds = emptySet(), showMoveToGroupSheet = false,
            showShelfCustomizeSheet = false, showStartCoReadSheet = false, manageTargetBookId = null,
            showScraperSheet = false, scraperTargetBookId = null, showWeReadImportSheet = false,
            wereadImportBookId = null, activeBookAnnotations = emptyList(), activeBookBookmarks = emptyList(),
            activeBookCoReadAnnotations = emptyList(), toastMessage = null) }
    }

    fun setShelfFilter(filter: String) {
        if (filter == "hidden") return
        lockHiddenShelf()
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
        updateShelfMembership(mapOf(bookId to next))
        viewModelScope.launch {
            persistAll()
            flushPendingShelfChanges()
            if (next && target.isRemoteBook && !target.isPrivateImport) {
                // An older server's profile response may omit a batch of times.
                // When re-adding an uncached book, fetch that exact book; the
                // already cached contribution is visible without waiting.
                val current = _uiState.value
                val owner = current.readingOwnerKey
                if (owner != null && current.cloudShelfOwnerKey == owner) {
                    try {
                        val time = cloudForBook(bookId)?.fetchBookReadingStats(bookId)
                        if (time != null) annotationRepo.cacheVerifiedCloudBookTimes(owner, mapOf(bookId to time))
                        refreshProfileStats()
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { /* Cached records remain valid offline. */ }
                }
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
        showUploadSheet = false, uploadBatch = emptyList(), uploadStatus = null, stagedUploadUri = null, stagedUploadName = null, stagedUploadMeta = null,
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

    fun openFriendMessages(peerId: String? = null) {
        if (!_uiState.value.isCloudSignedIn) return openAuthScreen()
        refreshMembers()
        _uiState.update { it.copy(directMessagePeerId = peerId ?: "", directMessages = emptyList(), directMessageDraft = "") }
        if (!peerId.isNullOrBlank()) loadFriendMessages(peerId)
    }
    fun closeFriendMessages() { _uiState.update { it.copy(directMessagePeerId = null) } }
    fun setDirectMessageDraft(value: String) { _uiState.update { it.copy(directMessageDraft = value.take(2000)) } }
    fun loadFriendMessages(peerId: String) {
        if (peerId.isBlank()) {
            _uiState.update { it.copy(directMessagePeerId = "", directMessages = emptyList(), isLoadingDirectMessages = false) }
            refreshMembers()
            return
        }
        val cloud = getCloudClient() ?: return
        _uiState.update { it.copy(directMessagePeerId = peerId, isLoadingDirectMessages = true) }
        viewModelScope.launch { runCatching { cloud.fetchConversation(peerId) }.onSuccess { rows ->
            if (_uiState.value.directMessagePeerId == peerId)
                _uiState.update { it.copy(directMessages = rows, isLoadingDirectMessages = false) }
            refreshMembers()
        }.onFailure { e -> _uiState.update { it.copy(isLoadingDirectMessages = false) }; showToast(e.message ?: "无法读取私信") } }
    }

    private var directMessagePollJob: Job? = null
    fun setFriendMessagesPolling(active: Boolean) {
        directMessagePollJob?.cancel()
        directMessagePollJob = null
        if (!active) return
        directMessagePollJob = viewModelScope.launch {
            while (true) {
                delay(4000L)
                val s = _uiState.value
                if (!s.isCloudSignedIn) break
                val peer = s.directMessagePeerId
                val cloud = getCloudClient() ?: break
                if (!peer.isNullOrBlank()) {
                    runCatching { cloud.fetchConversation(peer) }.onSuccess { rows ->
                        if (_uiState.value.directMessagePeerId == peer) {
                            _uiState.update { it.copy(directMessages = rows) }
                        }
                    }
                }
                refreshMembers()
            }
        }
    }

    fun refreshMembers() {
        val cloud = getCloudClient() ?: return
        viewModelScope.launch {
            runCatching { cloud.fetchMembers() }.onSuccess { list ->
                _uiState.update { state -> state.copy(members = list.map { m -> MemberItem(
                    id = m.id, name = m.displayName, initial = m.initial,
                    color = Color(accentKeyToArgb(m.accentLamp)), motto = m.motto,
                    isAdmin = m.isAdmin, isSuperAdmin = m.isSuperAdmin,
                    isFriend = m.isFriend, blocked = m.blocked, unread = m.unread, isMe = m.isMe,
                    username = m.username, avatarUrl = m.avatarUrl,
                    localAvatarPath = if (m.isMe) state.localAvatarPath.takeIf { it.isNotBlank() }
                        else state.members.firstOrNull { it.id == m.id }?.localAvatarPath
                ) }) }
            }
        }
    }

    fun setFriendBlocked(peerId: String, blocked: Boolean) {
        val cloud = getCloudClient() ?: return
        viewModelScope.launch {
            runCatching { cloud.setFriendBlocked(peerId, blocked) }.onSuccess {
                refreshMembers()
                showToast(if (blocked) "已屏蔽该书友，不再互相展示共读与私信" else "已解除屏蔽")
            }.onFailure { showToast(it.message ?: "操作失败") }
        }
    }

    fun sendFriendMessage() {
        val s = _uiState.value; val peer = s.directMessagePeerId ?: return
        if (peer.isBlank()) return
        val content = s.directMessageDraft.trim(); if (content.isEmpty()) return
        val cloud = getCloudClient() ?: return
        viewModelScope.launch { runCatching { cloud.sendDirectMessage(peer, content) }.onSuccess {
            _uiState.update { it.copy(directMessageDraft = "") }; loadFriendMessages(peer)
        }.onFailure { e -> showToast(e.message ?: "发送失败") } }
    }
    fun deleteMember(memberId: String) {
        if (!_uiState.value.isCurrentUserSuperAdmin) return
        val cloud = getCloudClient() ?: return
        viewModelScope.launch { runCatching { cloud.deleteMember(memberId) }.onSuccess {
            _uiState.update { it.copy(members = it.members.filterNot { member -> member.id == memberId }) }; showToast("成员已删除")
        }.onFailure { e -> showToast(e.message ?: "删除成员失败") } }
    }

    fun toggleMemberAdmin(memberId: String) {
        val target = _uiState.value.members.firstOrNull { it.id == memberId } ?: return
        // Never pass isAdmin=false with isSuperAdmin=true (server rejects it).
        setMemberRole(memberId, isAdmin = !target.isAdmin, isSuperAdmin = false)
    }

    fun setMemberRole(memberId: String, isAdmin: Boolean, isSuperAdmin: Boolean) {
        if (!_uiState.value.isCurrentUserSuperAdmin) return
        if (isSuperAdmin && !isAdmin) return
        val target = _uiState.value.members.firstOrNull { it.id == memberId } ?: return
        viewModelScope.launch {
            val cloud = getCloudClient()
            if (cloud != null) {
                runCatching { cloud.updateMemberRole(memberId, isAdmin, isSuperAdmin) }
                    .onFailure { err ->
                        if (!handleCloudAuthErrorIf401(err)) showToast(err.message ?: "权限修改失败")
                        return@launch
                    }
            }
            _uiState.update { state ->
                state.copy(
                    members = state.members.map { m ->
                        if (m.id == memberId) m.copy(isAdmin = isAdmin || isSuperAdmin, isSuperAdmin = isSuperAdmin) else m
                    }
                )
            }
            if (target.isMe) { prefs.setAdmin(isAdmin || isSuperAdmin); prefs.setSuperAdmin(isSuperAdmin) }
            val label = when {
                isSuperAdmin -> "超级管理员"
                isAdmin -> "管理员"
                else -> "普通成员"
            }
            showToast("${target.name} 已设为$label")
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
        val batch = draft.uploadBatch.isNotEmpty()
        val files = if (batch) draft.uploadBatch else listOf(UploadFile(
            draft.stagedUploadUri ?: return showToast("请先选择要共享的电子书或文档文件"),
            draft.stagedUploadName ?: title))
        val cloud = getCloudClient() ?: return showToast("共享书库需要先登录；仅在本机阅读请从书架导入")
        if (!draft.isCurrentUserAdmin) return showToast("只有管理员可以上传至共享书库")
        fun sameAccount(state: ReaderUiState) = state.authToken == draft.authToken &&
            state.currentUserId == draft.currentUserId && state.serverBaseUrl == draft.serverBaseUrl
        _uiState.update { it.copy(isPublishingBook = true, uploadStatus = null) }
        viewModelScope.launch {
            val failed = mutableListOf<UploadFile>()
            var cacheErrors = 0
            try {
                localRestore.join()
                for ((index, file) in files.withIndex()) {
                    if (!sameAccount(_uiState.value) || !_uiState.value.isCurrentUserAdmin) {
                        _uiState.update { it.closedPublicDraft() }
                        showToast("账号或权限已改变，已停止发布")
                        return@launch
                    }
                    if (batch) _uiState.update { it.copy(uploadStatus = "第 ${index + 1} / ${files.size} 本 · ${file.name}") }
                    var staged: BookItem? = null
                    var accepted = false
                    try {
                        // Each file owns its metadata and cover. Keep just one payload in memory.
                        val book = bookRepository.preparePublishedBook(file.uri,
                            title.takeUnless { batch }, author.takeUnless { batch },
                            draft.stagedScrapedTranslator, draft.stagedScrapedPublisher, category,
                            intro.takeUnless { batch }, draft.stagedScrapedCoverBytes,
                            draft.stagedScrapedWeReadBookId, coreadFeatured).getOrThrow()
                        staged = book
                        val coverBytes = withContext(Dispatchers.IO) {
                            draft.stagedScrapedCoverBytes ?: book.coverImagePath?.let { File(it).readBytes() }
                        }
                        check(sameAccount(_uiState.value) && _uiState.value.isCurrentUserAdmin) { "账号或权限已改变" }
                        val remote = cloud.createBookMultipart(
                            title = book.title, author = book.author, translator = book.translator, publisher = book.publisher,
                            words = book.words, category = book.category, intro = book.intro, format = book.format,
                            chapterCount = book.chapterCount, coreadFeatured = book.coread, wereadBookId = book.wereadBookId,
                            bookFile = File(requireNotNull(book.localFilePath)),
                            bookFileName = "book.${book.format.lowercase(Locale.ROOT)}", coverBytes = coverBytes
                        )
                        // An acknowledged POST must never be retried because of a cache failure.
                        accepted = true
                        val (path, cover) = bookRepository.migrateLocalBookId(book.id, remote.id)
                        val confirmed = book.copy(id = remote.id, localFilePath = path ?: book.localFilePath,
                            coverImagePath = cover ?: book.coverImagePath, remoteCoverUrl = remote.coverUrl,
                            remoteFileUrl = remote.fileUrl, isRemoteBook = true,
                            uploadedBy = remote.uploadedBy ?: draft.currentUserId)
                        _uiState.update { state ->
                            if (!sameAccount(state)) state else state.copy(
                                books = listOf(confirmed) + state.books.filterNot { it.id == confirmed.id })
                        }
                        persistAll()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (err: Exception) {
                        if (accepted) cacheErrors++ else {
                            if (handleCloudAuthErrorIf401(err)) {
                                _uiState.update { it.closedPublicDraft() }
                                return@launch
                            }
                            failed.add(file.copy(error = importFailureReason(err)))
                        }
                    } finally {
                        if (!accepted) staged?.let { bookRepository.deleteLocalBookFiles(it.id) }
                    }
                }
                if (!sameAccount(_uiState.value)) {
                    _uiState.update { it.closedPublicDraft() }
                    return@launch
                }
                val count = files.size - failed.size
                val message = when {
                    batch -> "已发布 $count 本" + if (failed.isEmpty()) "" else "，${failed.size} 本未发布"
                    failed.isEmpty() -> "已上传《$title》至共享书库"
                    else -> "未上传：${failed.first().error}"
                } + if (cacheErrors > 0) "，部分缓存未保存，请刷新书库" else ""
                _uiState.update { state ->
                    when {
                        failed.isEmpty() -> state.closedPublicDraft()
                        batch -> state.copy(uploadBatch = failed.toList(), uploadStatus = message)
                        else -> state.copy(uploadStatus = message)
                    }
                }
                showToast(message)
            } finally {
                _uiState.update { it.copy(isPublishingBook = false) }
            }
        }
    }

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

    private fun sameWeReadScope(a: ReaderUiState, b: ReaderUiState): Boolean =
        a.readingOwnerKey == b.readingOwnerKey && a.wereadApiKey == b.wereadApiKey
            && a.wereadGatewayUrl == b.wereadGatewayUrl

    private fun automaticWeReadMatch(book: BookItem, shelf: List<WeReadShelfBook>): WeReadShelfBook? =
        exactWeReadShelfMatch(book.title, book.author, shelf)

    private fun requireBookOnShelf(book: BookItem): Boolean {
        if (book.inShelf) return true
        showToast("请先将《${book.title}》加入书架，再导入微信读书记录")
        return false
    }

    private data class WeReadSelection(val id: String, val record: WeReadShelfBook?, val repairedEmptyBinding: Boolean = false)

    private suspend fun selectWeReadPersonalEdition(book: BookItem, index: WeReadPersonalBookIndex,
        owner: String?): WeReadSelection? {
        val linked = book.wereadBookId?.takeIf(String::isNotBlank)
        val prior = linked?.let { id -> index.books.firstOrNull { it.bookId == id } }
        if (prior != null) return WeReadSelection(prior.bookId, prior)
        val exact = automaticWeReadMatch(book, index.books)
        if (linked == null) return exact?.let { WeReadSelection(it.bookId, it) }
        // A catalogue scrape may have stored a public store edition with no
        // personal history. Prefer a unique exact personal edition only when
        // the whole personal index was checked and the old binding has no
        // verified imported time or notes to preserve.
        if (exact != null && index.complete && exact.bookId != linked &&
            !wouldChangeVerifiedWeReadBinding(book, exact.bookId, owner))
            return WeReadSelection(exact.bookId, exact, repairedEmptyBinding = true)
        // An older personal record can be off the WeRead shelf with no notebook.
        // Query this exact ID, but do not call unknown zero an empty history.
        return WeReadSelection(linked, null)
    }

    private data class WeReadImportResult(
        val anchored: Int, val unmatched: Int, val reportedSeconds: Long?,
        val retainedSeconds: Long, val dailyCount: Int, val underlines: Int?,
        val thoughts: Int?, val notesComplete: Boolean, val warnings: List<String>
    ) {
        val verifiedTime: Boolean get() = reportedSeconds != null
    }

    private data class WeReadFetch<T>(val value: T?, val problem: String?)
    private suspend fun <T> fetchWeReadRecord(label: String, block: suspend () -> T?): WeReadFetch<T> = try {
        val value = block()
        WeReadFetch(value, if (value == null) "$label 未返回可核实数据" else null)
    } catch (cancel: CancellationException) { throw cancel }
    catch (failure: Exception) {
        WeReadFetch(null, "$label：${(failure as? WeReadApiException)?.friendlyMessage ?: "暂时无法读取"}")
    }

    private fun reportWeReadImport(result: WeReadImportResult): String {
        val time = when {
            result.reportedSeconds == null && result.retainedSeconds > 0 -> "累计读时未取到（保留原 ${formatDurationBrief(result.retainedSeconds)}）"
            result.reportedSeconds == null -> "累计读时未知"
            result.reportedSeconds < result.retainedSeconds ->
                "本次返回 ${formatDurationBrief(result.reportedSeconds)}，保留历史 ${formatDurationBrief(result.retainedSeconds)}"
            else -> "已核实读时 ${formatDurationBrief(result.reportedSeconds)}"
        }
        val markings = result.underlines?.let { "划线 ${it} 条" } ?: "划线未取到"
        val thoughts = result.thoughts?.let { "想法 ${it} 条" } ?: "想法未取到"
        val location = if (result.anchored + result.unmatched > 0)
            "；${result.anchored} 条入书，${result.unmatched} 条边注" else ""
        val warning = result.warnings.take(4).takeIf { it.isNotEmpty() }?.joinToString("；", prefix = "；").orEmpty()
        return "$time · $markings · $thoughts$location$warning"
    }

    fun syncWeReadFromProfile() {
        val client = getWeReadClient()
        if (client == null) {
            openWeReadConfigSheet()
            showToast("请先配置微信读书 API Key")
            return
        }
        if (_uiState.value.isSyncingProfile || _uiState.value.isSyncingDetail || _uiState.value.importingWeReadId != null) return
        val origin = _uiState.value
        _uiState.update { it.copy(isSyncingProfile = true, syncProgressMessage = "正在核对微信读书个人书架与笔记本…") }
        viewModelScope.launch {
            try {
                val index = try { client.fetchPersonalBookIndex() }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (failure: Exception) { WeReadPersonalBookIndex(emptyList(), false,
                        listOf((failure as? WeReadApiException)?.friendlyMessage ?: "个人记录目录暂不可用")) }
                var imported = 0
                var verifiedTime = 0
                var partial = 0
                var failed = 0
                var unresolved = 0
                var underlines = 0
                var thoughts = 0
                val sourceCache = mutableMapOf<String, WeReadSourceRecords>()
                val countedSources = hashSetOf<String>()
                val failures = mutableListOf<String>()
                for (book in _uiState.value.profileShelfBooks) {
                    if (!sameWeReadScope(origin, _uiState.value)) throw CancellationException("阅读账户已变更")
                    val latest = _uiState.value.books.firstOrNull { it.id == book.id && it.inShelf } ?: continue
                    val selection = selectWeReadPersonalEdition(latest, index, origin.statsOwnerForBook(latest))
                    if (selection == null) { unresolved++; continue }
                    _uiState.update { it.copy(syncProgressMessage = "正在同步《${latest.title}》…") }
                    try {
                        // The same exact external ID may correspond to copies
                        // on this device. Read each endpoint once, then anchor
                        // separately to each actual local document.
                        val records = sourceCache[selection.id] ?: loadWeReadSourceRecords(client, selection.id).also {
                            sourceCache[selection.id] = it
                        }
                        val result = syncSingleBookInternal(latest, selection, origin, records)
                        imported++
                        if (result.verifiedTime) verifiedTime++
                        if (result.warnings.isNotEmpty()) { partial++; failures += result.warnings }
                        if (countedSources.add(selection.id)) {
                            underlines += result.underlines ?: 0
                            thoughts += result.thoughts ?: 0
                        }
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (failure: Exception) {
                        failed++
                        failures += (failure as? WeReadApiException)?.friendlyMessage ?: "该书暂时无法同步"
                    }
                }
                val label = bookRepository.formatNowLabel()
                val status = when {
                    imported > 0 -> "$label · $verifiedTime 本读时已核实；$partial 本部分成功"
                    failed > 0 -> "$label · $failed 本未取到可核实记录"
                    else -> "$label · 未找到唯一匹配版本"
                }
                if (sameWeReadScope(origin, _uiState.value)) prefs.setWeReadLastSyncLabel(status)
                persistAll()
                refreshProfileStats()
                _uiState.value.activeReaderBookId?.let { loadBookExtras(it) }
                _uiState.value.detailBookId?.let { loadBookExtras(it) }
                val notice = when {
                    imported == 0 && failed == 0 -> "未找到唯一的个人记录版本，可按书名手动选择"
                    else -> "$verifiedTime 本读时已核实，已取到 $underlines 条划线、$thoughts 条想法；$partial 本部分成功、$failed 本失败" +
                        (if (unresolved > 0) "；$unresolved 本需确认版本" else "")
                }
                if (sameWeReadScope(origin, _uiState.value))
                    showToast(notice + (failures.firstOrNull()?.let { "。$it" } ?: index.warnings.firstOrNull()?.let { "。$it" }.orEmpty()))
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                if (sameWeReadScope(origin, _uiState.value))
                    showToast((failure as? WeReadApiException)?.friendlyMessage ?: "微信读书同步失败，请稍后重试")
            } finally {
                _uiState.update { it.copy(isSyncingProfile = false, syncProgressMessage = null) }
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
        if (_uiState.value.isSyncingDetail || _uiState.value.isSyncingProfile ||
            _uiState.value.importingWeReadId != null || !requireBookOnShelf(book)) return
        val origin = _uiState.value
        _uiState.update { it.copy(isSyncingDetail = true) }
        viewModelScope.launch {
            try {
                // Read actual personal catalogue, not merely the metadata
                // scraper's public store ID that may have zero user history.
                val index = try { client.fetchPersonalBookIndex() }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (failure: Exception) {
                        if (book.wereadBookId.isNullOrBlank()) throw failure
                        WeReadPersonalBookIndex(emptyList(), false, listOf("个人记录目录暂不可用"))
                    }
                val selection = selectWeReadPersonalEdition(book, index, origin.statsOwnerForBook(book))
                    ?: throw WeReadApiException(WeReadErrorKind.API, "未找到唯一的个人记录版本，请按书名手动选择")
                val records = loadWeReadSourceRecords(client, selection.id)
                val result = syncSingleBookInternal(book, selection, origin, records)
                persistAll()
                refreshProfileStats()
                loadBookExtras(bookId)
                if (sameWeReadScope(origin, _uiState.value)) showToast(reportWeReadImport(result))
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                if (sameWeReadScope(origin, _uiState.value))
                    showToast((failure as? WeReadApiException)?.friendlyMessage ?: "同步失败，请稍后重试")
            } finally {
                _uiState.update { it.copy(isSyncingDetail = false) }
            }
        }
    }

    private suspend fun wouldChangeVerifiedWeReadBinding(book: BookItem, nextBookId: String, owner: String?): Boolean {
        val previous = book.wereadBookId?.takeIf(String::isNotBlank) ?: return false
        if (previous == nextBookId) return false
        return annotationRepo.loadBookReadingStatSummary(book.id, owner).bookWeReadSeconds > 0L ||
            annotationRepo.getAnnotationsForBook(book.id, owner).any { it.isFromWeRead }
    }

    private data class WeReadSourceRecords(
        val progress: WeReadFetch<WeReadProgress>, val readInfo: WeReadFetch<WeReadReadInfo>,
        val bookmarks: WeReadFetch<WeReadBatch<WeReadBookmarkItem>>, val thoughts: WeReadFetch<WeReadBatch<WeReadThoughtItem>>
    )

    private suspend fun loadWeReadSourceRecords(client: WeReadClient, id: String): WeReadSourceRecords =
        WeReadSourceRecords(
            fetchWeReadRecord("阅读进度") { client.fetchProgress(id) },
            fetchWeReadRecord("单书阅读明细") { client.fetchReadInfo(id) },
            fetchWeReadRecord("划线") { client.fetchBookmarks(id) },
            fetchWeReadRecord("想法") { client.fetchAllThoughts(id) }
        )

    private suspend fun syncSingleBookInternal(
        book: BookItem, selection: WeReadSelection, origin: ReaderUiState, records: WeReadSourceRecords,
        confirmedPreviousId: String? = null
    ): WeReadImportResult {
        val wereadBookId = selection.id
        val owner = origin.statsOwnerForBook(book)
        val clientAtStart = activitySyncClient(book.id)
        fun stillCurrent(expectedId: String? = book.wereadBookId) = _uiState.value.let {
            sameWeReadScope(origin, it) && it.books.any { current -> current.id == book.id && current.inShelf &&
                current.wereadBookId == expectedId && it.statsOwnerForBook(current) == owner }
        }
        if (!stillCurrent()) throw CancellationException("阅读账户或书架已变更")
        val switching = !confirmedPreviousId.isNullOrBlank() && confirmedPreviousId == book.wereadBookId &&
            confirmedPreviousId != wereadBookId
        if (!switching && wouldChangeVerifiedWeReadBinding(book, wereadBookId, owner))
            throw WeReadApiException(WeReadErrorKind.API, "原关联版本有阅读记录，请手动确认切换版本")

        val progress = records.progress.value
        val readInfo = records.readInfo.value
        val bookmarkBatch = records.bookmarks.value
        val thoughtBatch = records.thoughts.value
        val bookmarks = bookmarkBatch?.items.orEmpty()
        val thoughts = thoughtBatch?.items.orEmpty()
        val personal = selection.record
        val expectedUnderlines = listOfNotNull(readInfo?.underlineCount, personal?.knownUnderlineCount).maxOrNull()
        val expectedThoughts = listOfNotNull(readInfo?.reviewCount, personal?.knownReviewCount, thoughtBatch?.reportedCount).maxOrNull()
        val underlinesComplete = bookmarkBatch?.complete == true &&
            (expectedUnderlines == null || bookmarkBatch.returnedCount >= expectedUnderlines)
        val thoughtsComplete = thoughtBatch?.complete == true &&
            (expectedThoughts == null || thoughtBatch.returnedCount >= expectedThoughts)
        val notesComplete = underlinesComplete && thoughtsComplete
        // Verify cumulative fields only. Daily rows are a distinct historical
        // source; absence of a lifetime total must not discard them or notes.
        val total = listOfNotNull(
            readInfo?.takeIf { it.hasVerifiedTotal }?.totalReadingTime,
            progress?.takeIf { it.hasVerifiedReadingTime }?.recordReadingTime,
            progress?.takeIf { it.hasVerifiedReadingTime }?.readingTime
        ).maxOrNull()
        val dailyMap = readInfo?.dailyEntries?.associate { it.dateKey to it.readSeconds }.orEmpty()
        val warnings = mutableListOf<String>()
        if (total == null) warnings += if (switching) "新版本未返回累计读时" else "未取得该书的可核实累计读时，原记录保留"
        if (!underlinesComplete) warnings += if (expectedUnderlines != null)
            "微信读书报告 ${expectedUnderlines} 条划线，本次仅取得 ${bookmarks.size} 条；已保留原记录"
            else "${records.bookmarks.problem ?: bookmarkBatch?.warning ?: "划线未完整读取"}，原记录保留"
        if (!thoughtsComplete) warnings += if (expectedThoughts != null)
            "微信读书报告 ${expectedThoughts} 条想法，本次仅取得 ${thoughtBatch?.returnedCount ?: 0} 条；已保留原记录"
            else "${records.thoughts.problem ?: thoughtBatch?.warning ?: "想法未完整读取"}，原记录保留"
        if (readInfo?.dailyAvailable != true) warnings += "逐日明细未提供，不补为零"
        if (switching) {
            for (i in warnings.indices) warnings[i] = warnings[i]
                .removeSuffix("，原记录保留").removeSuffix("；已保留原记录")
        }
        if (selection.repairedEmptyBinding) warnings += "已改用唯一匹配的个人记录版本"

        if (total == null && dailyMap.isEmpty() && bookmarks.isEmpty() && thoughts.isEmpty())
            throw WeReadApiException(WeReadErrorKind.NETWORK, warnings.firstOrNull()
                ?: records.progress.problem ?: "未获取到可核实的个人阅读记录")
        if (personal == null && (total == null || total == 0L) && dailyMap.isEmpty() &&
            bookmarks.isEmpty() && thoughts.isEmpty())
            throw WeReadApiException(WeReadErrorKind.API,
                "此版本不在已核对的个人书架或笔记本中，返回零记录；请按书名选择实际个人版本")

        val previous = annotationRepo.getAnnotationsForBook(book.id, owner)
        val previousImported = previous.filter { it.isFromWeRead }
        if (switching) {
            if ((total ?: 0L) <= 0 && dailyMap.values.none { it > 0 } && bookmarks.isEmpty() && thoughts.isEmpty())
                throw WeReadApiException(WeReadErrorKind.API, "所选版本没有可导入的记录，已保留原版本")
            if (previousImported.isNotEmpty() && (!notesComplete ||
                    (bookmarks.isEmpty() && thoughts.isEmpty() && (expectedUnderlines != 0 || expectedThoughts != 0))))
                throw WeReadApiException(WeReadErrorKind.API, "所选版本的笔记未完整取得，已保留原版本，请重试")
        }
        // A missing/invalid source document must not downgrade already anchored
        // annotations. Successful notes can still appear as external edge notes.
        val workingBook = if (bookmarks.isNotEmpty() || thoughts.isNotEmpty()) try {
            prepareBookBody(book, clientAtStart)
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { book }
        else book
        val doc = if (bookmarks.isNotEmpty() || thoughts.isNotEmpty()) try {
            bookRepository.loadDocument(workingBook)
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { null }
        else null
        val anchorSummary = WeReadAnchoringEngine.anchorNotesToDocument(workingBook.id,
            doc ?: com.readingtogether.reader.reader.parser.ReaderDocument(workingBook.id, workingBook.title, workingBook.author, emptyList()),
            bookmarks, thoughts, _uiState.value.highlightPreferences)
        if (!stillCurrent()) throw CancellationException("阅读账户或书架已变更")
        // Explicit complete empty lists can replace only when known totals
        // actually confirm emptiness. An unexpected empty response must not
        // erase good previous records.
        val confirmedEmpty = expectedUnderlines == 0 && expectedThoughts == 0
        val replaceComplete = switching || notesComplete &&
            (anchorSummary.annotations.isNotEmpty() || previousImported.isEmpty() || confirmedEmpty) &&
            (doc != null || previousImported.none { it.isAnchored })
        val persisted = if (switching) {
            annotationRepo.switchWeReadEdition(workingBook, owner, wereadBookId, total, dailyMap, anchorSummary.annotations)
        } else if (anchorSummary.annotations.isNotEmpty() || replaceComplete)
            annotationRepo.mergeWeReadAnnotationsForBook(workingBook.id, anchorSummary.annotations, replaceComplete, owner)
        else previousImported
        if (notesComplete && anchorSummary.annotations.isEmpty() && previousImported.isNotEmpty() && !confirmedEmpty)
            warnings += "本次空列表未得到个人计数确认，原笔记保留"

        if (!switching && (total != null || dailyMap.isNotEmpty()))
            annotationRepo.upsertWeReadBookStats(workingBook.id, total, dailyMap, owner,
                bookTitle = workingBook.title, wereadBookId = wereadBookId, bookAuthor = workingBook.author)
        if (!stillCurrent()) throw CancellationException("阅读账户或书架已变更")

        val chapterTitle = progress?.chapterUid?.let { uid ->
            bookmarks.firstOrNull { it.chapterUid == uid && !it.chapterTitle.isNullOrBlank() }?.chapterTitle
                ?: thoughts.firstOrNull { it.chapterUid == uid && !it.chapterName.isNullOrBlank() }?.chapterName
        }
        val syncLabel = bookRepository.formatNowLabel()
        val isFinished = personal?.finishReading == 1 || (readInfo?.finishedDate ?: 0L) > 0L ||
            (progress?.finishTime ?: 0L) > 0L
        val reportedProgress = when {
            isFinished -> 100f
            progress?.hasVerifiedProgress == true -> progress.progress
            else -> readInfo?.readingProgress
        }
        val changedEdition = workingBook.wereadBookId != wereadBookId
        val nextProgress = reportedProgress ?: if (changedEdition) 0f else workingBook.wereadProgress
        val existingOv = metaOverrides[workingBook.id] ?: BookMetaOverride()
        metaOverrides[workingBook.id] = existingOv.copy(wereadBookId = wereadBookId,
            wereadProgress = nextProgress, wereadSyncAt = syncLabel,
            wereadChapterTitle = chapterTitle ?: existingOv.wereadChapterTitle.takeUnless { changedEdition })
        _uiState.update { state ->
            if (!sameWeReadScope(origin, state)) state else state.copy(
                activeBookStatBookId = state.activeBookStatBookId.takeUnless { switching && it == workingBook.id },
                books = state.books.map { b ->
                    if (b.id != workingBook.id) b else b.copy(
                        localFilePath = workingBook.localFilePath ?: b.localFilePath,
                        wereadBookId = wereadBookId, wereadProgress = nextProgress,
                        wereadSyncAt = syncLabel, wereadChapterTitle = chapterTitle ?: b.wereadChapterTitle.takeUnless { changedEdition })
                })
        }
        if (switching) {
            persistAll()
            refreshBookStats(workingBook.id)
        }
        updateOwnAnnotationsIfCurrent(workingBook.id, owner, annotationRepo.getAnnotationsForBook(workingBook.id, owner))
        // Local data is real and already committed. Prior server versions
        // could silently skip globally colliding annotation IDs; verify exact
        // read-back and clearly report if remote persistence is incomplete.
        clientAtStart?.takeIf { stillCurrent(wereadBookId) }?.let { cloud ->
            val ids = anchorSummary.annotations.mapTo(hashSetOf()) { it.id }
            val outgoing = if (replaceComplete) persisted else persisted.filter { it.id in ids }
            if (outgoing.isNotEmpty() || replaceComplete) {
                try {
                    cloud.upsertAnnotations(workingBook.id, outgoing, replaceWeRead = replaceComplete)
                    val remote = cloud.fetchAnnotations(workingBook.id)
                    val remoteIds = remote.filter { it.isFromWeRead }.mapTo(hashSetOf()) { it.id }
                    if (outgoing.any { it.id !in remoteIds }) warnings += "云端笔记未全部回读确认；本机已保存"
                    if (owner != null) annotationRepo.cacheVerifiedCloudAnnotations(owner, workingBook.id, remote)
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { warnings += "云端笔记同步未确认；本机已保存" }
            }
            if (switching || total != null || dailyMap.isNotEmpty()) try {
                cloud.recordReadingStats(workingBook.id, totalWeReadSeconds = total, wereadDailyMap = dailyMap,
                    wereadBookId = wereadBookId, switchEdition = switching)
                if (total != null) {
                    val remoteTime = cloud.fetchBookReadingStats(workingBook.id)
                    if (remoteTime.wereadSeconds < total || (switching && remoteTime.wereadBookId != wereadBookId)) warnings += "云端读时未确认；本机已保存"
                    else if (owner != null) annotationRepo.cacheVerifiedCloudBookTimes(owner, mapOf(workingBook.id to remoteTime))
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { warnings += "云端读时同步未确认；本机已保存" }
            if (reportedProgress != null) try {
                cloud.updateProgress(workingBook.id, workingBook.currentChapter, workingBook.currentCharOffset,
                    workingBook.progress, wereadProgress = nextProgress, wereadChapterTitle = chapterTitle, wereadSyncAt = syncLabel)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { warnings += "云端阅读进度未确认" }
        }
        val retained = annotationRepo.loadBookReadingStatSummary(workingBook.id, owner).bookWeReadSeconds
        return WeReadImportResult(anchorSummary.anchoredCount, anchorSummary.unmatchedCount, total, retained,
            dailyMap.size, bookmarkBatch?.items?.size?.takeIf { underlinesComplete || it > 0 },
            thoughtBatch?.items?.size?.takeIf { thoughtsComplete || it > 0 }, notesComplete, warnings.distinct())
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
        if (!requireBookOnShelf(book)) return
        val origin = _uiState.value
        val generation = ++weReadPickerGeneration
        weReadStoreSearchGeneration++
        _uiState.update {
            it.copy(
                showWeReadImportSheet = true,
                wereadImportBookId = bookId,
                wereadImportQuery = book.title,
                wereadShelfAll = emptyList(),
                wereadShelfCandidates = emptyList(),
                wereadStoreCandidates = emptyList(),
                wereadImportError = null,
                isLoadingWeReadImport = false
            )
        }
        val client = getWeReadClient() ?: return
        _uiState.update { it.copy(isLoadingWeReadImport = true) }
        viewModelScope.launch {
            runCatching { client.fetchPersonalBookIndex() }
                .onSuccess { index ->
                    if (generation != weReadPickerGeneration || !sameWeReadScope(origin, _uiState.value) ||
                        _uiState.value.wereadImportBookId != bookId) return@onSuccess
                    val shelf = index.books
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
                            wereadShelfCandidates = displayList,
                            wereadImportError = index.warnings.takeIf { messages -> messages.isNotEmpty() }?.joinToString("；")
                        )
                    }
                }
                .onFailure { err ->
                    if (generation != weReadPickerGeneration || !sameWeReadScope(origin, _uiState.value) ||
                        _uiState.value.wereadImportBookId != bookId) return@onFailure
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
        weReadPickerGeneration++
        weReadStoreSearchGeneration++
        _uiState.update {
            it.copy(
                showWeReadImportSheet = false,
                wereadImportBookId = null,
                wereadShelfAll = emptyList(),
                wereadShelfCandidates = emptyList(),
                wereadStoreCandidates = emptyList(),
                isLoadingWeReadImport = false,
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
        val origin = _uiState.value
        if (clean.isEmpty() || origin.wereadImportBookId == null) return
        val generation = weReadPickerGeneration
        val searchGeneration = ++weReadStoreSearchGeneration
        fun current() = generation == weReadPickerGeneration && searchGeneration == weReadStoreSearchGeneration &&
            sameWeReadScope(origin, _uiState.value) && _uiState.value.wereadImportBookId == origin.wereadImportBookId
        _uiState.update { it.copy(isLoadingWeReadImport = true, wereadImportError = null, wereadImportQuery = clean) }
        viewModelScope.launch {
            runCatching { client.searchStore(clean) }
                .onSuccess { list ->
                    if (!current()) return@onSuccess
                    _uiState.update {
                        it.copy(
                            isLoadingWeReadImport = false,
                            wereadStoreCandidates = list,
                            wereadImportError = if (list.isEmpty() && it.wereadShelfCandidates.isEmpty()) "未检索到匹配书目" else null
                        )
                    }
                }
                .onFailure { err ->
                    if (!current()) return@onFailure
                    _uiState.update {
                        it.copy(
                            isLoadingWeReadImport = false,
                            wereadImportError = (err as? WeReadApiException)?.friendlyMessage ?: "搜书城失败"
                        )
                    }
                }
        }
    }

    fun importWeReadRecordForBook(wereadBookId: String, finishReading: Int, confirmedPreviousId: String? = null) {
        val origin = _uiState.value
        val localBookId = origin.wereadImportBookId ?: return
        val book = origin.books.firstOrNull { it.id == localBookId } ?: return
        val client = getWeReadClient() ?: run { openWeReadConfigSheet(); return }
        if (origin.importingWeReadId != null || origin.isSyncingProfile || origin.isSyncingDetail || !requireBookOnShelf(book)) return
        val personal = origin.wereadShelfAll.firstOrNull { it.bookId == wereadBookId }
        val generation = weReadPickerGeneration
        fun currentPicker() = generation == weReadPickerGeneration && sameWeReadScope(origin, _uiState.value)
        _uiState.update { it.copy(importingWeReadId = wereadBookId, wereadImportError = null) }
        viewModelScope.launch {
            try {
                val owner = origin.statsOwnerForBook(book)
                if (confirmedPreviousId != null && confirmedPreviousId != book.wereadBookId)
                    throw WeReadApiException(WeReadErrorKind.API, "关联版本已变化，请重新选择")
                if (confirmedPreviousId == null && wouldChangeVerifiedWeReadBinding(book, wereadBookId, owner))
                    throw WeReadApiException(WeReadErrorKind.API, "原关联版本有阅读记录，请手动确认切换版本")
                val selection = WeReadSelection(wereadBookId, personal?.copy(finishReading = finishReading))
                val records = loadWeReadSourceRecords(client, wereadBookId)
                if (!currentPicker()) return@launch
                val result = syncSingleBookInternal(book, selection, origin, records, confirmedPreviousId)
                persistAll()
                refreshProfileStats()
                loadBookExtras(localBookId)
                val report = reportWeReadImport(result)
                if (currentPicker()) _uiState.update { state -> state.copy(importingWeReadId = null,
                    showWeReadImportSheet = result.warnings.isNotEmpty(),
                    wereadImportError = if (result.warnings.isNotEmpty()) report else null) }
                if (sameWeReadScope(origin, _uiState.value)) showToast(report)
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                if (currentPicker()) _uiState.update { it.copy(wereadImportError =
                    (failure as? WeReadApiException)?.friendlyMessage ?: "导入失败") }
            } finally { if (currentPicker()) _uiState.update { it.copy(importingWeReadId = null) } }
        }
    }

    // ==================== 管理员书库管理（编辑 / 换封面 / 删除） ====================

    fun openAdminBookManage(bookId: String) {
        val target = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        if (!_uiState.value.canEditBook(target)) { showToast("只能编辑自己上传的书"); return }
        _uiState.update {
            it.copy(
                manageTargetBookId = bookId,
                stagedManageCoverBytes = null,
                isManagingBook = false
            )
        }
    }

    fun closeAdminBookManage() {
        if (_uiState.value.isManagingBook) return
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
        if (!_uiState.value.canEditBook(target)) { showToast("只能编辑自己上传的书"); return }
        val session = _uiState.value
        if (session.isManagingBook || session.manageTargetBookId != bookId) return
        val canCurate = session.canManageBook(target)
        val nextCoread = if (canCurate) coread else target.coread
        val cleanTitle = title.trim().ifBlank { target.title }
        val cleanAuthor = author.trim().ifBlank { target.author }
        val cleanTranslator = translator.trim()
        val cleanPublisher = publisher.trim()
        val cleanIntro = intro.trim()
        val newCoverBytes = _uiState.value.stagedManageCoverBytes

        _uiState.update { it.copy(isManagingBook = true) }
        launchPreviewSensitiveWrite {
            try {
                if (!target.isPrivateImport) {
                    val cloud = cloudForBook(bookId) ?: error("请登录原上传账号后重试")
                    val fields = linkedMapOf("title" to cleanTitle, "author" to cleanAuthor,
                        "translator" to cleanTranslator, "publisher" to cleanPublisher,
                        "category" to category, "intro" to cleanIntro)
                    if (canCurate) fields["coreadFeatured"] = nextCoread.toString()
                    cloud.updateBookMultipart(bookId, fields, newCoverBytes)
                    if (_uiState.value.readingOwnerKey != session.readingOwnerKey) return@launchPreviewSensitiveWrite
                }
                val savedCover = newCoverBytes?.let { bookRepository.saveScrapedCover(bookId, it) }
                if (target.isPrivateImport && newCoverBytes != null && savedCover == null) error("无法保存封面")
                val changes = (metaOverrides[bookId]?.takeIf { target.isPrivateImport } ?: BookMetaOverride()).copy(
                    title = cleanTitle, author = cleanAuthor, translator = cleanTranslator,
                    publisher = cleanPublisher, category = category, intro = cleanIntro,
                    coverImagePath = savedCover ?: target.coverImagePath, coread = nextCoread)
                diskWrites.withLock {
                    fun edited(state: ReaderUiState) = state.copy(books = state.books.map { book ->
                        if (book.id == bookId) applyOverride(book, changes) else book
                    })
                    val current = _uiState.value
                    if (!target.isPrivateImport && current.readingOwnerKey != session.readingOwnerKey) return@launchPreviewSensitiveWrite
                    if (current.books.none { it.id == bookId }) return@launchPreviewSensitiveWrite
                    val oldOverride = metaOverrides[bookId]
                    if (target.isPrivateImport) metaOverrides[bookId] = changes
                    try {
                        persistStateWhileLocked(edited(current))
                    } catch (error: Exception) {
                        if (oldOverride != null) metaOverrides[bookId] = oldOverride else metaOverrides.remove(bookId)
                        throw error
                    }
                    _uiState.update { state ->
                        if (!target.isPrivateImport && state.readingOwnerKey != session.readingOwnerKey) state
                        else edited(state).copy(manageTargetBookId = null, stagedManageCoverBytes = null)
                    }
                }
                refreshProfileStats()
                showToast("已保存书目信息")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (!handleCloudAuthErrorIf401(error)) showToast("保存失败：${error.message ?: "请重试"}")
            } finally {
                _uiState.update { it.copy(isManagingBook = false) }
            }
        }
    }

    fun deleteBookAsAdmin(bookId: String) {
        val target = _uiState.value.books.firstOrNull { it.id == bookId } ?: return
        if (!_uiState.value.canManageBook(target)) { showToast("只能删除自己上传的书"); return }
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
                val bindingBlocked = options.bindWeReadId && target != null &&
                    wouldChangeVerifiedWeReadBinding(target, candidate.bookId, _uiState.value.statsOwnerForBook(target))
                val nextWeReadId = if (options.bindWeReadId && !bindingBlocked) candidate.bookId else target?.wereadBookId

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
                if (cloud != null && target != null && !target.isPrivateImport && _uiState.value.canEditBook(target)) {
                    val fields = linkedMapOf<String, String>()
                    if (options.applyTitle && !nextTitle.isNullOrBlank()) fields["title"] = nextTitle
                    if (options.applyAuthor && !nextAuthor.isNullOrBlank()) {
                        fields["author"] = nextAuthor
                        fields["translator"] = nextTranslator
                    }
                    if (options.applyPublisher && !nextPublisher.isNullOrBlank()) fields["publisher"] = nextPublisher
                    if (options.applyIntro && !nextIntro.isNullOrBlank()) fields["intro"] = nextIntro
                    if (_uiState.value.canManageBook(target) && options.bindWeReadId && !bindingBlocked && !nextWeReadId.isNullOrBlank()) fields["wereadBookId"] = nextWeReadId
                    if (fields.isNotEmpty() || coverBytes != null) {
                        runCatching { cloud.updateBookMultipart(targetBookId, fields, coverBytes) }
                    }
                }
                showToast(if (bindingBlocked) "已更新书目信息；原关联版本有导入读时，保留原关联"
                    else "已按所选字段更新《${nextTitle ?: candidate.title}》")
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

    fun toggleLaunchAnimation() {
        val enabled = !_uiState.value.launchAnimationEnabled
        launchPrefs.edit().putBoolean("animation", enabled).apply()
        _uiState.update { it.copy(launchAnimationEnabled = enabled) }
    }

    fun saveServerBaseUrl(rawUrl: String) {
        val normalized = DengyeApiClient.normalizeBaseUrl(rawUrl)
        viewModelScope.launch {
            if (prefs.setServerBaseUrl(normalized, _uiState.value.testedServerUrl == normalized)) {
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
                    prefs.markServerVerified(normalized)
                    _uiState.update {
                        it.copy(
                            isTestingServer = false,
                            testedServerUrl = normalized,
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
                    if (result.user.isSuperAdmin) "注册成功，你已成为超级管理员"
                    else if (result.user.isAdmin) "注册成功，你已作为首位成员成为管理员"
                    else "注册成功，欢迎来到 Verso"
                )
                syncWithCloudServer(silent = true)
            }.onFailure { err ->
                val msg = (err as? DengyeApiException)?.friendlyMessage ?: "注册失败，请重试"
                _uiState.update { it.copy(isAuthSubmitting = false, authError = msg) }
            }
        }
    }

    private suspend fun applyAuthSession(serverUrl: String, result: ServerAuthResult, registering: Boolean = false): Boolean {
        val previousUserId = _uiState.value.currentUserId
        if (previousUserId.isNotBlank() && previousUserId != result.user.id) {
            // WeRead credentials are restored from the selected cloud account.
            // Clear the previous account's local copy before switching identities.
            prefs.clearWeReadConfig()
            cachedClient = null
        }
        val saved = prefs.saveAuthSession(
            serverUrl = serverUrl,
            token = result.token,
            userId = result.user.id,
            username = result.user.username,
            displayName = result.user.displayName,
            motto = result.user.motto,
            avatarUrl = result.user.avatarUrl.orEmpty(),
            isAdmin = result.user.isAdmin,
            isSuperAdmin = result.user.isSuperAdmin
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
                isAdmin = result.user.isAdmin,
                isSuperAdmin = result.user.isSuperAdmin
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
            val current = _uiState.value
            val owner = current.readingOwnerKey
            val cloud = getCloudClient()
            if (cloud != null && owner != null) {
                // Flush while the bearer token is still valid so a manual
                // logout/login cycle never drops the last reading session.
                runCatching { flushPendingReadingUploads(owner, cloud) }
                runCatching { pushDirtyProgress(owner, cloud) }
                runCatching {
                    val key = current.wereadApiKey.trim()
                    if (key.isNotBlank()) cloud.saveWeReadConfig(key, current.wereadGatewayUrl, current.wereadUserName)
                }
            }
            cloud?.logout()
            prefs.clearAuthSession()
            prefs.setAdmin(false)
            prefs.setSuperAdmin(false)
            cachedClient = null
            _uiState.update { state ->
                state.copy(
                    authToken = "",
                    currentUserId = "",
                    currentUsername = "",
                    currentDisplayName = "",
                    currentMotto = "",
                    currentAvatarUrl = "",
                    isAdmin = false,
                    isSuperAdmin = false,
                    cloudShelfOwnerKey = null,
                    adminInviteCode = "",
                    members = emptyList(),
                    allCoReadRounds = emptyList(),
                    books = state.books.filter { it.localFilePath != null && !it.isRemoteBook }
                )
            }
            restoreCloudShelf(null)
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
        val session = _uiState.value
        viewModelScope.launch {
          cloudSyncMutex.withLock {
            if (_uiState.value.authToken != session.authToken ||
                _uiState.value.currentUserId != session.currentUserId) {
                _uiState.update { it.copy(isSyncingCloud = false) }
                return@withLock
            }
            _uiState.update { it.copy(isSyncingCloud = true) }
            try {
            runCatching {
                localRestore.join()
                restoreCloudShelf(session.readingOwnerKey)
                flushPendingShelfChanges()
                session.readingOwnerKey?.let { owner ->
                    pushDirtyProgress(owner, cloud)
                    flushPendingReadingUploads(owner, cloud)
                }
                val versionsAtRequest = shelfVersions.toMap()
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
                    isAdmin = me.isAdmin,
                    isSuperAdmin = me.isSuperAdmin
                )
                if (!sameSession) {
                    _uiState.update { it.copy(isSyncingCloud = false) }
                    return@runCatching
                }
                prefs.updateCachedProfile(localAvatarPath = avatarLocal)

                // Push local WeRead credentials to an account that has none, or
                // pull the account's saved key onto a fresh phone/re-login.
                val localKey = _uiState.value.wereadApiKey.trim()
                val remoteWeRead = runCatching { cloud.fetchWeReadConfig() }.getOrNull()
                val effectiveWeRead = when {
                    remoteWeRead != null && !remoteWeRead.first.isBlank() -> remoteWeRead
                    localKey.isNotBlank() && (remoteWeRead == null || remoteWeRead.first.isBlank()) -> {
                        runCatching { cloud.saveWeReadConfig(localKey, _uiState.value.wereadGatewayUrl,
                            _uiState.value.wereadUserName) }
                        Triple(localKey, _uiState.value.wereadGatewayUrl, _uiState.value.wereadUserName)
                    }
                    else -> remoteWeRead
                }
                if (effectiveWeRead != null &&
                    _uiState.value.authToken == session.authToken && _uiState.value.currentUserId == me.id) {
                    prefs.setWeReadConfig(effectiveWeRead.first, effectiveWeRead.second, effectiveWeRead.third)
                    cachedClient = null
                    _uiState.update { it.copy(wereadApiKey = effectiveWeRead.first,
                        wereadGatewayUrl = effectiveWeRead.second, wereadUserName = effectiveWeRead.third) }
                }

                val remoteBooks = cloud.fetchBooks()
                val remoteMembers = cloud.fetchMembers()
                val remoteStats = try { cloud.fetchProfileStats() }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { null }
                val remoteRounds = cloud.fetchAllCoReadRounds()

                val existingList = _uiState.value.books
                val existingMap = existingList.filterNot { it.isPrivateImport }.associateBy { it.id }
                // Reconcile local preferences that may be newer on this device
                // (or absent on a fresh phone restoring a cloud account).
                val accountTheme = AppThemeMode.fromWireKey(me.themeMode)
                if (accountTheme != null && accountTheme != _uiState.value.themeMode &&
                    _uiState.value.authToken == session.authToken) {
                    themeWrites.withLock {
                        prefs.setThemeMode(accountTheme)
                        _uiState.update { it.copy(themeMode = accountTheme) }
                    }
                }
                val currentTypography = _uiState.value.readerTypography
                val cloudTypography = runCatching {
                    prefs.restoreCloudReaderTypography(me.readerPrefs.takeIf { it.length() > 0 }, currentTypography)
                }.getOrNull()
                val typographyForPush = when {
                    cloudTypography != null -> cloudTypography
                    else -> currentTypography
                }
                if (cloudTypography != null) {
                    lastStoredReaderTypography = cloudTypography
                    _uiState.update { it.copy(readerTypography = cloudTypography) }
                } else if (_uiState.value.authToken == session.authToken) {
                    runCatching { cloud.updateProfile(readerPrefs = typographyForPush.toJson()) }
                }
                val dupKey = { title: String, author: String ->
                    title.trim().lowercase(Locale.ROOT) + "||" + author.trim().lowercase(Locale.ROOT)
                }
                val localByKey = existingList.filter { !it.isRemoteBook && !it.isPrivateImport && it.id !in session.hiddenBookIds }.groupBy { dupKey(it.title, it.author) }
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

                    val localProgressEntry = progressMap[rb.id] ?: dupLocal?.let { progressMap[it.id] }
                    val localProgressTs = localProgressEntry?.updatedAt ?: prev?.progressUpdatedAt ?: 0L
                    val lp = localProgressEntry
                    val preferLocalProgress = lp != null && localProgressTs > rb.progressUpdatedAt
                    val mergedProgress = when {
                        preferLocalProgress -> lp.progressPercent
                        rb.progress > 0f || rb.progressUpdatedAt > 0L -> rb.progress
                        else -> prev?.progress ?: 0f
                    }
                    val mergedChapter = when {
                        preferLocalProgress -> lp.chapterIndex
                        rb.progress > 0f || rb.progressUpdatedAt > 0L -> rb.currentChapter
                        else -> prev?.currentChapter ?: rb.currentChapter
                    }
                    val mergedOffset = when {
                        preferLocalProgress -> lp.charOffset
                        rb.progress > 0f || rb.progressUpdatedAt > 0L -> rb.currentCharOffset
                        else -> prev?.currentCharOffset ?: rb.currentCharOffset
                    }
                    val mergedProgressTs = maxOf(rb.progressUpdatedAt, if (preferLocalProgress) localProgressTs else 0L)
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
                            lastRead = localProgressEntry?.lastReadText
                                ?.takeIf { preferLocalProgress && it.isNotBlank() }
                                ?: if (mergedProgress > 0f) "已读 ${mergedProgress.toInt()}%" else "未读",
                            currentChapter = mergedChapter,
                            currentCharOffset = mergedOffset,
                            progressUpdatedAt = mergedProgressTs,
                            coread = rb.coreadFeatured,
                            wereadProgress = maxOf(rb.wereadProgress, prev?.wereadProgress ?: 0f),
                            wereadSyncAt = rb.wereadSyncAt ?: prev?.wereadSyncAt ?: "未同步",
                            wereadChapterTitle = rb.wereadChapterTitle ?: prev?.wereadChapterTitle,
                            // A user's chosen external edition cannot be silently
                            // replaced by a shared catalogue metadata refresh.
                            wereadBookId = prev?.wereadBookId ?: rb.wereadBookId,
                            intro = rb.intro,
                            format = rb.format,
                            chapterCount = rb.chapterCount,
                            localFilePath = resolvedLocalFile,
                            coverImagePath = coverPath,
                            remoteCoverUrl = rb.coverUrl,
                            remoteFileUrl = rb.fileUrl,
                            isRemoteBook = true,
                            uploadedBy = rb.uploadedBy
                        )
                    )
                    if (preferLocalProgress && lp != null && rb.id !in _uiState.value.hiddenBookIds && _uiState.value.authToken == session.authToken) {
                        runCatching {
                            cloud.updateProgress(rb.id, lp.chapterIndex,
                                lp.charOffset, lp.progressPercent,
                                updatedAt = localProgressTs)
                        }
                    }
                }
                val remoteById = remoteBooks.associateBy { it.id }
                val remoteIds = remoteById.keys
                val remoteOwner = readingStatsOwnerKey(session.serverBaseUrl, me.id)
                var annotationHydrationIncomplete = false
                if (remoteOwner != null) {
                    val verifiedTimes = remoteStats?.bookTimes?.filterKeys { it in remoteIds } ?: buildMap {
                        // Older deployed servers may omit the new batch field.
                        // Read only the exact editions on the user's shelf; never
                        // manufacture per-book data from their aggregate total.
                        for (id in remoteBooks.filter { it.inShelf }.map { it.id }.distinct()) {
                            if (_uiState.value.authToken != session.authToken ||
                                _uiState.value.serverBaseUrl != session.serverBaseUrl) break
                            try { put(id, cloud.fetchBookReadingStats(id)) }
                            catch (cancel: CancellationException) { throw cancel }
                            catch (_: Exception) { /* Keep cached verified rows. */ }
                        }
                    }
                    if (verifiedTimes.isNotEmpty()) annotationRepo.cacheVerifiedCloudBookTimes(remoteOwner, verifiedTimes)
                    remoteStats?.dailyHistory?.let { history ->
                        annotationRepo.cacheVerifiedCloudDailyHistory(remoteOwner, history)
                    }
                    // Profile used to show cloud lifetime with no own notes.
                    // The existing authorized cloud sync can hydrate exact
                    // shelf editions without querying WeRead again or scanning
                    // the entire public catalogue on startup.
                    flushPendingReadingUploads(remoteOwner, cloud)
                    // Restore all shelf notes, bookmarks and local progress on
                    // login/re-login so a fresh device does not silently miss
                    // books without imported WeRead time.
                    val targets = remoteBooks.distinctBy { it.id }
                    val localWereadBooks = targets.mapNotNull { target ->
                        val days = runCatching { annotationRepo.loadLocalWereadDailyMap(remoteOwner, target.id) }
                            .getOrDefault(emptyMap())
                        if (days.isEmpty()) null else Triple(target, days, days.values.fold(0L) { a, b -> a + b })
                    }
                    for ((target, days, totalDays) in localWereadBooks) {
                        if (_uiState.value.authToken != session.authToken) break
                        runCatching {
                            cloud.recordReadingStats(
                                target.id,
                                totalWeReadSeconds = totalDays,
                                wereadDailyMap = days,
                                wereadBookId = _uiState.value.books.firstOrNull { it.id == target.id }?.wereadBookId
                            )
                        }
                    }
                    for (target in targets) {
                        if (_uiState.value.authToken != session.authToken ||
                            _uiState.value.serverBaseUrl != session.serverBaseUrl ||
                            (_uiState.value.currentUserId.isNotBlank() && _uiState.value.currentUserId != me.id)) break
                        try {
                            reconcileCloudAnnotations(target.id, remoteOwner, cloud)
                            reconcileCloudBookmarks(target.id, remoteOwner, cloud)
                        } catch (cancel: CancellationException) { throw cancel }
                        catch (_: Exception) { annotationHydrationIncomplete = true }
                    }
                }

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
                        isSuperAdmin = m.isSuperAdmin,
                        isFriend = m.isFriend,
                        blocked = m.blocked,
                        unread = m.unread,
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
                    if (state.authToken != session.authToken || state.serverBaseUrl != session.serverBaseUrl ||
                        (state.currentUserId.isNotBlank() && state.currentUserId != me.id))
                        return@update state.copy(isSyncingCloud = false)
                    val privateIds = state.books.filter { it.isPrivateImport }.mapTo(hashSetOf()) { it.id }
                    state.copy(
                        isSyncingCloud = false,
                        cloudShelfOwnerKey = remoteOwner,
                        profileCloudAnnotationReportOwner = remoteOwner,
                        profileCloudReportedUnderlines = remoteStats?.totalUnderlines,
                        profileCloudReportedLegacyAnnotations = remoteStats?.totalAnnotations,
                        profileCloudReportedNotes = remoteStats?.totalNotes,
                        profileCloudAnnotationFetchIncomplete = annotationHydrationIncomplete,
                        currentUserId = me.id,
                        pendingCloudShelfChanges = state.pendingCloudShelfChanges.filterKeys { it in remoteIds },
                        currentDisplayName = me.displayName,
                        currentMotto = me.motto,
                        currentAvatarUrl = me.avatarUrl.orEmpty(),
                        localAvatarPath = avatarLocal,
                        isAdmin = me.isAdmin,
                        isSuperAdmin = me.isSuperAdmin,
                        // The HTTP work above suspends. Preserve editions imported/removed
                        // (and local progress changes) while the catalog was in flight.
                        books = mergedBooks.filterNot { it.id in privateIds }.map { merged ->
                            val latest = state.books.firstOrNull { it.id == merged.id }
                            val previous = existingMap[merged.id]
                            var next = merged
                            if (latest != null && latest.wereadBookId != null &&
                                (latest.wereadBookId != previous?.wereadBookId || latest.wereadBookId != remoteById[merged.id]?.wereadBookId)) {
                                next = next.copy(wereadBookId = latest.wereadBookId, wereadProgress = latest.wereadProgress,
                                    wereadSyncAt = latest.wereadSyncAt, wereadChapterTitle = latest.wereadChapterTitle)
                            }
                            val pendingMembership = state.pendingCloudShelfChanges[merged.id]
                            if (pendingMembership != null) next = next.copy(inShelf = pendingMembership)
                            else if (latest != null && shelfVersions[merged.id] != versionsAtRequest[merged.id])
                                next = next.copy(inShelf = latest.inShelf)
                            if (latest != null && latest.localFilePath != previous?.localFilePath && latest.localFilePath != null) {
                                next = next.copy(localFilePath = latest.localFilePath, chapterCount = latest.chapterCount)
                            }
                            if (latest != null && previous != null &&
                                (latest.id in state.hiddenBookIds || latest.progressUpdatedAt > merged.progressUpdatedAt ||
                                    latest.currentChapter != previous.currentChapter ||
                                    latest.currentCharOffset != previous.currentCharOffset ||
                                    latest.progress != previous.progress)) {
                                next = next.copy(currentChapter = latest.currentChapter, currentCharOffset = latest.currentCharOffset,
                                    progress = latest.progress, lastRead = latest.lastRead,
                                    progressUpdatedAt = maxOf(latest.progressUpdatedAt, merged.progressUpdatedAt))
                            }
                            next
                        } + state.books.filter { it.isPrivateImport ||
                            (!it.isRemoteBook && it.id !in remoteIds && it.id !in consumedDuplicateLocalIds) },
                        members = mappedMembers,
                        allCoReadRounds = mappedRounds
                    )
                }
                persistAll()
                remoteOwner?.let { owner ->
                    if (_uiState.value.readingOwnerKey == owner) pushDirtyProgress(owner, cloud)
                }
                refreshProfileStats()
            }.onSuccess {
                if (!silent) showToast("已与云端书房完成同步")
            }.onFailure { err ->
                val current = _uiState.value
                if (current.authToken == session.authToken && current.serverBaseUrl == session.serverBaseUrl) {
                    if (!handleCloudAuthErrorIf401(err) && !silent) {
                        showToast((err as? DengyeApiException)?.friendlyMessage ?: "云端同步失败")
                    }
                }
            }
            } finally {
                _uiState.update { it.copy(isSyncingCloud = false) }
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
