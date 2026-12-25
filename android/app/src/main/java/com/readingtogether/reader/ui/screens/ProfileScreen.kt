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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.MemberItem
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.*
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import ui.feice.mochi.list.MochiListStatusChip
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
    onTransientMenuVisibility: (Boolean) -> Unit = {}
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
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            item("identity") {
                AccountSurface(radius = 23.dp, strong = true, accented = true) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp))
                            .clickable(role = Role.Button, onClickLabel = "编辑个人资料", onClick = onPickAvatar)
                            .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Box(Modifier.size(54.dp).clip(CircleShape).background(c.glassPill)
                            .border(1.dp, rememberGlassRimBrush(), CircleShape), contentAlignment = Alignment.Center) {
                            DengyeUserAvatar(initial = state.currentUserInitial, fallbackColor = c.accent,
                                localPath = state.localAvatarPath, avatarUrl = state.currentAvatarUrl, size = 46.dp)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(state.currentDisplayName.ifBlank { if (state.isCloudSignedIn) state.currentUsername else "离线读者" },
                                color = c.text, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                            if (state.isCloudSignedIn) {
                                AccountCaption("@${state.currentUsername}")
                                if (state.isCurrentUserAdmin) MochiListStatusChip(text = "管理员", containerColor = c.accentSoft, contentColor = c.text)
                            } else MochiListStatusChip(text = "本机档案", containerColor = c.glassPill, contentColor = c.text2)
                            if (state.currentMotto.isNotBlank()) AccountCaption(state.currentMotto)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(c.glassPill)
                                .border(.6.dp, rememberGlassRimBrush(), CircleShape), contentAlignment = Alignment.Center) {
                                ChevronRightIcon(tint = c.text, size = 14.dp)
                            }
                            AccountCaption("资料")
                        }
                    }
                }
            }
            item("reading") {
                val stacked = LocalDensity.current.fontScale > 1.35f
                val local = stats.localSeconds.coerceAtLeast(0L)
                val remote = stats.wereadSeconds.coerceAtLeast(0L)
                val total = local + remote
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        StatsIcon(c.text2, 14.dp)
                        Text("阅读手记", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    if (stacked) {
                        ProfileFigure("累计阅读", formatDuration(total), Modifier.fillMaxWidth(), accented = true)
                        ProfileFigure("历史连续阅读", "${stats.streakDays} 天", Modifier.fillMaxWidth())
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProfileFigure("累计阅读", formatDuration(total), Modifier.weight(1.2f), accented = true)
                            ProfileFigure("历史连续阅读", "${stats.streakDays} 天", Modifier.weight(.8f))
                        }
                    }
                    AccountSurface(radius = 17.dp) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("灯页本机读时（历史累计）", color = c.text2, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(formatDuration(local), color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("微信读书 · 当前书架（含隐藏）", color = c.text2, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(formatDuration(remote), color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            AccountCaption("已计入 ${state.profileVerifiedImportedBookCount}/${state.profileShelfBooks.size} 本书的已知导入读时；移出书架不清除历史。")
                            // Two separate genuine sources: device lifetime and current shelf imports.
                            MochiProgressBar(progress = if (total > 0) local.toDouble().div(total.toDouble()).toFloat() else 0f,
                                color = c.accent, trackColor = if (total > 0) c.track else c.chipBg, height = 4.dp,
                                modifier = Modifier.semantics { contentDescription = "灯页本机历史读时与当前书架微信读书已导入读时比例" })
                            AccountRule()
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("最近十二周", color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            AccountCaption("${active} 天")
                        }
                        AccountCaption("历史活动：本机读时与已知逐日导入记录，不随移出书架消失。")
                        if (stats.hasUnassignedWeReadHistory) AccountCaption("旧版未归属的微信读书逐日记录已保留，未计入当前账户。")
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
                        if (state.isCloudSignedIn) "已登录 · 共享书库与共读记录" else "登录或注册，以使用共享书库和共读。",
                        if (!state.isCloudSignedIn) onOpenAuth else if (!state.isSyncingCloud) onSyncCloud else null,
                        leading = { AccountTile { ServerIcon(c.text2, 16.dp) } },
                        trailing = if (state.isCloudSignedIn) { { AccountCaption(if (state.isSyncingCloud) "同步中…" else "同步") } } else null)
                    AccountRule()
                    AccountRow("微信读书", state.syncProgressMessage ?: if (state.isWeReadConnected)
                        "${state.wereadUserName.ifBlank { "已连接" }} · ${state.wereadLastSyncLabel}" else "未连接 · 单向导入阅读记录",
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
                    AccountRow("设置", "外观、书架、服务器与权限", onOpenSettings, leading = { AccountTile { SettingsIcon(c.text2, 16.dp) } })
                    AccountRule()
                    AccountRow("重播开屏动画", action = onReplaySplash, leading = { AccountTile { RefreshIcon(c.text2, 16.dp) } })
                }
            }
        }
    }
    }
}

@Composable
private fun ProfileFigure(label: String, value: String, modifier: Modifier, accented: Boolean = false) {
    val c = LocalDengyeColors.current
    AccountSurface(modifier, radius = 20.dp, strong = !accented, accented = accented) {
        Column(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                AccountCaption(label)
                if (accented) StatsIcon(tint = c.accent, size = 13.dp) else BookmarkIcon(tint = c.text2, size = 13.dp)
            }
            Text(value, color = c.text, fontSize = 21.sp, lineHeight = 28.sp, fontFamily = VresoSans, fontWeight = FontWeight.SemiBold)
        }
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
    onDismiss: () -> Unit, onToggleAdmin: (String) -> Unit
) {
    val c = LocalDengyeColors.current
    GlassOverlaySheet(visible = visible, title = "成员与权限", hazeState = hazeState, onDismiss = onDismiss) {
        AccountCaption("管理员可以向公共书库上传图书。更改权限不会影响成员的本地书架。")
        AccountGroup {
            if (members.isEmpty()) AccountRow("暂无成员", "成员列表同步后会显示在这里。")
            members.forEachIndexed { index, member ->
                if (index > 0) AccountRule()
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DengyeUserAvatar(initial = member.initial, fallbackColor = if (member.isMe) c.accent else member.color,
                        localPath = member.localAvatarPath, avatarUrl = member.avatarUrl, size = 32.dp)
                    Column(Modifier.weight(1f)) {
                        Text(member.name + if (member.isMe) "（我）" else "", color = c.text, fontSize = 15.sp)
                        AccountCaption((if (member.username.isBlank()) "" else "@${member.username} · ") +
                            if (member.isAdmin) "管理员" else "成员")
                    }
                    MacSwitch(checked = member.isAdmin, onCheckedChange = { onToggleAdmin(member.id) },
                        modifier = Modifier.semantics { contentDescription = "${member.name}的管理员权限" })
                }
            }
        }
    }
}
