package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.ui.theme.LocalDengyeColors

@Composable
fun AuthScreen(
    initialServerUrl: String, isSubmitting: Boolean, isTestingServer: Boolean,
    serverHealthText: String?, errorMessage: String?,
    onTestServer: (String) -> Unit,
    onLogin: (serverUrl: String, username: String, password: String) -> Unit,
    onRegister: (serverUrl: String, username: String, password: String, displayName: String, inviteCode: String) -> Unit,
    onDismiss: () -> Unit,
    verifiedServer: String = "", testedServer: String = ""
) {
    val c = LocalDengyeColors.current
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var server by remember(initialServerUrl) { mutableStateOf(initialServerUrl) }
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    // Secrets are transient. Never retain them in Android's saved-state bundle.
    var password by remember { mutableStateOf("") }
    var repeatPassword by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var showServer by remember { mutableStateOf(false) }
    val register = mode == 1

    AccountPage(onBack = onDismiss, navTitle = "云端书房", prominentTitle = true) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = LocalAccountHeaderInset.current + 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)) {
            AccountSurface(radius = 22.dp, accented = true) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    AccountCaption("共享书库、共读与跨设备记录。离线阅读无需账号。")
                    AccountChoices(listOf("登录", "注册"), mode) { mode = it; localError = null }
                }
            }
            AccountGroup(if (register) "创建账号" else "账号资料") {
                AccountField("账号", username, { username = it; localError = null }, "字母、数字、下划线或点")
                if (register) AccountField("昵称", displayName, { displayName = it; localError = null }, "展示给书友的名字")
                AccountField("密码", password, { password = it; localError = null }, "输入密码",
                    password = !showPassword, secretKeyboard = true, trailing = {
                        Box(Modifier.clickable(role = Role.Button) { showPassword = !showPassword }
                            .heightIn(min = 32.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                            Text(if (showPassword) "隐藏密码" else "显示密码", color = c.text2, fontSize = 13.sp)
                        }
                    })
                if (register) {
                    AccountField("确认密码", repeatPassword, { repeatPassword = it; localError = null }, "再次输入密码",
                        password = !showPassword, secretKeyboard = true)
                    AccountField("邀请码（如有）", invite, { invite = it; localError = null }, "服务器要求时填写")
                }
            }
            AccountGroup {
                AccountRow("高级设置", "手动配置服务器", { showServer = !showServer }) {
                    AccountCaption(if (showServer) "收起" else "编辑")
                }
                if (showServer) {
                    AccountRule()
                    val address = com.readingtogether.reader.data.DengyeApiClient.normalizeBaseUrl(server)
                    ServerAddressField(server, address.isNotBlank() && (address == verifiedServer || address == testedServer),
                        isTestingServer) { server = it; localError = null }
                    AccountRow(if (isTestingServer) "正在检测…" else "检测连接", serverHealthText?.takeIf { address == testedServer },
                        if (!isTestingServer && server.isNotBlank()) ({ onTestServer(server.trim()) }) else null)
                }
            }
            val error = localError ?: errorMessage
            if (!error.isNullOrBlank()) AccountError(error)
            AccountAction(if (isSubmitting) "正在提交…" else if (register) "创建账号" else "登录书房", {
                when {
                    server.isBlank() -> { showServer = true; localError = "请填写服务器地址" }
                    username.isBlank() || password.isBlank() -> localError = "请填写账号和密码"
                    register && password.length < 6 -> localError = "新密码至少需要 6 位"
                    register && password != repeatPassword -> localError = "两次输入的密码不一致"
                    register -> onRegister(server.trim(), username.trim(), password, displayName.ifBlank { username }.trim(), invite.trim())
                    else -> onLogin(server.trim(), username.trim(), password)
                }
            }, Modifier.fillMaxWidth(), primary = true, enabled = !isSubmitting)
            AccountAction("继续离线阅读", onDismiss, Modifier.fillMaxWidth(), quiet = true)
            Spacer(Modifier.height(12.dp))
        }
    }
}
