package com.readingtogether.reader.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.readingtogether.reader.data.WeReadSearchBook
import com.readingtogether.reader.data.WeReadShelfBook
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import dev.chrisbanes.haze.HazeState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h792dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class WeReadImportPickerTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun personalHistoricallyReadEditionIsDistinguishableAndSelectedExactly() {
        val historical = WeReadShelfBook("wr-history", "纸灯", "虚构作者", "", "", 100L, 1,
            knownUnderlineCount = 8, knownReviewCount = 2, fromNotebook = true)
        val unread = WeReadShelfBook("wr-shelf", "纸灯", "虚构作者", "", "", 0L, 0)
        val store = WeReadSearchBook("wr-store", "纸灯", "虚构作者", "", "另一出版社", "", "", 0)
        var imported: Pair<String, Int>? = null
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                WeReadRecordImportSheet(true, "纸灯", true, false, null,
                    listOf(historical, unread), listOf(store), null, remember { HazeState() },
                    onDismiss = {}, onFilterQuery = {}, onSearchStore = {},
                    onImport = { id, finish -> imported = id to finish }, onOpenWeReadConfig = {},
                    linkedId = "wr-shelf", onSwitch = { id, finish, old ->
                        assertEquals("wr-shelf", old)
                        imported = id to finish
                    })
            }
        }
        ui.onNodeWithText("个人记录").assertIsDisplayed()
        ui.onNodeWithText("笔记本 · 已读完 · 划线 8 · 想法/点评 2").assertIsDisplayed()
        ui.onNodeWithContentDescription("版本 ID：wr-history").assertIsDisplayed()
        ui.onNodeWithText("个人书架").assertIsDisplayed()
        ui.onNodeWithText("划线 0", substring = true).assertDoesNotExist()
        ui.onNodeWithContentDescription("导入版本 wr-history").performScrollTo().performClick()
        ui.onNodeWithText("确认切换并导入").performScrollTo().performClick()
        ui.runOnIdle { assertEquals("wr-history" to 1, imported) }
        ui.onNodeWithText("查询书城").performScrollTo().performClick()
        ui.onNodeWithText("书城版本不代表此账号有阅读记录。").assertIsDisplayed()
        ui.onNodeWithContentDescription("导入版本 wr-store").performScrollTo().performClick()
        ui.onNodeWithText("确认切换并导入").performScrollTo().performClick()
        ui.runOnIdle { assertEquals("wr-store" to 0, imported) }
    }
}
