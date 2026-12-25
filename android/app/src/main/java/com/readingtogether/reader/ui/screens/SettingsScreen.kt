package com.readingtogether.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.CameraIcon
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.LogoutIcon
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.RefreshIcon
import com.readingtogether.reader.ui.components.ShieldIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.LocalDengyeColors

/**
 * 独立设置中心（现代主义编号分节：账号与资料 / 云端服务器 / 微信读书 / 外观与偏好 / 管理员控制台 / 关于）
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
    onClearCache: () -> Unit
) {
    val colors = LocalDengyeColors.current
    var displayName by remember(state.currentDisplayName) { mutableStateOf(state.currentDisplayName) }
    var motto by remember(state.currentMotto) { mutableStateOf(state.currentMotto) }
    var serverUrl by remember(state.serverBaseUrl) { mutableStateOf(state.serverBaseUrl) }
    var showPwdForm by remember { mutableStateOf(false) }
    var currentPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var inviteDraft by remember(state.adminInviteCode) { mutableStateOf(state.adminInviteCode) }

    LaunchedEffect(state.isCloudSignedIn, state.isCurrentUserAdmin) {
        if (state.isCloudSignedIn && state.isCurrentUserAdmin) {
            onLoadInviteCode()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 顶部返回栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.chipBg)
                    .border(0.75.dp, colors.glassBorder, RoundedCornerShape(8.dp))
                    .tapScale(onBack),
                contentAlignment = Alignment.Center
            ) {
                BackIcon(tint = colors.text, size = 18.dp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "PREFERENCES",
                    color = colors.text3,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.6.sp
                )
                Text(
                    text = "设置",
                    color = colors.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif
                )
            }
            Spacer(modifier = Modifier.size(36.dp))
        }
        HorizontalDivider(thickness = 0.75.dp, color = colors.divider)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 01 / 账号与资料
            SettingsSection(index = "01", title = "账号与资料") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(64.dp).tapScale(onPickAvatar)) {
                        UserAvatarView(
                            localPath = state.localAvatarPath,
                            initial = state.currentUserInitial,
                            accent = colors.accent,
                            sizeDp = 64.dp,
                            fontSizeSp = 23.sp
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.text)
                                .border(1.5.dp, colors.bgSolid, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            CameraIcon(tint = colors.bgSolid, size = 11.dp)
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = state.currentDisplayName,
                                color = colors.text,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (state.isCurrentUserAdmin) colors.accentSoft else colors.chipBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (state.isCurrentUserAdmin) "ADMIN" else "MEMBER",
                                    color = if (state.isCurrentUserAdmin) colors.accent else colors.text3,
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Text(
                            text = if (state.isCloudSignedIn) "@${state.currentUsername} · 已登录云端"
                            else "当前为离线档案，点击下方登录同步",
                            color = colors.text3,
                            fontSize = 12.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "更换并裁剪头像",
                                color = colors.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.tapScale(onPickAvatar)
                            )
                            if (state.localAvatarPath.isNotBlank() || state.currentAvatarUrl.isNotBlank()) {
                                Text(
                                    text = "移除",
                                    color = colors.text3,
                                    fontSize = 12.sp,
                                    modifier = Modifier.tapScale(onRemoveAvatar)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("昵称", color = colors.text2, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    ModernTextField(value = displayName, onValueChange = { displayName = it }, placeholder = "你的显示昵称")
                    Text("个性签名", color = colors.text2, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    ModernTextField(value = motto, onValueChange = { motto = it }, placeholder = "一句话描述你的阅读气质")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.text)
                            .tapScale {
                                if (!state.isSavingProfile) onSaveProfile(displayName, motto)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.isSavingProfile) {
                            CircularProgressIndicator(color = colors.bgSolid, strokeWidth = 1.8.dp, modifier = Modifier.size(16.dp))
                        } else {
                            Text("保存个人资料", color = colors.bgSolid, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                if (state.isCloudSignedIn) {
                    HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tapScale { showPwdForm = !showPwdForm }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("修改登录密码", color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        Text(if (showPwdForm) "收起" else "展开", color = colors.text3, fontSize = 12.sp)
                    }
                    AnimatedVisibility(visible = showPwdForm) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ModernTextField(value = currentPwd, onValueChange = { currentPwd = it }, placeholder = "当前密码", isPassword = true)
                            ModernTextField(value = newPwd, onValueChange = { newPwd = it }, placeholder = "新密码（至少 6 位）", isPassword = true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.accentSoft)
                                    .tapScale {
                                        onChangePassword(currentPwd, newPwd)
                                        currentPwd = ""
                                        newPwd = ""
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                            ) {
                                Text("更新密码", color = colors.accent, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x12D63E26))
                            .border(0.75.dp, Color(0x38D63E26), RoundedCornerShape(8.dp))
                            .tapScale(onLogout)
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LogoutIcon(tint = Color(0xFFD63E26), size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("退出当前云端账号", color = Color(0xFFD63E26), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.accent)
                            .tapScale(onOpenAuth)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("登录或注册云端书房", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // 02 / 云端服务器
            SettingsSection(index = "02", title = "云端服务器") {
                ModernTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    placeholder = "http://IP:3000 或 https://你的域名",
                    monospace = true
                )
                if (!state.serverHealthText.isNullOrBlank()) {
                    Text(
                        text = state.serverHealthText,
                        color = colors.friendText,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.chipBg)
                            .border(0.75.dp, colors.glassBorder, RoundedCornerShape(8.dp))
                            .tapScale {
                                onSaveServerUrl(serverUrl)
                                onTestServer(serverUrl)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.isTestingServer) "检测中…" else "保存并检测",
                            color = colors.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (state.isCloudSignedIn) colors.text else colors.chipBg)
                            .tapScale {
                                if (state.isCloudSignedIn) onSyncCloud() else onOpenAuth()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RefreshIcon(
                                tint = if (state.isCloudSignedIn) colors.bgSolid else colors.text2,
                                size = 14.dp
                            )
                            Text(
                                text = when {
                                    state.isSyncingCloud -> "同步中…"
                                    state.isCloudSignedIn -> "立即同步"
                                    else -> "去登录"
                                },
                                color = if (state.isCloudSignedIn) colors.bgSolid else colors.text2,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 03 / 微信读书桥接
            SettingsSection(index = "03", title = "微信读书桥接") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (state.isWeReadConnected) "已连接：${state.wereadUserName.ifBlank { "微信读书" }}" else "未连接",
                            color = colors.text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text("单向同步读时、进度、划线与书城元数据", color = colors.text3, fontSize = 11.5.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.chipBg)
                                .border(0.75.dp, colors.glassBorder, RoundedCornerShape(6.dp))
                                .tapScale(onOpenWeReadConfig)
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text("配置", color = colors.text, fontSize = 12.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (state.isWeReadConnected) colors.text else colors.chipBg)
                                .tapScale(onSyncWeRead)
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (state.isSyncingProfile) "同步中" else "同步",
                                color = if (state.isWeReadConnected) colors.bgSolid else colors.text2,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // 04 / 外观与阅读偏好
            SettingsSection(index = "04", title = "外观与偏好") {
                SettingSwitchRow("深色暗房模式", "高对比冷曜暗色界面", state.isDark, onToggleDark)
                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                SettingSwitchRow("默认开启共读层", "在正文中叠加书友划线与讨论", state.defaultCoreadOn, onToggleDefaultCoread)
                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("强调色标", color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccentLamp.entries.forEach { lamp ->
                            val c = lamp.color(colors.isDark)
                            val active = state.accentLamp == lamp
                            Column(
                                modifier = Modifier.weight(1f).tapScale { onSelectAccent(lamp) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .then(if (active) Modifier.border(1.8.dp, colors.text, RoundedCornerShape(6.dp)).padding(2.5.dp) else Modifier)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(c)
                                )
                                Text(
                                    text = lamp.label,
                                    color = if (active) colors.text else colors.text3,
                                    fontSize = 9.5.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                Row(
                    modifier = Modifier.fillMaxWidth().tapScale(onReplaySplash).padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("重播现代主义开屏动画", color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    ChevronRightIcon(tint = colors.text3, size = 16.dp)
                }
            }

            // 05 / 管理员控制台
            if (state.isCurrentUserAdmin) {
                SettingsSection(index = "05", title = "管理员控制台") {
                    Row(
                        modifier = Modifier.fillMaxWidth().tapScale(onOpenRoles).padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            ShieldIcon(tint = colors.accent, size = 16.dp)
                            Column {
                                Text("成员与管理员权限", color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                Text("共 ${state.members.size} 位成员 · 管理书库上传权限", color = colors.text3, fontSize = 11.5.sp)
                            }
                        }
                        ChevronRightIcon(tint = colors.text3, size = 16.dp)
                    }
                    if (state.isCloudSignedIn) {
                        HorizontalDivider(thickness = 0.6.dp, color = colors.divider)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("新成员注册邀请码（留空则开放注册）", color = colors.text2, fontSize = 12.sp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ModernTextField(
                                    value = inviteDraft,
                                    onValueChange = { inviteDraft = it },
                                    placeholder = "例如：DENGYE-2026",
                                    monospace = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.text)
                                        .tapScale { onSaveInviteCode(inviteDraft) }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("保存", color = colors.bgSolid, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }

            // 06 / 关于与缓存
            SettingsSection(index = if (state.isCurrentUserAdmin) "06" else "05", title = "关于与缓存") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("灯页 · Dengye", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
                        Text("v0.2.0 · Modernist Edition", color = colors.text3, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.chipBg)
                            .border(0.75.dp, colors.glassBorder, RoundedCornerShape(6.dp))
                            .tapScale(onClearCache)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text("清理缓存", color = colors.text2, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSection(
    index: String,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalDengyeColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = index,
                color = colors.accent,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = title,
                color = colors.text2,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp
            )
        }
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val colors = LocalDengyeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.text3, fontSize = 11.5.sp)
        }
        MacSwitch(checked = checked, onCheckedChange = onToggle)
    }
}
