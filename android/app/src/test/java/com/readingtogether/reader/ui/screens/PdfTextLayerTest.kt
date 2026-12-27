package com.readingtogether.reader.ui.screens

import android.content.Context
import androidx.compose.ui.geometry.Rect
import com.readingtogether.reader.data.AnnotationRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PdfTextLayerTest {
    @Test fun textQuotesSurviveDatabaseAndReverseSelection() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        val glyphs = listOf("甲", "乙", "丙", "丁").mapIndexed { i, s ->
            val x = (i % 2) * .1f
            val y = (i / 2) * .2f
            PdfGlyph(s, Rect(x, y, x + .1f, y + .1f), i / 2)
        }
        val layer = PdfTextLayer(glyphs)
        val start = glyphs[1].bounds.center
        val end = glyphs[3].bounds.center
        assertEquals("甲乙", layer.select("a", 6, start, start)?.quoteText)
        val mark = requireNotNull(layer.select("a", 6, end, start)).copy(noteText = "想法")
        assertEquals("乙\n丙丁", mark.quoteText)
        val repo = AnnotationRepository(context)
        repo.upsertAnnotation(mark)
        val saved = repo.getAnnotationsForBook("a").single()
        assertEquals(mark, saved)
        assertEquals(2, layer.boxes(saved).size)
        repo.upsertAnnotation(saved.copy(noteText = ""))
        assertEquals("", repo.getAnnotationsForBook("a").single().noteText)
        repo.deleteAnnotation(saved.id, bookId = saved.bookId)
        assertTrue(repo.getAnnotationsForBook("a").isEmpty())
        assertTrue(layer.boxes(saved.copy(quoteText = "other")).isEmpty())
        assertNull(PdfTextLayer(emptyList()).select("a", 0, start, end))
    }

    @Test fun extractRealPageWhenLocalSampleAvailable() = runBlocking {
        val path = System.getenv("VRESO_SAMPLE_PDF")?.takeIf { it.isNotBlank() } ?: return@runBlocking
        val context: Context = RuntimeEnvironment.getApplication()
        for (page in listOf(12, 200, 400)) {
            val layer = readPdfText(context, path, page)
            println("PDF page $page, glyphs ${layer.glyphs.size}")
            assertTrue(layer.glyphs.any { it.text.last() in '一'..'鿿' })
            val anchor = layer.glyphs.first { it.text.last() in '一'..'鿿' }.bounds.center
            val mark = requireNotNull(layer.select("test", page, anchor, anchor))
            assertTrue(layer.boxes(mark).isNotEmpty())
        }
    }
}
