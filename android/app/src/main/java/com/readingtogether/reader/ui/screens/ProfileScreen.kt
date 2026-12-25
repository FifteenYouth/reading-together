package com.readingtogether.reader.ui.screens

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.MemberItem
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.components.GlassCard
import com.readingtogether.reader.ui.components.GlassOverlaySheet
import com.readingtogether.reader.ui.components.MacSwitch
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import dev.chrisbanes.haze.HazeState
import java.util.Locale

@Composable
fun ProfileScreen(
    state: ReaderUiState,
    onSelectAccent: (AccentLamp) -> Unit,
    onToggleDefaultCoread: () -> Unit,
    onSyncWeRead: () -> Unit,
    onOpenWeReadConfig: () -> Unit,
    onOpenRoles: () -> Unit,
    onReplaySplash: () -> Unit = {}
) {
    val colors = LocalDengyeColors.current
    val isAdmin = state.isCurrentUserAdmin

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 114.dp, bottom = 122.dp, start = 20.dp, end = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 个人资料卡
        item(key = "card") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft)
                            .tapScale(onReplaySplash)
                            .padding(5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(colors.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "周",
                                color = Color(0xFFFFFDF9),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Serif
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "周远",
                                color = colors.text,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Serif
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isAdmin) colors.accentSoft else colors.chipBg)
                                    .padding(horizontal = 9.dp, vertical = 2.5.dp)
                            ) {
                                Text(
                                    text = if (isAdmin) "管理员" else "书友",
                                    color = if (isAdmin) colors.accent else colors.text2,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Text(
                            text = "在慢下来的黄昏里，与旧书重逢。",
                            color = colors.text2,
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Serif
                        )
                    }
                }
            }
        }

        // 双源阅读时长与连续天数（真实 SQLite 本机读时 + 微信读书分桶汇总）
        item(key = "stats") {
            val stats = state.profileStats
            val totalHours = (stats.localSeconds + stats.wereadSeconds) / 3600f
            val localText = formatShortDuration(stats.localSeconds)
            val wereadText = formatShortDuration(stats.wereadSeconds)
            val annSummary = if (stats.totalNotes > 0) {
                "${stats.totalAnnotations} 条划线 · ${stats.totalNotes} 想法"
            } else {
                "已记录 ${stats.totalAnnotations} 条划线"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassCard(modifier = Modifier.weight(1f), shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = String.format(Locale.US, "%.1f", totalHours),
                                color = colors.text,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Serif
                            )
                            Spacer(Modifier.width(2.dp))
                            Text("h", color = colors.text2, fontSize = 12.5.sp, modifier = Modifier.padding(bottom = 3.dp))
                        }
                        Text("累计阅读时长", color = colors.text2, fontSize = 12.sp)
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
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${stats.streakDays}", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
                            Spacer(Modifier.width(2.dp))
                            Text("天", color = colors.text2, fontSize = 12.5.sp, modifier = Modifier.padding(bottom = 3.dp))
                        }
                        Text("连续阅读", color = colors.text2, fontSize = 12.sp)
                        Text(annSummary, color = colors.text3, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // 12 周灯火热力图（真实双源逐日读时）
        item(key = "heatmap") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("灯火日历", color = colors.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
                        Text("近 12 周 · 双源", color = colors.text3, fontSize = 12.sp)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        for (col in 0 until 12) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                for (row in 0 until 7) {
                                    val lv = state.profileStats.heatmapLevels.getOrElse(col * 7 + row) { 0 }
                                    val cellColor = when (lv) {
                                        1 -> colors.accentSoft
                                        2 -> colors.accent.copy(alpha = 0.42f)
                                        3 -> colors.accent.copy(alpha = 0.72f)
                                        4 -> colors.accent
                                        else -> colors.chipBg
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(cellColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 微信读书同步卡（真实配置与连接状态）
        item(key = "weread") {
            val connected = state.isWeReadConnected
            val maskedKey = remember(state.wereadApiKey) {
                val k = state.wereadApiKey.trim()
                if (k.length <= 8) "••••" else "${k.take(4)}••••${k.takeLast(4)}"
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("微信读书同步", color = colors.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (connected) colors.friendSoft else colors.chipBg)
                                .padding(horizontal = 9.dp, vertical = 3.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (connected) colors.friend else colors.text3)
                            )
                            Text(
                                text = if (connected) "已连接" else "未连接",
                                color = if (connected) colors.friendText else colors.text3,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (connected) {
                                    val who = state.wereadUserName.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
                                    "${who}$maskedKey"
                                } else "配置微信读书 API Key",
                                color = colors.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = state.syncProgressMessage
                                    ?: if (connected) "上次同步：${state.wereadLastSyncLabel}"
                                    else "单向同步读时、进度、划线与书城信息",
                                color = colors.text3,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.chipBg)
                                    .border(0.8.dp, colors.glassBorder, CircleShape)
                                    .tapScale(onOpenWeReadConfig)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("配置", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (connected) colors.text else colors.chipBg)
                                    .border(0.8.dp, if (connected) Color.Transparent else colors.glassBorder, CircleShape)
                                    .tapScale(onSyncWeRead)
                                    .padding(horizontal = 13.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (state.isSyncingProfile) "同步中…" else "同步",
                                    color = if (connected) colors.bgSolid else colors.text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // 设置与管理员权限卡
        item(key = "settings") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    if (isAdmin) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tapScale(onOpenRoles)
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("成员与管理员权限", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text("决定哪些书友可向书库上传电子书", color = colors.text3, fontSize = 11.5.sp)
                            }
                            ChevronRightIcon(tint = colors.text3, size = 16.dp)
                        }
                        HorizontalDivider(thickness = 0.7.dp, color = colors.divider)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("默认开启书友共读层", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("阅读正文中显示共读书友的划线与想法", color = colors.text3, fontSize = 11.5.sp)
                        }
                        MacSwitch(checked = state.defaultCoreadOn, onCheckedChange = onToggleDefaultCoread)
                    }

                    HorizontalDivider(thickness = 0.7.dp, color = colors.divider)

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("个人灯火色", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("应用于进度光环、你的划线与热力图", color = colors.text3, fontSize = 11.5.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            AccentLamp.entries.forEach { lamp ->
                                val c = lamp.color(colors.isDark)
                                val active = state.accentLamp == lamp
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .then(if (active) Modifier.border(2.dp, c, CircleShape).padding(3.dp) else Modifier)
                                        .clip(CircleShape)
                                        .background(c)
                                        .tapScale { onSelectAccent(lamp) }
                                )
                            }
                        }
                    }
                }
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
 * 微信读书 API Key 配置与连接验证毛玻璃面板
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
            text = "粘贴你的微信读书 Agent API Key（通常以 wrk- 开头）。连接后仅单向拉取你的阅读时长、进度、划线与想法，同时支持书城封面与元数据刮削。",
            color = colors.text2,
            fontSize = 12.5.sp,
            lineHeight = 19.sp
        )

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("API Key", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.chipBg)
                    .border(0.8.dp, colors.glassBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                if (apiKey.isEmpty()) {
                    Text("wrk-xxxxxxxxxxxxxxxx", color = colors.text3, fontSize = 13.5.sp)
                }
                BasicTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.text, fontSize = 13.5.sp),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (showAdvanced) "隐藏网关地址" else "自定义网关地址（默认官方）",
                color = colors.text3,
                fontSize = 11.5.sp,
                modifier = Modifier.tapScale { showAdvanced = !showAdvanced }.padding(vertical = 2.dp)
            )
        }

        if (showAdvanced) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Gateway URL", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.chipBg)
                        .border(0.8.dp, colors.glassBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    BasicTextField(
                        value = gatewayUrl,
                        onValueChange = { gatewayUrl = it },
                        singleLine = true,
                        textStyle = TextStyle(color = colors.text, fontSize = 12.5.sp),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x1FD15442))
                    .border(0.6.dp, Color(0x55D15442), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(errorMessage, color = Color(0xFFD15442), fontSize = 12.sp, lineHeight = 17.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isConnected) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.chipBg)
                        .border(0.8.dp, colors.glassBorder, CircleShape)
                        .tapScale(onDisconnect)
                        .padding(horizontal = 18.dp, vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("断开", color = Color(0xFFD15442), fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .tapScale { if (!isTesting) onSaveAndTest(apiKey, gatewayUrl) }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isTesting) "验证连接中…" else "验证并连接",
                    color = Color(0xFFFFFDF9),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

/**
 * 成员与管理员权限管理 Bottom Sheet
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
            text = "书库中的电子书仅由管理员上传。关闭自己的管理员权限后，书库页将隐藏上传入口。",
            color = colors.text2,
            fontSize = 12.5.sp,
            lineHeight = 19.sp
        )
        members.forEach { m ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.chipBg)
                    .border(0.6.dp, colors.glassBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (m.isMe) colors.accent else m.color),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(m.initial, color = Color(0xFFFFFDF8), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (m.isMe) "${m.name}（我）" else m.name,
                            color = colors.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (m.isAdmin) "管理员 · 可上传书库" else "普通书友",
                            color = colors.text3,
                            fontSize = 12.sp
                        )
                    }
                }
                MacSwitch(checked = m.isAdmin, onCheckedChange = { onToggleAdmin(m.id) })
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}
