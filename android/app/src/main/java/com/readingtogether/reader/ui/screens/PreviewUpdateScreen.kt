package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.components.RefreshIcon
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.updates.PreviewUpdateState
import com.readingtogether.reader.updates.UpdatePhase
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiSwitchDefaults
import java.util.Locale

/** Install only from the browsing surface or explicit update page, never over reader work. */
internal fun previewUpdateUiIsIdle(state: ReaderUiState, updatePage: Boolean): Boolean =
    state.activeReaderBookId == null &&
        state.preparingReaderBookId == null &&
        state.detailBookId == null &&
        !state.isDownloadingRemoteBook &&
        !state.isImportingBook && !state.isPublishingBook &&
        !state.isManagingShelf && !state.isManagingBook &&
        !state.showMoveToGroupSheet && !state.showShelfCustomizeSheet &&
        !state.showUploadSheet && !state.showRolesSheet && !state.showStartCoReadSheet &&
        !state.showAuthScreen && !state.showProfileEditScreen && !state.showReadingHistoryScreen &&
        state.pendingAvatarCropUri == null &&
        !state.showWeReadConfigSheet && !state.showWeReadImportSheet && !state.showScraperSheet &&
        state.manageTargetBookId == null && state.stagedUploadUri == null &&
        !state.isAuthSubmitting && !state.isTestingServer && !state.isSavingProfile &&
        !state.isTestingWeReadKey && !state.isSyncingCloud && !state.isSyncingProfile && !state.isLoadingReadingHistory &&
        !state.isSyncingDetail && !state.isScraping && !state.isApplyingScrape &&
        !state.isLoadingWeReadImport && state.importingWeReadId == null &&
        (!state.showSettingsScreen || updatePage)

internal fun PreviewUpdateState.summaryLabel(): String = when (phase) {
    UpdatePhase.UNAVAILABLE -> "此版本不支持测试更新"
    UpdatePhase.IDLE -> "尚未检查更新"
    UpdatePhase.CHECKING -> "正在检查最新测试版"
    UpdatePhase.UP_TO_DATE -> "已是最新测试版"
    UpdatePhase.AVAILABLE -> "发现新测试版"
    UpdatePhase.DOWNLOADING -> "正在下载更新"
    UpdatePhase.READY -> "更新包已下载"
    UpdatePhase.WAITING_IDLE -> "等待应用空闲"
    UpdatePhase.PERMISSION_REQUIRED -> "需要系统安装权限"
    UpdatePhase.INSTALLING -> "正在请求系统安装"
    UpdatePhase.APPROVAL_REQUIRED -> "等待系统安装确认"
    UpdatePhase.INSTALLED -> "系统已确认安装完成"
    UpdatePhase.ERROR -> "更新未完成"
}

@Composable
internal fun PreviewUpdatePanel(
    state: PreviewUpdateState,
    onSetEnabled: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onOpenPermission: () -> Unit,
    onConfirmInstall: () -> Unit
) {
    if (!state.eligible || state.phase == UpdatePhase.UNAVAILABLE) return
    val c = LocalDengyeColors.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        AccountSurface(radius = 22.dp, accented = true, strong = true) {
            Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    AccountTile { RefreshIcon(c.text2, 17.dp) }
                    Column(Modifier.weight(1f)) {
                        Text("测试更新频道", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        AccountCaption("当前版本 ${state.currentVersionName} · 构建 ${state.currentVersionCode}")
                    }
                }
                if (state.releaseVersionName != null) {
                    AccountCaption("最新版本 ${state.releaseVersionName} · 构建 ${state.releaseVersionCode ?: "—"}")
                }
                AccountRule()
                Text(state.summaryLabel(), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (state.phase == UpdatePhase.DOWNLOADING) {
                    if (state.totalBytes > 0) {
                        val progress = (state.downloadedBytes.toDouble() / state.totalBytes).coerceIn(0.0, 1.0).toFloat()
                        MochiProgressBar(progress = progress, color = c.accent, trackColor = c.track, height = 5.dp)
                        AccountCaption("${(progress * 100).toInt()}% · ${formatUpdateBytes(state.downloadedBytes)} / ${formatUpdateBytes(state.totalBytes)}")
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp), color = c.accent, trackColor = c.track)
                        AccountCaption("已下载 ${formatUpdateBytes(state.downloadedBytes)}")
                    }
                }
                state.message?.takeIf(String::isNotBlank)?.let {
                    if (state.phase == UpdatePhase.ERROR) AccountError(it) else AccountCaption(it)
                }
            }
        }

        AccountGroup("自动更新") {
            Row(Modifier.fillMaxWidth()
                .toggleable(value = state.enabled, role = Role.Switch, onValueChange = onSetEnabled)
                .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("自动更新测试版", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    AccountCaption("空闲时开始检查，可在使用中下载；退出阅读并空闲后才尝试安装。")
                }
                MochiSwitch(checked = state.enabled, onCheckedChange = null,
                    colors = MochiSwitchDefaults.colors(checkedTrack = c.accent, uncheckedTrack = c.track, thumb = c.bgSolid))
            }
        }

        when (state.phase) {
            UpdatePhase.IDLE, UpdatePhase.UP_TO_DATE ->
                AccountAction("手动检查更新", onCheck, Modifier.fillMaxWidth(), primary = true)
            UpdatePhase.CHECKING ->
                AccountAction("停止检查", onCancel, Modifier.fillMaxWidth(), quiet = true)
            UpdatePhase.AVAILABLE -> {
                AccountAction("下载更新", onDownload, Modifier.fillMaxWidth(), primary = true)
                AccountAction("重新检查", onCheck, Modifier.fillMaxWidth(), quiet = true)
            }
            UpdatePhase.DOWNLOADING ->
                AccountAction("取消下载", onCancel, Modifier.fillMaxWidth())
            UpdatePhase.READY, UpdatePhase.WAITING_IDLE -> {
                AccountAction("安装更新", onInstall, Modifier.fillMaxWidth(), primary = true)
                AccountAction("暂不安装", onCancel, Modifier.fillMaxWidth(), quiet = true)
            }
            UpdatePhase.PERMISSION_REQUIRED -> {
                if (!state.canRequestInstalls) {
                    AccountAction("打开系统安装权限", onOpenPermission, Modifier.fillMaxWidth(), primary = true)
                } else {
                    AccountAction("重试安装", onInstall, Modifier.fillMaxWidth(), primary = true)
                }
                AccountAction("暂不安装", onCancel, Modifier.fillMaxWidth(), quiet = true)
            }
            UpdatePhase.APPROVAL_REQUIRED -> {
                AccountAction("前往系统确认安装", onConfirmInstall, Modifier.fillMaxWidth(), primary = true)
                AccountAction("暂不安装", onCancel, Modifier.fillMaxWidth(), quiet = true)
            }
            UpdatePhase.ERROR -> {
                AccountAction("重试更新", onRetry, Modifier.fillMaxWidth(), primary = true)
                AccountAction("重新检查", onCheck, Modifier.fillMaxWidth(), quiet = true)
            }
            UpdatePhase.INSTALLED ->
                AccountCaption("系统可能会关闭并重新启动应用，以加载已安装的新版。")
            UpdatePhase.INSTALLING, UpdatePhase.UNAVAILABLE -> Unit
        }

        AccountCaption("下载可以在使用中进行，退到后台会暂停。阅读、导入或编辑期间不会发起安装。Android 可能根据设备安全策略要求确认安装或授予此来源的安装权限；只有你主动点击对应按钮时，才会打开这些系统页面。")
    }
}

private fun formatUpdateBytes(bytes: Long): String = String.format(Locale.getDefault(), "%.1f MB", bytes.coerceAtLeast(0L) / 1_048_576.0)
