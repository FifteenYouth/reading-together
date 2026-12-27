package com.readingtogether.reader.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.AppearanceIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.SunIcon
import com.readingtogether.reader.ui.components.MoonIcon
import com.readingtogether.reader.ui.components.CheckIcon
import com.readingtogether.reader.ui.components.GridTuneIcon
import com.readingtogether.reader.ui.components.LibraryIcon
import com.readingtogether.reader.ui.components.ProfileIcon
import com.readingtogether.reader.ui.components.ServerIcon
import com.readingtogether.reader.ui.components.SettingsIcon
import com.readingtogether.reader.ui.components.RefreshIcon
import com.readingtogether.reader.updates.PreviewUpdater
import com.readingtogether.reader.ui.components.ShieldIcon
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiSwitchDefaults
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.buildDengyeColors

private enum class SettingsPage(val title: String) {
    ROOT("设置"), APPEARANCE("阅读外观"), SHELF("书架陈列"),
    CLOUD("云端书房"), WEREAD("微信读书"), ADMIN("成员与注册"), UPDATES("应用更新"), ABOUT("存储与关于")
}

@Composable
fun SettingsScreen(
    state: ReaderUiState, onBack: () -> Unit, onOpenAuth: () -> Unit,
    onTestServer: (String) -> Unit, onSaveServerUrl: (String) -> Unit, onSyncCloud: () -> Unit,
    onOpenWeReadConfig: () -> Unit, onSyncWeRead: () -> Unit, onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectAccent: (AccentLamp) -> Unit, onToggleDefaultCoread: () -> Unit, onToggleLaunchAnimation: () -> Unit,
    onOpenRoles: () -> Unit, onLoadInviteCode: () -> Unit, onSaveInviteCode: (String) -> Unit, onClearCache: () -> Unit,
    onSetShelfViewMode: (String) -> Unit = {}, onSetShelfColumns: (Int) -> Unit = {}, onSetShelfVisibleRows: (Int) -> Unit = {},
    onToggleShelfHideFocusCard: () -> Unit = {}, onToggleShelfHideCoverMeta: () -> Unit = {},
    onToggleShelfHideCoreadBanner: () -> Unit = {}, onOpenProfile: () -> Unit,
    previewUpdater: PreviewUpdater? = null,
    onPreviewUpdatePageVisibility: (Boolean) -> Unit = {}
) {
    val c = LocalDengyeColors.current
    var pageName by rememberSaveable { mutableStateOf(SettingsPage.ROOT.name) }
    val current = SettingsPage.valueOf(pageName)
    val open: (SettingsPage) -> Unit = { pageName = it.name }
    val back: () -> Unit = { if (current == SettingsPage.ROOT) onBack() else open(SettingsPage.ROOT) }
    var server by remember(state.serverBaseUrl) { mutableStateOf(state.serverBaseUrl) }
    var manualServer by remember(current) { mutableStateOf(false) }
    var invite by remember(state.adminInviteCode) { mutableStateOf(state.adminInviteCode) }
    val admin = state.isCurrentUserAdmin
    val updateState = previewUpdater?.state?.collectAsStateWithLifecycle()?.value
    val updatesAvailable = updateState?.eligible == true
    val reportUpdatePage by rememberUpdatedState(onPreviewUpdatePageVisibility)
    DisposableEffect(current, updatesAvailable) {
        reportUpdatePage(current == SettingsPage.UPDATES && updatesAvailable)
        onDispose { reportUpdatePage(false) }
    }
    LaunchedEffect(current, updatesAvailable) {
        if (current == SettingsPage.UPDATES && !updatesAvailable) open(SettingsPage.ROOT)
    }
    // Do not query privileged configuration just because Settings was opened.
    LaunchedEffect(current, admin, state.isCloudSignedIn) {
        if (current == SettingsPage.ADMIN) {
            if (!admin) open(SettingsPage.ROOT)
            else if (state.isCloudSignedIn) onLoadInviteCode()
        }
    }
    BackHandler(enabled = current != SettingsPage.ROOT && !state.showAuthScreen && !state.showProfileEditScreen &&
        !state.showRolesSheet && !state.showWeReadConfigSheet, onBack = back)
    AccountPage(onBack = back, navTitle = "设置", prominentTitle = current == SettingsPage.ROOT) {
        AnimatedContent(targetState = current, label = "settingsLevel", transitionSpec = {
            val d = if (targetState == SettingsPage.ROOT) -1 else 1
            (fadeIn() + slideInHorizontally { d * it / 5 }) togetherWith (fadeOut() + slideOutHorizontally { -d * it / 7 })
        }) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = LocalAccountHeaderInset.current + 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)) {
                if (page != SettingsPage.ROOT) AccountTitle(page.title)
                when (page) {
                    SettingsPage.ROOT -> {
                        AccountSurface(radius = 23.dp, strong = true, accented = true) {
                            AccountRow("个人资料", state.currentDisplayName.ifBlank { "昵称、头像与账号安全" }, onOpenProfile,
                                leading = { DengyeUserAvatar(initial = state.currentUserInitial, fallbackColor = c.accent,
                                    localPath = state.localAvatarPath, avatarUrl = state.currentAvatarUrl, size = 42.dp) })
                        }
                        AccountGroup("阅读") {
                            AccountRow("阅读外观", "${state.themeMode.label} · ${state.accentLamp.label}",
                                { open(SettingsPage.APPEARANCE) }, leading = { AccountTile { AppearanceIcon(c.text2, 16.dp) } })
                            AccountRule()
                            AccountRow("书架陈列", if (state.shelfViewMode == "spine") "列表视图" else "封面视图 · ${state.shelfColumns} 列",
                                { open(SettingsPage.SHELF) }, leading = { AccountTile { GridTuneIcon(c.text2, 16.dp) } })
                        }
                        AccountGroup("账号与服务") {
                            AccountRow("云端书房", if (state.isCloudSignedIn) "已登录 · ${state.currentUsername}" else "未登录",
                                { open(SettingsPage.CLOUD) }, leading = { AccountTile { ServerIcon(c.text2, 16.dp) } })
                            AccountRule()
                            AccountRow("微信读书", if (state.isWeReadConnected) "已连接" else "未连接", { open(SettingsPage.WEREAD) }, leading = { AccountTile { LibraryIcon(c.text2, 16.dp) } })
                            if (admin) {
                                AccountRule()
                                AccountRow("成员与注册", "${state.members.size} 位成员", { open(SettingsPage.ADMIN) }, leading = { AccountTile { ShieldIcon(c.text2, 16.dp) } })
                            }
                        }
                        if (updatesAvailable && updateState != null) AccountGroup {
                            AccountRow("应用更新", updateState.summaryLabel(), { open(SettingsPage.UPDATES) },
                                leading = { AccountTile { RefreshIcon(c.text2, 16.dp) } })
                        }
                        AccountGroup { AccountRow("存储与关于", action = { open(SettingsPage.ABOUT) },
                            leading = { AccountTile { SettingsIcon(c.text2, 16.dp) } }) }
                    }
                    SettingsPage.APPEARANCE -> {
                        AccountGroup("显示") {
                            ThemePreviewPicker(state.themeMode, state.systemDark, state.accentLamp, onSelectThemeMode)
                            AccountRule()
                            SettingsToggle("默认显示共读层", "打开图书时显示书友的划线与想法。", state.defaultCoreadOn, onToggleDefaultCoread)
                        }
                        AccountGroup("强调色") {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp).selectableGroup(),
                                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                AccentLamp.entries.toList().chunked(3).forEach { choices ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        choices.forEach { lamp ->
                                            val selected = state.accentLamp == lamp
                                            Column(
                                                Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                                    .background(if (selected) c.accentSoft else Color.Transparent)
                                                    .border(if (selected) .8.dp else .5.dp, if (selected) c.accent else c.divider, RoundedCornerShape(10.dp))
                                                    .selectable(selected, role = Role.RadioButton) { onSelectAccent(lamp) }
                                                    .heightIn(min = 54.dp).padding(horizontal = 2.dp, vertical = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(Modifier.size(23.dp).clip(CircleShape).background(lamp.color(c.isDark)),
                                                    contentAlignment = Alignment.Center) {
                                                    if (selected) Text("✓", color = Color.White, fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold)
                                                }
                                                Text(lamp.label, color = c.text, fontSize = 12.sp, lineHeight = 16.sp,
                                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)
                                            }
                                        }
                                        repeat(3 - choices.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                    SettingsPage.SHELF -> {
                        AccountGroup("布局") {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                AccountCaption("陈列方式")
                                AccountChoices(listOf("封面", "列表"), if (state.shelfViewMode == "spine") 1 else 0) {
                                    onSetShelfViewMode(if (it == 1) "spine" else "grid")
                                }
                                ShelfArrangementPreview(state.shelfViewMode == "spine", state.shelfColumns)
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
                            ServerAddressField(server, state.shouldMaskServer(server), state.isTestingServer) { server = it }
                            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    AccountAction(if (state.isTestingServer) "检测中…" else "检测连接", { onTestServer(server.trim()) },
                                        Modifier.weight(1f), enabled = !state.isTestingServer && server.isNotBlank())
                                    AccountAction(if (server.isBlank() && changed) "清除地址" else "保存地址",
                                        { onSaveServerUrl(server.trim()) }, Modifier.weight(1f), primary = true,
                                        enabled = changed && !signOutFirst)
                                }
                                if (DengyeApiClient.normalizeBaseUrl(server) == state.testedServerUrl) {
                                    state.serverHealthText?.let { AccountCaption(it) }
                                }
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
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                AccountCaption("设置后，新成员注册时需要提供此邀请码。留空并保存后，持有服务器地址的人均可注册。")
                                AccountAction("保存邀请码", { onSaveInviteCode(invite) }, Modifier.fillMaxWidth(), primary = true)
                            }
                        }
                    }
                    SettingsPage.UPDATES -> if (updatesAvailable && updateState != null && previewUpdater != null) {
                        val context = LocalContext.current
                        val activity = remember(context) { context.previewActivity() }
                        var activityError by remember { mutableStateOf(false) }
                        PreviewUpdatePanel(
                            state = updateState,
                            onSetEnabled = previewUpdater::setEnabled,
                            onCheck = previewUpdater::checkNow,
                            onDownload = previewUpdater::downloadNow,
                            onInstall = previewUpdater::installNow,
                            onRetry = previewUpdater::retry,
                            onCancel = previewUpdater::cancel,
                            onOpenPermission = {
                                if (activity == null) activityError = true
                                else previewUpdater.openUnknownSourcesSettings(activity)
                            },
                            onConfirmInstall = {
                                if (activity == null) activityError = true
                                else previewUpdater.confirmInstall(activity)
                            }
                        )
                        if (activityError) AccountError("当前无法打开系统页面，请返回应用后重试。")
                    }
                    SettingsPage.ABOUT -> {
                        val context = LocalContext.current
                        val version = remember(context) {
                            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
                        }
                        AccountGroup("维护") {
                            AccountRow("清理图片缓存", "仅清除缓存的封面，不删除导入的图书。", onClearCache)
                            AccountRule()
                            SettingsToggle("开屏动画", "下次启动时生效", state.launchAnimationEnabled, onToggleLaunchAnimation)
                        }
                        AccountGroup { AccountRow(context.getString(R.string.app_name), version?.let { "版本 $it" }) }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** Three distinct previews: the system option is intentionally not the resolved light/dark mode. */
@Composable
private fun ThemePreviewPicker(
    selectedMode: AppThemeMode,
    systemDark: Boolean,
    accent: AccentLamp,
    onSelect: (AppThemeMode) -> Unit
) {
    val c = LocalDengyeColors.current
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("界面外观", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            AppThemeMode.entries.forEach { mode ->
                val selected = selectedMode == mode
                Column(Modifier.weight(1f).clip(RoundedCornerShape(15.dp))
                    .background(if (selected) c.accentSoft else c.chipBg)
                    .border(if (selected) 1.dp else .5.dp, if (selected) c.accent else c.divider, RoundedCornerShape(15.dp))
                    .selectable(selected, role = Role.RadioButton) { if (!selected) onSelect(mode) }
                    .heightIn(min = 64.dp).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth().height(39.dp).clip(RoundedCornerShape(10.dp))) {
                        if (mode == AppThemeMode.SYSTEM) {
                            Row(Modifier.fillMaxSize()) {
                                ThemePreviewPage(false, accent, Modifier.weight(1f).fillMaxHeight(), compact = true)
                                ThemePreviewPage(true, accent, Modifier.weight(1f).fillMaxHeight(), compact = true)
                            }
                        } else ThemePreviewPage(mode == AppThemeMode.DARK, accent, Modifier.fillMaxSize())
                        if (selected) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(13.dp)
                            .clip(CircleShape).background(c.accent),
                            contentAlignment = Alignment.Center) { CheckIcon(c.bgSolid, 9.dp) }
                    }
                    Text(mode.label, color = c.text, fontSize = 12.sp, lineHeight = 17.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
        AccountCaption(if (selectedMode == AppThemeMode.SYSTEM)
            "跟随设备外观 · 当前${if (systemDark) "深色" else "浅色"}"
            else "已固定为${selectedMode.label}，不随设备切换")
    }
}

@Composable
private fun ThemePreviewPage(night: Boolean, accent: AccentLamp, modifier: Modifier, compact: Boolean = false) {
    val sample = buildDengyeColors(night, accent)
    Box(modifier.background(sample.bg).padding(if (compact) 4.dp else 6.dp)) {
        if (night) MoonIcon(sample.text, 10.dp, Modifier.align(Alignment.TopStart))
        else SunIcon(sample.text, 10.dp, Modifier.align(Alignment.TopStart))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(15.dp)
            .clip(RoundedCornerShape(5.dp)).background(sample.bgSolid)) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 4.dp).fillMaxWidth(.67f)
                .height(2.dp).clip(CircleShape).background(sample.text2))
        }
    }
}

@Composable
private fun ShelfArrangementPreview(list: Boolean, columns: Int) {
    val c = LocalDengyeColors.current
    Box(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp))
        .background(c.chipBg).padding(horizontal = 9.dp, vertical = 7.dp),
        contentAlignment = Alignment.CenterStart) {
        if (list) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(2) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.width(8.dp).height(12.dp).clip(RoundedCornerShape(2.dp)).background(c.accentSoft))
                        Box(Modifier.fillMaxWidth(.60f).height(3.dp).clip(CircleShape).background(c.track))
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(columns.coerceIn(2, 5)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.fillMaxWidth().height(21.dp).clip(RoundedCornerShape(4.dp)).background(c.accentSoft))
                        Box(Modifier.fillMaxWidth(.72f).height(3.dp).clip(CircleShape).background(c.track))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsToggle(label: String, detail: String?, checked: Boolean, change: () -> Unit) {
    val c = LocalDengyeColors.current
    Row(Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = { change() })
        .heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, color = c.text, fontSize = 14.sp, lineHeight = 19.sp)
            if (detail != null) AccountCaption(detail)
        }
        MochiSwitch(checked = checked, onCheckedChange = null,
            colors = MochiSwitchDefaults.colors(checkedTrack = c.accent, uncheckedTrack = c.track, thumb = c.bgSolid))
    }
}


private tailrec fun Context.previewActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> if (baseContext === this) null else baseContext.previewActivity()
    else -> null
}
