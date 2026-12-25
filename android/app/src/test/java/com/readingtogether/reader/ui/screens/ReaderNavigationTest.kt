package com.readingtogether.reader.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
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
import com.readingtogether.reader.reader.parser.TocNode
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import dev.chrisbanes.haze.HazeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test fun groupedContentsRevealsActiveAncestorsAndSeparatesChapterFromDisclosure() {
        var selectedChapter: Int? = null
        val hierarchical = doc.copy(
            bookId = "hierarchy",
            title = "精装书",
            tocNodes = listOf(
                TocNode("第一册", 0, depth = 0, isSectionOnly = true),
                TocNode("上篇", 0, depth = 1),
                TocNode("正文子章", 1, depth = 2),
                TocNode("下篇", 2, depth = 1),
                TocNode("第二册", 3, depth = 0, isSectionOnly = true),
                TocNode("其他章节", 3, depth = 1)
            )
        )
        compose.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReaderLibraryDrawer(doc = hierarchical, allowCoRead = false, onSearch = {},
                    currentChapterIdx = 1, annotations = emptyList(), coReadAnnotations = emptyList(),
                    coReadEnabled = false, bookmarks = emptyList(), paper = PaperTheme.PAPER,
                    hazeState = remember { HazeState() }, onToggleCoRead = {}, onSelectChapter = { selectedChapter = it },
                    onJumpToAnnotation = {}, onDeleteAnnotation = {}, onJumpToCoRead = {},
                    onJumpToBookmark = {}, onDeleteBookmark = {}, onClose = {})
            }
        }
        // Reader opens with the complete current branch, but not unrelated volumes.
        compose.onNodeWithText("正文子章").assertIsDisplayed()
        compose.onNodeWithText("其他章节").assertDoesNotExist()
        compose.onNodeWithContentDescription("展开第二册").performClick()
        compose.onNodeWithText("其他章节").assertIsDisplayed()
        compose.runOnIdle { assertEquals(null, selectedChapter) }

        // A real parent chapter may both navigate and expand: these are separate actions.
        compose.onNodeWithContentDescription("折叠上篇").performClick()
        compose.onNodeWithText("正文子章").assertDoesNotExist()
        compose.runOnIdle { assertEquals(null, selectedChapter) }
        compose.onNodeWithContentDescription("展开上篇").performClick()
        compose.onNodeWithText("正文子章").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, selectedChapter) }
        compose.onNodeWithText("上篇").performClick()
        compose.runOnIdle { assertEquals(0, selectedChapter) }
    }

    @Test fun nativeBookProgressSliderTapDragAndTalkBackCommitOnceAndMatchDisplayedPercent() {
        var current by mutableFloatStateOf(25f)
        val commits = mutableListOf<Float>()
        compose.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReaderGlassBottomIsland(progressPercent = current,
                    paper = PaperTheme.PAPER, hazeState = remember { HazeState() },
                    onSeekProgress = { current = it; commits += it },
                    onOpenToc = {}, onOpenStats = {}, onOpenAppearance = {}, onOpenLayout = {}, onToggleAppTheme = {})
            }
        }
        val slider = compose.onNode(hasContentDescription("阅读进度") and SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        val percent = compose.onNodeWithText("25.0%").assertIsDisplayed()
        compose.onNodeWithText("第 1/2 章").assertDoesNotExist()
        val sliderBounds = slider.fetchSemanticsNode().boundsInRoot
        val percentBounds = percent.fetchSemanticsNode().boundsInRoot
        val density = org.robolectric.RuntimeEnvironment.getApplication().resources.displayMetrics.density
        assertTrue("Compact single-line progress meter aligns track and percentage vertically",
            kotlin.math.abs(sliderBounds.center.y - percentBounds.center.y) <= 3f * density)
        assertTrue("Percentage sits just beside the track, rather than another empty row",
            (percentBounds.left - sliderBounds.right) / density in 0f..14f)
        assertTrue("Keep the real slider's touch height while compacting the strip",
            sliderBounds.height / density in 44f..49f)
        compose.onNodeWithContentDescription("切换应用至深色主题").assertIsDisplayed()
        fun thumb() = slider.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo].current
        assertEquals(25f, thumb(), .001f)
        slider.assertIsDisplayed().performTouchInput { click(Offset(width * .94f, height / 2f)) }
        compose.runOnIdle { assertEquals(1, commits.size); assertTrue(commits.single() > 85f) }
        assertEquals(current, thumb(), .001f)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.runOnIdle { assertEquals(2, commits.size); assertEquals(0f, commits.last(), .001f) }
        slider.performTouchInput {
            down(Offset(width * .10f, height / 2f))
            moveTo(Offset(width * .92f, height / 2f))
        }
        compose.runOnIdle { assertEquals("Dragging must not commit yet", 2, commits.size) }
        assertTrue("The actual thumb reports draft percent", thumb() > 75f)
        slider.performTouchInput { up() }
        compose.runOnIdle { assertEquals(3, commits.size); assertTrue(commits.last() > 75f) }
        assertEquals(current, thumb(), .001f)
        compose.onNodeWithText(String.format(java.util.Locale.US, "%.1f%%", current)).assertIsDisplayed()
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
