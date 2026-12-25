package com.readingtogether.reader.ui.screens

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import com.readingtogether.reader.updates.PreviewUpdateState
import com.readingtogether.reader.updates.UpdatePhase
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w360dp-h792dp")
class PreviewUpdateInteractionTest {
    @get:Rule val ui = createComposeRule()

    @Test fun unavailableBuildHasNoUpdateControls() {
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                PreviewUpdatePanel(PreviewUpdateState(), {}, {}, {}, {}, {}, {}, {}, {})
            }
        }
        ui.onNodeWithText("自动更新测试版").assertDoesNotExist()
        ui.onNodeWithText("手动检查更新").assertDoesNotExist()
    }

    @Test fun testerCanDisableAutoAndRequestARealDownloadAndSeeItsProgress() {
        var state by mutableStateOf(PreviewUpdateState(eligible = true, enabled = true, phase = UpdatePhase.AVAILABLE,
            currentVersionName = "0.5.1", currentVersionCode = 51, releaseVersionName = "0.5.2", releaseVersionCode = 52))
        var downloaded = 0
        var cancelled = 0
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                PreviewUpdatePanel(state,
                    onSetEnabled = { state = state.copy(enabled = it) }, onCheck = {},
                    onDownload = {
                        downloaded++
                        state = state.copy(phase = UpdatePhase.DOWNLOADING, downloadedBytes = 1048576, totalBytes = 4194304)
                    }, onInstall = {}, onRetry = {}, onCancel = {
                        cancelled++
                        state = state.copy(phase = UpdatePhase.IDLE)
                    }, onOpenPermission = {}, onConfirmInstall = {})
            }
        }
        ui.onNodeWithText("当前版本 0.5.1 · 构建 51").assertIsDisplayed()
        ui.onNodeWithText("最新版本 0.5.2 · 构建 52").assertIsDisplayed()
        ui.onNodeWithText("自动更新测试版").assertIsOn().performClick().assertIsOff()
        assertEquals(0, downloaded)
        ui.onNodeWithText("下载更新").performClick()
        ui.onNodeWithText("25%", substring = true).assertIsDisplayed()
        assertEquals(1, downloaded)
        ui.onNodeWithText("取消下载").performClick()
        ui.onNodeWithText("手动检查更新").assertIsDisplayed()
        assertEquals(1, cancelled)
    }

    @Test fun permissionAndSystemInstallerAreNeverOpenedByRenderingAStatus() {
        var state by mutableStateOf(PreviewUpdateState(eligible = true, enabled = true,
            phase = UpdatePhase.PERMISSION_REQUIRED, currentVersionName = "0.5.1"))
        var permissions = 0
        var approvals = 0
        var cancellations = 0
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                PreviewUpdatePanel(state, {}, {}, {}, {}, {},
                    onCancel = { cancellations++; state = state.copy(phase = UpdatePhase.READY) },
                    onOpenPermission = { permissions++ }, onConfirmInstall = { approvals++ })
            }
        }
        ui.onNodeWithText("打开系统安装权限").assertIsDisplayed()
        assertEquals(0, permissions)
        ui.onNodeWithText("打开系统安装权限").performClick()
        assertEquals(1, permissions)
        ui.runOnIdle { state = state.copy(phase = UpdatePhase.APPROVAL_REQUIRED, canRequestInstalls = true) }
        ui.onNodeWithText("前往系统确认安装").assertIsDisplayed()
        assertEquals(0, approvals)
        ui.onNodeWithText("前往系统确认安装").performClick()
        assertEquals(1, approvals)
        ui.onNodeWithText("暂不安装").performClick()
        assertEquals(1, cancellations)
        ui.onNodeWithText("安装更新").assertIsDisplayed()
        ui.onNodeWithText("前往系统确认安装").assertDoesNotExist()
    }

    @Test fun updateIdleGateExcludesAllReadingEditingOpeningAndModalPaths() {
        val base = ReaderUiState()
        assertTrue(previewUpdateUiIsIdle(base, false))
        assertFalse(previewUpdateUiIsIdle(base.copy(showSettingsScreen = true), false))
        assertTrue(previewUpdateUiIsIdle(base.copy(showSettingsScreen = true), true))
        val busy = listOf(
            base.copy(activeReaderBookId = "book"),
            base.copy(preparingReaderBookId = "opening"),
            base.copy(detailBookId = "detail"),
            base.copy(isDownloadingRemoteBook = true),
            base.copy(isImportingBook = true),
            base.copy(isPublishingBook = true),
            base.copy(isManagingShelf = true),
            base.copy(isManagingBook = true),
            base.copy(showAuthScreen = true),
            base.copy(showProfileEditScreen = true),
            base.copy(showReadingHistoryScreen = true),
            base.copy(isLoadingReadingHistory = true),
            base.copy(pendingAvatarCropUri = Uri.parse("content://fixture/avatar")),
            base.copy(showUploadSheet = true),
            base.copy(showRolesSheet = true),
            base.copy(showScraperSheet = true),
            base.copy(showMoveToGroupSheet = true),
            base.copy(showShelfCustomizeSheet = true),
            base.copy(showStartCoReadSheet = true),
            base.copy(showWeReadConfigSheet = true),
            base.copy(showWeReadImportSheet = true),
            base.copy(isApplyingScrape = true),
            base.copy(isSyncingCloud = true),
            base.copy(isSyncingProfile = true),
            base.copy(isSyncingDetail = true),
            base.copy(isSavingProfile = true),
            base.copy(stagedUploadUri = Uri.parse("content://fixture/book")),
            base.copy(importingWeReadId = "wx")
        )
        busy.forEach {
            assertFalse(previewUpdateUiIsIdle(it, false))
            assertFalse(previewUpdateUiIsIdle(it, true))
        }
    }
}
