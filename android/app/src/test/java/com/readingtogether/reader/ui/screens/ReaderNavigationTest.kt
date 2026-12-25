package com.readingtogether.reader.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.readingtogether.reader.data.CoReadAnnotation
import com.readingtogether.reader.data.SearchHit
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.parser.ParsedChapter
import com.readingtogether.reader.reader.parser.ReaderBlock
import com.readingtogether.reader.reader.parser.ReaderDocument
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import dev.chrisbanes.haze.HazeState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

/** Production reader controls on a 360 dp, pre-RenderEffect Android device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w360dp-h792dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ReaderNavigationTest {
    @get:Rule val compose = createComposeRule()

    private val doc = ReaderDocument("book", "书", "作者",
        (1..100).map { n -> ParsedChapter(n - 1, "章节 $n", listOf(ReaderBlock.Paragraph(if (n == 91) "纸上有风" else "正文")), 4) })

    @Test fun privateContentsOpensAtActualChapterAndJumpsFromSearch() {
        var hit: SearchHit? = null
        compose.setContent {
            var searching by remember { mutableStateOf(false) }
            var query by remember { mutableStateOf("") }
            val haze = remember { HazeState() }
            DengyeTheme(false, AccentLamp.MAPLE) {
                if (searching) {
                    ReaderSearchSheet(doc, query, { query = it }, PaperTheme.PAPER, haze,
                        onDismiss = { searching = false }, onSelectHit = { hit = it })
                } else {
                    ReaderLibraryDrawer(doc = doc, allowCoRead = false, onSearch = { searching = true },
                        currentChapterIdx = 90, annotations = emptyList(), coReadAnnotations = emptyList(),
                        coReadEnabled = false, bookmarks = emptyList(), paper = PaperTheme.PAPER, hazeState = haze,
                        onToggleCoRead = {}, onSelectChapter = {}, onJumpToAnnotation = {}, onDeleteAnnotation = {},
                        onJumpToCoRead = {}, onJumpToBookmark = {}, onDeleteBookmark = {}, onClose = {})
                }
            }
        }

        compose.onNodeWithText("章节 91").assertIsDisplayed()
        compose.onNodeWithText("共读").assertDoesNotExist()
        compose.onNodeWithText("划线").performClick()
        compose.onNodeWithText("还没有划线。长按正文可标记或写想法。").assertIsDisplayed()
        compose.onNodeWithContentDescription("搜索本书").performClick()
        compose.onNodeWithContentDescription("书内关键词").performTextInput("有风")
        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("1 处匹配")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("纸上有风").performClick()
        compose.runOnIdle { assertEquals(90, hit?.chapterIndex); assertEquals(2, hit?.charOffset) }
    }

    @Test fun spoilerIsAbsentFromAccessibilityUntilExplicitReveal() {
        val thought = "结尾才会揭晓"
        val entry = CoReadAnnotation(id = "c", bookId = "b", authorId = "f", authorName = "书友",
            authorInitial = "书", authorColorArgb = 0xff854934L, chapterIndex = 0, chapterTitle = "第一章",
            startOffset = 0, endOffset = 2, quoteText = "原句", thoughtText = thought, isSpoiler = true)
        compose.setContent {
            DengyeTheme(true, AccentLamp.MAPLE) {
                CoReadDiscussionSheet(entry, false, PaperTheme.INK, remember { HazeState() }, {}, {}, {}, {})
            }
        }
        compose.onNodeWithText(thought, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("含剧透 · 点击查看").performClick()
        compose.onNodeWithText(thought).assertIsDisplayed()
    }
}
