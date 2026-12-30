package com.readingtogether.reader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.CoReadRound
import com.readingtogether.reader.data.rangesOverlap
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.list.MochiListStatusChip

@Composable
fun CoReadRoundDetailDrawer(
    visible: Boolean, book: BookItem?, allRounds: List<CoReadRound>, selectedRoundId: String?,
    coReadAnnotations: List<CoReadAnnotation>, personalAnnotations: List<BookAnnotation>,
    onSelectRound: (String) -> Unit, onJoinRound: (String) -> Unit, onLeaveRound: (String) -> Unit,
    onFinishRound: (String) -> Unit, onStartRead: (Int) -> Unit, onDismiss: () -> Unit
) {
    val c = LocalDengyeColors.current
    BackHandler(enabled = visible, onBack = onDismiss)
    AnimatedVisibility(visible = visible && book != null, enter = slideInHorizontally { it / 3 } + fadeIn(),
        exit = slideOutHorizontally { it / 3 } + fadeOut()) {
        val b = book ?: return@AnimatedVisibility
        val round = allRounds.find { it.id == selectedRoundId } ?: allRounds.firstOrNull { it.isActive } ?: allRounds.firstOrNull()
        if (round == null) {
            AccountPage(onBack = onDismiss) {
                Column(Modifier.padding(start = 18.dp, end = 18.dp, top = LocalAccountHeaderInset.current + 12.dp)) { AccountTitle("共读", "这本书还没有共读轮次。") }
            }
            return@AnimatedVisibility
        }
        val sorted = remember(round.participants, b.progress, round.isActive) {
            round.participants.map { p ->
                if (p.isMe && round.isActive) p.copy(progress = maxOf(p.progress, b.progress)) else p
            }.sortedWith(compareByDescending<com.readingtogether.reader.data.CoReadRoundParticipant> { it.progress }.thenByDescending { it.isMe })
        }
        val notes = remember(coReadAnnotations, b.id, round.id) {
            coReadAnnotations.filter { it.bookId == b.id && it.roundId == round.id }
        }
        val unassigned = remember(coReadAnnotations, b.id) { coReadAnnotations.filter { it.bookId == b.id && it.roundId == null } }
        val overlapIds = remember(notes, unassigned, personalAnnotations) {
            (notes + unassigned).filter { cr -> personalAnnotations.any { mine ->
                mine.isAnchored && cr.chapterIndex == mine.chapterIndex && rangesOverlap(cr.startOffset, cr.endOffset, mine.startOffset, mine.endOffset)
            } }.mapTo(mutableSetOf()) { it.id }
        }
        val dates = remember { SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()) }
        val shortDate = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
        val area = if (round.isActive) "进行中" else "已结束"
        var tab by rememberSaveable(round.id) { mutableIntStateOf(0) }
        var chooseRound by remember { mutableStateOf(false) }
        var showUnassigned by rememberSaveable(round.id, notes.isEmpty()) { mutableStateOf(notes.isEmpty()) }
        var confirmFinish by remember(round.id) { mutableStateOf(false) }
        val read: (Int) -> Unit = { chapter -> onDismiss(); onStartRead(chapter.coerceAtLeast(0)) }

        AccountPage(onBack = onDismiss, navTitle = "共读", trailing = {
            TextButton(onClick = { read(b.currentChapter) }) { Text("去阅读", color = c.text) }
        }) {
            Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = LocalAccountHeaderInset.current, bottom = 1.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("第 ${round.roundNumber} 次 · $area", modifier = Modifier.weight(1f), color = c.text2,
                        fontSize = 14.sp, lineHeight = 20.sp)
                    if (allRounds.size > 1) TextButton(onClick = { chooseRound = true }) {
                        Text("切换轮次", color = c.text, fontSize = 14.sp)
                    }
                }
                AccountChoices(listOf("概览", "书友", "想法"), tab) { tab = it }
            }
            key(round.id, tab) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 30.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    when (tab) {
                        0 -> {
                            item {
                                AccountSurface(radius = 22.dp, strong = true, accented = true) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(11.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    LiteraryBookCover(book = b, modifier = Modifier.width(67.dp).height(95.dp), titleSize = 11.sp,
                                        showKicker = false, showAuthor = false, paddingHorizontal = 5.dp, paddingVertical = 7.dp)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(round.title.ifBlank { "本次共读" }, color = c.text, fontSize = 18.sp,
                                            lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
                                        AccountCaption(b.title)
                                        MochiListStatusChip(text = area, containerColor = c.glassPill, contentColor = c.text2)
                                    }
                                }
                                }
                            }
                            item {
                                AccountGroup("本轮记录") {
                                    val until = round.finishedAt ?: System.currentTimeMillis()
                                    val days = ((until - round.startedAt).coerceAtLeast(0) / 86_400_000L) + 1
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        DengyeUserAvatar(initial = round.initiatorInitial.ifBlank { "书" }, fallbackColor = c.accent,
                                            localPath = round.initiatorLocalAvatarPath, avatarUrl = round.initiatorAvatarUrl, size = 32.dp)
                                        Column {
                                            Text("${round.initiatorName.ifBlank { "书友" }} 发起", color = c.text, fontSize = 15.sp)
                                            AccountCaption(dates.format(Date(round.startedAt)) +
                                                (round.finishedAt?.let { " 至 ${dates.format(Date(it))}" } ?: " · 第 $days 天"))
                                        }
                                    }
                                    AccountRule()
                                    val progress = if (sorted.isEmpty()) "暂无进度" else
                                        String.format(Locale.getDefault(), "平均进度 %.0f%%", sorted.map { it.progress }.average())
                                    AccountRow("书友 ${sorted.size} 人", progress, { tab = 1 })
                                    AccountRule()
                                    AccountRow("共读想法 ${maxOf(round.noteCount, notes.size)} 条", "重合划线 ${notes.count { it.id in overlapIds }} 处", { tab = 2 })
                                }
                            }
                            if (round.isActive) item {
                                if (!round.hasMeJoined) AccountAction("加入本次共读", { onJoinRound(round.id) }, Modifier.fillMaxWidth(), primary = true)
                                else AccountGroup("管理本轮") {
                                    AccountRow("退出本轮", action = { onLeaveRound(round.id) })
                                    AccountRule()
                                    AccountRow("结束并归档", action = { confirmFinish = true })
                                }
                            }
                        }
                        1 -> {
                            item { AccountTitle("书友", "本轮共有 ${sorted.size} 位参与者，按阅读进度排列。") }
                            if (sorted.isEmpty()) item { AccountGroup { AccountRow("还没有参与者") } }
                            else items(sorted, key = { it.userId }) { p ->
                                Column {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    DengyeUserAvatar(initial = p.initial, fallbackColor = Color(p.colorArgb), size = 32.dp,
                                        localPath = p.localAvatarPath, avatarUrl = p.avatarUrl)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(p.name.ifBlank { "书友" } + (if (p.isMe) "（我）" else "") +
                                                (if (sorted.first() == p && p.progress > 0f) " · 领读" else ""),
                                                Modifier.weight(1f), color = c.text, fontSize = 15.sp)
                                            AccountCaption(String.format(Locale.getDefault(), "%.1f%%", p.progress))
                                        }
                                        MochiProgressBar(progress = p.progress / 100f, height = 3.dp, trackColor = c.track,
                                            color = if (p.isMe) c.accent else c.text2)
                                    }
                                }
                                AccountRule()
                                }
                            }
                        }
                        else -> {
                            item {
                                AccountTitle("共读想法", if (notes.isNotEmpty()) "本轮可见 ${notes.size} 条记录"
                                    else "全书共享 ${unassigned.size} 条记录")
                            }
                            if (notes.isEmpty() && unassigned.isEmpty()) item {
                                AccountGroup { AccountRow("还没有共读想法", "在阅读页划线，选择将想法分享到共读。") }
                            }
                            else items(notes, key = { it.id }) { note ->
                                RoundNote(note, note.id in overlapIds, shortDate.format(Date(note.createdAt))) { read(note.chapterIndex) }
                            }
                            if (unassigned.isNotEmpty()) {
                                if (notes.isNotEmpty()) item("book-notes") {
                                    AccountGroup {
                                        AccountRow("全书共享", "${unassigned.size} 条想法，不限轮次", { showUnassigned = !showUnassigned }) {
                                            AccountCaption(if (showUnassigned) "收起" else "查看")
                                        }
                                    }
                                }
                                if (notes.isEmpty() || showUnassigned) items(unassigned, key = { "older-" + it.id }) { note ->
                                    RoundNote(note, note.id in overlapIds, shortDate.format(Date(note.createdAt))) { read(note.chapterIndex) }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (chooseRound) AlertDialog(onDismissRequest = { chooseRound = false }, containerColor = c.bgSolid, shape = RoundedCornerShape(28.dp),
            title = { Text("切换共读轮次", color = c.text) },
            text = {
                LazyColumn(Modifier.heightIn(max = 350.dp)) {
                    items(allRounds, key = { it.id }) { item ->
                        AccountRow("第 ${item.roundNumber} 次 · ${item.title}", if (item.isActive) "进行中" else "已结束",
                            { chooseRound = false; onSelectRound(item.id) }) {
                            if (round.id == item.id) Text("已选", color = c.text2, fontSize = 13.sp)
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { chooseRound = false }) { Text("关闭", color = c.text) } })
        if (confirmFinish) AlertDialog(onDismissRequest = { confirmFinish = false }, containerColor = c.bgSolid, shape = RoundedCornerShape(28.dp),
            title = { Text("结束本次共读？", color = c.text) },
            text = { AccountCaption("本轮将归档，已有的阅读记录与想法会保留。") },
            confirmButton = { TextButton(onClick = { confirmFinish = false; onFinishRound(round.id) }) { Text("结束并归档", color = c.text) } },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("取消", color = c.text2) } })
    }
}

@Composable
private fun RoundNote(note: CoReadAnnotation, overlaps: Boolean, stamp: String, onOpenChapter: () -> Unit) {
    val c = LocalDengyeColors.current
    var revealed by rememberSaveable(note.id, note.isSpoiler) { mutableStateOf(!note.isSpoiler) }
    AccountGroup {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DengyeUserAvatar(initial = note.authorInitial, fallbackColor = Color(note.authorColorArgb),
                    localPath = note.authorLocalAvatarPath, avatarUrl = note.authorAvatarUrl, size = 32.dp)
                Column(Modifier.weight(1f)) {
                    Text(note.authorName.ifBlank { "书友" }, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    AccountCaption(stamp + if (overlaps) " · 心有灵犀" else "")
                }
            }
            if (revealed) {
                if (note.quoteText.isNotBlank()) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(10.dp))
                        .background(c.chipBg).padding(7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxHeight().width(2.dp).clip(RoundedCornerShape(2.dp)).background(c.accent.copy(alpha = .72f)))
                        Text(note.quoteText, Modifier.weight(1f), color = c.text2, fontFamily = VresoSans, fontSize = 13.sp, lineHeight = 20.sp)
                    }
                }
                if (note.thoughtText.isNotBlank()) Text(note.thoughtText, color = c.text, fontSize = 14.sp, lineHeight = 22.sp)
                if (note.replies.isNotEmpty()) {
                    AccountCaption("${note.replies.size} 条回复")
                    note.replies.forEach { reply ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DengyeUserAvatar(initial = reply.authorInitial, fallbackColor = Color(reply.authorColorArgb),
                                localPath = reply.authorLocalAvatarPath, avatarUrl = reply.authorAvatarUrl, size = 23.dp)
                            Column(Modifier.weight(1f)) {
                                AccountCaption(reply.authorName.ifBlank { if (reply.isMe) "我" else "书友" })
                                Text(reply.content, color = c.text, fontSize = 14.sp, lineHeight = 21.sp)
                            }
                        }
                    }
                }
            } else AccountAction("含剧透，点此查看想法", { revealed = true }, Modifier.fillMaxWidth())
        }
        AccountRule()
        AccountRow("回到原文", note.chapterTitle.ifBlank { "第 ${note.chapterIndex.coerceAtLeast(0) + 1} 章" }, onOpenChapter)
    }
}
