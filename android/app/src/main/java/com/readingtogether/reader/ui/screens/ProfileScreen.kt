package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.MemberItem
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.*
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import dev.chrisbanes.haze.HazeState
import java.util.Locale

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
    onToggleDark: () -> Unit = {}
) {
    val c = LocalDengyeColors.current
    val stats = state.profileStats
    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp).fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item("heading") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AccountTitle("我的", modifier = Modifier.weight(1f))
                    AccountIcon(if (c.isDark) "切换为浅色模式" else "切换为深色模式", onToggleDark) {
                        if (c.isDark) SunIcon(tint = c.text, size = 19.dp) else MoonIcon(tint = c.text, size = 19.dp)
                    }
                    AccountIcon("设置", onOpenSettings) { SettingsIcon(tint = c.text, size = 20.dp) }
                }
            }
            item("identity") {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = "编辑个人资料", onClick = onPickAvatar)
                        .padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DengyeUserAvatar(initial = state.currentUserInitial, fallbackColor = c.accent,
                        localPath = state.localAvatarPath, avatarUrl = state.currentAvatarUrl, size = 60.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(state.currentDisplayName.ifBlank { if (state.isCloudSignedIn) state.currentUsername else "离线读者" },
                            color = c.text, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
                        AccountCaption(if (state.isCloudSignedIn) "@${state.currentUsername}" +
                            (if (state.isCurrentUserAdmin) " · 管理员" else "") else "本机档案")
                        if (state.currentMotto.isNotBlank()) AccountCaption(state.currentMotto)
                    }
                    ChevronRightIcon(tint = c.text3, size = 15.dp)
                }
            }
            item("reading") {
                AccountGroup("阅读手记") {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProfileFigure("累计阅读", formatDuration(stats.localSeconds + stats.wereadSeconds), Modifier.weight(1f))
                            ProfileFigure("连续阅读", "${stats.streakDays} 天", Modifier.weight(1f))
                        }
                        HorizontalDivider(thickness = 0.6.dp, color = c.divider)
                        AccountCaption("本机 ${formatDuration(stats.localSeconds)}　·　微信读书 ${formatDuration(stats.wereadSeconds)}")
                        AccountCaption("${stats.totalAnnotations} 条划线　·　${stats.totalNotes} 个想法")
                    }
                }
            }
            item("history") {
                AccountGroup("最近十二周") {
                    val levels = stats.heatmapLevels
                    val active = levels.take(84).count { it > 0 }
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth().semantics { contentDescription = "过去十二周有 ${active} 天阅读记录，颜色越深读时越长" },
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (week in 0 until 12) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    for (day in 0 until 7) {
                                        val level = (levels.getOrNull(week * 7 + day) ?: 0).coerceIn(0, 4)
                                        val fill = if (level == 0) c.chipBg else c.accent.copy(alpha = listOf(0f, .22f, .46f, .72f, 1f)[level])
                                        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(2.dp)).background(fill))
                                    }
                                }
                            }
                        }
                        AccountCaption(if (active == 0) "这段时间还没有阅读记录。" else "共阅读 ${active} 天，颜色越深，读时越长。")
                    }
                }
            }
            item("connections") {
                AccountGroup("连接与同步") {
                    AccountRow(if (state.isCloudSignedIn) "云端书房" else "登录云端书房",
                        if (state.isCloudSignedIn) state.serverBaseUrl else "登录或注册，以使用共享书库和共读。",
                        if (!state.isCloudSignedIn) onOpenAuth else if (!state.isSyncingCloud) onSyncCloud else null,
                        trailing = if (state.isCloudSignedIn) { { AccountCaption(if (state.isSyncingCloud) "同步中…" else "同步") } } else null)
                    AccountRule()
                    AccountRow("微信读书", state.syncProgressMessage ?: if (state.isWeReadConnected)
                        "${state.wereadUserName.ifBlank { "已连接" }} · ${state.wereadLastSyncLabel}" else "未连接 · 单向导入阅读记录",
                        onOpenWeReadConfig)
                    if (state.isWeReadConnected) {
                        AccountRule()
                        AccountRow(if (state.isSyncingProfile) "正在同步微信读书…" else "同步微信读书记录",
                            action = if (state.isSyncingProfile) null else onSyncWeRead)
                    }
                }
            }
            item("preferences") {
                AccountGroup {
                    AccountRow("设置", "外观、书架、服务器与权限", onOpenSettings)
                    AccountRule()
                    AccountRow("重播开屏动画", action = onReplaySplash)
                }
            }
        }
    }
}

@Composable
private fun ProfileFigure(label: String, value: String, modifier: Modifier) {
    val c = LocalDengyeColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        AccountCaption(label)
        Text(value, color = c.text, fontSize = 24.sp, lineHeight = 31.sp, fontFamily = FontFamily.Serif)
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
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DengyeUserAvatar(initial = member.initial, fallbackColor = if (member.isMe) c.accent else member.color,
                        localPath = member.localAvatarPath, avatarUrl = member.avatarUrl, size = 36.dp)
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
