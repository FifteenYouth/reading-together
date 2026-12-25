package com.readingtogether.reader.ui.screens

import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.readingtogether.reader.MainActivity
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.ReaderViewModel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Launches the real activity; run only against the instrumented test app's sandbox. */
@RunWith(AndroidJUnit4::class)
class MainActivityReaderDeviceTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    @Test fun actualActivityShelfToDetailToReaderAndBack() {
        val identifier = UUID.randomUUID().toString().take(8)
        val title = "Activity test $identifier"
        val source = File(app.activity.cacheDir, "activity-$identifier.epub")
        ZipOutputStream(source.outputStream()).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray()); zip.closeEntry()
            }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", """<container><rootfiles><rootfile full-path="book.opf"/></rootfiles></container>""")
            put("book.opf", """<package xmlns="http://www.idpf.org/2007/opf" version="3.0"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>$title</dc:title><dc:creator>测试作者</dc:creator></metadata><manifest><item id="one" href="one.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="one"/></spine></package>""")
            put("one.xhtml", "<html><body><h1>正文测试</h1>" +
                (1..36).joinToString("") { "<p>纸上的灯光，阅读体验测试第 $it 段。</p>" } + "</body></html>")
        }
        lateinit var vm: ReaderViewModel
        app.runOnIdle {
            vm = ViewModelProvider(app.activity)[ReaderViewModel::class.java]
            vm.selectTab(AppTab.SHELF)
            vm.importLocalBookFromUri(Uri.fromFile(source), openImmediately = false)
        }
        var id: String? = null
        try {
            app.waitUntil(20_000) { vm.uiState.value.books.any { it.title == title } }
            val book = vm.uiState.value.books.single { it.title == title }
            id = book.id
            assertTrue(book.isPrivateImport && book.inShelf && book.localFilePath != null)
            assertTrue(source.delete())

            // Import feedback opens the real shelf detail; normal import must not auto-enter.
            assertNull(vm.uiState.value.activeReaderBookId)
            app.onNodeWithText("查看书目").assertIsDisplayed().performClick()
            app.onNodeWithText("开始阅读").assertIsDisplayed().performClick()
            app.waitUntil(25_000) { vm.uiState.value.activeReaderBookId == id }
            app.waitUntil(25_000) {
                app.onAllNodesWithContentDescription("阅读正文").fetchSemanticsNodes().isNotEmpty()
            }
            app.onNodeWithContentDescription("阅读正文").assertIsDisplayed()
            assertTrue(app.onRoot().captureToImage().height > 100)

            // The actual MainActivity must keep app appearance as the only
            // source of truth for reading paper, without replacing the user's
            // selected body font or dropping the open page.
            val priorMode = vm.uiState.value.themeMode
            val priorBodyFont = vm.uiState.value.readerTypography.font
            fun currentPage() = app.onNodeWithContentDescription("阅读正文").fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.StateDescription)
            val priorPage = requireNotNull(currentPage())
            fun paperLuminance(): Float {
                val bitmap = app.onRoot().captureToImage()
                val pixels = bitmap.toPixelMap()
                val samples = (1..5).flatMap { row ->
                    listOf(.035f, .05f, .07f).map { x ->
                        val c = pixels[(bitmap.width * x).toInt().coerceIn(0, bitmap.width - 1),
                            (bitmap.height * (.15f + row * .12f)).toInt().coerceIn(0, bitmap.height - 1)]
                        .2126f * c.red + .7152f * c.green + .0722f * c.blue
                    }
                }.sorted()
                return samples[samples.size / 2]
            }
            try {
                app.runOnIdle { vm.setThemeMode(AppThemeMode.DARK) }
                app.onNodeWithContentDescription("阅读正文").assertIsDisplayed()
                app.waitUntil(15_000) { paperLuminance() < .40f }
                assertEquals(priorPage, currentPage())
                app.runOnIdle { vm.setThemeMode(AppThemeMode.LIGHT) }
                app.onNodeWithContentDescription("阅读正文").assertIsDisplayed()
                app.waitUntil(15_000) { paperLuminance() > .60f }
                assertEquals(priorPage, currentPage())
                assertEquals(priorBodyFont, vm.uiState.value.readerTypography.font)
                assertNull("Resolved runtime color mode must not overwrite saved reader preference",
                    vm.uiState.value.readerTypography.appAppearanceDark)
            } finally {
                app.runOnIdle { vm.setThemeMode(priorMode) }
            }

            // Exercise the actual heartbeat entry rather than creating a synthetic
            // UI history row. These two minutes are deterministic fixture input
            // into the same durable DB path the real reader uses every 15 seconds.
            app.runOnIdle { vm.recordReadingSeconds(book.id, 120) }
            app.onRoot().performTouchInput { click(center) }
            app.onNodeWithContentDescription("返回").assertIsDisplayed().performClick()
            app.waitUntil(10_000) { vm.uiState.value.activeReaderBookId == null }
            app.runOnIdle { vm.closeDetail() }
            app.onNode(hasText("我的") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
                .assertIsDisplayed().performClick()
            app.onNodeWithTag("profile-reading-history").assertIsDisplayed().performClick()
            app.onNodeWithText("阅读记录").assertIsDisplayed()
            app.waitUntil(15_000) {
                vm.uiState.value.readingHistory.days.any { day ->
                    day.books.any { time -> time.bookId == book.id && time.readerSeconds >= 120L }
                }
            }
            app.onNodeWithTag("reading-history-scroll").performScrollToNode(hasText(title))
            app.onNodeWithText(title).assertIsDisplayed()
            val recordedDay = requireNotNull(vm.uiState.value.readingHistory.days.firstOrNull { day ->
                day.books.any { time -> time.bookId == book.id && time.readerSeconds >= 120L }
            })
            app.onNodeWithTag("history-day-total-${recordedDay.dateKey}").assertExists()
            assertEquals(7, vm.uiState.value.readingHistory.days.size)
            app.onNodeWithContentDescription("返回").assertIsDisplayed().performClick()
            app.waitUntil(5_000) { !vm.uiState.value.showReadingHistoryScreen }
        } finally {
            source.delete()
            id?.let { importedId ->
                app.runOnIdle {
                    vm.closeReader()
                    vm.closeDetail()
                    vm.closeReadingHistoryScreen()
                    vm.selectTab(AppTab.SHELF)
                    vm.enterShelfManageMode(importedId)
                    vm.deleteSelectedShelfBooks()
                }
                app.waitUntil(15_000) { vm.uiState.value.books.none { it.id == importedId } }
            }
        }
    }
}
