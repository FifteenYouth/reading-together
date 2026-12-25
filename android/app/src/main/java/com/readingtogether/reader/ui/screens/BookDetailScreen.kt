package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.SeedData
import com.readingtogether.reader.data.WeReadClient
import com.readingtogether.reader.data.WeReadSearchBook
import com.readingtogether.reader.data.rangesOverlap
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.SearchIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import dev.chrisbanes.haze.HazeState
import java.util.Locale

@Composable
fun BookDetailScreen(
    book: BookItem,
    introExpanded: Boolean,
    isSyncing: Boolean,
    chaptersPreview: List<com.readingtogether.reader.data.ChapterPreview> = SeedData.chapters,
    coReadAnnotations: List<CoReadAnnotation> = emptyList(),
    personalAnnotations: List<BookAnnotation> = emptyList(),
    onBack: () -> Unit,
    onToggleIntro: () -> Unit,
    onToggleShelf: () -> Unit,
    onToggleBookCoRead: () -> Unit,
    onSyncWeRead: () -> Unit,
    onOpenScraper: () -> Unit,
    onStartRead: (chapterIndex: Int?) -> Unit,
    onMore: (String) -> Unit
) {
    val colors = LocalDengyeColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 28.dp)
    ) {
        // 封面主色柔和氛围头图
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(410.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                book.aura.copy(alpha = if (colors.isDark) 0.42f else 0.34f),
                                book.aura.copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.glass)
                            .border(0.8.dp, colors.glassBorder, CircleShape)
                            .tapScale(onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        BackIcon(tint = colors.text, size = 18.dp)
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.glass)
                            .border(0.8.dp, colors.glassBorder, CircleShape)
                            .tapScale(onOpenScraper)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        SearchIcon(tint = colors.text, size = 13.5.dp)
                        Text("刮削信息", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                LiteraryBookCover(
                    book = book,
                    titleSize = 19.sp,
                    paddingHorizontal = 12.dp,
                    paddingVertical = 14.dp,
                    modifier = Modifier.width(126.dp).height(184.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = book.title,
                    color = colors.text,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = if (book.translator.isNotEmpty()) "${book.author} · ${book.translator} 译" else book.author,
                    color = colors.text2,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(book.category, book.words, book.format).forEach { tag ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.chipBg)
                                .border(0.6.dp, colors.glassBorder, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(tag, color = colors.text2, fontSize = 11.5.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(colors.text)
                            .tapScale { onStartRead(null) }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                book.progress >= 100f -> "重读此书"
                                book.progress > 0f -> "继续阅读"
                                else -> "开始阅读"
                            },
                            color = colors.bgSolid,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.glass)
                            .border(0.9.dp, colors.glassBorder, CircleShape)
                            .tapScale(onToggleShelf)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (book.inShelf) "已在书架" else "加入书架",
                            color = colors.text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 简介卡
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .animateContentSize(),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("简介", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "刮削信息",
                            color = colors.text3,
                            fontSize = 12.sp,
                            modifier = Modifier.tapScale(onOpenScraper)
                        )
                        Text(
                            text = if (introExpanded) "收起" else "展开",
                            color = colors.accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.tapScale(onToggleIntro)
                        )
                    }
                }
                Text(
                    text = book.intro,
                    color = colors.text2,
                    fontSize = 13.5.sp,
                    lineHeight = 23.sp,
                    fontFamily = FontFamily.Serif,
                    maxLines = if (introExpanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (book.publisher.isNotBlank()) {
                    Text(
                        text = "出版社：${book.publisher}",
                        color = colors.text3,
                        fontSize = 11.5.sp,
                        modifier = Modifier.tapScale { onMore("出版社：${book.publisher}") }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 附加「共读与微信读书同步」毛玻璃卡
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("共读与同步", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (book.coread) colors.friendSoft else colors.chipBg)
                            .border(0.6.dp, if (book.coread) colors.friend.copy(alpha = 0.25f) else colors.glassBorder, CircleShape)
                            .tapScale(onToggleBookCoRead)
                            .padding(horizontal = 10.dp, vertical = 3.5.dp)
                    ) {
                        Text(
                            text = if (book.coread) "共读第 ${book.coreadDay.coerceAtLeast(1)} 日" else "单人阅读",
                            color = if (book.coread) colors.friendText else colors.text2,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (coReadAnnotations.isNotEmpty()) {
                    val overlapCount = coReadAnnotations.count { cr ->
                        personalAnnotations.any { my ->
                            my.isAnchored && my.chapterIndex == cr.chapterIndex &&
                                rangesOverlap(cr.startOffset, cr.endOffset, my.startOffset, my.endOffset)
                        }
                    }
                    Text(
                        text = buildString {
                            append("书友共读 · ${coReadAnnotations.size} 条想法")
                            if (overlapCount > 0) append(" · $overlapCount 处心有灵犀")
                        },
                        color = if (overlapCount > 0) Color(0xFFC48618) else colors.text3,
                        fontSize = 11.5.sp,
                        fontWeight = if (overlapCount > 0) FontWeight.Medium else FontWeight.Normal
                    )
                }

                ProgressReaderRow("周", "我", book.progress, colors.accent)
                if (book.coread && book.friendName.isNotEmpty()) {
                    ProgressReaderRow(book.friendInitial, book.friendName, book.friendProgress, colors.friend)
                }

                HorizontalDivider(thickness = 0.7.dp, color = colors.divider)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "微信读书进度 · ${String.format(Locale.US, "%.1f%%", book.wereadProgress)}",
                            color = colors.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (book.wereadBookId != null) "已绑定微信读书 · 上次同步：${book.wereadSyncAt}"
                            else "上次同步：${book.wereadSyncAt}",
                            color = colors.text3,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.chipBg)
                            .border(0.8.dp, colors.glassBorder, CircleShape)
                            .tapScale(onSyncWeRead)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (isSyncing) "同步中…" else "立即同步",
                            color = colors.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 目录预览卡
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("目录", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
                    Text("${book.chapterCount.coerceAtLeast(chaptersPreview.size)} 章", color = colors.text3, fontSize = 12.sp)
                }
                chaptersPreview.forEachIndexed { idx, ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tapScale { onStartRead(idx) }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ch.title,
                            color = colors.text,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Serif,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(colors.friend))
                            Text(if (ch.noteCount > 0) "${ch.noteCount} 条" else "阅读", color = colors.text3, fontSize = 12.sp)
                        }
                    }
                    if (idx < chaptersPreview.lastIndex) {
                        HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                    }
                }
            }
        }
    }
}

/**
 * TMDB 式微信读书书城元数据与高清封面刮削毛玻璃面板
 */
@Composable
fun BookMetadataScraperSheet(
    visible: Boolean,
    initialQuery: String,
    isWeReadConnected: Boolean,
    results: List<WeReadSearchBook>,
    isSearching: Boolean,
    applyingBookId: String?,
    errorMessage: String?,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onApply: (WeReadSearchBook) -> Unit,
    onOpenWeReadConfig: () -> Unit
) {
    val colors = LocalDengyeColors.current
    var query by remember(visible, initialQuery) { mutableStateOf(initialQuery) }

    LaunchedEffect(visible, initialQuery) {
        if (visible) query = initialQuery
    }

    GlassOverlaySheet(
        visible = visible,
        title = "刮削书籍信息",
        hazeState = hazeState,
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.chipBg)
                    .border(0.8.dp, colors.glassBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchIcon(tint = colors.text3, size = 15.dp)
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("输入书名或作者关键词", color = colors.text3, fontSize = 13.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = colors.text, fontSize = 13.sp),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent)
                    .tapScale { if (!isSearching) onSearch(query) }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(if (isSearching) "搜索中" else "搜索", color = Color(0xFFFFFDF9), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }
        }

        when {
            !isWeReadConnected -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.chipBg)
                        .border(0.6.dp, colors.glassBorder, RoundedCornerShape(18.dp))
                        .padding(vertical = 26.dp, horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("刮削书城信息需先配置微信读书 API Key", color = colors.text2, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accent)
                            .tapScale(onOpenWeReadConfig)
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                    ) {
                        Text("去配置", color = Color(0xFFFFFDF9), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            isSearching -> {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                }
            }
            !errorMessage.isNullOrBlank() && results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    Text(errorMessage, color = colors.text3, fontSize = 12.5.sp, textAlign = TextAlign.Center)
                }
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    results.forEach { item ->
                        val isApplyingThis = applyingBookId == item.bookId
                        ScraperResultRow(
                            item = item,
                            isApplying = isApplyingThis,
                            disabled = applyingBookId != null,
                            onApply = { onApply(item) }
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun ScraperResultRow(
    item: WeReadSearchBook,
    isApplying: Boolean,
    disabled: Boolean,
    onApply: () -> Unit
) {
    val colors = LocalDengyeColors.current
    var thumb by remember(item.cover) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.cover) {
        if (item.cover.isNotBlank()) {
            thumb = WeReadClient.loadThumbnailBitmap(item.cover)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.chipBg)
            .border(0.6.dp, colors.glassBorder, RoundedCornerShape(16.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(68.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.divider),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = item.title.take(1),
                    color = colors.text3,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Serif
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = item.title.ifBlank { "未命名" },
                color = colors.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Serif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val metaLine = buildString {
                if (item.author.isNotBlank()) append(item.author)
                if (item.translator.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append("${item.translator} 译")
                }
                if (item.publisher.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(item.publisher)
                }
            }
            if (metaLine.isNotEmpty()) {
                Text(metaLine, color = colors.text2, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (item.intro.isNotBlank()) {
                Text(item.intro, color = colors.text3, fontSize = 11.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (isApplying) colors.accentSoft else colors.text)
                .tapScale { if (!disabled) onApply() }
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = if (isApplying) "应用中" else "应用",
                color = if (isApplying) colors.accent else colors.bgSolid,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ProgressReaderRow(initial: String, name: String, progress: Float, barColor: Color) {
    val colors = LocalDengyeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(26.dp).clip(CircleShape).background(barColor),
            contentAlignment = Alignment.Center
        ) {
            Text(initial, color = Color(0xFFFFFDF8), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
        }
        Text(name, color = colors.text, fontSize = 13.sp, modifier = Modifier.width(38.dp))
        Box(
            modifier = Modifier.weight(1f).height(3.5.dp).clip(CircleShape).background(colors.track)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth((progress / 100f).coerceIn(0f, 1f))
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
        Text(
            text = String.format(Locale.US, "%.1f%%", progress),
            color = colors.text2,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(42.dp),
            textAlign = TextAlign.End
        )
    }
}
