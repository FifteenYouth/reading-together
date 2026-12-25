package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.CoReadRound
import com.readingtogether.reader.data.rangesOverlap
import com.readingtogether.reader.ui.components.AmbientBackdrop
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.rememberGlassRimBrush
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.dengyeGlassHazeStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 全屏液态玻璃共读轮次详情侧栏（从书籍详情页右侧全屏滑出）
 * 完整展示本轮概览、真实头像参与者进度榜、轮次操作、共读想法与书友回复。
 */
@Composable
fun CoReadRoundDetailDrawer(
    visible: Boolean,
    book: BookItem?,
    allRounds: List<CoReadRound>,
    selectedRoundId: String?,
    coReadAnnotations: List<CoReadAnnotation>,
    personalAnnotations: List<BookAnnotation>,
    onSelectRound: (String) -> Unit,
    onJoinRound: (String) -> Unit,
    onLeaveRound: (String) -> Unit,
    onFinishRound: (String) -> Unit,
    onStartRead: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDengyeColors.current
    val drawerHaze = remember { HazeState() }
    val rimBrush = rememberGlassRimBrush()

    BackHandler(enabled = visible) { onDismiss() }

    AnimatedVisibility(
        visible = visible && book != null,
        enter = slideInHorizontally(
            animationSpec = spring(stiffness = 300f, dampingRatio = 0.86f),
            initialOffsetX = { it }
        ) + fadeIn(tween(180)),
        exit = slideOutHorizontally(
            animationSpec = tween(220),
            targetOffsetX = { it }
        ) + fadeOut(tween(160))
    ) {
        val currentBook = book ?: return@AnimatedVisibility
        val round = allRounds.firstOrNull { it.id == selectedRoundId }
            ?: allRounds.firstOrNull { it.isActive }
            ?: allRounds.firstOrNull()
            ?: return@AnimatedVisibility

        val dateFmt = remember { SimpleDateFormat("yyyy.MM.dd", Locale.CHINA) }
        val shortFmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.CHINA) }
        val durationDays = remember(round.startedAt, round.finishedAt) {
            val end = round.finishedAt ?: System.currentTimeMillis()
            (((end - round.startedAt).coerceAtLeast(0L)) / 86_400_000L).toInt() + 1
        }
        val dateSpan = if (round.finishedAt != null) {
            "${dateFmt.format(Date(round.startedAt))} — ${dateFmt.format(Date(round.finishedAt))}"
        } else {
            "${dateFmt.format(Date(round.startedAt))} 发起 · 第 $durationDays 天"
        }

        val sortedParticipants = remember(round.participants, currentBook.progress, round.isActive) {
            round.participants.map { p ->
                val effProgress = if (p.isMe && round.isActive) maxOf(p.progress, currentBook.progress) else p.progress
                p.copy(progress = effProgress)
            }.sortedWith(compareByDescending<com.readingtogether.reader.data.CoReadRoundParticipant> { it.progress }.thenByDescending { it.isMe })
        }
        val avgProgress = if (sortedParticipants.isEmpty()) 0f else sortedParticipants.map { it.progress }.average().toFloat()

        val roundNotes = remember(coReadAnnotations, round.id) {
            val strict = coReadAnnotations.filter { it.roundId == round.id }
            if (strict.isNotEmpty()) strict else coReadAnnotations.filter { it.roundId == null }
        }
        val overlapCount = remember(roundNotes, personalAnnotations) {
            roundNotes.count { cr ->
                personalAnnotations.any { my ->
                    my.isAnchored && my.chapterIndex == cr.chapterIndex &&
                        rangesOverlap(cr.startOffset, cr.endOffset, my.startOffset, my.endOffset)
                }
            }
        }
        var confirmFinish by remember(round.id) { mutableStateOf(false) }

        Box(modifier = Modifier.fillMaxSize()) {
            // 背景景深层（独立 HazeSource）
            Box(modifier = Modifier.fillMaxSize().hazeSource(drawerHaze)) {
                AmbientBackdrop()
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeEffect(state = drawerHaze, style = dengyeGlassHazeStyle(colors, strong = true))
                    .background(colors.bg.copy(alpha = if (colors.isDark) 0.56f else 0.58f))
            ) {
                // 顶部悬浮液态玻璃导航栏
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    colors.glassStrong.copy(alpha = if (colors.isDark) 0.65f else 0.72f),
                                    Color.Transparent
                                )
                            )
                        )
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.glassPill)
                                .border(0.85.dp, rimBrush, CircleShape)
                                .tapScale(onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            BackIcon(tint = colors.text, size = 18.dp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "共读详情",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = VresoSans
                            )
                            Text(
                                text = "第 ${round.roundNumber} 次共读 · ${if (round.isActive) "进行中" else "已结营"}",
                                color = if (round.isActive) colors.friendText else colors.text3,
                                fontSize = 11.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accentSoft)
                                .border(0.8.dp, colors.accent.copy(alpha = 0.35f), CircleShape)
                                .tapScale { onDismiss(); onStartRead(currentBook.currentChapter) }
                                .padding(horizontal = 13.dp, vertical = 8.dp)
                        ) {
                            Text("去阅读", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 多轮快速切换胶囊
                    if (allRounds.size > 1) {
                        item(key = "round-switcher") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                allRounds.forEach { item ->
                                    val active = item.id == round.id
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (active) colors.text else colors.glassPill)
                                            .border(0.8.dp, if (active) Color.Transparent else colors.glassBorder, CircleShape)
                                            .tapScale { onSelectRound(item.id) }
                                            .padding(horizontal = 13.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (item.isActive) {
                                            Box(
                                                Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (active) colors.bgSolid else colors.friend)
                                            )
                                        }
                                        Text(
                                            text = "第 ${item.roundNumber} 次 · ${item.title}",
                                            color = if (active) colors.bgSolid else colors.text2,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 英雄概览玻璃卡
                    item(key = "hero") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LiteraryBookCover(
                                        book = currentBook,
                                        titleSize = 10.sp,
                                        showKicker = false,
                                        showAuthor = false,
                                        showCoreadBadge = false,
                                        paddingHorizontal = 6.dp,
                                        paddingVertical = 7.dp,
                                        modifier = Modifier.width(64.dp).height(94.dp)
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(if (round.isActive) colors.friendSoft else colors.chipBg)
                                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = if (round.isActive) "进行中" else "已结营",
                                                    color = if (round.isActive) colors.friendText else colors.text3,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            Text(
                                                text = currentBook.title,
                                                color = colors.text3,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                        }
                                        Text(
                                            text = round.title,
                                            color = colors.text,
                                            fontSize = 20.sp,
                                            lineHeight = 26.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = VresoSans
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            DengyeUserAvatar(
                                                initial = round.initiatorInitial.ifBlank { "灯" },
                                                fallbackColor = colors.friend,
                                                localPath = round.initiatorLocalAvatarPath,
                                                avatarUrl = round.initiatorAvatarUrl,
                                                size = 20.dp
                                            )
                                            Text(
                                                text = "${round.initiatorName.ifBlank { "书友" }} 发起 · $dateSpan",
                                                color = colors.text2,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // 四宫格数据胶囊
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RoundStatPill(label = "参与人数", value = "${sortedParticipants.size} 人", modifier = Modifier.weight(1f))
                                    RoundStatPill(label = "平均进度", value = String.format(Locale.US, "%.0f%%", avgProgress), modifier = Modifier.weight(1f))
                                    RoundStatPill(label = "共读想法", value = "${maxOf(round.noteCount, roundNotes.size)}", modifier = Modifier.weight(1f))
                                    RoundStatPill(label = "心有灵犀", value = "$overlapCount 处", highlight = overlapCount > 0, modifier = Modifier.weight(1f))
                                }

                                // 本轮操作条
                                if (round.isActive) {
                                    HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                                    if (!round.hasMeJoined) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(CircleShape)
                                                .background(colors.friend)
                                                .tapScale { onJoinRound(round.id) }
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("加入本次共读", color = Color(0xFFFFFDF9), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(CircleShape)
                                                    .background(colors.glassPill)
                                                    .border(0.8.dp, colors.glassBorder, CircleShape)
                                                    .tapScale { onLeaveRound(round.id) }
                                                    .padding(vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("退出本轮", color = colors.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(CircleShape)
                                                    .background(if (confirmFinish) Color(0xFFD63E26) else colors.accentSoft)
                                                    .border(0.8.dp, if (confirmFinish) Color.Transparent else colors.accent.copy(alpha = 0.35f), CircleShape)
                                                    .tapScale {
                                                        if (!confirmFinish) confirmFinish = true
                                                        else {
                                                            confirmFinish = false
                                                            onFinishRound(round.id)
                                                        }
                                                    }
                                                    .padding(vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (confirmFinish) "再次点击确认结营" else "结营归档",
                                                    color = if (confirmFinish) Color.White else colors.accent,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 参与者进度榜（全员真实头像）
                    item(key = "participants") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("参与者进度", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans)
                                    Text("共 ${sortedParticipants.size} 位书友", color = colors.text3, fontSize = 12.sp)
                                }
                                if (sortedParticipants.isEmpty()) {
                                    Text("暂时还没有参与者。", color = colors.text3, fontSize = 13.sp)
                                } else {
                                    sortedParticipants.forEachIndexed { idx, p ->
                                        val barColor = if (p.isMe) colors.accent else Color(p.colorArgb)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(11.dp)
                                        ) {
                                            DengyeUserAvatar(
                                                initial = p.initial,
                                                fallbackColor = barColor,
                                                localPath = p.localAvatarPath,
                                                avatarUrl = p.avatarUrl,
                                                size = 36.dp,
                                                borderColor = if (p.isMe) colors.accent.copy(alpha = 0.65f) else barColor.copy(alpha = 0.45f),
                                                borderWidth = 1.4.dp
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = if (p.isMe) "${p.name.ifBlank { "我" }}（我）" else p.name.ifBlank { "书友" },
                                                            color = colors.text,
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                        if (idx == 0 && p.progress > 0f) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(CircleShape)
                                                                    .background(colors.accentSoft)
                                                                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                                            ) {
                                                                Text("领读", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        text = String.format(Locale.US, "%.1f%%", p.progress),
                                                        color = colors.text2,
                                                        fontSize = 12.sp,
                                                        fontFamily = VresoSans,
                                                        fontWeight = FontWeight.Medium,
                                                        textAlign = TextAlign.End
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .clip(CircleShape)
                                                        .background(colors.track)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxHeight()
                                                            .fillMaxWidth((p.progress / 100f).coerceIn(0f, 1f))
                                                            .clip(CircleShape)
                                                            .background(barColor)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 讨论流标题
                    item(key = "notes-header") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("本轮共读想法", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans)
                            Text("${roundNotes.size} 条记录", color = colors.text3, fontSize = 12.sp)
                        }
                    }

                    if (roundNotes.isEmpty()) {
                        item(key = "notes-empty") {
                            GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("还没有留下共读想法", color = colors.text2, fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = VresoSans)
                                    Text("在阅读页长按划线并勾选「分享到共读」，想法就会出现在这里。", color = colors.text3, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
                                }
                            }
                        }
                    } else {
                        items(roundNotes, key = { it.id }) { cr ->
                            val isOverlap = personalAnnotations.any { my ->
                                my.isAnchored && my.chapterIndex == cr.chapterIndex &&
                                    rangesOverlap(cr.startOffset, cr.endOffset, my.startOffset, my.endOffset)
                            }
                            var revealed by remember(cr.id) { mutableStateOf(!cr.isSpoiler) }
                            val fColor = Color(cr.authorColorArgb)
                            val gold = Color(0xFFC48618)
                            val accent = if (isOverlap) gold else fColor

                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                onClick = { onDismiss(); onStartRead(cr.chapterIndex.coerceAtLeast(0)) }
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            DengyeUserAvatar(
                                                initial = cr.authorInitial,
                                                fallbackColor = fColor,
                                                localPath = cr.authorLocalAvatarPath,
                                                avatarUrl = cr.authorAvatarUrl,
                                                size = 30.dp
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(cr.authorName.ifBlank { "书友" }, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                    if (isOverlap) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .background(gold.copy(alpha = 0.16f))
                                                                .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                                        ) {
                                                            Text("心有灵犀", color = gold, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = "${cr.chapterTitle.ifBlank { "第 ${cr.chapterIndex + 1} 章" }} · ${shortFmt.format(Date(cr.createdAt))}",
                                                    color = colors.text3,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (cr.replies.isNotEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(colors.chipBg)
                                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                            ) {
                                                Text("${cr.replies.size} 回复", color = colors.text3, fontSize = 11.sp)
                                            }
                                        }
                                    }

                                    if (cr.quoteText.isNotBlank()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                                        ) {
                                            Box(Modifier.width(2.5.dp).fillMaxHeight().clip(CircleShape).background(accent))
                                            Text(
                                                text = cr.quoteText,
                                                color = colors.text2,
                                                fontSize = 13.sp,
                                                lineHeight = 19.sp,
                                                fontFamily = VresoSans,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }

                                    if (revealed) {
                                        if (cr.thoughtText.isNotBlank()) {
                                            Text(
                                                text = cr.thoughtText,
                                                color = colors.text,
                                                fontSize = 14.sp,
                                                lineHeight = 21.sp
                                            )
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0x16C95239))
                                                .border(0.7.dp, Color(0x36C95239), RoundedCornerShape(14.dp))
                                                .clickable { revealed = true }
                                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                        ) {
                                            Text("涉及后文剧透 · 点击揭开想法", color = Color(0xFFC95239), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }

                                    if (cr.replies.isNotEmpty() && revealed) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(colors.chipBg)
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            cr.replies.forEach { reply ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    DengyeUserAvatar(
                                                        initial = reply.authorInitial,
                                                        fallbackColor = Color(reply.authorColorArgb),
                                                        localPath = reply.authorLocalAvatarPath,
                                                        avatarUrl = reply.authorAvatarUrl,
                                                        size = 20.dp
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = reply.authorName.ifBlank { if (reply.isMe) "我" else "书友" },
                                                            color = colors.text2,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                        Text(
                                                            text = reply.content,
                                                            color = colors.text,
                                                            fontSize = 13.sp,
                                                            lineHeight = 18.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    val colors = LocalDengyeColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlight) Color(0x1EC48618) else colors.chipBg)
            .border(0.6.dp, if (highlight) Color(0x44C48618) else colors.glassBorder, RoundedCornerShape(16.dp))
            .padding(vertical = 9.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            color = if (highlight) Color(0xFFC48618) else colors.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = VresoSans,
            maxLines = 1
        )
        Text(label, color = colors.text3, fontSize = 11.sp, maxLines = 1)
    }
}
