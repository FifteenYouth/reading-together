package com.readingtogether.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.ui.components.AmbientBackdrop
import com.readingtogether.reader.ui.components.CloseIcon
import com.readingtogether.reader.ui.components.MacSegmentedControl
import com.readingtogether.reader.ui.components.ServerIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors

/**
 * 现代主义编排式云端登录 / 注册页（支持任意自建 server/ 实例地址与实时健康检测）
 */
@Composable
fun AuthScreen(
    initialServerUrl: String,
    isSubmitting: Boolean,
    isTestingServer: Boolean,
    serverHealthText: String?,
    errorMessage: String?,
    onTestServer: (String) -> Unit,
    onLogin: (serverUrl: String, username: String, password: String) -> Unit,
    onRegister: (serverUrl: String, username: String, password: String, displayName: String, inviteCode: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDengyeColors.current
    var mode by remember { mutableIntStateOf(0) } // 0=登录 1=注册
    var serverUrl by remember(initialServerUrl) { mutableStateOf(initialServerUrl) }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val displayError = localError ?: errorMessage

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientBackdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 顶部索引与关闭
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "00 / CLOUD ACCESS",
                    color = colors.text3,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.6.sp
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.chipBg)
                        .border(0.75.dp, colors.glassBorder, RoundedCornerShape(8.dp))
                        .tapScale(onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    CloseIcon(tint = colors.text2, size = 16.dp)
                }
            }

            // 现代主义大标题区
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height(3.dp)
                        .background(colors.accent)
                )
                Text(
                    text = "灯页云端书房",
                    color = colors.text,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "DENGYE CLOUD MONOGRAPH · 跨设备书库、划线与多轮共读同步",
                    color = colors.text3,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 17.sp
                )
            }

            HorizontalDivider(thickness = 0.75.dp, color = colors.divider)

            // 服务器地址栏 + 连通检测
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ServerIcon(tint = colors.text2, size = 14.dp)
                        Text("服务器地址", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    if (!serverHealthText.isNullOrBlank()) {
                        Text(
                            text = serverHealthText,
                            color = colors.friendText,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ModernTextField(
                        value = serverUrl,
                        onValueChange = {
                            serverUrl = it
                            localError = null
                        },
                        placeholder = "http://你的服务器IP:3000 或 https://...",
                        monospace = true,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.chipBg)
                            .border(0.75.dp, colors.glassBorder, RoundedCornerShape(8.dp))
                            .tapScale {
                                localError = null
                                onTestServer(serverUrl)
                            }
                            .padding(horizontal = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isTestingServer) {
                            CircularProgressIndicator(color = colors.text, strokeWidth = 1.6.dp, modifier = Modifier.size(14.dp))
                        } else {
                            Text("检测", color = colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // 登录 / 注册 分段切换
            MacSegmentedControl(
                options = listOf("登录", "注册"),
                selectedIndex = mode,
                onSelect = {
                    mode = it
                    localError = null
                },
                modifier = Modifier.fillMaxWidth()
            )

            // 表单主体
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FieldBlock("账号") {
                    ModernTextField(
                        value = username,
                        onValueChange = { username = it; localError = null },
                        placeholder = "3–32 位字母、数字、下划线或点",
                        monospace = true
                    )
                }

                AnimatedVisibility(visible = mode == 1, enter = fadeIn(), exit = fadeOut()) {
                    FieldBlock("昵称") {
                        ModernTextField(
                            value = displayName,
                            onValueChange = { displayName = it; localError = null },
                            placeholder = "展示在共读卡片与回复中"
                        )
                    }
                }

                FieldBlock("密码", trailing = {
                    Text(
                        text = if (showPassword) "隐藏" else "显示",
                        color = colors.text3,
                        fontSize = 11.5.sp,
                        modifier = Modifier.tapScale { showPassword = !showPassword }
                    )
                }) {
                    ModernTextField(
                        value = password,
                        onValueChange = { password = it; localError = null },
                        placeholder = "至少 6 位",
                        isPassword = !showPassword
                    )
                }

                AnimatedVisibility(visible = mode == 1, enter = fadeIn(), exit = fadeOut()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        FieldBlock("确认密码") {
                            ModernTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it; localError = null },
                                placeholder = "再次输入密码",
                                isPassword = !showPassword
                            )
                        }
                        FieldBlock("邀请码（选填）") {
                            ModernTextField(
                                value = inviteCode,
                                onValueChange = { inviteCode = it; localError = null },
                                placeholder = "服务器首位注册用户自动成为管理员，无需邀请码",
                                monospace = true
                            )
                        }
                    }
                }
            }

            if (!displayError.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x16D63E26))
                        .border(0.75.dp, Color(0x4DD63E26), RoundedCornerShape(8.dp))
                        .padding(horizontal = 13.dp, vertical = 10.dp)
                ) {
                    Text(displayError, color = Color(0xFFD63E26), fontSize = 12.5.sp, lineHeight = 18.sp)
                }
            }

            // 主提交按钮
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.text)
                    .tapScale {
                        if (isSubmitting) return@tapScale
                        if (serverUrl.isBlank()) {
                            localError = "请先填写服务器地址"
                            return@tapScale
                        }
                        if (username.isBlank() || password.isBlank()) {
                            localError = "请填写账号与密码"
                            return@tapScale
                        }
                        if (mode == 0) {
                            onLogin(serverUrl, username, password)
                        } else {
                            if (password.length < 6) {
                                localError = "密码长度至少 6 位"
                                return@tapScale
                            }
                            if (password != confirmPassword) {
                                localError = "两次输入的密码不一致"
                                return@tapScale
                            }
                            onRegister(serverUrl, username, password, displayName.ifBlank { username }, inviteCode)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(color = colors.bgSolid, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text(
                        text = if (mode == 0) "登录书房" else "创建账号并进入",
                        color = colors.bgSolid,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp
                    )
                }
            }

            // 离线跳过入口
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .tapScale(onDismiss)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "暂不登录，先离线使用本地书架",
                    color = colors.text3,
                    fontSize = 12.5.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FieldBlock(
    label: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = LocalDengyeColors.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            trailing?.invoke()
        }
        content()
    }
}

@Composable
internal fun ModernTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
    monospace: Boolean = false,
    singleLine: Boolean = true
) {
    val colors = LocalDengyeColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (singleLine) 44.dp else 72.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.bgSolid)
            .border(0.75.dp, colors.glassBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 13.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
    ) {
        val padMod = if (singleLine) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().padding(vertical = 10.dp)
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = colors.text3,
                fontSize = 13.sp,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
                modifier = padMod
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(
                color = colors.text,
                fontSize = 13.5.sp,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif
            ),
            cursorBrush = SolidColor(colors.accent),
            modifier = padMod
        )
    }
}
