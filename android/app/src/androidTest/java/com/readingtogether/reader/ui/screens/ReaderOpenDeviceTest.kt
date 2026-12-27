package com.readingtogether.reader.ui.screens

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.LocalBookRepository
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderOpenDeviceTest : ReaderOpenCases() {
    @Test fun nativePdfOpensOnSavedPageAndTurnsBack() {
        val repo = LocalBookRepository(ui.activity)
        val file = File(ui.activity.cacheDir, "two-pages.pdf")
        val pdf = PdfDocument()
        try {
            for (number in 1..2) {
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(360, 540, number).create())
                page.canvas.drawText("Page $number", 266f, 270f, Paint().apply { textSize = 22f })
                pdf.finishPage(page)
            }
            file.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        val book = runBlocking { repo.importPrivateFromUri(Uri.fromFile(file), emptyList()).getOrThrow() }
        assertEquals(2, book.chapterCount)
        val saved = AtomicInteger(-1)
        val marks = mutableStateListOf<BookAnnotation>()
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReaderScreen(
                    book = book.copy(currentChapter = 1), initialChapterIndex = null,
                    typography = ReaderTypographyConfig(), repository = repo,
                    bookAnnotations = marks.toList(), bookBookmarks = emptyList(),
                    onTypographyChange = {}, onProgressSave = { page, _, _ -> saved.set(page) },
                    onUpsertAnnotation = { marks.add(it) },
                    onDeleteAnnotation = { id -> marks.removeAll { it.id == id } },
                    onToggleBookmark = { _, _, _, _ -> },
                    onDeleteBookmark = {}, onRecordReadingSeconds = {}, onBack = {}, onShowToast = {}
                )
            }
        }
        ui.waitUntil(30000) { saved.get() == 1 }
        ui.onNodeWithContentDescription("PDF 第 2 页").assertIsDisplayed().performTouchInput {
            click(center.copy(x = width * .15f))
        }
        ui.waitUntil(30000) { saved.get() == 0 }
        val first = ui.onNodeWithContentDescription("PDF 第 1 页").assertIsDisplayed()
        first.performTouchInput { longClick(center.copy(x = width * .80f, y = center.y - width * .02f)) }
        ui.waitUntil(15000) { ui.onAllNodesWithText("划线").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("划线").performTouchInput { click() }
        ui.waitUntil(5000) { marks.size == 1 }
        // Right page-turn zone, slightly below the baseline on a real PdfRenderer page.
        first.performTouchInput { click(center.copy(x = width * .80f, y = center.y + 6.dp.toPx())) }
        ui.onNodeWithText("删除").performTouchInput { click() }
        ui.onNodeWithText("确认删除").performTouchInput { click() }
        ui.waitUntil(5000) { marks.isEmpty() }
        assertEquals(0, saved.get())
        first.performTouchInput { click(center.copy(x = width * .80f)) }
        ui.waitUntil(10000) { saved.get() == 1 }
    }
}
