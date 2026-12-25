package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.MemberItem
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.CameraIcon
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.DengyeUserAvatar
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.RefreshIcon
import com.readingtogether.reader.ui.components.ServerIcon
import com.readingtogether.reader.ui.components.SettingsIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import dev.chrisbanes.haze.HazeState
import java.io.File
import java.util.Locale

@Composable
fun UserAvatarView(
    localPath: String?,
    initial: String,
    accent: Color,
    sizeDp: Dp = 60.dp,
    fontSizeSp: TextUnit = 22.sp,
    modifier: Modifier = Modifier
) {
    val bmp = remember(localPath) {
        localPath?.takeIf { it.isNotBlank() }?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(accent),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initial.ifBlank { "D" },
                color = Color(0xFFFFFFFF),
                fontSize = fontSizeSp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = VresoSans
            )
        }
    }
}

@Composable
fun ProfileScreen(
    state: ReaderUiState,
    onOpenAuth: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickAvatar: () -> Unit,
    onSyncCloud: () -> Unit,
    onSyncWeRead: () -> Unit,
    onOpenWeReadConfig: () -> Unit,
    onReplaySplash: () -> Unit = {}
) {
    val colors = LocalDengyeColors.current
    val isAdmin = state.isCurrentUserAdmin

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 114.dp, bottom = 122.dp, start = 20.dp, end = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 个人档案卡（真实裁剪头像 / 昵称 / @username / 签名）
        item(key = "card") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                onClick = onPickAvatar
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(64.dp)) {
                        UserAvatarView(
                            localPath = state.localAvatarPath,
                            initial = state.currentUserInitial,
                            accent = colors.accent,
                            sizeDp = 64.dp,
                            fontSizeSp = 24.sp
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

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = state.currentDisplayName.ifBlank { if (state.isCloudSignedIn) state.currentUsername else "离线读者" },
                                color = colors.text,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = VresoSans,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isAdmin) colors.accentSoft else colors.chipBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (isAdmin) "ADMIN" else "READER",
                                    color = if (isAdmin) colors.accent else colors.text3,
                                    fontSize = 11.sp,
                                    fontFamily = VresoSans,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (state.isCloudSignedIn) {
                            Text(
                                text = "@${state.currentUsername}",
                                color = colors.text3,
                                fontSize = 11.sp,
                                fontFamily = VresoSans
                            )
                        }
                        Text(
                            text = state.currentMotto.ifBlank { if (state.isCloudSignedIn) "尚未填写签名" else "点击上方或下方登录云端书房" },
                            color = colors.text2,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 云端账号状态条（未登录一键登录/注册，已登录一键全量同步）
        item(key = "cloud-bar") {
            GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (state.isCloudSignedIn) colors.friendSoft else colors.chipBg),
                            contentAlignment = Alignment.Center
                        ) {
                            ServerIcon(
                                tint = if (state.isCloudSignedIn) colors.friendText else colors.text2,
                                size = 16.dp
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = if (state.isCloudSignedIn) "已连接云端书房" else "未登录云端账号",
                                color = colors.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (state.isCloudSignedIn) state.serverBaseUrl
                                else "登录后同步共享书库、进度、划线与共读",
                                color = colors.text3,
                                fontSize = 11.sp,
                                fontFamily = if (state.isCloudSignedIn) VresoSans else FontFamily.SansSerif,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (state.isCloudSignedIn) colors.text else colors.accent)
                            .tapScale {
                                if (state.isCloudSignedIn) onSyncCloud() else onOpenAuth()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (state.isCloudSignedIn) {
                                RefreshIcon(tint = colors.bgSolid, size = 12.5.dp)
                            }
                            Text(
                                text = when {
                                    state.isSyncingCloud -> "同步中"
                                    state.isCloudSignedIn -> "同步"
                                    else -> "登录 / 注册"
                                },
                                color = if (state.isCloudSignedIn) colors.bgSolid else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // 双源阅读统计（Monospace 数值层次）
        item(key = "stats") {
            val stats = state.profileStats
            val totalHours = (stats.localSeconds + stats.wereadSeconds) / 3600f
            val localText = formatShortDuration(stats.localSeconds)
            val wereadText = formatShortDuration(stats.wereadSeconds)
            val annSummary = if (stats.totalNotes > 0) {
                "${stats.totalAnnotations} 划线 · ${stats.totalNotes} 想法"
            } else {
                "记录 ${stats.totalAnnotations} 条划线"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassCard(modifier = Modifier.weight(1f), shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "TOTAL HOURS",
                            color = colors.text3,
                            fontSize = 11.sp,
                            fontFamily = VresoSans,
                            letterSpacing = 1.sp
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = String.format(Locale.US, "%.1f", totalHours),
                                color = colors.text,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = VresoSans
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("h", color = colors.text2, fontSize = 12.sp, modifier = Modifier.padding(bottom = 3.dp))
                        }
                        Text(
                            text = "本机 $localText + 微信 $wereadText",
                            color = colors.text3,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                GlassCard(modifier = Modifier.weight(1f), shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "STREAK",
                            color = colors.text3,
                            fontSize = 11.sp,
                            fontFamily = VresoSans,
                            letterSpacing = 1.sp
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${stats.streakDays}",
                                color = colors.text,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = VresoSans
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("d", color = colors.text2, fontSize = 12.sp, modifier = Modifier.padding(bottom = 3.dp))
                        }
                        Text(annSummary, color = colors.text3, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // 12 周阅读矩阵（现代主义方格）
        item(key = "heatmap") {
            GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("阅读矩阵", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("12 WEEKS", color = colors.text3, fontSize = 11.sp, fontFamily = VresoSans, letterSpacing = 1.2.sp)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (col in 0 until 12) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (row in 0 until 7) {
                                    val lv = state.profileStats.heatmapLevels.getOrElse(col * 7 + row) { 0 }
                                    val cellColor = when (lv) {
                                        1 -> colors.accentSoft
                                        2 -> colors.accent.copy(alpha = 0.42f)
                                        3 -> colors.accent.copy(alpha = 0.74f)
                                        4 -> colors.accent
                                        else -> colors.chipBg
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(cellColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 微信读书速览卡
        item(key = "weread") {
            val connected = state.isWeReadConnected
            GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("微信读书桥接", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = state.syncProgressMessage
                                ?: if (connected) "${state.wereadUserName.ifBlank { "已连接" }} · ${state.wereadLastSyncLabel}"
                                else "配置 API Key 单向同步读时与划线",
                            color = colors.text3,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.chipBg)
                                .border(0.75.dp, colors.glassBorder, CircleShape)
                                .tapScale(onOpenWeReadConfig)
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text("配置", color = colors.text2, fontSize = 12.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (connected) colors.text else colors.chipBg)
                                .tapScale(onSyncWeRead)
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (state.isSyncingProfile) "同步中" else "同步",
                                color = if (connected) colors.bgSolid else colors.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // 独立设置入口
        item(key = "settings-entry") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                onClick = onOpenSettings
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        SettingsIcon(tint = colors.text, size = 18.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("全部设置与账号管理", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("个人资料 · 密码 · 服务器 · 外观 · 管理员控制台", color = colors.text3, fontSize = 12.sp)
                        }
                    }
                    ChevronRightIcon(tint = colors.text3, size = 16.dp)
                }
            }
        }

        item(key = "splash-hint") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .tapScale(onReplaySplash)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "REPLAY OPENING SEQUENCE",
                    color = colors.text3.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    fontFamily = VresoSans,
                    letterSpacing = 1.6.sp
                )
            }
        }
    }
}

private fun formatShortDuration(seconds: Long): String = when {
    seconds >= 3600L -> String.format(Locale.US, "%.1fh", seconds / 3600f)
    seconds >= 60L -> "${seconds / 60L}m"
    else -> "${seconds.coerceAtLeast(0L)}s"
}

/**
 * 微信读书 API Key 配置与连接验证面板
 */
@Composable
fun WeReadConfigSheet(
    visible: Boolean,
    initialApiKey: String,
    initialGatewayUrl: String,
    isConnected: Boolean,
    isTesting: Boolean,
    errorMessage: String?,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onSaveAndTest: (apiKey: String, gatewayUrl: String) -> Unit,
    onDisconnect: () -> Unit
) {
    val colors = LocalDengyeColors.current
    var apiKey by remember(visible, initialApiKey) { mutableStateOf(initialApiKey) }
    var gatewayUrl by remember(visible, initialGatewayUrl) { mutableStateOf(initialGatewayUrl) }
    var showAdvanced by remember(visible) { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            apiKey = initialApiKey
            gatewayUrl = initialGatewayUrl
        }
    }

    GlassOverlaySheet(
        visible = visible,
        title = "配置微信读书同步",
        hazeState = hazeState,
        onDismiss = onDismiss
    ) {
        Text(
            text = "粘贴微信读书 Agent API Key（通常以 wrk- 开头）。连接后仅单向拉取阅读时长、进度、划线与书城元数据。",
            color = colors.text2,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("API Key", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            ModernTextField(value = apiKey, onValueChange = { apiKey = it }, placeholder = "wrk-xxxxxxxxxxxxxxxx", monospace = true)
        }
        Text(
            text = if (showAdvanced) "隐藏网关地址" else "自定义网关地址（默认官方）",
            color = colors.text3,
            fontSize = 12.sp,
            modifier = Modifier.tapScale { showAdvanced = !showAdvanced }
        )
        if (showAdvanced) {
            ModernTextField(value = gatewayUrl, onValueChange = { gatewayUrl = it }, placeholder = "https://...", monospace = true)
        }
        if (!errorMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color(0x16D63E26))
                    .border(0.75.dp, Color(0x4DD63E26), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(errorMessage, color = Color(0xFFD63E26), fontSize = 12.sp)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (isConnected) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.chipBg)
                        .border(0.75.dp, colors.glassBorder, CircleShape)
                        .tapScale(onDisconnect)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("断开", color = Color(0xFFD63E26), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .tapScale { if (!isTesting) onSaveAndTest(apiKey, gatewayUrl) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (isTesting) "验证连接中…" else "验证并连接", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

/**
 * 成员与管理员权限管理面板
 */
@Composable
fun RolesManageSheet(
    visible: Boolean,
    members: List<MemberItem>,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onToggleAdmin: (String) -> Unit
) {
    val colors = LocalDengyeColors.current
    GlassOverlaySheet(
        visible = visible,
        title = "成员与权限",
        hazeState = hazeState,
        onDismiss = onDismiss
    ) {
        Text(
            text = "书库中的电子书仅由管理员上传。关闭管理员权限后，对方书库页将隐藏上传入口。",
            color = colors.text2,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        members.forEach { m ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.chipBg)
                    .border(0.75.dp, colors.glassBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DengyeUserAvatar(
                        initial = m.initial,
                        fallbackColor = if (m.isMe) colors.accent else m.color,
                        localPath = m.localAvatarPath,
                        avatarUrl = m.avatarUrl,
                        size = 38.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (m.isMe) "${m.name}（我）" else m.name,
                            color = colors.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        val handle = if (m.username.isNotBlank()) "@${m.username} · " else ""
                        Text(
                            text = handle + if (m.isAdmin) "管理员" else "成员",
                            color = colors.text3,
                            fontSize = 12.sp,
                            fontFamily = VresoSans
                        )
                    }
                }
                MacSwitch(checked = m.isAdmin, onCheckedChange = { onToggleAdmin(m.id) })
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}
