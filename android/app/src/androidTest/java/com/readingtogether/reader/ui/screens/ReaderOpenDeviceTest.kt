package com.readingtogether.reader.ui.screens

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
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
                page.canvas.drawText("Page $number", 60f, 180f, Paint().apply { textSize = 22f })
                pdf.finishPage(page)
            }
            file.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        val book = runBlocking { repo.importPrivateFromUri(Uri.fromFile(file), emptyList()).getOrThrow() }
        assertEquals(2, book.chapterCount)
        val saved = AtomicInteger(-1)
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReaderScreen(
                    book = book.copy(currentChapter = 1), initialChapterIndex = null,
                    typography = ReaderTypographyConfig(), repository = repo,
                    bookAnnotations = emptyList(), bookBookmarks = emptyList(),
                    onTypographyChange = {}, onProgressSave = { page, _, _ -> saved.set(page) },
                    onUpsertAnnotation = {}, onDeleteAnnotation = {}, onToggleBookmark = { _, _, _, _ -> },
                    onDeleteBookmark = {}, onRecordReadingSeconds = {}, onBack = {}, onShowToast = {}
                )
            }
        }
        ui.waitUntil(30000) { saved.get() == 1 }
        ui.onNodeWithContentDescription("PDF 第 2 页").assertIsDisplayed().performTouchInput {
            click(center.copy(x = width * .15f))
        }
        ui.waitUntil(30000) { saved.get() == 0 }
        ui.onNodeWithContentDescription("PDF 第 1 页").assertIsDisplayed()
    }
}
