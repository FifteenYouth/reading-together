package com.readingtogether.reader.ui.screens

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.Color
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.BookReadingTime
import com.readingtogether.reader.data.CoReadRound
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.ProfileReadingStats
import androidx.compose.ui.unit.dp
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w360dp-h792dp")
class AccountInteractionTest {
    @get:Rule val ui = createComposeRule()

    @Test fun settingsNavigatesToTheRealProfileAndTurnsOffAnInitiallyVisibleShelfOption() {
        var openedProfile = 0
        var loadedInvites = 0
        var toggled = 0
        ui.setContent {
            var state by remember { mutableStateOf(ReaderUiState()) }
            DengyeTheme(isDark = false, accentLamp = AccentLamp.MAPLE) {
                SettingsScreen(state = state, onBack = {}, onOpenAuth = {}, onTestServer = {}, onSaveServerUrl = {},
                    onSyncCloud = {}, onOpenWeReadConfig = {}, onSyncWeRead = {}, onSelectThemeMode = {}, onSelectAccent = {},
                    onToggleDefaultCoread = {}, onToggleLaunchAnimation = {
                        state = state.copy(launchAnimationEnabled = !state.launchAnimationEnabled)
                    }, onOpenRoles = {}, onLoadInviteCode = { loadedInvites++ },
                    onSaveInviteCode = {}, onClearCache = {}, onOpenProfile = { openedProfile++ },
                    onToggleShelfHideFocusCard = { toggled++; state = state.copy(shelfHideHero = !state.shelfHideHero) })
            }
        }
        // Compact first-level directory makes the entire normal settings index visible on 360dp.
        ui.onNodeWithText("存储与关于").assertIsDisplayed()
        ui.onNodeWithContentDescription("返回").assertWidthIsEqualTo(44.dp)
        ui.onNodeWithText("个人资料").performClick()
        assertEquals(1, openedProfile)
        ui.onNodeWithText("成员与注册").assertDoesNotExist()
        ui.onNodeWithText("书架陈列").performClick()
        ui.onNodeWithText("继续阅读").performScrollTo().assertIsOn().performClick().assertIsOff()
        assertEquals(1, toggled)
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithText("个人资料").assertIsDisplayed()
        ui.onNodeWithText("存储与关于").performClick()
        ui.onNodeWithText("开屏动画").assertIsOn().performClick().assertIsOff()
        assertEquals(0, loadedInvites)
    }

    @Test fun profileShowsRealReadingMetricsAndCloudEntryTogether() {
        val stats = ProfileReadingStats(localSeconds = 1800, wereadSeconds = 900, streakDays = 3,
            totalAnnotations = 7, totalNotes = 2, heatmapLevels = List(84) { if (it < 3) 2 else 0 })
        val book = BookItem(id = "profile-fixture", title = "史料札记", author = "作者", publisher = "", words = "",
            category = "", kicker = "", bgTop = Color.Gray, bgBottom = Color.Gray, spineBg = Color.Gray, aura = Color.White,
            inShelf = true, progress = 0f, lastRead = "", intro = "", isPrivateImport = true)
        var state by mutableStateOf(ReaderUiState(profileDeviceHistory = stats, books = listOf(book),
            profileDeviceBookTimes = mapOf(book.id to BookReadingTime(1800, 900)), serverBaseUrl = "http://fixture.invalid"))
        var openedProfile = 0
        var signIn = 0
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ProfileScreen(state = state,
                    onOpenAuth = { signIn++ }, onOpenSettings = {}, onPickAvatar = { openedProfile++ }, onSyncCloud = {},
                    onSyncWeRead = {}, onOpenWeReadConfig = {})
            }
        }
        ui.onNodeWithText("45 分钟").assertIsDisplayed()
        ui.onAllNodesWithText("3 天").assertCountEquals(2)
        ui.onNodeWithText("7 条划线").assertIsDisplayed()
        ui.onNodeWithText("2 个想法").assertIsDisplayed()
        ui.onNodeWithText("http://fixture.invalid").assertDoesNotExist()
        ui.runOnIdle { state = state.copy(hiddenBookIds = setOf(book.id)) }
        ui.onNodeWithText("45 分钟").assertDoesNotExist()
        ui.runOnIdle { state = state.copy(hiddenBookIds = emptySet(), books = listOf(book.copy(inShelf = false))) }
        ui.onNodeWithText("45 分钟").assertDoesNotExist()
        ui.onAllNodesWithText("30 分钟").assertCountEquals(2)
        ui.runOnIdle { state = state.copy(books = listOf(book)) }
        ui.onNodeWithText("45 分钟").assertExists()
        ui.onNodeWithText("最近十二周").assertExists()
        ui.onNodeWithText("离线读者").performClick()
        // Summary details move the connection card below the initial viewport.
        ui.onNode(hasScrollAction()).performScrollToNode(hasText("登录云端书房"))
        ui.onNodeWithText("登录云端书房").assertIsDisplayed().performClick()
        assertEquals(1, openedProfile)
        assertEquals(1, signIn)
    }

    @Test fun visualThemeChoicesApplyOnlyWhenSelectionChangesAndSystemIsDistinct() {
        var selected by mutableStateOf(AppThemeMode.SYSTEM)
        var deviceDark by mutableStateOf(false)
        var changes = 0
        ui.setContent {
            val state = ReaderUiState(themeMode = selected, systemDark = deviceDark)
            DengyeTheme(state.isDark, AccentLamp.MAPLE) {
                SettingsScreen(state = state, onBack = {}, onOpenAuth = {}, onTestServer = {}, onSaveServerUrl = {},
                    onSyncCloud = {}, onOpenWeReadConfig = {}, onSyncWeRead = {},
                    onSelectThemeMode = { changes++; selected = it }, onSelectAccent = {},
                    onToggleDefaultCoread = {}, onToggleLaunchAnimation = {}, onOpenRoles = {}, onLoadInviteCode = {},
                    onSaveInviteCode = {}, onClearCache = {}, onOpenProfile = {})
            }
        }
        ui.onNodeWithText("阅读外观").performClick()
        ui.onNodeWithText("跟随系统").assertIsSelected().performClick()
        assertEquals(0, changes)
        ui.onNodeWithText("深色").performClick().assertIsSelected()
        ui.onNodeWithText("已固定为深色，不随设备切换").assertIsDisplayed()
        assertEquals(1, changes)
        ui.runOnIdle { deviceDark = true }
        ui.onNodeWithText("浅色").performClick().assertIsSelected()
        assertEquals(2, changes)
        ui.onNodeWithText("跟随系统").performClick().assertIsSelected()
        assertEquals(3, changes)
        ui.onNodeWithText("跟随设备外观 · 当前深色").assertIsDisplayed()
        ui.runOnIdle { deviceDark = false }
        ui.onNodeWithText("跟随设备外观 · 当前浅色").assertIsDisplayed()
        assertEquals(3, changes)
        ui.onNodeWithText("默认显示共读层").assertIsDisplayed()
    }

    @Test fun changingTheEndpointRequiresSigningOutButAnOfflineReaderCanClearIt() {
        var profileOpened = 0
        var probed: String? = null
        var saved: String? = null
        var state by mutableStateOf(ReaderUiState(serverBaseUrl = "https://a.invalid", authToken = "test-only"))
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                SettingsScreen(state = state, onBack = {}, onOpenAuth = {}, onTestServer = { probed = it }, onSaveServerUrl = { saved = it },
                    onSyncCloud = {}, onOpenWeReadConfig = {}, onSyncWeRead = {}, onSelectThemeMode = {}, onSelectAccent = {},
                    onToggleDefaultCoread = {}, onToggleLaunchAnimation = {}, onOpenRoles = {}, onLoadInviteCode = {},
                    onSaveInviteCode = {}, onClearCache = {}, onOpenProfile = { profileOpened++ })
            }
        }
        ui.onNodeWithText("云端书房").performScrollTo().performClick()
        ui.onNodeWithContentDescription("服务器地址").assertDoesNotExist()
        ui.onNodeWithText("https://a.invalid").assertDoesNotExist()
        ui.onNodeWithText("高级设置").performClick()
        ui.onNodeWithText("https://a.invalid").assertDoesNotExist()
        ui.onNodeWithContentDescription("服务器地址").assertDoesNotExist()
        ui.onNodeWithText("显示地址").performClick()
        ui.onNodeWithContentDescription("服务器地址").performTextReplacement("https://b.invalid")
        ui.onNodeWithText("保存地址").assertWidthIsAtLeast(100.dp).assertIsNotEnabled()
        ui.onNodeWithText("检测连接").assertWidthIsAtLeast(100.dp).performClick()
        assertEquals("https://b.invalid", probed)
        ui.onNodeWithText("前往个人资料退出账号").performClick()
        assertEquals(1, profileOpened)
        assertEquals(null, saved)
        ui.runOnIdle { state = state.copy(authToken = "") }
        ui.onNodeWithContentDescription("服务器地址").performTextClearance()
        ui.onNodeWithText("清除地址").assertWidthIsAtLeast(100.dp).assertIsEnabled().performClick()
        assertEquals("", saved)
    }

    @Test fun roundNotesHideBothSpoilerQuoteAndThoughtAndKeepUnassignedNotesSeparate() {
        val book = BookItem(id = "test-book", title = "测试书", author = "书友", publisher = "", words = "", category = "",
            kicker = "", bgTop = Color.Gray, bgBottom = Color.DarkGray, spineBg = Color.Gray, aura = Color.White,
            inShelf = true, progress = 10f, lastRead = "", intro = "")
        val round = CoReadRound(id = "r1", bookId = book.id, roundNumber = 1, title = "第一轮", initiatorName = "正月",
            initiatorInitial = "正", status = "ACTIVE", startedAt = 1L)
        val note = CoReadAnnotation(id = "n", bookId = book.id, authorId = "u", authorName = "墨", authorInitial = "墨",
            authorColorArgb = 0xFF5A4433, chapterIndex = 4, chapterTitle = "第五章", startOffset = 1, endOffset = 10,
            quoteText = "不可提前看到的引文", thoughtText = "不可提前看到的想法", isSpoiler = true, roundId = round.id)
        val old = note.copy(id = "legacy", roundId = null, quoteText = "未归档引文", thoughtText = "", isSpoiler = false)
        var openAt = -1
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                CoReadRoundDetailDrawer(true, book, listOf(round), round.id, listOf(note, old), emptyList(),
                    onSelectRound = {}, onJoinRound = {}, onLeaveRound = {}, onFinishRound = {},
                    onStartRead = { openAt = it }, onDismiss = {})
            }
        }
        ui.onNodeWithText("想法").performClick()
        ui.onNodeWithText("本轮可见 1 条记录").assertIsDisplayed()
        ui.onNodeWithText("不可提前看到的引文").assertDoesNotExist()
        ui.onNodeWithText("不可提前看到的想法").assertDoesNotExist()
        ui.onNodeWithText("未归档引文").assertDoesNotExist()
        ui.onNodeWithText("含剧透，点此查看想法").performClick()
        ui.onNodeWithText("不可提前看到的引文").assertIsDisplayed()
        ui.onNodeWithText("不可提前看到的想法").assertIsDisplayed()
        ui.onNodeWithText("回到原文").performClick()
        assertEquals(4, openAt)
    }

    @Test fun normalSignInUsesProvidedDefaultWithoutExposingTheAddress() {
        var submitted: Triple<String, String, String>? = null
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                AuthScreen(initialServerUrl = "http://default.invalid:8787", isSubmitting = false, isTestingServer = false,
                    serverHealthText = null, errorMessage = null, onTestServer = {},
                    onLogin = { host, user, password -> submitted = Triple(host, user, password) },
                    onRegister = { _, _, _, _, _ -> }, onDismiss = {})
            }
        }
        ui.onNodeWithContentDescription("服务器地址").assertDoesNotExist()
        ui.onNodeWithText("http://default.invalid:8787").assertDoesNotExist()
        ui.onNodeWithContentDescription("账号").performTextInput("reader")
        ui.onNodeWithContentDescription("密码").performTextInput("fixture-pass")
        ui.onNodeWithText("登录书房").performScrollTo().performClick()
        assertEquals(Triple("http://default.invalid:8787", "reader", "fixture-pass"), submitted)
    }

    @Test fun existingServerStaysCollapsedAndDoesNotRequireCloudForOfflineReading() {
        var dismissed = 0
        var connections = 0
        ui.setContent {
            DengyeTheme(isDark = true, accentLamp = AccentLamp.MAPLE) {
                AuthScreen(initialServerUrl = "https://example.invalid", isSubmitting = false, isTestingServer = false,
                    serverHealthText = null, errorMessage = null, onTestServer = { connections++ },
                    onLogin = { _, _, _ -> connections++ }, onRegister = { _, _, _, _, _ -> connections++ },
                    onDismiss = { dismissed++ })
            }
        }
        ui.onNodeWithContentDescription("服务器地址").assertDoesNotExist()
        ui.onNodeWithText("https://example.invalid").assertDoesNotExist()
        ui.onNodeWithText("高级设置").performScrollTo().performClick()
        ui.onNodeWithContentDescription("服务器地址").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("继续离线阅读").performScrollTo().performClick()
        assertEquals(1, dismissed)
        assertEquals(0, connections)
    }

    @Test fun unconnectedServerIsEditableAndOnlyTheSuccessfulEndpointIsMasked() {
        var tested by mutableStateOf("")
        val address = "https://books.invalid"
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                AuthScreen("", false, false, null, null, { tested = it },
                    { _, _, _ -> }, { _, _, _, _, _ -> }, {}, testedServer = tested)
            }
        }
        ui.onNodeWithText("高级设置").performScrollTo().performClick()
        ui.onNodeWithContentDescription("服务器地址").performTextInput(address)
        ui.onNodeWithText(address).assertExists()
        ui.onNodeWithText("检测连接").performScrollTo().performClick()
        ui.onNodeWithText(address).assertDoesNotExist()
        ui.onNodeWithText("显示地址").performClick()
        ui.onNodeWithText(address).assertExists()
        ui.onNodeWithText("隐藏地址").performClick()
        ui.onNodeWithText(address).assertDoesNotExist()
        ui.onNodeWithText("显示地址").performClick()
        ui.onNodeWithContentDescription("服务器地址").performTextReplacement("https://other.invalid")
        ui.onNodeWithText("https://other.invalid").assertExists()
        ui.onNodeWithText("隐藏地址").assertDoesNotExist()
    }
}
