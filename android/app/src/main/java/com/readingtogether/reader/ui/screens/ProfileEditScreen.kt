package com.readingtogether.reader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.theme.LocalDengyeColors

@Composable
fun ProfileEditScreen(
    visible: Boolean, state: ReaderUiState, onDismiss: () -> Unit, onPickAvatar: () -> Unit,
    onClearAvatar: () -> Unit, onSaveProfile: (displayName: String, motto: String) -> Unit,
    onChangePassword: (oldPwd: String, newPwd: String) -> Unit,
    onOpenAuth: () -> Unit, onSignOut: () -> Unit
) {
    val c = LocalDengyeColors.current
    BackHandler(enabled = visible && state.pendingAvatarCropUri == null) { onDismiss() }

    AnimatedVisibility(visible = visible,
        enter = slideInHorizontally { it / 3 } + fadeIn(),
        exit = slideOutHorizontally { it / 3 } + fadeOut()) {
        var name by remember(state.currentDisplayName) { mutableStateOf(state.currentDisplayName) }
        var motto by remember(state.currentMotto) { mutableStateOf(state.currentMotto) }
        var editingPassword by remember { mutableStateOf(false) }
        var oldPassword by remember { mutableStateOf("") }
        var newPassword by remember { mutableStateOf("") }
        var repeated by remember { mutableStateOf("") }
        var passwordError by remember { mutableStateOf<String?>(null) }
        var confirmSignOut by remember { mutableStateOf(false) }

        AccountPage(onBack = onDismiss, navTitle = "个人资料", prominentTitle = true) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = LocalAccountHeaderInset.current + 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)) {
                AccountSurface(radius = 22.dp, strong = true, accented = true) {
                    AccountCaption(if (state.isCloudSignedIn) "@${state.currentUsername} · " +
                        if (state.isCurrentUserAdmin) "管理员" else "成员" else "本机档案", Modifier.padding(start = 14.dp, top = 12.dp))
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        DengyeUserAvatar(initial = state.currentUserInitial, fallbackColor = c.accent,
                            localPath = state.localAvatarPath, avatarUrl = state.currentAvatarUrl, size = 62.dp)
                        AccountAction("更换头像", onPickAvatar, modifier = Modifier.weight(1f))
                    }
                    if (state.localAvatarPath.isNotBlank() || state.currentAvatarUrl.isNotBlank()) {
                        AccountRule()
                        AccountRow("移除头像", action = onClearAvatar)
                    }
                }
                AccountGroup(if (state.isCloudSignedIn) "公开资料" else "本地资料") {
                    AccountField("昵称", name, { name = it }, "你的名字")
                    AccountField("个性签名", motto, { motto = it }, "写下一句喜欢的话", multiline = true)
                    AccountAction(if (state.isSavingProfile) "保存中…" else "保存资料",
                        { onSaveProfile(name, motto) }, Modifier.fillMaxWidth().padding(14.dp), primary = true,
                        enabled = !state.isSavingProfile)
                }
                AccountGroup("账号与安全") {
                    if (!state.isCloudSignedIn) {
                        AccountRow("登录云端书房", "本地书架无需登录。", { onDismiss(); onOpenAuth() })
                    } else {
                        AccountRow("修改登录密码", action = {
                            editingPassword = !editingPassword
                            if (!editingPassword) { oldPassword = ""; newPassword = ""; repeated = ""; passwordError = null }
                        }) { AccountCaption(if (editingPassword) "收起" else "修改") }
                        if (editingPassword) {
                            AccountField("当前密码", oldPassword, { oldPassword = it; passwordError = null }, "输入当前密码", password = true)
                            AccountField("新密码", newPassword, { newPassword = it; passwordError = null }, "至少 6 位", password = true)
                            AccountField("确认新密码", repeated, { repeated = it; passwordError = null }, "再输入一次", password = true)
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                passwordError?.let { AccountError(it) }
                                AccountAction("确认修改密码", {
                                    when {
                                        oldPassword.isBlank() || newPassword.length < 6 -> passwordError = "请填写当前密码；新密码至少需要 6 位。"
                                        newPassword != repeated -> passwordError = "两次输入的密码不一致。"
                                        else -> {
                                            onChangePassword(oldPassword, newPassword)
                                            oldPassword = ""; newPassword = ""; repeated = ""; editingPassword = false
                                        }
                                    }
                                }, Modifier.fillMaxWidth(), primary = true)
                            }
                        }
                        AccountRule()
                        AccountRow("退出云端账号", action = { confirmSignOut = !confirmSignOut })
                        if (confirmSignOut) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                AccountCaption("确认退出当前账号？")
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    AccountAction("取消", { confirmSignOut = false }, Modifier.weight(1f))
                                    AccountAction("确认退出", { confirmSignOut = false; onSignOut(); onDismiss() }, Modifier.weight(1f), destructive = true)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
