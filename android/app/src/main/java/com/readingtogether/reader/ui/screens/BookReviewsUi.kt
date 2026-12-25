package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.BookReview
import com.readingtogether.reader.data.BookReviewPage
import com.readingtogether.reader.data.BookReviewValidation
import com.readingtogether.reader.data.ReviewKind
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import dev.chrisbanes.haze.HazeState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ReviewKind.label: String get() = if (this == ReviewKind.SHORT) "短评" else "长评"
private val ReviewKind.contentLimit: Int get() = if (this == ReviewKind.SHORT) BookReviewValidation.SHORT_MAX else BookReviewValidation.LONG_MAX
private val BookItem.isLocalReviewBook: Boolean get() = isPrivateImport || !isRemoteBook
private const val ReviewTitleLimit = BookReviewValidation.TITLE_MAX
private fun String.reviewLength(): Int = BookReviewValidation.length(this)

internal fun LazyListScope.bookReviewItems(
    book: BookItem,
    page: BookReviewPage?,
    selectedKind: ReviewKind?,
    loading: Boolean,
    error: String?,
    unsupported: Boolean,
    canWrite: Boolean,
    onSelectKind: (ReviewKind?) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onLogin: () -> Unit,
    onCompose: (ReviewKind) -> Unit,
    onOpen: (BookReview) -> Unit
) {
    val reviews = page?.reviews.orEmpty()
    val more = page?.nextOffset != null
    item("reviews-header") {
        val c = LocalDengyeColors.current
        DetailPaperSection(bottom = reviews.isEmpty() && !more) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (book.isLocalReviewBook) "我的书评" else "书友的书评",
                        Modifier.semantics { heading() }, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (book.isLocalReviewBook) "私人的阅读笔记，仅保存在这台设备。" else "短评记录一瞬感想，长评保留完整的阅读思考。",
                        color = c.text2, fontSize = 12.sp, lineHeight = 18.sp)
                }
                if (canWrite && !unsupported && (page != null || book.isLocalReviewBook)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailFooterAction("写短评", { onCompose(ReviewKind.SHORT) }, Modifier.weight(1f), primary = false)
                        DetailFooterAction("写长评", { onCompose(ReviewKind.LONG) }, Modifier.weight(1f), primary = true)
                    }
                }
                if (page != null && !unsupported) {
                    ReviewFilters(page, selectedKind, onSelectKind)
                }
                when {
                    unsupported -> ReviewStatus("当前服务器尚未支持书评",
                        "需要更新云端书房服务端后才能查看和发表。已有阅读记录不受影响。",
                        onAction = onRefresh, action = "重新检测")
                    loading && page == null -> ReviewLoading("正在读取书评…")
                    error != null -> ReviewStatus("书评暂时不可用", error, onAction = onRefresh, action = "重试")
                    page == null && !book.isLocalReviewBook && !canWrite -> ReviewStatus("登录书房查看书评",
                        "登录后即可查看并发表书评。", onAction = onLogin, action = "登录云端书房")
                    page == null -> ReviewStatus("尚未取得书评", "可重新加载这本书的书评。",
                        onAction = onRefresh, action = "重新加载")
                    reviews.isEmpty() && !loading -> ReviewStatus(
                        if (selectedKind == null) "还没有书评" else "还没有${selectedKind.label}",
                        if (book.isLocalReviewBook) "读到值得记住的地方，就把感想写下来。" else "欢迎留下这本书的阅读感想。"
                    )
                }
                if (page != null && !canWrite && !book.isLocalReviewBook && !unsupported) {
                    CollectionAction("登录后发表书评", onLogin, Modifier.fillMaxWidth(), filled = true)
                }
            }
        }
    }
    // Entries arrive already filtered by the repository/query. Counts represent the actual
    // whole book; never infer an empty kind by filtering an incomplete local page.
    items(reviews, key = { "review:${it.id}" }) { review ->
        DetailPaperSection(bottom = review.id == reviews.lastOrNull()?.id && !more && !loading) {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = LocalDengyeColors.current.divider, thickness = .5.dp)
            ReviewPreviewCard(review, onOpen = { onOpen(review) })
        }
    }
    if (more || (loading && page != null)) item("reviews-more") {
        DetailPaperSection(bottom = true) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (loading) ReviewLoading("正在加载…")
                else if (more) CollectionAction("加载更多书评", onLoadMore, Modifier.fillMaxWidth(), filled = true)
            }
        }
    }
}

@Composable
private fun ReviewFilters(page: BookReviewPage, selected: ReviewKind?, onSelect: (ReviewKind?) -> Unit) {
    val c = LocalDengyeColors.current
    val options = listOf(
        null to "全部 ${page.shortCount.toLong() + page.longCount.toLong()}",
        ReviewKind.SHORT to "短评 ${page.shortCount}",
        ReviewKind.LONG to "长评 ${page.longCount}"
    )
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("review-kind-filter")) {
        if (maxWidth.value / options.size >= options.maxOf { it.second.length } * 9f * fontScale + 13f) {
            MochiSegmentedControl(
                selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0),
                onSelect = { index -> options.getOrNull(index)?.let { onSelect(it.first) } },
                items = remember(options) { options.map { it.second }.toImmutableList() },
                colors = MochiSegmentedDefaults.colors(track = c.chipBg,
                    thumb = if (c.isDark) lerp(c.bgSolid, c.text, .12f) else c.bgSolid,
                    selectedContent = c.text, content = c.text2,
                    shadow = Color.Black.copy(alpha = if (c.isDark) .20f else .10f)),
                behavior = MochiSegmentedDefaults.behavior(height = (40f + 10f * (fontScale - 1f).coerceAtLeast(0f)).dp,
                    segmentPadding = 6.dp, gel = .78f),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            // No clipped counts or horizontal scrolling trap at enlarged text sizes.
            Column(Modifier.fillMaxWidth().selectableGroup().clip(RoundedCornerShape(14.dp)).background(c.chipBg)
                .padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.forEach { (kind, label) ->
                    val active = selected == kind
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp))
                        .background(if (active) c.bgSolid else Color.Transparent)
                        .selectable(active, role = Role.Tab) { onSelect(kind) }
                        .heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart) {
                        Text(label, color = if (active) c.text else c.text2, fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewStatus(title: String, explanation: String, onAction: (() -> Unit)? = null, action: String = "") {
    val c = LocalDengyeColors.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(c.chipBg).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Text(explanation, color = c.text2, fontSize = 13.sp, lineHeight = 20.sp)
        if (onAction != null) CollectionAction(action, onAction, Modifier.fillMaxWidth(), filled = true)
    }
}

@Composable
private fun ReviewLoading(label: String) {
    val c = LocalDengyeColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), color = c.accent, strokeWidth = 1.8.dp)
        Text(label, color = c.text2, fontSize = 13.sp)
    }
}

@Composable
private fun ReviewByline(review: BookReview) {
    val c = LocalDengyeColors.current
    val name = if (review.isLocal) "我 · 本机" else review.authorName.ifBlank { "书友" }
    val date = remember(review.createdAt, review.updatedAt) {
        val millis = review.updatedAt.takeIf { it > 0 } ?: review.createdAt
        if (millis > 0L) SimpleDateFormat("yyyy.MM.dd", Locale.CHINA).format(Date(millis)) else "日期未记录"
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        DengyeUserAvatar(initial = if (review.isLocal) "我" else review.authorInitial.ifBlank { name.take(1) },
            fallbackColor = c.friend, avatarUrl = review.authorAvatarUrl.takeUnless { review.isLocal }, size = 30.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name + if (review.isMine && !review.isLocal) " · 我" else "",
                color = c.text, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
            Text(date + if (review.updatedAt > review.createdAt) " · 已编辑" else "",
                color = c.text3, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Box(Modifier.clip(RoundedCornerShape(7.dp)).background(c.chipBg).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(review.kind.label, color = c.text2, fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ReviewPreviewCard(review: BookReview, onOpen: () -> Unit) {
    val c = LocalDengyeColors.current
    Column(Modifier.fillMaxWidth().testTag("review-preview-${review.id}")
        .clickable(role = Role.Button, onClickLabel = "查看完整${review.kind.label}", onClick = onOpen)
        .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ReviewByline(review)
        if (review.kind == ReviewKind.LONG) Text(review.title, color = c.text, fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold, lineHeight = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(review.content, color = c.text, fontSize = 14.sp, lineHeight = 22.sp,
            maxLines = if (review.kind == ReviewKind.LONG) 4 else 3, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (review.kind == ReviewKind.LONG) "阅读全文" else "查看短评", Modifier.weight(1f),
                color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            ChevronRightIcon(c.text3, size = 14.dp)
        }
    }
}

@Composable
internal fun BookReviewReadSheet(
    book: BookItem,
    review: BookReview?,
    canWrite: Boolean,
    onDismiss: () -> Unit,
    onEdit: (BookReview) -> Unit,
    onDelete: suspend (String) -> Result<Unit>
) {
    val c = LocalDengyeColors.current
    val scope = rememberCoroutineScope()
    var confirmDelete by rememberSaveable(review?.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable(review?.id) { mutableStateOf<String?>(null) }
    GlassOverlaySheet(true, review?.kind?.label ?: "书评", remember { HazeState() }, onDismiss, canDismiss = !busy) {
        if (review == null) {
            Text("这篇书评暂不可用，请返回列表后重新加载。", color = c.text2, fontSize = 14.sp)
        } else {
            Text("《${book.title}》", color = c.text2, fontSize = 13.sp, lineHeight = 19.sp)
            ReviewByline(review)
            if (review.isMine && canWrite) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailFooterAction("编辑书评", { onEdit(review) }, Modifier.weight(1f), primary = false, enabled = !busy)
                DetailFooterAction("删除书评", { error = null; confirmDelete = true }, Modifier.weight(1f), primary = false, enabled = !busy)
            }
            HorizontalDivider(color = c.divider, thickness = .5.dp)
            if (review.kind == ReviewKind.LONG) Text(review.title, Modifier.semantics { heading() },
                color = c.text, fontSize = 23.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold)
            Text(review.content, Modifier.testTag("review-full-body"), color = c.text, fontSize = 15.sp, lineHeight = 25.sp)
        }
    }
    if (confirmDelete && review != null && review.isMine && canWrite) {
        AlertDialog(onDismissRequest = { if (!busy) confirmDelete = false }, containerColor = c.bgSolid,
            title = { Text("删除这篇${review.kind.label}？", color = c.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (review.isLocal) "这会移除本机保存的这篇书评，不影响书籍或阅读记录。"
                    else "这会从云端书房移除你发表的这篇书评，其他书友也将无法查看。", color = c.text2, fontSize = 14.sp, lineHeight = 22.sp)
                    error?.let { ReviewError(it) }
                }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmDelete = false }) { Text("取消", color = c.text2) } },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val result = runReviewOperation { onDelete(review.id) }
                            if (result.isSuccess) { confirmDelete = false; onDismiss() }
                            else error = reviewOperationError(result, "删除失败，请重试")
                        } finally { busy = false }
                    }
                }) { Text(if (busy) "正在删除…" else "确认删除", color = c.accent) }
            })
    }
}

@Composable
internal fun BookReviewEditorSheet(
    book: BookItem,
    kind: ReviewKind,
    editingId: String?,
    initialReview: BookReview?,
    onDismiss: () -> Unit,
    onSave: suspend (String?, ReviewKind, String, String) -> Result<Unit>
) {
    val c = LocalDengyeColors.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val initialTitle = initialReview?.title.orEmpty()
    val initialBody = initialReview?.content.orEmpty()
    var title by rememberSaveable(book.id, kind.name, editingId) { mutableStateOf(initialTitle) }
    var body by rememberSaveable(book.id, kind.name, editingId) { mutableStateOf(initialBody) }
    var busy by remember { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable(book.id, kind.name, editingId) { mutableStateOf(false) }
    var error by rememberSaveable(book.id, kind.name, editingId) { mutableStateOf<String?>(null) }
    val isEditing = editingId != null
    val missingTarget = isEditing && (initialReview == null || !initialReview.isMine || initialReview.kind != kind)
    val long = kind == ReviewKind.LONG
    val titleLength = title.trim().reviewLength()
    val bodyLength = body.trim().reviewLength()
    val validationError = BookReviewValidation.validate(kind, if (long) title.trim() else "", body.trim())
    val dirty = title != initialTitle || body != initialBody
    val dismiss: () -> Unit = {
        if (!busy) {
            focus.clearFocus()
            if (dirty) confirmDiscard = true else onDismiss()
        }
    }
    GlassOverlaySheet(true, if (isEditing) "编辑${kind.label}" else "写${kind.label}",
        remember { HazeState() }, dismiss, canDismiss = !busy) {
        Text("《${book.title}》", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 23.sp)
        Text(if (book.isLocalReviewBook) "仅保存到这台设备，不会上传至云端书房。"
            else "发表后，云端书房中的其他书友可以看到这篇书评。",
            color = c.text2, fontSize = 13.sp, lineHeight = 20.sp)
        if (missingTarget) {
            ReviewStatus("无法编辑此书评", "请返回列表，重新加载并选择自己的书评。")
        } else {
            if (long) ReviewEditorField("书评标题", title, "为这篇长评写一个标题", titleLength, ReviewTitleLimit,
                singleLine = true, enabled = !busy, onChange = { title = it; error = null })
            ReviewEditorField("书评正文", body,
                if (long) "从作品、人物、语言或阅读感受出发，写下你的完整思考。" else "此时此刻，你对这本书有什么感想？",
                bodyLength, kind.contentLimit, singleLine = false, enabled = !busy, onChange = { body = it; error = null },
                minLines = if (long) 7 else 4)
            if ((body.isNotBlank() && (long && title.isNotBlank() || !long) ||
                    titleLength > ReviewTitleLimit || bodyLength > kind.contentLimit) && validationError != null)
                ReviewError(validationError)
            error?.let { ReviewError(it) }
            DetailFooterAction(
                if (busy) "正在保存…" else if (isEditing) "保存修改" else if (book.isLocalReviewBook) "保存${kind.label}" else "发表${kind.label}",
                {
                    focus.clearFocus()
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val result = runReviewOperation { onSave(editingId, kind, if (long) title.trim() else "", body.trim()) }
                            if (result.isSuccess) onDismiss()
                            else error = reviewOperationError(result, "保存失败，已保留草稿。请重试。")
                        } finally { busy = false }
                    }
                },
                Modifier.fillMaxWidth(), primary = true, enabled = !busy && validationError == null
            )
        }
    }
    if (confirmDiscard) AlertDialog(onDismissRequest = { confirmDiscard = false }, containerColor = c.bgSolid,
        title = { Text("放弃未保存的书评？", color = c.text) },
        text = { Text("未提交的内容将丢失。", color = c.text2, fontSize = 14.sp) },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("继续编辑", color = c.text2) } },
        confirmButton = { TextButton(onClick = { confirmDiscard = false; onDismiss() }) { Text("放弃草稿", color = c.accent) } })
}

@Composable
private fun ReviewEditorField(
    label: String, value: String, placeholder: String, count: Int, limit: Int,
    singleLine: Boolean, enabled: Boolean, onChange: (String) -> Unit, minLines: Int = 1
) {
    val c = LocalDengyeColors.current
    val shape = RoundedCornerShape(15.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text("$count / $limit", color = if (count > limit) c.accent else c.text2, fontSize = 12.sp)
        }
        BasicTextField(value, onValueChange = onChange, enabled = enabled, singleLine = singleLine,
            minLines = minLines, maxLines = if (singleLine) 1 else 13,
            textStyle = TextStyle(fontFamily = VresoSans, color = c.text, fontSize = 15.sp, lineHeight = 24.sp),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (singleLine) ImeAction.Next else ImeAction.Default),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().clip(shape).background(c.chipBg)
                    .border(.7.dp, if (count > limit) c.accent else c.divider, shape)
                    .heightIn(min = if (singleLine) 48.dp else 112.dp)
                    .padding(horizontal = 13.dp, vertical = 12.dp)) {
                    if (value.isEmpty()) Text(placeholder, color = c.text2, fontSize = 14.sp, lineHeight = 22.sp)
                    inner()
                }
            })
    }
}

@Composable
private fun ReviewError(message: String) {
    val c = LocalDengyeColors.current
    Text(message, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = c.accent, fontSize = 13.sp, lineHeight = 20.sp)
}

private suspend fun runReviewOperation(operation: suspend () -> Result<Unit>): Result<Unit> =
    try { operation() }
    catch (cancel: CancellationException) { throw cancel }
    catch (err: Exception) { Result.failure(err) }

private fun reviewOperationError(result: Result<Unit>, fallback: String): String =
    result.exceptionOrNull()?.message?.trim()?.take(200)?.takeIf { it.isNotEmpty() } ?: fallback
