package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.MemberItem
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.reader.engine.ReaderTypefaceProvider
import com.readingtogether.reader.ui.components.*
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiPageMenuHost
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.basic.MochiProgressBar

@Composable
fun ProfileScreen(
    state: ReaderUiState,
    onOpenAuth: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickAvatar: () -> Unit,
    onSyncCloud: () -> Unit,
    onSyncWeRead: () -> Unit,
    onOpenWeReadConfig: () -> Unit,
    onReplaySplash: () -> Unit = {},
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    sharedBackdrop: MochiBackdrop? = null,
    captureBackdrop: Boolean = true,
    onTransientMenuVisibility: (Boolean) -> Unit = {},
    onOpenReadingHistory: () -> Unit = {},
    onOpenFriendMessages: (String?) -> Unit = {},
    onSetMessageDraft: (String) -> Unit = {},
    onSendMessage: () -> Unit = {},
    onOpenRoles: () -> Unit = {}
) {
    val c = LocalDengyeColors.current
    val stats = state.profileStats
    var appearanceMenu by remember { mutableStateOf(false) }
    val reportMenu by rememberUpdatedState(onTransientMenuVisibility)
    DisposableEffect(appearanceMenu) {
        reportMenu(appearanceMenu)
        onDispose { reportMenu(false) }
    }
    LaunchedEffect(captureBackdrop) { if (!captureBackdrop) appearanceMenu = false }
    MochiPageMenuHost(Modifier.fillMaxSize()) {
    AccountViewport(sharedBackdrop = sharedBackdrop, captureBackdrop = captureBackdrop, chrome = {
        Text("我的", modifier = Modifier.weight(1f).padding(start = 10.dp), fontFamily = VresoSans,
            color = c.text, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
        CollectionMenu("外观模式", appearanceMenu, { appearanceMenu = it },
            AppThemeMode.entries.map { mode ->
                MochiItem(mode.label, checked = state.themeMode == mode,
                    icon = { tint -> when (mode) {
                        AppThemeMode.SYSTEM -> AppearanceIcon(tint, 17.dp)
                        AppThemeMode.LIGHT -> SunIcon(tint, 17.dp)
                        AppThemeMode.DARK -> MoonIcon(tint, 17.dp)
                    } })
            }, { index ->
                AppThemeMode.entries.getOrNull(index)?.let(onSelectThemeMode)
                appearanceMenu = false
            }) {
            when (state.themeMode) {
                AppThemeMode.SYSTEM -> AppearanceIcon(c.text, size = 18.dp)
                AppThemeMode.LIGHT -> SunIcon(c.text, size = 18.dp)
                AppThemeMode.DARK -> MoonIcon(c.text, size = 18.dp)
            }
        }
        AccountIcon("设置", onOpenSettings) { SettingsIcon(tint = c.text, size = 18.dp) }
    }) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = LocalAccountHeaderInset.current + 5.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item("identity") {
                AccountSurface(radius = 23.dp, strong = true, accented = true) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp))
                            .clickable(role = Role.Button, onClickLabel = "编辑个人资料", onClick = onPickAvatar)
                            .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Box(Modifier.size(54.dp).clip(CircleShape).background(c.glassPill)
                            .border(1.dp, rememberGlassRimBrush(), CircleShape), contentAlignment = Alignment.Center) {
                            DengyeUserAvatar(initial = state.currentUserInitial, fallbackColor = c.accent,
                                localPath = state.localAvatarPath, avatarUrl = state.currentAvatarUrl, size = 46.dp)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(state.currentDisplayName.ifBlank { if (state.isCloudSignedIn) state.currentUsername else "离线读者" },
                                    modifier = Modifier.weight(1f, fill = false), color = c.text,
                                    fontFamily = VresoSans, fontSize = 18.sp, lineHeight = 24.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (state.isCloudSignedIn && state.isCurrentUserSuperAdmin) {
                                    ProfileIdentityBadge("超级管理员", privileged = true)
                                } else if (state.isCloudSignedIn && state.isCurrentUserAdmin) {
                                    ProfileIdentityBadge("管理员", privileged = true)
                                } else if (!state.isCloudSignedIn) {
                                    ProfileIdentityBadge("本机档案", privileged = false)
                                }
                            }
                            if (state.isCloudSignedIn && state.currentUsername.isNotBlank()) {
                                // A handle is metadata, not a second display name.
                                Text("@${state.currentUsername}", color = c.text3, fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Light,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (state.currentMotto.isNotBlank()) {
                                ProfileSignature(state.currentMotto)
                            }
                        }
                        ChevronRightIcon(tint = c.text3, size = 15.dp)
                    }
                }
            }
            item("reading") {
                val stacked = LocalDensity.current.fontScale > 1.35f
                val local = stats.localSeconds.coerceAtLeast(0L)
                val remote = stats.wereadSeconds.coerceAtLeast(0L)
                val total = local + remote
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        StatsIcon(c.text2, 14.dp)
                        Text("阅读手记", color = c.text, fontFamily = VresoSans, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    AccountSurface(radius = 22.dp, strong = true) {
                        Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (stacked) {
                                ProfileFigure("累计阅读", formatDuration(total), Modifier.fillMaxWidth(),
                                    onClick = onOpenReadingHistory, accented = true)
                                ProfileFigure("历史连续阅读", "${stats.streakDays} 天", Modifier.fillMaxWidth())
                            } else {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ProfileFigure("累计阅读", formatDuration(total), Modifier.weight(1.24f),
                                        onClick = onOpenReadingHistory, accented = true)
                                    ProfileFigure("历史连续阅读", "${stats.streakDays} 天", Modifier.weight(.76f))
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ProfileSource("本机", formatDuration(local), Modifier.weight(1f), c.accent)
                                ProfileSource("微信读书 · 已导入", formatDuration(remote), Modifier.weight(1f), c.friend)
                            }
                            MochiProgressBar(progress = if (total > 0) local.toDouble().div(total.toDouble()).toFloat() else 0f,
                                color = c.accent, trackColor = if (total > 0) c.friend.copy(alpha = .25f) else c.chipBg,
                                height = 3.dp, modifier = Modifier.padding(horizontal = 3.dp)
                                    .semantics { contentDescription = "本机与微信读书已导入读时比例" })
                            HorizontalDivider(thickness = .5.dp, color = c.divider)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                HighlightIcon(tint = c.text2, size = 13.dp)
                                AccountCaption("${stats.totalAnnotations} 条划线", Modifier.weight(1f))
                                NoteIcon(tint = c.text2, size = 13.dp)
                                AccountCaption("${stats.totalNotes} 个想法", Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            item("history") {
                val levels = stats.heatmapLevels
                val active = levels.take(84).count { it > 0 }
                AccountSurface(radius = 20.dp, strong = true) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("最近十二周", color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            AccountCaption("${active} 天")
                        }
                        Row(
                            Modifier.fillMaxWidth().semantics { contentDescription = "历史阅读活动，过去十二周有 ${active} 天阅读记录，颜色越深读时越长" },
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (week in 0 until 12) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    for (day in 0 until 7) {
                                        val level = (levels.getOrNull(week * 7 + day) ?: 0).coerceIn(0, 4)
                                        val fill = if (level == 0) c.chipBg else c.accent.copy(alpha = listOf(0f, .22f, .46f, .72f, 1f)[level])
                                        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(3.dp)).background(fill))
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            AccountCaption(if (active == 0) "暂无阅读记录" else "阅读时长", Modifier.weight(1f))
                            AccountCaption("少")
                            Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                listOf(.22f, .46f, .72f, 1f).forEach { alpha ->
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(c.accent.copy(alpha = alpha)))
                                }
                            }
                            AccountCaption("多")
                        }
                    }
                }
            }
            item("connections") {
                AccountGroup("连接与同步") {
                    AccountRow(if (state.isCloudSignedIn) "云端书房" else "登录云端书房",
                        when {
                            !state.isCloudSignedIn -> "未登录"
                            state.profileCloudNotesPending -> "云端笔记待同步"
                            stats.hasUnassignedLegacyAnnotations -> "旧笔记待核对"
                            else -> "已登录"
                        },
                        if (!state.isCloudSignedIn) onOpenAuth else if (!state.isSyncingCloud) onSyncCloud else null,
                        leading = { AccountTile { ServerIcon(c.text2, 16.dp) } },
                        trailing = if (state.isCloudSignedIn) { { AccountCaption(if (state.isSyncingCloud) "同步中…" else "同步") } } else null)
                    AccountRule()
                    AccountRow("微信读书", state.syncProgressMessage ?: if (state.isWeReadConnected)
                        "${state.wereadUserName.ifBlank { "已连接" }} · ${state.wereadLastSyncLabel}" else "未连接",
                        onOpenWeReadConfig, leading = { AccountTile { LibraryIcon(c.text2, 16.dp) } })
                    if (state.isWeReadConnected) {
                        AccountRule()
                        AccountRow(if (state.isSyncingProfile) "正在同步微信读书…" else "同步微信读书记录",
                            action = if (state.isSyncingProfile) null else onSyncWeRead)
                    }
                }
            }
            item("preferences") {
                AccountGroup {
                    if (state.isCloudSignedIn) {
                        AccountRow("书友与私信", "${state.members.count { it.isFriend }} 位书友 · ${state.members.sumOf { it.unread }} 条未读",
                            action = { onOpenFriendMessages(null) }, leading = { AccountTile { Text("友", color = c.text2) } })
                        if (state.isCurrentUserSuperAdmin) { AccountRule(); AccountRow("成员与权限", "超级管理员", action = onOpenRoles, leading = { AccountTile { Text("管", color = c.text2) } }) }
                        AccountRule()
                    }
                    AccountRow("设置", action = onOpenSettings, leading = { AccountTile { SettingsIcon(c.text2, 16.dp) } })
                    AccountRule()
                    AccountRow("重播开屏动画", action = onReplaySplash, leading = { AccountTile { RefreshIcon(c.text2, 16.dp) } })
                }
            }
        }
    }
    }
}

/** Real calligraphy, not the ordinary serif body font. FandolKai is
 * already shipped for the reader. Android's cursive family supplies Latin
 * handwriting, and both use italic synthesis when the face has no italic. */
@Composable
private fun ProfileSignature(signature: String) {
    val c = LocalDengyeColors.current
    val context = LocalContext.current
    val hasHan = remember(signature) {
        signature.codePoints().anyMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }
    }
    val family = remember(context, hasHan) {
        if (hasHan) FontFamily(ReaderTypefaceProvider.kaiTypeface(context)) else FontFamily.Cursive
    }
    Text(signature, color = c.text2,
        style = TextStyle(fontFamily = family, fontStyle = FontStyle.Italic, fontSynthesis = FontSynthesis.Style,
            fontSize = 14.sp, lineHeight = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun ProfileIdentityBadge(label: String, privileged: Boolean) {
    val c = LocalDengyeColors.current
    Box(Modifier.clip(RoundedCornerShape(6.dp))
        .background(if (privileged) c.accentSoft else c.chipBg)
        .padding(horizontal = 5.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (privileged) c.accent else c.text2, fontFamily = VresoSans,
            fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ProfileFigure(
    label: String,
    value: String,
    modifier: Modifier,
    onClick: (() -> Unit)? = null,
    accented: Boolean = false
) {
    val c = LocalDengyeColors.current
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .then(if (accented) Modifier.background(c.accentSoft.copy(alpha = if (c.isDark) .15f else .11f)) else Modifier)
        .then(if (onClick != null) Modifier.testTag("profile-reading-history").clickable(role = Role.Button, onClick = onClick,
            onClickLabel = "查看阅读记录") else Modifier)
        .heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, Modifier.weight(1f), color = c.text2, fontFamily = VresoSans, fontSize = 11.sp,
                lineHeight = 16.sp, fontWeight = FontWeight.Medium)
            if (onClick != null) ChevronRightIcon(tint = c.accent, size = 13.dp)
            else BookmarkIcon(tint = c.text3, size = 12.dp)
        }
        Text(value, color = c.text, fontSize = 21.sp, lineHeight = 27.sp, fontFamily = VresoSans,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ProfileSource(label: String, duration: String, modifier: Modifier, tint: androidx.compose.ui.graphics.Color) {
    val c = LocalDengyeColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(tint))
            Text(label, color = c.text2, fontFamily = VresoSans, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Text(duration, modifier = Modifier.padding(start = 11.dp), color = c.text,
            fontFamily = VresoSans, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

private fun formatDuration(seconds: Long): String = when {
    seconds >= 3600 -> String.format(Locale.getDefault(), "%.1f 小时", seconds / 3600.0)
    seconds >= 60 -> "${seconds / 60} 分钟"
    else -> "${seconds.coerceAtLeast(0L)} 秒"
}

@Composable
fun WeReadConfigSheet(
    visible: Boolean, initialApiKey: String, initialGatewayUrl: String, isConnected: Boolean,
    isTesting: Boolean, errorMessage: String?, hazeState: HazeState, onDismiss: () -> Unit,
    onSaveAndTest: (apiKey: String, gatewayUrl: String) -> Unit, onDisconnect: () -> Unit
) {
    var apiKey by remember(visible, initialApiKey) { mutableStateOf(initialApiKey) }
    var gatewayUrl by remember(visible, initialGatewayUrl) { mutableStateOf(initialGatewayUrl) }
    var advanced by remember(visible) { mutableStateOf(false) }
    GlassOverlaySheet(visible = visible, title = "微信读书", hazeState = hazeState, onDismiss = onDismiss) {
        AccountCaption("从微信读书单向导入时长、进度与笔记。")
        AccountGroup {
            AccountField("API Key", apiKey, { apiKey = it }, "输入以 wrk- 开头的密钥", password = true)
            AccountRow("网关地址", if (advanced) null else initialGatewayUrl.ifBlank { "使用默认网关" }, { advanced = !advanced }) {
                AccountCaption(if (advanced) "收起" else "编辑")
            }
            if (advanced) AccountField("自定义地址", gatewayUrl, { gatewayUrl = it }, "https://…", url = true)
        }
        if (!errorMessage.isNullOrBlank()) AccountError(errorMessage)
        AccountAction(if (isTesting) "正在验证…" else "验证并连接", { onSaveAndTest(apiKey.trim(), gatewayUrl.trim()) },
            Modifier.fillMaxWidth(), primary = true, enabled = !isTesting && apiKey.isNotBlank())
        if (isConnected) AccountAction("断开连接", onDisconnect, Modifier.fillMaxWidth(), destructive = true, enabled = !isTesting)
    }
}

@Composable
fun RolesManageSheet(
    visible: Boolean, members: List<MemberItem>, hazeState: HazeState,
    onDismiss: () -> Unit, onToggleAdmin: (String) -> Unit,
    isSuperAdmin: Boolean = false, onDeleteMember: (String) -> Unit = {},
    onSetRole: (String, Boolean, Boolean) -> Unit = { _, _, _ -> }
) {
    val c = LocalDengyeColors.current
    var confirmDeleteId by remember(visible) { mutableStateOf<String?>(null) }
    LaunchedEffect(members) {
        if (confirmDeleteId != null && members.none { it.id == confirmDeleteId }) confirmDeleteId = null
    }
    GlassOverlaySheet(visible = visible, title = "成员与权限", hazeState = hazeState, onDismiss = onDismiss) {
        AccountCaption(if (isSuperAdmin) "超级管理员可管理全站用户与书库。普通管理员只能管理自己上传的书。" else "管理员只能管理自己上传的图书。")
        LazyColumn(Modifier.heightIn(max = 480.dp).fillMaxWidth()) {
            item {
                AccountGroup {
                    if (members.isEmpty()) AccountRow("暂无成员", "成员列表同步后会显示在这里。")
                    members.forEachIndexed { index, member ->
                        if (index > 0) AccountRule()
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DengyeUserAvatar(initial = member.initial, fallbackColor = if (member.isMe) c.accent else member.color,
                                    localPath = member.localAvatarPath, avatarUrl = member.avatarUrl, size = 32.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(member.name + if (member.isMe) "（我）" else "", color = c.text, fontSize = 15.sp)
                                    AccountCaption((if (member.username.isBlank()) "" else "@${member.username} · ") + when {
                                        member.isSuperAdmin -> "超级管理员"
                                        member.isAdmin -> "管理员"
                                        else -> "普通成员"
                                    })
                                }
                            }
                            if (isSuperAdmin && !member.isMe) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        onSetRole(member.id, !member.isAdmin || member.isSuperAdmin, false)
                                    }, modifier = Modifier.weight(1f)) {
                                        Text(if (member.isAdmin && !member.isSuperAdmin) "取消管理员" else "设为管理员",
                                            color = c.accent, fontSize = 13.sp)
                                    }
                                    TextButton(onClick = {
                                        onSetRole(member.id, true, !member.isSuperAdmin)
                                    }, modifier = Modifier.weight(1f)) {
                                        Text(if (member.isSuperAdmin) "撤销超管" else "设为超管",
                                            color = c.text, fontSize = 13.sp)
                                    }
                                    if (confirmDeleteId == member.id) {
                                        TextButton(onClick = { confirmDeleteId = null }) {
                                            Text("取消", color = c.text2, fontSize = 13.sp)
                                        }
                                        TextButton(onClick = {
                                            onDeleteMember(member.id)
                                            confirmDeleteId = null
                                        }) { Text("确认删除", color = c.accent, fontSize = 13.sp) }
                                    } else {
                                        TextButton(onClick = { confirmDeleteId = member.id }) {
                                            Text("删除", color = c.accent, fontSize = 13.sp)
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
fun FriendMessagesSheet(
    visible: Boolean, state: ReaderUiState, hazeState: HazeState, onDismiss: () -> Unit,
    onSelectPeer: (String) -> Unit, onDraft: (String) -> Unit, onSend: () -> Unit,
    onSetPolling: (Boolean) -> Unit = {}, onToggleBlock: (String, Boolean) -> Unit = { _, _ -> },
    onRefreshFriends: () -> Unit = {}
) {
    val c = LocalDengyeColors.current
    val peerId = state.directMessagePeerId.orEmpty()
    val peer = state.members.firstOrNull { it.id == peerId }
    var text by remember(peerId) { mutableStateOf("") }
    LaunchedEffect(state.directMessageDraft) { if (state.directMessageDraft.isEmpty()) text = "" }
    LaunchedEffect(visible) { if (visible) onSetPolling(true) }
    LaunchedEffect(visible, peerId) { if (visible) onRefreshFriends() }
    DisposableEffect(Unit) { onDispose { onSetPolling(false) } }
    GlassOverlaySheet(visible, if (peer == null) "书友" else "与 ${peer.name} 私信", hazeState, onDismiss) {
        if (peer == null) {
            AccountCaption("同一云端书房的成员默认互为书友。只有书友才能看到彼此的共读并加入，也可以互发私信。屏蔽后将互不可见。")
            val friends = state.members.filter { !it.isMe }
            if (friends.isEmpty()) AccountGroup { AccountRow("暂时没有书友", "书房有其他成员加入后会自动成为书友。") }
            LazyColumn(Modifier.heightIn(max = 440.dp).fillMaxWidth()) {
                items(friends.size) { i ->
                    val member = friends[i]
                    AccountGroup {
                        AccountRow(
                            if (member.blocked) "${member.name}（已屏蔽）" else member.name,
                            when {
                                member.blocked -> "点击解除屏蔽"
                                member.unread > 0 -> "${member.unread} 条未读私信"
                                member.motto.isNotBlank() -> member.motto
                                else -> "发私信"
                            },
                            action = if (member.blocked) null else ({ onSelectPeer(member.id) })
                        )
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onToggleBlock(member.id, !member.blocked) }) {
                                Text(if (member.blocked) "解除屏蔽" else "屏蔽", color = c.text2, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onSelectPeer("") }) { Text("‹ 书友列表", color = c.accent) }
                AccountCaption(if (peer.blocked) "已屏蔽 · 解除后才能收发私信" else "书友私信")
                TextButton(onClick = { onToggleBlock(peer.id, !peer.blocked) }) {
                    Text(if (peer.blocked) "解除" else "屏蔽", color = c.text2, fontSize = 13.sp)
                }
            }
            if (state.directMessages.isEmpty()) AccountCaption("还没有消息，和 ${peer.name} 打个招呼吧。")
            LazyColumn(Modifier.heightIn(max = 360.dp).fillMaxWidth(), reverseLayout = false) {
                items(state.directMessages.size) { i ->
                    val m = state.directMessages[i]
                    val mine = m.sender != peerId
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                        Text(
                            m.content,
                            modifier = Modifier
                                .widthIn(max = 270.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (mine) c.accentSoft else c.chipBg)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            color = if (mine) c.accent else c.text,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextField(value = text, onValueChange = { text = it; onDraft(it) },
                    modifier = Modifier.weight(1f), placeholder = { Text("输入私信") }, enabled = !peer.blocked)
                TextButton(onClick = { if (text.isNotBlank()) onSend() }, enabled = !peer.blocked && text.isNotBlank()) {
                    Text("发送", color = c.accent)
                }
            }
        }
    }
}
