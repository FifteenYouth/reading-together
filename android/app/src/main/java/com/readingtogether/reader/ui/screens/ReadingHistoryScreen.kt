package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.ReadingHistory
import com.readingtogether.reader.data.ReadingHistoryBook
import com.readingtogether.reader.data.ReadingHistoryDay
import com.readingtogether.reader.ui.components.LibraryIcon
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.StatsIcon
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A standalone page with a fixed glass navigation header. All dates and time
 * provenance come from the repository's scoped reading history, not from
 * percentages, current shelf membership, or invented per-book allocation.
 */
@Composable
internal fun ReadingHistoryScreen(
    history: ReadingHistory,
    books: List<BookItem>,
    loading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit
) {
    val c = LocalDengyeColors.current
    val days = history.days
    var selectedDate by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = days.firstOrNull { it.dateKey == selectedDate } ?: days.lastOrNull()
    val sections = remember(days) { days.asReversed() }
    val byId = remember(books) { books.associateBy { it.id } }
    val listState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()

    AccountPage(onBack = onBack, navTitle = "阅读记录", prominentTitle = true) {
        // The independently scrollable history starts below the fixed glass
        // header, so a date jump never hides its heading under the chrome.
        LazyColumn(Modifier.fillMaxSize().padding(top = LocalAccountHeaderInset.current + 5.dp)
            .testTag("reading-history-scroll"), state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (days.isEmpty()) {
                item("state") {
                    AccountSurface(radius = 21.dp, strong = true) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            if (loading) {
                                CircularProgressIndicator(Modifier.size(22.dp), color = c.accent, strokeWidth = 2.dp)
                                AccountCaption("正在读取阅读记录…")
                            } else if (errorMessage != null) {
                                AccountError("暂时无法读取阅读记录")
                                AccountTextAction("重试", onRetry)
                            } else {
                                StatsIcon(c.text3, 22.dp)
                                AccountCaption("暂无可用记录")
                            }
                        }
                    }
                }
            } else {
                item("seven-day-chart") {
                    AccountSurface(radius = 22.dp, strong = true, accented = true) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("最近七日", color = c.text, fontFamily = VresoSans, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                                AccountCaption("${shortDate(days.first())} – ${shortDate(days.last())}")
                            }
                            ReadingDaysChart(days, selected?.dateKey, onSelect = { date ->
                                selectedDate = date
                                val index = sections.indexOfFirst { it.dateKey == date }
                                // Chart stays an index; every daily section remains
                                // present. Position is stable: chart + seven date cards.
                                if (index >= 0) scrollScope.launch { listState.animateScrollToItem(index + 1) }
                            })
                            Row(Modifier.fillMaxWidth().padding(horizontal = 7.dp),
                                horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                HistoryLegend("本机", c.accent)
                                Spacer(Modifier.width(12.dp))
                                HistoryLegend("微信读书", c.friend)
                            }
                            if (loading || errorMessage != null) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween) {
                                    AccountCaption(if (loading) "更新中…" else "暂未更新")
                                    if (!loading) AccountTextAction("重试", onRetry)
                                }
                            }
                        }
                    }
                }
                items(sections, key = { "history-section-${it.dateKey}" }) { day ->
                    ReadingDaySection(day, byId)
                }
            }
        }
    }
}

/** Each calendar date is its own continuously available section, including
 * a verified zero day. A tap in the chart only navigates here; it never
 * changes which days or books the list contains. */
@Composable
private fun ReadingDaySection(day: ReadingHistoryDay, knownBooks: Map<String, BookItem>) {
    val c = LocalDengyeColors.current
    val total = readingSecondsSum(day.readerSeconds, day.wereadSeconds)
    val entries = day.books.filter { it.readerSeconds > 0 || it.wereadSeconds > 0 }
        .sortedByDescending { readingSecondsSum(it.readerSeconds, it.wereadSeconds) }
    val missingReader = day.unattributedReaderSeconds.coerceAtLeast(0L)
    val missingWeRead = day.unattributedWeReadSeconds.coerceAtLeast(0L)
    AccountSurface(Modifier.testTag("history-section-${day.dateKey}"), radius = 19.dp, strong = total > 0L) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (total > 0L) 9.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(fullDate(day), color = c.text, fontFamily = VresoSans, fontSize = 14.sp,
                    lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                Text(if (total == 0L) "无阅读记录" else sourceBreakdown(day.readerSeconds, day.wereadSeconds),
                    color = c.text2, fontFamily = VresoSans, fontSize = 11.sp, lineHeight = 15.sp)
            }
            Text(historyDuration(total), modifier = Modifier.testTag("history-day-total-${day.dateKey}").widthIn(max = 122.dp),
                color = if (total == 0L) c.text3 else c.text, fontFamily = VresoSans,
                fontSize = if (total == 0L) 13.sp else 16.sp, lineHeight = 22.sp,
                fontWeight = if (total == 0L) FontWeight.Medium else FontWeight.SemiBold)
        }
        if (total > 0L) {
            if (entries.isEmpty() && missingReader == 0L && missingWeRead == 0L) {
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), thickness = .5.dp, color = c.divider)
                AccountCaption("书籍明细暂不可用", Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            } else {
                entries.forEach { entry ->
                    HorizontalDivider(Modifier.padding(start = 12.dp), thickness = .5.dp, color = c.divider)
                    ReadingHistoryBookRow(day.dateKey, entry, knownBooks[entry.bookId])
                }
                if (missingReader > 0L || missingWeRead > 0L) {
                    HorizontalDivider(Modifier.padding(start = 12.dp), thickness = .5.dp, color = c.divider)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        StatsIcon(c.text3, 15.dp)
                        Text("未分书时长", Modifier.weight(1f), color = c.text2, fontFamily = VresoSans,
                            fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(historyDuration(readingSecondsSum(missingReader, missingWeRead)),
                            color = c.text2, fontFamily = VresoSans, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingDaysChart(
    days: List<ReadingHistoryDay>,
    selectedDate: String?,
    onSelect: (String) -> Unit
) {
    val c = LocalDengyeColors.current
    val maximum = days.maxOfOrNull { readingSecondsSum(it.readerSeconds, it.wereadSeconds) }
        ?.coerceAtLeast(1L) ?: 1L
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = maxOf(maxWidth / days.size, (44f * fontScale.coerceAtLeast(1f)).dp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup()) {
            days.forEach { day ->
                val reader = day.readerSeconds.coerceAtLeast(0L)
                val imported = day.wereadSeconds.coerceAtLeast(0L)
                val total = readingSecondsSum(reader, imported)
                val selected = selectedDate == day.dateKey
                val shape = RoundedCornerShape(11.dp)
                Column(
                    Modifier.width(cell).heightIn(min = 104.dp).clip(shape)
                        .background(if (selected) c.accentSoft.copy(alpha = .10f) else Color.Transparent)
                        .then(if (selected) Modifier.border(.65.dp, c.accent.copy(alpha = .33f), shape) else Modifier)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(day.dateKey) })
                        .testTag("history-day-${day.dateKey}")
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${fullDate(day)}，${historyDuration(total)}"
                        }.padding(horizontal = 3.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Shared zero baseline and common scale for the entire week.
                    Box(Modifier.fillMaxWidth().height(73.dp), contentAlignment = Alignment.BottomCenter) {
                        if (total == 0L) {
                            Box(Modifier.width(13.dp).height(2.dp).clip(CircleShape).background(c.track))
                        } else {
                            val height = (73 * (total.toDouble() / maximum).toFloat()).coerceAtLeast(3f).dp
                            Column(Modifier.width(15.dp).height(height).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp,
                                bottomStart = 2.dp, bottomEnd = 2.dp))) {
                                if (imported > 0L) Box(Modifier.fillMaxWidth().weight(imported.toFloat()).background(c.friend.copy(alpha = .72f)))
                                if (reader > 0L) Box(Modifier.fillMaxWidth().weight(reader.toFloat()).background(c.accent))
                            }
                        }
                    }
                    Text(day.label.ifBlank { shortDate(day) }, color = if (selected) c.accent else c.text2,
                        fontFamily = VresoSans, fontSize = 11.sp, lineHeight = 15.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                    Box(Modifier.size(4.dp).clip(CircleShape).background(if (selected) c.accent else Color.Transparent))
                }
            }
        }
    }
}

@Composable
private fun HistoryLegend(label: String, color: Color) {
    val c = LocalDengyeColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(label, color = c.text2, fontFamily = VresoSans, fontSize = 11.sp)
    }
}

@Composable
private fun ReadingHistoryBookRow(dateKey: String, entry: ReadingHistoryBook, knownBook: BookItem?) {
    val c = LocalDengyeColors.current
    val title = knownBook?.title?.takeIf { it.isNotBlank() }
        ?: entry.title?.takeIf { it.isNotBlank() } ?: "书名未保存"
    val author = knownBook?.author?.takeIf { it.isNotBlank() }
        ?: entry.author?.takeIf { it.isNotBlank() }
    val duration = historyDuration(readingSecondsSum(entry.readerSeconds, entry.wereadSeconds))
    val stacked = LocalDensity.current.fontScale > 1.35f
    Row(Modifier.fillMaxWidth().testTag("history-book-$dateKey-${entry.bookId}").padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        if (knownBook != null && !knownBook.coverImagePath.isNullOrBlank()) {
            LiteraryBookCover(knownBook, Modifier.width(32.dp).height(45.dp), titleSize = 8.sp,
                showKicker = false, showAuthor = false, paddingHorizontal = 2.dp, paddingVertical = 3.dp)
        } else {
            Box(Modifier.width(32.dp).height(43.dp).clip(RoundedCornerShape(4.dp))
                .background(c.chipBg).border(.5.dp, c.divider, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center) { LibraryIcon(c.text3, 15.dp) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = c.text, fontFamily = VresoSans, fontSize = 14.sp, lineHeight = 19.sp,
                fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (author != null) Text(author, color = c.text3, fontFamily = VresoSans, fontSize = 11.sp,
                lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sourceBreakdown(entry.readerSeconds, entry.wereadSeconds), color = c.text2,
                fontFamily = VresoSans, fontSize = 11.sp, lineHeight = 15.sp)
            if (stacked) Text(duration, color = c.text, fontFamily = VresoSans, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold)
        }
        if (!stacked) Text(duration, modifier = Modifier.widthIn(max = 100.dp), color = c.text,
            fontFamily = VresoSans, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun sourceBreakdown(reader: Long, imported: Long): String = listOfNotNull(
    if (reader > 0) "本机 ${historyDuration(reader)}" else null,
    if (imported > 0) "微信读书 ${historyDuration(imported)}" else null
).joinToString(" · ")

private fun shortDate(day: ReadingHistoryDay): String =
    runCatching { LocalDate.parse(day.dateKey).format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINESE)) }
        .getOrDefault(day.label)

private fun fullDate(day: ReadingHistoryDay): String = runCatching {
    val date = LocalDate.parse(day.dateKey)
    val weekday = listOf("一", "二", "三", "四", "五", "六", "日")[date.dayOfWeek.value - 1]
    "${date.monthValue}月${date.dayOfMonth}日 · 周$weekday"
}.getOrDefault(day.label)

private fun readingSecondsSum(a: Long, b: Long): Long {
    val safeA = a.coerceAtLeast(0L)
    return safeA + b.coerceIn(0L, Long.MAX_VALUE - safeA)
}

private fun historyDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = safe % 3600L / 60L
    val s = safe % 60L
    return listOfNotNull(if (h > 0) "$h 小时" else null, if (m > 0) "$m 分钟" else null,
        if (s > 0 || safe == 0L) "$s 秒" else null).joinToString(" ")
}

@Composable
private fun AccountTextAction(label: String, action: () -> Unit) {
    val c = LocalDengyeColors.current
    Box(Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp).clip(RoundedCornerShape(9.dp))
        .clickable(role = Role.Button, onClick = action).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
        Text(label, color = c.accent, fontFamily = VresoSans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
