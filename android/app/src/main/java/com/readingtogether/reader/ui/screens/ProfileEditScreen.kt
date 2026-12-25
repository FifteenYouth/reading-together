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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.readingtogether.reader.ui.components.AmbientBackdrop
import com.readingtogether.reader.ui.components.BackIcon
import com.readingtogether.reader.ui.components.CameraIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.KeyIcon
import com.readingtogether.reader.ui.components.LogoutIcon
import com.readingtogether.reader.ui.components.rememberGlassRimBrush
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.dengyeGlassHazeStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

/**
 * 个人信息与账号设置独立全屏页（由个人主页点击头像进入）
 */
@Composable
fun ProfileEditScreen(
    visible: Boolean,
    state: ReaderUiState,
    onDismiss: () -> Unit,
    onPickAvatar: () -> Unit,
    onClearAvatar: () -> Unit,
    onSaveProfile: (displayName: String, motto: String) -> Unit,
    onChangePassword: (oldPwd: String, newPwd: String) -> Unit,
    onOpenAuth: () -> Unit,
    onSignOut: () -> Unit
) {
    val colors = LocalDengyeColors.current
    val localHaze = remember { HazeState() }
    val rimBrush = rememberGlassRimBrush()

    BackHandler(enabled = visible) { onDismiss() }

    var displayName by remember(state.currentDisplayName, visible) { mutableStateOf(state.currentDisplayName) }
    var motto by remember(state.currentMotto, visible) { mutableStateOf(state.currentMotto) }
    var showPwdBox by remember { mutableStateOf(false) }
    var oldPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var confirmPwd by remember { mutableStateOf("") }
    var pwdError by remember { mutableStateOf<String?>(null) }
    var confirmSignOut by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            displayName = state.currentDisplayName
            motto = state.currentMotto
            showPwdBox = false
            oldPwd = ""
            newPwd = ""
            confirmPwd = ""
            pwdError = null
            confirmSignOut = false
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            animationSpec = spring(stiffness = 300f, dampingRatio = 0.86f),
            initialOffsetX = { it }
        ) + fadeIn(tween(180)),
        exit = slideOutHorizontally(
            animationSpec = tween(220),
            targetOffsetX = { it }
        ) + fadeOut(tween(160))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().hazeSource(localHaze)) {
                AmbientBackdrop()
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeEffect(state = localHaze, style = dengyeGlassHazeStyle(colors, strong = true))
                    .background(colors.bg.copy(alpha = if (colors.isDark) 0.52f else 0.56f))
            ) {
                // 顶部栏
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
                            .tapScale(onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        BackIcon(tint = colors.text, size = 18.dp)
                    }
                    Text(
                        text = "个人资料",
                        color = colors.text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = VresoSans
                    )
                    Spacer(modifier = Modifier.size(38.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 头像与身份卡片
                    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.size(92.dp).tapScale(onPickAvatar)) {
                                DengyeUserAvatar(
                                    initial = state.currentUserInitial,
                                    fallbackColor = colors.accent,
                                    localPath = state.localAvatarPath,
                                    avatarUrl = state.currentAvatarUrl,
                                    size = 92.dp,
                                    borderColor = colors.accent.copy(alpha = 0.45f),
                                    borderWidth = 2.dp
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(colors.text)
                                        .border(2.dp, colors.bgSolid, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CameraIcon(tint = colors.bgSolid, size = 14.dp)
                                }
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = state.currentDisplayName.ifBlank { "未命名读者" },
                                        color = colors.text,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = VresoSans
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (state.isCurrentUserAdmin) colors.accentSoft else colors.chipBg)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (state.isCurrentUserAdmin) "管理员" else "成员",
                                            color = if (state.isCurrentUserAdmin) colors.accent else colors.text3,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                Text(
                                    text = if (state.isCloudSignedIn) "@${state.currentUsername}" else "离线本地档案",
                                    color = colors.text3,
                                    fontSize = 12.sp
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.text)
                                        .tapScale(onPickAvatar)
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text("更换并裁剪头像", color = colors.bgSolid, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                                if (state.localAvatarPath.isNotBlank() || state.currentAvatarUrl.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.glassPill)
                                            .border(0.75.dp, colors.glassBorder, CircleShape)
                                            .tapScale(onClearAvatar)
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text("移除", color = colors.text2, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    // 资料编辑卡
                    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("公开档案", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("昵称", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                ModernTextField(value = displayName, onValueChange = { displayName = it }, placeholder = "你在共读卡片与书友回复中的名字")
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("个性签名", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                ModernTextField(value = motto, onValueChange = { motto = it }, placeholder = "写下一句喜欢的话", singleLine = false)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .background(colors.accent)
                                    .tapScale { if (!state.isSavingProfile) onSaveProfile(displayName, motto) }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (state.isSavingProfile) "保存中…" else "保存个人资料",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // 账号与安全卡
                    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("账号与安全", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = VresoSans)
                            if (!state.isCloudSignedIn) {
                                Text("当前为离线本地模式。登录云端书房后可同步个人资料、头像、书库与共读记录。", color = colors.text3, fontSize = 13.sp, lineHeight = 19.sp)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CircleShape)
                                        .background(colors.text)
                                        .tapScale { onDismiss(); onOpenAuth() }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("登录 / 注册云端书房", color = colors.bgSolid, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.glassPill)
                                        .border(0.75.dp, colors.glassBorder, RoundedCornerShape(16.dp))
                                        .tapScale { showPwdBox = !showPwdBox }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        KeyIcon(tint = colors.text2, size = 16.dp)
                                        Text("修改登录密码", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    }
                                    Text(if (showPwdBox) "收起" else "展开", color = colors.text3, fontSize = 12.sp)
                                }

                                if (showPwdBox) {
                                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                        ModernTextField(value = oldPwd, onValueChange = { oldPwd = it; pwdError = null }, placeholder = "当前密码", isPassword = true)
                                        ModernTextField(value = newPwd, onValueChange = { newPwd = it; pwdError = null }, placeholder = "新密码（至少 6 位）", isPassword = true)
                                        ModernTextField(value = confirmPwd, onValueChange = { confirmPwd = it; pwdError = null }, placeholder = "确认新密码", isPassword = true)
                                        if (!pwdError.isNullOrBlank()) {
                                            Text(pwdError.orEmpty(), color = Color(0xFFD63E26), fontSize = 12.sp)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(CircleShape)
                                                .background(colors.text)
                                                .tapScale {
                                                    when {
                                                        oldPwd.isBlank() || newPwd.length < 6 -> pwdError = "请输入当前密码，且新密码至少 6 位"
                                                        newPwd != confirmPwd -> pwdError = "两次输入的新密码不一致"
                                                        else -> {
                                                            onChangePassword(oldPwd, newPwd)
                                                            oldPwd = ""; newPwd = ""; confirmPwd = ""; showPwdBox = false
                                                        }
                                                    }
                                                }
                                                .padding(vertical = 11.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("确认修改密码", color = colors.bgSolid, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }

                                HorizontalDivider(thickness = 0.6.dp, color = colors.divider)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CircleShape)
                                        .background(if (confirmSignOut) Color(0xFFD63E26) else Color(0x16D63E26))
                                        .border(0.75.dp, if (confirmSignOut) Color.Transparent else Color(0x38D63E26), CircleShape)
                                        .tapScale {
                                            if (!confirmSignOut) confirmSignOut = true
                                            else {
                                                confirmSignOut = false
                                                onSignOut()
                                                onDismiss()
                                            }
                                        }
                                        .padding(vertical = 11.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LogoutIcon(tint = if (confirmSignOut) Color.White else Color(0xFFD63E26), size = 15.dp)
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = if (confirmSignOut) "再次点击确认退出登录" else "退出当前云端账号",
                                        color = if (confirmSignOut) Color.White else Color(0xFFD63E26),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }
}
