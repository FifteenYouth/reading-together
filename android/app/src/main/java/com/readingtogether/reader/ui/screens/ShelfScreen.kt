package com.readingtogether.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.PlusIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import java.util.Locale

@Composable
fun ShelfScreen(
    state: ReaderUiState,
    onSetFilter: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onQuickRead: (BookItem) -> Unit,
    onImportLocalBook: () -> Unit
) {
    val colors = LocalDengyeColors.current
    val focus = state.books.firstOrNull { it.id == "siddhartha" }
        ?: state.books.firstOrNull { it.inShelf }
        ?: state.books.first()
    val shelfBooks = state.books.filter { b ->
        b.inShelf && when (state.shelfFilter) {
            "reading" -> b.progress > 0f && b.progress < 100f
            "coread" -> b.coread
            else -> true
        }
    }
    val rows = shelfBooks.chunked(3)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 114.dp, bottom = 122.dp, start = 20.dp, end = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 焦点在读卡
        item(key = "hero") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .align(Alignment.TopEnd)
                            .background(
                                Brush.radialGradient(
                                    listOf(colors.accentGlow.copy(alpha = 0.52f), Color.Transparent)
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiteraryBookCover(
                            book = focus,
                            titleSize = 14.sp,
                            modifier = Modifier
                                .width(84.dp)
                                .height(122.dp)
                                .tapScale { onOpenDetail(focus.id) }
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                                Text(
                                    text = if (focus.coread) "与${focus.friendName}共读 · 第 ${focus.coreadDay} 日" else "上次阅读",
                                    color = colors.text3,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = focus.title,
                                color = colors.text,
                                fontSize = 19.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Serif
                            )
                            Text(
                                text = "读至第 ${focus.currentChapter + 1} 章 · ${focus.lastRead}",
                                color = colors.text2,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.5.dp)
                                        .clip(CircleShape)
                                        .background(colors.track)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(focus.progress / 100f)
                                            .clip(CircleShape)
                                            .background(colors.accent)
                                    )
                                }
                                Text(
                                    text = String.format(Locale.US, "%.1f%%", focus.progress),
                                    color = colors.text2,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Row(
                                modifier = Modifier.padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.text)
                                        .tapScale { onQuickRead(focus) }
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "继续阅读",
                                        color = colors.bgSolid,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.chipBg)
                                        .border(0.8.dp, colors.glassBorder, CircleShape)
                                        .tapScale { onOpenDetail(focus.id) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "详情",
                                        color = colors.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 筛选胶囊行
        item(key = "filters") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("all" to "全部", "reading" to "在读", "coread" to "共读中").forEach { (key, label) ->
                        val active = state.shelfFilter == key
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.glassActive else colors.chipBg)
                                .border(
                                    0.8.dp,
                                    if (active) colors.glassBorder else Color.Transparent,
                                    CircleShape
                                )
                                .tapScale { onSetFilter(key) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (active) colors.text else colors.text2,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${shelfBooks.size} 本",
                        color = colors.text3,
                        fontSize = 12.sp
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.glass)
                            .border(0.8.dp, colors.glassBorder, CircleShape)
                            .tapScale(onImportLocalBook)
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PlusIcon(tint = colors.accent, size = 12.5.dp)
                        Text(
                            text = "导入",
                            color = colors.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 封面网格 ↔ 竖排书脊切换
        if (state.shelfViewMode == "grid") {
            items(items = rows, key = { row -> row.joinToString("-") { it.id } }) { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    rowItems.forEach { book ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .tapScale { onOpenDetail(book.id) },
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            LiteraryBookCover(
                                book = book,
                                titleSize = 11.4.sp,
                                showCoreadBadge = true,
                                paddingHorizontal = 8.dp,
                                paddingVertical = 9.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f / 1.44f)
                            )
                            Text(
                                text = book.title,
                                color = colors.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Serif,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = when {
                                        book.progress >= 100f -> "已读完"
                                        book.progress <= 0f -> "未读"
                                        else -> String.format(Locale.US, "%.1f%%", book.progress)
                                    },
                                    color = colors.text3,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = book.category,
                                    color = colors.text3,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            item(key = "spine-shelf") {
                val heights = listOf(198.dp, 180.dp, 212.dp, 186.dp, 204.dp, 176.dp)
                AnimatedContent(
                    targetState = shelfBooks.size,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
                    label = "spineCount"
                ) { _ ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 16.dp, top = 26.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            shelfBooks.forEachIndexed { i, book ->
                                val h = heights[i % heights.size]
                                Column(
                                    modifier = Modifier
                                        .width(46.dp)
                                        .height(h)
                                        .shadow(5.dp, RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .background(book.spineBg)
                                        .background(
                                            Brush.horizontalGradient(
                                                0f to Color.White.copy(alpha = 0.14f),
                                                0.18f to Color.Transparent,
                                                0.82f to Color.Transparent,
                                                1f to Color.Black.copy(alpha = 0.22f)
                                            )
                                        )
                                        .tapScale { onOpenDetail(book.id) }
                                        .padding(vertical = 12.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        book.title.take(7).forEach { ch ->
                                            Text(
                                                text = ch.toString(),
                                                color = Color(0xFFF4EDE0),
                                                fontSize = 12.5.sp,
                                                lineHeight = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                fontFamily = FontFamily.Serif
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (book.progress > 0f) "${book.progress.toInt()}%" else "新",
                                        color = Color(0xCCF4EDE0),
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            if (colors.isDark) Color(0x1FFFFFFF) else Color(0x221F1C18),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("轻触书脊翻阅详情", color = colors.text3, fontSize = 12.sp)
                            Text("共 ${shelfBooks.size} 册", color = colors.text3, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 底部轻量共读动态微卡
        item(key = "coread-banner") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                onClick = { onQuickRead(focus) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(46.dp).height(28.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(27.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent)
                                    .border(1.8.dp, colors.bgSolid, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("周", color = Color(0xFFFFFDF8), fontSize = 11.5.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .padding(start = 18.dp)
                                    .size(27.dp)
                                    .clip(CircleShape)
                                    .background(colors.friend)
                                    .border(1.8.dp, colors.bgSolid, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("林", color = Color(0xFFFFFDF8), fontSize = 11.5.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "林屿在《悉达多》留了 2 条新想法",
                                color = colors.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "已与微信读书同步 · 42 分钟前",
                                color = colors.text3,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    ChevronRightIcon(tint = colors.text3, size = 16.dp)
                }
            }
        }
    }
}
