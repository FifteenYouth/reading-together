package com.readingtogether.reader.data

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Identity scope for review ownership. Never use title matching or send local/private IDs. */
@Immutable
internal data class BookReviewScope(
    val bookId: String,
    val local: Boolean,
    val server: String = "",
    val account: String = ""
)

internal fun reviewScopeFor(book: BookItem?, state: ReaderUiState): BookReviewScope? {
    book ?: return null
    return if (book.isPrivateImport || !book.isRemoteBook) BookReviewScope(book.id, local = true)
    else if (state.isCloudSignedIn && state.currentUserId.isNotBlank())
        BookReviewScope(book.id, false, state.serverBaseUrl.trimEnd('/'), state.currentUserId)
    else null
}

@Immutable
internal data class DetailReviewUiState(
    val scope: BookReviewScope? = null,
    val kind: ReviewKind? = null,
    val page: BookReviewPage? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val unsupported: Boolean = false
) {
    fun forBook(book: BookItem, state: ReaderUiState): DetailReviewUiState {
        val expected = reviewScopeFor(book, state)
        return if (scope == expected) this else DetailReviewUiState(scope = expected)
    }
}

/** The owner/detail/access scope changes independently of a dialog coroutine.
 * Every HTTP response and mutation is rechecked before affecting visible state. */
internal class LocalReviewAccessException(message: String) : IllegalStateException(message)

internal class BookDetailReviewCoordinator(
    context: Context,
    private val work: CoroutineScope,
    private val ui: StateFlow<ReaderUiState>,
    private val cloudForBook: (String) -> DengyeApiClient?,
    private val keepLocalBeforeWrite: suspend (BookItem) -> BookItem,
    private val unauthorized: (Throwable) -> Boolean
) {
    private val local = ReviewRepository(context.applicationContext)
    private val _state = MutableStateFlow(DetailReviewUiState())
    val state: StateFlow<DetailReviewUiState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var generation = 0L
    private val mutation = Mutex()

    private data class Access(val key: BookReviewScope, val book: BookItem, val token: String, val cloud: DengyeApiClient?)

    init {
        work.launch {
            // A renewed token on the same account also invalidates an old in-flight
            // request; otherwise a discarded response could leave loading stuck.
            var priorToken = ""
            ui.map { state ->
                val key = reviewScopeFor(state.detailBook, state)
                key to if (key != null && !key.local) state.authToken else ""
            }.distinctUntilChanged().collect { (key, token) ->
                if (_state.value.scope != key || priorToken != token) {
                    priorToken = token
                    rebind(key)
                    if (key != null) load(null, append = false)
                }
            }
        }
    }

    private fun access(): Access? {
        val current = ui.value
        val book = current.detailBook ?: return null
        val key = reviewScopeFor(book, current) ?: return null
        if (key.local) return Access(key, book, "", null)
        // Only true cloud catalogue books reach the HTTP client, including cached copies.
        val cloud = cloudForBook(book.id) ?: return null
        return Access(key, book, current.authToken, cloud)
    }

    private fun stillCurrent(access: Access): Boolean {
        val state = ui.value
        return reviewScopeFor(state.detailBook, state) == access.key &&
            (access.key.local || state.authToken == access.token)
    }

    private fun rebind(key: BookReviewScope?) {
        generation++
        loadJob?.cancel()
        loadJob = null
        _state.value = DetailReviewUiState(scope = key)
    }

    fun refresh() {
        val current = access()?.key
        load(_state.value.kind.takeIf { _state.value.scope == current }, append = false)
    }
    fun select(kind: ReviewKind?) = load(kind, append = false)
    fun loadMore() {
        if (_state.value.scope == access()?.key && _state.value.page?.nextOffset != null && !_state.value.loading)
            load(_state.value.kind, append = true)
    }

    private fun load(kind: ReviewKind?, append: Boolean) {
        val access = access() ?: run { rebind(null); return }
        val before = _state.value
        val priorPage = before.page.takeIf { before.scope == access.key && before.kind == kind }
        val offset = if (append) priorPage?.nextOffset ?: return else 0
        generation++
        val request = generation
        loadJob?.cancel()
        _state.value = DetailReviewUiState(scope = access.key, kind = kind,
            page = priorPage, loading = true)
        loadJob = work.launch {
            try {
                val result = if (access.key.local) local.listReviews(access.book, kind, offset)
                else access.cloud!!.fetchBookReviews(access.book.id, kind, offset)
                if (request == generation && stillCurrent(access)) {
                    val combined = if (append && priorPage != null) result.copy(
                        reviews = (priorPage.reviews + result.reviews).distinctBy { it.id }) else result
                    _state.value = DetailReviewUiState(access.key, kind, combined)
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                if (request == generation && stillCurrent(access)) {
                    val unsupported = !access.key.local && (failure as? DengyeApiException)?.errorCode == "review_api_unavailable"
                    _state.value = DetailReviewUiState(access.key, kind, priorPage, error = if (unsupported)
                        "当前服务器暂未提供书评接口，请升级服务端后重试。" else message(failure, access.key.local),
                        unsupported = unsupported)
                    if (!access.key.local) unauthorized(failure)
                }
            }
        }
    }

    private fun message(failure: Throwable, local: Boolean): String {
        if (local) return "本机书评操作未完成，请重试。"
        return when ((failure as? DengyeApiException)?.statusCode) {
            400, 422 -> "书评内容不符合格式或长度限制。"
            401 -> "登录已过期，请重新登录。"
            403 -> "只能修改或删除自己发布的书评。"
            404 -> "书目或书评不存在，或服务器尚未升级书评接口。"
            409 -> "书评已变化，请刷新后重试。"
            429 -> "请求过于频繁，请稍后重试。"
            else -> "无法连接书房或服务暂不可用，请重试。"
        }
    }

    suspend fun save(id: String?, kind: ReviewKind, title: String, content: String): Result<Unit> {
        BookReviewValidation.validate(kind, title, content)?.let { return Result.failure(IllegalArgumentException(it)) }
        return performMutation { access ->
            if (access.key.local) {
                if (id == null) local.createReview(access.book, kind, title, content)
                else local.updateReview(access.book, id, kind, title, content)
            } else {
                if (id == null) access.cloud!!.createBookReview(access.book.id, kind, title, content)
                else access.cloud!!.updateBookReview(access.book.id, id, kind, title, content)
            }
        }
    }

    suspend fun delete(id: String): Result<Unit> = performMutation { access ->
        if (access.key.local) local.deleteReview(access.book, id)
        else access.cloud!!.deleteBookReview(access.book.id, id)
    }

    /** A confirmed save survives the editor leaving composition, but never switches
     * accounts or substitutes a different book. A failed form remains recoverable. */
    private suspend fun performMutation(action: suspend (Access) -> Unit): Result<Unit> {
        val selected = access() ?: return Result.failure(IllegalStateException("请先登录书房。"))
        return work.async {
            mutation.withLock {
                if (!stillCurrent(selected)) return@withLock Result.failure(IllegalStateException("书目或账号已经切换。"))
                try {
                    // A legacy local edition must not silently become a cloud cache
                    // after a private review has been recorded.
                    val safe = if (selected.key.local) selected.copy(book = keepLocalBeforeWrite(selected.book)) else selected
                    action(safe)
                    if (stillCurrent(selected)) load(_state.value.kind, append = false)
                    Result.success(Unit)
                } catch (cancel: CancellationException) { throw cancel }
                catch (failure: Exception) {
                    if (!selected.key.local && stillCurrent(selected)) unauthorized(failure)
                    Result.failure(IllegalStateException(if (failure is LocalReviewAccessException) failure.message else
                        message(failure, selected.key.local)))
                }
            }
        }.await()
    }
}
