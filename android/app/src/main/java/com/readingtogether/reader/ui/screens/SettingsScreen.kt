package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.AmbientBackdrop
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.GridTuneIcon
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.MoonIcon
import com.readingtogether.reader.ui.components.RefreshIcon
import com.readingtogether.reader.ui.components.ServerIcon
import com.readingtogether.reader.ui.components.SettingsIcon
import com.readingtogether.reader.ui.components.ShieldIcon
import com.readingtogether.reader.ui.components.SunIcon
import com.readingtogether.reader.ui.components.TrashIcon
import com.readingtogether.reader.ui.components.rememberGlassRimBrush
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.dengyeGlassHazeStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

private enum class SettingsPage(val title: String) {
    ROOT("设置"),
    APPEARANCE("外观与阅读"),
    SHELF_LAYOUT("书架与排版"),
    CLOUD("云端服务器"),
    WEREAD("微信读书桥接"),
    ADMIN("管理员控制台"),
    ABOUT("存储与关于")
}

/**
 * 多级液态玻璃设置中心（一级清晰导航 + 二级独立子页面；个人信息请由「我的 → 头像」进入）
 */
@Composable
fun SettingsScreen(
    state: ReaderUiState,
    onBack: () -> Unit,
    onOpenAuth: () -> Unit,
    onLogout: () -> Unit,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onSaveProfile: (displayName: String, motto: String) -> Unit,
    onChangePassword: (currentPassword: String, newPassword: String) -> Unit,
    onTestServer: (String) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onSyncCloud: () -> Unit,
    onOpenWeReadConfig: () -> Unit,
    onSyncWeRead: () -> Unit,
    onToggleDark: () -> Unit,
    onSelectAccent: (AccentLamp) -> Unit,
    onToggleDefaultCoread: () -> Unit,
    onReplaySplash: () -> Unit,
    onOpenRoles: () -> Unit,
    onLoadInviteCode: () -> Unit,
    onSaveInviteCode: (String) -> Unit,
    onClearCache: () -> Unit,
    onSetShelfViewMode: (String) -> Unit = {},
    onSetShelfColumns: (Int) -> Unit = {},
    onSetShelfVisibleRows: (Int) -> Unit = {},
    onToggleShelfHideFocusCard: () -> Unit = {},
    onToggleShelfHideCoverMeta: () -> Unit = {},
    onToggleShelfHideCoreadBanner: () -> Unit = {}
) {
    val colors = LocalDengyeColors.current
    val rimBrush = rememberGlassRimBrush()
    val localHaze = remember { HazeState() }
    var currentPage by remember { mutableStateOf(SettingsPage.ROOT) }
    var serverUrl by remember(state.serverBaseUrl) { mutableStateOf(state.serverBaseUrl) }
    var inviteDraft by remember(state.adminInviteCode) { mutableStateOf(state.adminInviteCode) }

    LaunchedEffect(state.isCloudSignedIn, state.isCurrentUserAdmin) {
        if (state.isCloudSignedIn && state.isCurrentUserAdmin) {
            onLoadInviteCode()
        }
    }

    BackHandler(enabled = currentPage != SettingsPage.ROOT) {
        currentPage = SettingsPage.ROOT
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().hazeSource(localHaze)) {
            AmbientBackdrop()
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeEffect(state = localHaze, style = dengyeGlassHazeStyle(colors, strong = true))
                .background(colors.bg.copy(alpha = if (colors.isDark) 0.56f else 0.58f))
        ) {
            // 悬浮液态玻璃顶栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.glassPill)
                        .border(0.85.dp, rimBrush, CircleShape)
                        .tapScale {
                            if (currentPage != SettingsPage.ROOT) currentPage = SettingsPage.ROOT else onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    BackIcon(tint = colors.text, size = 18.dp)
                }
                Text(
                    text = currentPage.title,
                    color = colors.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = VresoSans
                )
                Spacer(modifier = Modifier.size(38.dp))
            }

            AnimatedContent(
                targetState = currentPage,
                transitionSpec = {
                    val forward = targetState != SettingsPage.ROOT
                    if (forward) {
                        (slideInHorizontally(spring(stiffness = 320f, dampingRatio = 0.86f)) { it / 2 } + fadeIn(tween(160))) togetherWith
                            (slideOutHorizontally(tween(180)) { -it / 5 } + fadeOut(tween(130)))
                    } else {
                        (slideInHorizontally(spring(stiffness = 320f, dampingRatio = 0.86f)) { -it / 4 } + fadeIn(tween(160))) togetherWith
                            (slideOutHorizontally(tween(180)) { it / 2 } + fadeOut(tween(130)))
                    }
                },
                label = "settingsSubPage",
                modifier = Modifier.weight(1f)
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (page) {
                        SettingsPage.ROOT -> {
                            // 组 1：界面与排版
                            SettingsGroup(title = "界面与阅读") {
                                SettingsMenuRow(
                                    title = "外观与阅读",
                                    subtitle = "${if (state.isDark) "墨夜深色" else "宣纸浅色"} · ${state.accentLamp.label}",
                                    icon = { if (state.isDark) MoonIcon(tint = colors.accent, size = 18.dp) else SunIcon(tint = colors.accent, size = 18.dp) },
                                    iconTint = colors.accent,
                                    onClick = { currentPage = SettingsPage.APPEARANCE }
                                )
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider, modifier = Modifier.padding(start = 52.dp))
                                SettingsMenuRow(
                                    title = "书架与排版",
                                    subtitle = "${if (state.shelfViewMode == "spine") "书脊陈列" else "${state.shelfColumns} 列封面"} · 同屏 ${state.shelfVisibleRows} 行",
                                    icon = { GridTuneIcon(tint = colors.text, size = 17.dp) },
                                    iconTint = colors.text2,
                                    onClick = { currentPage = SettingsPage.SHELF_LAYOUT }
                                )
                            }

                            // 组 2：数据与桥接
                            SettingsGroup(title = "同步与服务") {
                                SettingsMenuRow(
                                    title = "云端服务器",
                                    subtitle = if (state.isCloudSignedIn) "已连接" else if (state.serverBaseUrl.isNotBlank()) "已配置地址 · 未登录" else "未配置",
                                    icon = { ServerIcon(tint = colors.friend, size = 17.dp) },
                                    iconTint = colors.friend,
                                    onClick = { currentPage = SettingsPage.CLOUD }
                                )
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider, modifier = Modifier.padding(start = 52.dp))
                                SettingsMenuRow(
                                    title = "微信读书桥接",
                                    subtitle = if (state.isWeReadConnected) "已连接 · ${state.wereadUserName.ifBlank { "微信读书" }}" else "未连接",
                                    icon = { RefreshIcon(tint = Color(0xFF1E6B52), size = 17.dp) },
                                    iconTint = Color(0xFF1E6B52),
                                    onClick = { currentPage = SettingsPage.WEREAD }
                                )
                            }

                            // 组 3：管理与维护
                            SettingsGroup(title = "系统与维护") {
                                if (state.isCurrentUserAdmin) {
                                    SettingsMenuRow(
                                        title = "管理员控制台",
                                        subtitle = "成员权限 · 邀请码",
                                        icon = { ShieldIcon(tint = colors.accent, size = 17.dp) },
                                        iconTint = colors.accent,
                                        onClick = { currentPage = SettingsPage.ADMIN }
                                    )
                                    HorizontalDivider(thickness = 0.6.dp, color = colors.divider, modifier = Modifier.padding(start = 52.dp))
                                }
                                SettingsMenuRow(
                                    title = "存储与关于",
                                    subtitle = "清理缓存 · Vreso v0.2.3",
                                    icon = { SettingsIcon(tint = colors.text2, size = 17.dp) },
                                    iconTint = colors.text2,
                                    onClick = { currentPage = SettingsPage.ABOUT }
                                )
                            }

                            Text(
                                text = "提示：点击「我的」页面中的个人头像，即可进入个人资料页修改头像、昵称、签名、密码或退出账号。",
                                color = colors.text3,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }

                        SettingsPage.APPEARANCE -> {
                            SettingsGroup(title = "主题与共读") {
                                SettingsToggleRow(
                                    title = "墨夜深色模式",
                                    subtitle = "低眩光暗房色调，适配夜间阅读",
                                    checked = state.isDark,
                                    onCheckedChange = onToggleDark
                                )
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                                SettingsToggleRow(
                                    title = "默认显示共读层",
                                    subtitle = "打开书籍时默认呈现书友划线与想法",
                                    checked = state.defaultCoreadOn,
                                    onCheckedChange = onToggleDefaultCoread
                                )
                            }
                            SettingsGroup(title = "矿物强调色") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("用于按钮、进度指示、共读灯火与阅读页高光。", color = colors.text3, fontSize = 12.sp)
                                    AccentLamp.entries.chunked(3).forEach { rowItems ->
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            rowItems.forEach { lamp ->
                                                val active = lamp == state.accentLamp
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(CircleShape)
                                                        .background(if (active) lamp.color(colors.isDark).copy(alpha = 0.16f) else colors.glassPill)
                                                        .border(
                                                            if (active) 1.4.dp else 0.75.dp,
                                                            if (active) lamp.color(colors.isDark) else colors.glassBorder,
                                                            CircleShape
                                                        )
                                                        .tapScale { onSelectAccent(lamp) }
                                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(Modifier.size(12.dp).clip(CircleShape).background(lamp.color(colors.isDark)))
                                                    Text(lamp.label, color = colors.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsPage.SHELF_LAYOUT -> {
                            SettingsGroup(title = "陈列方式") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("默认书架视图", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    MacSegmentedControl(
                                        options = listOf("封面视图", "书脊视图"),
                                        selectedIndex = if (state.shelfViewMode == "spine") 1 else 0,
                                        onSelect = { onSetShelfViewMode(if (it == 1) "spine" else "grid") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("每行封面列数", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(2, 3, 4, 5).forEach { col ->
                                            val active = state.shelfColumns == col
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(CircleShape)
                                                    .background(if (active) colors.text else colors.glassPill)
                                                    .border(0.75.dp, if (active) Color.Transparent else colors.glassBorder, CircleShape)
                                                    .tapScale { onSetShelfColumns(col) }
                                                    .padding(vertical = 9.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("${col} 列", color = if (active) colors.bgSolid else colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("同屏展示行数", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(2, 3, 4).forEach { r ->
                                            val active = state.shelfVisibleRows == r
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(CircleShape)
                                                    .background(if (active) colors.text else colors.glassPill)
                                                    .border(0.75.dp, if (active) Color.Transparent else colors.glassBorder, CircleShape)
                                                    .tapScale { onSetShelfVisibleRows(r) }
                                                    .padding(vertical = 9.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("${r} 行", color = if (active) colors.bgSolid else colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                            }
                            SettingsGroup(title = "界面精简") {
                                SettingsToggleRow(title = "隐藏继续阅读焦点卡", subtitle = "书架直接从书籍网格开始", checked = state.shelfHideHero, onCheckedChange = onToggleShelfHideFocusCard)
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                                SettingsToggleRow(title = "隐藏封面下方文字", subtitle = "仅展示纯粹的封面网格", checked = state.shelfHideCoverMeta, onCheckedChange = onToggleShelfHideCoverMeta)
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                                SettingsToggleRow(title = "隐藏共读动态横幅", subtitle = "关闭书架底部的共读提示条", checked = state.shelfHideCoreadBanner, onCheckedChange = onToggleShelfHideCoreadBanner)
                            }
                        }

                        SettingsPage.CLOUD -> {
                            SettingsGroup(title = "服务器连接") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("后端服务器地址", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    ModernTextField(value = serverUrl, onValueChange = { serverUrl = it }, placeholder = "https://your-server.example.com", monospace = true)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(CircleShape)
                                                .background(colors.glassPill)
                                                .border(0.75.dp, colors.glassBorder, CircleShape)
                                                .tapScale { onSaveServerUrl(serverUrl) }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("保存地址", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(CircleShape)
                                                .background(colors.text)
                                                .tapScale { onTestServer(serverUrl) }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (state.isTestingServer) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.6.dp, color = colors.bgSolid)
                                            } else {
                                                Text("检测连通性", color = colors.bgSolid, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                    state.serverHealthText?.let { msg ->
                                        Text(msg, color = if (msg.contains("失败") || msg.contains("错误")) Color(0xFFD63E26) else Color(0xFF1E6B52), fontSize = 12.sp)
                                    }
                                }
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                                if (state.isCloudSignedIn) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("立即全量同步", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            Text("同步书库、进度、共读轮次与成员头像", color = colors.text3, fontSize = 12.sp)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(colors.accent)
                                                .tapScale { if (!state.isSyncingCloud) onSyncCloud() }
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(if (state.isSyncingCloud) "同步中…" else "同步", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(CircleShape)
                                            .background(colors.accent)
                                            .tapScale(onOpenAuth)
                                            .padding(vertical = 11.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("登录 / 注册云端书房", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }

                        SettingsPage.WEREAD -> {
                            SettingsGroup(title = "桥接状态") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = if (state.isWeReadConnected) "已连接：${state.wereadUserName.ifBlank { "微信读书" }}" else "尚未连接微信读书",
                                            color = colors.text,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = if (state.isWeReadConnected) "单向同步时长、进度、划线与想法到本地书籍。" else "配置 API Key 后即可单向拉取你的书架记录与笔记。",
                                            color = colors.text3,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(colors.glassPill)
                                            .border(0.75.dp, colors.glassBorder, CircleShape)
                                            .tapScale(onOpenWeReadConfig)
                                            .padding(vertical = 11.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(if (state.isWeReadConnected) "修改配置" else "立即配置", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    }
                                    if (state.isWeReadConnected) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(CircleShape)
                                                .background(colors.text)
                                                .tapScale(onSyncWeRead)
                                                .padding(vertical = 11.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(if (state.isSyncingProfile) "同步中…" else "立即同步", color = colors.bgSolid, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }

                        SettingsPage.ADMIN -> {
                            SettingsGroup(title = "成员与权限") {
                                SettingsMenuRow(
                                    title = "成员与管理员权限",
                                    subtitle = "共 ${state.members.size} 位成员 · 点击管理上传权限",
                                    icon = { ShieldIcon(tint = colors.accent, size = 17.dp) },
                                    iconTint = colors.accent,
                                    onClick = onOpenRoles
                                )
                            }
                            SettingsGroup(title = "注册邀请码") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("留空则允许任何持有服务器地址的书友注册；填写后须凭邀请码注册。", color = colors.text3, fontSize = 12.sp, lineHeight = 18.sp)
                                    ModernTextField(value = inviteDraft, onValueChange = { inviteDraft = it }, placeholder = "留空表示开放注册", monospace = true)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(CircleShape)
                                            .background(colors.accent)
                                            .tapScale { onSaveInviteCode(inviteDraft) }
                                            .padding(vertical = 11.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("保存邀请码", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }

                        SettingsPage.ABOUT -> {
                            SettingsGroup(title = "维护与缓存") {
                                SettingsMenuRow(
                                    title = "清理本地缓存",
                                    subtitle = "清理临时封面与阅读器排版缓存",
                                    icon = { TrashIcon(tint = colors.text2, size = 17.dp) },
                                    iconTint = colors.text2,
                                    onClick = onClearCache
                                )
                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider, modifier = Modifier.padding(start = 52.dp))
                                SettingsMenuRow(
                                    title = "重播开屏动画",
                                    subtitle = "再次欣赏 Vreso 折光透霜开场",
                                    icon = { RefreshIcon(tint = colors.accent, size = 17.dp) },
                                    iconTint = colors.accent,
                                    onClick = onReplaySplash
                                )
                            }
                            SettingsGroup(title = "关于 Vreso") {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("Vreso · Liquid Glass 文学阅读器", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans)
                                    Text("版本 v0.2.3 (Build 5)", color = colors.text3, fontSize = 12.sp, fontFamily = VresoSans)
                                    Text("纯粹本地排版引擎 × 液态玻璃质感 × 轻盈共读层。", color = colors.text2, fontSize = 13.sp, lineHeight = 19.sp)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalDengyeColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = colors.text3,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
private fun SettingsMenuRow(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    iconTint: Color,
    onClick: () -> Unit
) {
    val colors = LocalDengyeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
                Text(title, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = colors.text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        ChevronRightIcon(tint = colors.text3, size = 16.dp)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: () -> Unit
) {
    val colors = LocalDengyeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.text3, fontSize = 12.sp)
        }
        MacSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
