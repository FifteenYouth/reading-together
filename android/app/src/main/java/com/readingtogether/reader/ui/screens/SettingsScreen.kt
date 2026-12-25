package com.readingtogether.reader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.R
import com.readingtogether.reader.data.DengyeApiClient
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.LocalDengyeColors

private enum class SettingsPage(val title: String) {
    ROOT("设置"), APPEARANCE("阅读外观"), SHELF("书架陈列"),
    CLOUD("云端书房"), WEREAD("微信读书"), ADMIN("成员与注册"), ABOUT("存储与关于")
}

@Composable
fun SettingsScreen(
    state: ReaderUiState, onBack: () -> Unit, onOpenAuth: () -> Unit,
    onTestServer: (String) -> Unit, onSaveServerUrl: (String) -> Unit, onSyncCloud: () -> Unit,
    onOpenWeReadConfig: () -> Unit, onSyncWeRead: () -> Unit, onToggleDark: () -> Unit,
    onSelectAccent: (AccentLamp) -> Unit, onToggleDefaultCoread: () -> Unit, onReplaySplash: () -> Unit,
    onOpenRoles: () -> Unit, onLoadInviteCode: () -> Unit, onSaveInviteCode: (String) -> Unit, onClearCache: () -> Unit,
    onSetShelfViewMode: (String) -> Unit = {}, onSetShelfColumns: (Int) -> Unit = {}, onSetShelfVisibleRows: (Int) -> Unit = {},
    onToggleShelfHideFocusCard: () -> Unit = {}, onToggleShelfHideCoverMeta: () -> Unit = {},
    onToggleShelfHideCoreadBanner: () -> Unit = {}, onOpenProfile: () -> Unit
) {
    val c = LocalDengyeColors.current
    var pageName by rememberSaveable { mutableStateOf(SettingsPage.ROOT.name) }
    val current = SettingsPage.valueOf(pageName)
    val open: (SettingsPage) -> Unit = { pageName = it.name }
    val back: () -> Unit = { if (current == SettingsPage.ROOT) onBack() else open(SettingsPage.ROOT) }
    var server by rememberSaveable(state.serverBaseUrl) { mutableStateOf(state.serverBaseUrl) }
    var manualServer by remember(current) { mutableStateOf(false) }
    var invite by remember(state.adminInviteCode) { mutableStateOf(state.adminInviteCode) }
    val admin = state.isCurrentUserAdmin
    // Do not query privileged configuration just because Settings was opened.
    LaunchedEffect(current, admin, state.isCloudSignedIn) {
        if (current == SettingsPage.ADMIN) {
            if (!admin) open(SettingsPage.ROOT)
            else if (state.isCloudSignedIn) onLoadInviteCode()
        }
    }
    BackHandler(enabled = current != SettingsPage.ROOT && !state.showAuthScreen && !state.showProfileEditScreen &&
        !state.showRolesSheet && !state.showWeReadConfigSheet, onBack = back)
    AccountPage(onBack = back, navTitle = if (current == SettingsPage.ROOT) "" else "设置") {
        AnimatedContent(targetState = current, label = "settingsLevel", transitionSpec = {
            val d = if (targetState == SettingsPage.ROOT) -1 else 1
            (fadeIn() + slideInHorizontally { d * it / 5 }) togetherWith (fadeOut() + slideOutHorizontally { -d * it / 7 })
        }) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = LocalAccountHeaderInset.current + 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)) {
                AccountTitle(page.title)
                when (page) {
                    SettingsPage.ROOT -> {
                        AccountGroup {
                            AccountRow("个人资料", state.currentDisplayName.ifBlank { "昵称、头像和账号安全" }, onOpenProfile)
                        }
                        AccountGroup("阅读") {
                            AccountRow("阅读外观", if (state.isDark) "深色 · ${state.accentLamp.label}" else "浅色 · ${state.accentLamp.label}",
                                { open(SettingsPage.APPEARANCE) })
                            AccountRule()
                            AccountRow("书架陈列", if (state.shelfViewMode == "spine") "书脊视图" else "封面视图 · ${state.shelfColumns} 列",
                                { open(SettingsPage.SHELF) })
                        }
                        AccountGroup("账号与服务") {
                            AccountRow("云端书房", if (state.isCloudSignedIn) "已登录 · ${state.currentUsername}" else "未登录",
                                { open(SettingsPage.CLOUD) })
                            AccountRule()
                            AccountRow("微信读书", if (state.isWeReadConnected) "已连接" else "未连接", { open(SettingsPage.WEREAD) })
                            if (admin) {
                                AccountRule()
                                AccountRow("成员与注册", "${state.members.size} 位成员", { open(SettingsPage.ADMIN) })
                            }
                        }
                        AccountGroup { AccountRow("存储与关于", action = { open(SettingsPage.ABOUT) }) }
                    }
                    SettingsPage.APPEARANCE -> {
                        AccountGroup("显示") {
                            SettingsToggle("深色模式", "切换书架与界面的明暗外观。", state.isDark, onToggleDark)
                            AccountRule()
                            SettingsToggle("默认显示共读层", "打开图书时显示书友的划线与想法。", state.defaultCoreadOn, onToggleDefaultCoread)
                        }
                        AccountGroup("强调色") {
                            Column(Modifier.selectableGroup()) {
                                AccentLamp.entries.forEachIndexed { i, lamp ->
                                    if (i > 0) AccountRule()
                                    val selected = state.accentLamp == lamp
                                    Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) { onSelectAccent(lamp) }
                                        .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Box(Modifier.size(18.dp).clip(CircleShape).background(lamp.color(c.isDark)))
                                        Text(lamp.label, Modifier.weight(1f), color = c.text, fontSize = 16.sp)
                                        if (selected) Text("✓", color = c.text, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                    SettingsPage.SHELF -> {
                        AccountGroup("布局") {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                AccountCaption("陈列方式")
                                AccountChoices(listOf("封面", "书脊"), if (state.shelfViewMode == "spine") 1 else 0) {
                                    onSetShelfViewMode(if (it == 1) "spine" else "grid")
                                }
                                AccountCaption("每行封面列数")
                                AccountChoices(listOf("2 列", "3 列", "4 列", "5 列"), state.shelfColumns - 2) { onSetShelfColumns(it + 2) }
                                AccountCaption("同屏展示行数")
                                AccountChoices(listOf("2 行", "3 行", "4 行"), state.shelfVisibleRows - 2) { onSetShelfVisibleRows(it + 2) }
                            }
                        }
                        AccountGroup("书架上显示") {
                            SettingsToggle("继续阅读", null, !state.shelfHideHero, onToggleShelfHideFocusCard)
                            AccountRule()
                            SettingsToggle("封面下方文字", null, !state.shelfHideCoverMeta, onToggleShelfHideCoverMeta)
                            AccountRule()
                            SettingsToggle("共读动态", null, !state.shelfHideCoreadBanner, onToggleShelfHideCoreadBanner)
                        }
                    }
                    SettingsPage.CLOUD -> {
                        val changed = DengyeApiClient.normalizeBaseUrl(server) != DengyeApiClient.normalizeBaseUrl(state.serverBaseUrl)
                        val signOutFirst = state.isCloudSignedIn && changed
                        AccountGroup {
                            AccountRow("高级设置", "手动配置服务器", { manualServer = !manualServer }) {
                                AccountCaption(if (manualServer) "收起" else "编辑")
                            }
                        }
                        if (manualServer) AccountGroup("服务器连接") {
                            AccountField("服务器地址", server, { server = it }, "https://…", url = true)
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    AccountAction(if (state.isTestingServer) "检测中…" else "检测连接", { onTestServer(server.trim()) },
                                        Modifier.weight(1f), enabled = !state.isTestingServer && server.isNotBlank())
                                    AccountAction(if (server.isBlank() && changed) "清除地址" else "保存地址",
                                        { onSaveServerUrl(server.trim()) }, Modifier.weight(1f), primary = true,
                                        enabled = changed && !signOutFirst)
                                }
                                state.serverHealthText?.let { AccountCaption(it) }
                                state.authError?.let { AccountError(it) }
                            }
                            if (signOutFirst) {
                                AccountRule()
                                AccountRow("前往个人资料退出账号", "检测不会切换服务器。请先退出当前账号，再保存或清除地址。", onOpenProfile)
                            }
                        }
                        AccountGroup {
                            if (state.isCloudSignedIn) {
                                AccountRow(if (state.isSyncingCloud) "同步中…" else "同步云端记录", "@${state.currentUsername}",
                                    if (state.isSyncingCloud) null else onSyncCloud)
                            } else AccountRow("登录或注册", "使用服务器上的共享书库与共读。", onOpenAuth)
                        }
                    }
                    SettingsPage.WEREAD -> {
                        AccountGroup {
                            AccountRow(if (state.isWeReadConnected) "连接设置" else "连接微信读书",
                                if (state.isWeReadConnected) state.wereadUserName.ifBlank { "已连接" } else "需要微信读书 Agent API Key", onOpenWeReadConfig)
                            if (state.isWeReadConnected) {
                                AccountRule()
                                AccountRow(if (state.isSyncingProfile) "正在同步…" else "同步阅读记录",
                                    state.syncProgressMessage ?: state.wereadLastSyncLabel, if (state.isSyncingProfile) null else onSyncWeRead)
                            }
                        }
                        AccountCaption("同步方向：微信读书 → 本机。导入时长、进度、划线与想法，不会向微信读书写入。")
                    }
                    SettingsPage.ADMIN -> if (admin) {
                        AccountGroup {
                            AccountRow("成员与权限", "共 ${state.members.size} 位成员", onOpenRoles)
                        }
                        if (state.isCloudSignedIn) AccountGroup("注册邀请码") {
                            AccountField("邀请码", invite, { invite = it }, "留空表示开放注册")
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                AccountCaption("设置后，新成员注册时需要提供此邀请码。留空并保存后，持有服务器地址的人均可注册。")
                                AccountAction("保存邀请码", { onSaveInviteCode(invite) }, Modifier.fillMaxWidth(), primary = true)
                            }
                        }
                    }
                    SettingsPage.ABOUT -> {
                        val context = LocalContext.current
                        val version = remember(context) {
                            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
                        }
                        AccountGroup("维护") {
                            AccountRow("清理图片缓存", "仅清除缓存的封面，不删除导入的图书。", onClearCache)
                            AccountRule()
                            AccountRow("重播开屏动画", action = onReplaySplash)
                        }
                        AccountGroup { AccountRow(context.getString(R.string.app_name), version?.let { "版本 $it" }) }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SettingsToggle(label: String, detail: String?, checked: Boolean, change: () -> Unit) {
    val c = LocalDengyeColors.current
    Row(Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = { change() })
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, color = c.text, fontSize = 16.sp)
            if (detail != null) AccountCaption(detail)
        }
        Switch(checked = checked, onCheckedChange = null, colors = SwitchDefaults.colors(
            checkedTrackColor = c.accent, checkedThumbColor = c.bgSolid, checkedBorderColor = Color.Transparent,
            uncheckedTrackColor = c.track, uncheckedBorderColor = c.divider, uncheckedThumbColor = c.bgSolid))
    }
}
