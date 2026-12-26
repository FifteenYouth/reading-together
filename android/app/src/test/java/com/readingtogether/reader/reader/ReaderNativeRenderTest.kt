package com.readingtogether.reader.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.readingtogether.reader.reader.engine.LineKind
import com.readingtogether.reader.reader.engine.FooterSlot
import com.readingtogether.reader.reader.engine.HeaderSlot
import com.readingtogether.reader.reader.engine.LaidOutPage
import com.readingtogether.reader.reader.engine.ReaderBatteryGauge
import com.readingtogether.reader.reader.engine.ReaderBookProgress
import com.readingtogether.reader.reader.engine.CurlLightingGradient
import com.readingtogether.reader.ui.screens.trimReaderImageCache
import com.readingtogether.reader.reader.engine.PageLayoutEngine
import com.readingtogether.reader.reader.engine.PageSheetRenderer
import com.readingtogether.reader.reader.engine.ReaderBackgroundDrawer
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.EpubParser
import com.readingtogether.reader.reader.parser.canonicalPlainText
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.io.File
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/** Independently exercise the native Canvas bitmap renderer, not just a mocked page view. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ReaderNativeRenderTest {
    @Test fun optionalLocalEpubRetainsEveryExpectedBadgeThroughNativePagination() {
        val path = System.getenv("VERSO_TEST_EPUB") ?: return
        val expected = requireNotNull(System.getenv("VERSO_EXPECTED_NOTES")).toInt()
        val doc = EpubParser.parseDocument("fixture", File(path)).getOrThrow()
        val context = RuntimeEnvironment.getApplication()
        val badges = doc.chapters.flatMap { chapter ->
            PageLayoutEngine.paginateChapter(doc.bookId, chapter, 936f, 1900f, 3f, 3f,
                ReaderTypographyConfig(), context, 72f).flatMap { it.footnotes }
        }
        assertEquals(expected, badges.size)
        assertTrue(badges.all { it.content.isNotBlank() && it.hitRect.contains(it.centerX, it.centerY) })
    }

    @Test fun illustrationCacheDropsOlderUnneededImagesWithoutRecyclingActiveCanvases() {
        val old = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val adjacent = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val current = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            val images = linkedMapOf("old" to old, "adjacent" to adjacent, "current" to current)
            assertTrue(trimReaderImageCache(images, setOf("current", "adjacent"), current.allocationByteCount.toLong() * 2))
            assertEquals(setOf("current", "adjacent"), images.keys)
            assertFalse("A renderer can still hold an evicted bitmap", old.isRecycled)
            assertFalse(trimReaderImageCache(images, setOf("current", "adjacent"), 0L))
            assertFalse(current.isRecycled)
            assertFalse(adjacent.isRecycled)
        } finally {
            old.recycle(); adjacent.recycle(); current.recycle()
        }
    }

    @Test fun cachedCurlLightingMatchesTheOriginalNativeGradientPixels() {
        val width = 128
        val height = 192
        val lighting = CurlLightingGradient()
        // Opposite diagonals, a thin fold, and a near-vertical fold. Keep one
        // lighting object across all of them to assert no stale transform or alpha.
        val positions = listOf(
            floatArrayOf(53f, 48f, 98f, 100f),
            floatArrayOf(111f, 140f, 17f, 70f),
            floatArrayOf(42f, 95f, 48f, 106f),
            floatArrayOf(80f, 20f, 82f, 170f)
        )
        for (dark in listOf(false, true)) for (fade in listOf(.15f, .51f, 1f)) for (segment in positions) {
            val old = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val actual = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                val base = if (dark) Color.rgb(31, 33, 38) else Color.rgb(243, 239, 230)
                val a = Canvas(old)
                val b = Canvas(actual)
                a.drawColor(base); b.drawColor(base)
                val (x0, y0, x1, y1) = segment
                val alpha = ((if (dark) .56f else .28f) * fade * 255f).roundToInt().coerceIn(0, 200)
                // This is the original unnormalized native LinearGradient formulation
                // from PageCurlRenderer, including its per-frame alpha rounding.
                val castReference = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(x0, y0, x1, y1, intArrayOf(
                        Color.argb(alpha, 0, 0, 0),
                        Color.argb((alpha * .42f).roundToInt(), 0, 0, 0),
                        Color.TRANSPARENT), floatArrayOf(0f, .36f, 1f), Shader.TileMode.CLAMP)
                }
                val sheenReference = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    val shade = ((if (dark) .42f else .20f) * fade * 255f).roundToInt().coerceIn(0, 180)
                    val shine = ((if (dark) .14f else .44f) * fade * 255f).roundToInt().coerceIn(0, 160)
                    val edge = ((if (dark) .22f else .10f) * fade * 255f).roundToInt().coerceIn(0, 120)
                    shader = LinearGradient(x1, y1, x0, y0, intArrayOf(
                        Color.argb(shade, 0, 0, 0), Color.argb(shine, 255, 252, 246),
                        Color.TRANSPARENT, Color.argb(edge, 0, 0, 0)),
                        floatArrayOf(0f, .18f, .56f, 1f), Shader.TileMode.CLAMP)
                }
                // A fold occupies a clipped portion; neither transform may change
                // its existing clip, or paint beyond the original page.
                a.clipRect(9f, 13f, 120f, 180f); b.clipRect(9f, 13f, 120f, 180f)
                a.drawRect(0f, 0f, width.toFloat(), height.toFloat(), castReference)
                a.drawRect(0f, 0f, width.toFloat(), height.toFloat(), sheenReference)
                val saved = b.saveCount
                lighting.drawCast(b, width.toFloat(), height.toFloat(), x0, y0, x1, y1, alpha)
                lighting.drawSheen(b, width.toFloat(), height.toFloat(), x1, y1, x0, y0, dark, fade)
                assertEquals("Each reused gradient restores the native canvas transform", saved, b.saveCount)
                var maxDelta = 0
                val actualColors = HashSet<Int>()
                for (y in 0 until height) for (x in 0 until width) {
                    val expected = old.getPixel(x, y)
                    val observed = actual.getPixel(x, y)
                    actualColors += observed
                    maxDelta = maxOf(maxDelta, abs(Color.red(expected) - Color.red(observed)),
                        abs(Color.green(expected) - Color.green(observed)),
                        abs(Color.blue(expected) - Color.blue(observed)))
                }
                assertTrue("Curl lighting must retain its geometry/colors, max 8-bit channel rounding delta=$maxDelta", maxDelta <= 3)
                assertTrue("The real gradient may not collapse to a flat overlay", actualColors.size > 5)
                assertEquals(base, actual.getPixel(2, 2))
            } finally {
                old.recycle(); actual.recycle()
            }
        }
    }

    @Test fun wholeBookProgressSeeksUnevenChaptersByCanonicalUnitsAndHandlesEndpoints() {
        val mapping = ReaderBookProgress(listOf(100, 900, 3000))
        assertTrue(mapping.canSeek)
        assertEquals(4000L, mapping.totalUnits)
        assertEquals(38.5f, mapping.percent(2, 540), .0001f)
        assertEquals(ReaderBookProgress.Position(2, 540), mapping.positionAt(38.5f))
        assertEquals(ReaderBookProgress.Position(0, 0), mapping.positionAt(0f))
        assertEquals(ReaderBookProgress.Position(1, 0), mapping.positionAt(2.5f))
        assertEquals(ReaderBookProgress.Position(2, 0), mapping.positionAt(25f))
        assertEquals(ReaderBookProgress.Position(2, 1000), mapping.positionAt(50f))
        assertEquals(ReaderBookProgress.Position(2, 3000), mapping.positionAt(100f))
        assertNull(mapping.positionAt(Float.NaN))
        for (chapter in 0..2) for (offset in listOf(0, 3, 19, 42)) {
            assertEquals(ReaderBookProgress.Position(chapter, offset), mapping.positionAt(mapping.percent(chapter, offset)))
        }
        // Title/illustration placeholders have their real parser units. A visible
        // empty chapter has one progress unit but never a fabricated char anchor.
        val sparse = ReaderBookProgress(listOf(0, 4, 1, 0))
        assertEquals(7L, sparse.totalUnits)
        assertEquals(ReaderBookProgress.Position(0, 0), sparse.positionAt(0f))
        assertEquals(ReaderBookProgress.Position(1, 0), sparse.positionAt(sparse.percent(0, 1)))
        assertEquals(ReaderBookProgress.Position(2, 0), sparse.positionAt(sparse.percent(1, 4)))
        assertEquals(ReaderBookProgress.Position(3, 0), sparse.positionAt(sparse.percent(2, 1)))
        assertEquals(ReaderBookProgress.Position(3, 0), sparse.positionAt(100f))
        assertEquals(100f, sparse.percent(3, 1), .0001f)
        val only = ReaderBookProgress(listOf(1000))
        assertTrue("Single-chapter books retain full real seekability", only.canSeek)
        assertEquals(ReaderBookProgress.Position(0, 385), only.positionAt(38.5f))
        assertEquals(ReaderBookProgress.Position(0, 1000), only.positionAt(100f))
        val empty = ReaderBookProgress(emptyList())
        assertFalse(empty.canSeek)
        assertNull(empty.positionAt(50f))
        assertEquals(0f, empty.percent(0, 0), .001f)
        val long = ReaderBookProgress(listOf(Int.MAX_VALUE, Int.MAX_VALUE))
        assertEquals(4294967294L, long.totalUnits)
        assertEquals(ReaderBookProgress.Position(1, 0), long.positionAt(50f))
    }

    @Test fun nativeBatteryGaugeIsProportionalAlignedAndUnknownIsInvisible() {
        val image = Bitmap.createBitmap(360, 120, Bitmap.Config.ARGB_8888)
        try {
            for (color in listOf(Color.rgb(75, 67, 54), Color.rgb(202, 196, 185))) {
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 36f; typeface = Typeface.SANS_SERIF; this.color = color
                }
                val empty = ReaderBatteryGauge.measure(0, paint, 300f)!!
                val partial = ReaderBatteryGauge.measure(74, paint, 300f)!!
                val full = ReaderBatteryGauge.measure(100, paint, 300f)!!
                assertEquals("0%", empty.text)
                assertEquals("74%", partial.text)
                assertEquals("100%", full.text)
                assertEquals(0f, empty.fill.width(), .001f)
                assertEquals(full.fill.width() * .74f, partial.fill.width(), .001f)
                assertEquals(full.body, partial.body)
                assertEquals(full.terminal, partial.terminal)
                assertNull(ReaderBatteryGauge.measure(null, paint, 300f))
                assertNull(ReaderBatteryGauge.measure(-1, paint, 300f))
                assertNull(ReaderBatteryGauge.measure(101, paint, 300f))
                val narrow = ReaderBatteryGauge.measure(100, paint, 64f)!!
                assertEquals(64f, narrow.width, .001f)
                assertTrue(narrow.scale < 1f)
                assertEquals(full.fill.width(), narrow.fill.width(), .001f)

                fun draw(percent: Int?) {
                    image.eraseColor(Color.TRANSPARENT)
                    val canvas = Canvas(image)
                    val saveCount = canvas.saveCount
                    ReaderBatteryGauge.draw(canvas, percent, 24f, 76f, paint, 300f)
                    assertEquals(saveCount, canvas.saveCount)
                }
                fun sample(x: Float, y: Float) = image.getPixel((24f + x).toInt(), (76f + y).toInt())
                paint.textAlign = Paint.Align.LEFT
                draw(null)
                assertTrue((0 until image.height).all { y -> (0 until image.width).all { x -> image.getPixel(x, y) == Color.TRANSPARENT } })
                draw(0)
                assertEquals(Color.TRANSPARENT, sample(full.fill.centerX(), full.fill.centerY()))
                assertTrue("Even an empty battery retains its terminal", Color.alpha(sample(empty.terminal.centerX(), empty.terminal.centerY())) > 180)
                draw(74)
                val innerY = full.fill.centerY()
                assertEquals(color, sample(full.fill.left + full.fill.width() * .40f, innerY))
                assertEquals(Color.TRANSPARENT, sample(full.fill.left + full.fill.width() * .90f, innerY))
                draw(100)
                assertEquals(color, sample(full.fill.left + full.fill.width() * .90f, innerY))

                for (alignment in listOf(Paint.Align.LEFT, Paint.Align.CENTER, Paint.Align.RIGHT)) {
                    image.eraseColor(Color.TRANSPARENT)
                    paint.textAlign = alignment
                    val anchor = 180f
                    ReaderBatteryGauge.draw(Canvas(image), 74, anchor, 76f, paint, 130f)
                    val measured = ReaderBatteryGauge.measure(74, paint, 130f)!!
                    val leading = when (alignment) {
                        Paint.Align.LEFT -> anchor
                        Paint.Align.CENTER -> anchor - measured.width / 2f
                        else -> anchor - measured.width
                    }
                    var left = image.width
                    var right = -1
                    var captionInk = 0
                    for (y in 0 until image.height) for (x in 0 until image.width) {
                        if (Color.alpha(image.getPixel(x, y)) > 16) {
                            left = minOf(left, x); right = maxOf(right, x)
                            if (x >= leading + measured.textX * measured.scale) captionInk++
                        }
                    }
                    assertTrue("Group leading edge must use complete icon and percentage: $alignment", abs(left - leading) <= 2f)
                    assertTrue(right <= leading + measured.width + 1f)
                    assertTrue("The actual native percentage caption must be legible", captionInk > 20)
                }
            }
        } finally { image.recycle() }
    }

    @Test fun batteryMetadataUsesIdenticalNativePixelsInVectorSnapshotAndSettledOverlay() {
        val context = RuntimeEnvironment.getApplication()
        val page = LaidOutPage(0, "", 0, 1, 0, 0, emptyList(), emptyList(), emptyList(), emptyList(), 0f)
        val w = 480; val h = 620; val top = 102f; val bottom = 84f; val padding = 36f
        for (dark in listOf(false, true)) {
            val config = ReaderTypographyConfig(appAppearanceDark = dark,
                headerOffsetDp = if (dark) -9 else 0, footerOffsetDp = if (dark) 5 else 0,
                headerLeft = HeaderSlot.BATTERY, headerRight = HeaderSlot.BATTERY,
                footerLeft = FooterSlot.BATTERY, footerCenter = FooterSlot.BATTERY, footerRight = FooterSlot.BATTERY)
            fun snapshot(value: Int?, live: Boolean = false) = PageSheetRenderer.renderPageToBitmap(
                w, h, top, bottom, 0f, padding, page, "", 0f, "", "", config, emptyMap(), context, 3f, 3f,
                liveMetadataOverlay = live, batteryPercent = value)
            val unknown = snapshot(null)
            val static = snapshot(74)
            val settled = snapshot(74, live = true)
            val vector = snapshot(null)
            try {
                assertTrue("Unknown/live snapshots have no fabricated battery", unknown.sameAs(settled))
                assertFalse("Known battery values actually draw on native metadata slots", unknown.sameAs(static))
                PageSheetRenderer.drawLiveMetadata(Canvas(settled), w.toFloat(), h.toFloat(), top, bottom, padding,
                    "", 74, config, 3f, 3f)
                val vectorCanvas = Canvas(vector)
                PageSheetRenderer.drawHeaderMetadata(vectorCanvas, w.toFloat(), top, padding,
                    "", "", "", 74, config, 3f, 3f)
                PageSheetRenderer.drawFooterMetadata(vectorCanvas, w.toFloat(), h.toFloat(), bottom, padding,
                    "", 0f, "", "", 74, config, 3f, 3f)
                assertTrue("Settled overlay exactly matches the static snapshot (dark=$dark)", static.sameAs(settled))
                assertTrue("Vector metadata uses the exact same icon/text geometry (dark=$dark)", static.sameAs(vector))
            } finally { unknown.recycle(); static.recycle(); settled.recycle(); vector.recycle() }
        }
    }

    @Test fun customPhotoContrastFollowsBothResolvedAppAppearancesWithoutChangingStoredImage() {
        val bright = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val dark = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val page = Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888)
        try {
            val saved = ReaderTypographyConfig(customBgImagePath = "local-fixture.jpg",
                customBgDarkMode = true, customBgScrimAlpha = .28f)
            val actualDark = saved.copy(appAppearanceDark = true)
            val actualLight = saved.copy(appAppearanceDark = false)
            assertTrue(actualDark.effectiveIsDark)
            assertFalse(actualLight.effectiveIsDark)
            assertEquals(.82f, actualDark.effectiveCustomBgScrimAlpha, .001f)
            assertEquals(.82f, actualLight.effectiveCustomBgScrimAlpha, .001f)
            ReaderBackgroundDrawer.drawBackground(Canvas(page), 80f, 100f, actualDark, bright, 1f)
            assertTrue("A bright photo remains a dark reading surface", Color.red(page.getPixel(40, 50)) < 80)
            ReaderBackgroundDrawer.drawBackground(Canvas(page), 80f, 100f, actualLight, dark, 1f)
            assertTrue("The previous dark photo remains a light reading surface in app Light",
                Color.red(page.getPixel(40, 50)) > 185)
            assertEquals("local-fixture.jpg", actualLight.customBgImagePath)
            assertEquals(.28f, actualLight.customBgScrimAlpha, .001f)
            assertEquals(.28f, saved.copy(appAppearanceDark = null).effectiveCustomBgScrimAlpha, .001f)
        } finally {
            bright.recycle(); dark.recycle(); page.recycle()
        }
    }

    @Test fun realEpubTrackingChangesNativeGlyphPlacementWithoutBreakingUtf16Anchors() {
        val context = RuntimeEnvironment.getApplication()
        val source = File.createTempFile("spacing_reader_", ".epub", context.cacheDir)
        try {
            val short = "甲乙ABC，。短句🙂e\u0301"
            val paragraph = "书页之间，有光。「中文」与 English、ABC 相遇。🙂e\u0301 汲取文字。".repeat(92)
            ZipOutputStream(source.outputStream()).use { zip ->
                fun entry(name: String, text: String) {
                    zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
                }
                entry("mimetype", "application/epub+zip")
                entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>""")
                entry("content.opf", """<package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>真实字距</dc:title></metadata><manifest><item id="one" href="one.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="one"/></spine></package>""")
                entry("one.xhtml", "<html><body><h1>字距测试</h1><p>$short</p><p>$paragraph</p></body></html>")
            }
            val doc = EpubParser.parseDocument(source.name, source).getOrThrow()
            val chapter = doc.chapters.first()
            val normal = ReaderTypographyConfig()
            val tracked = normal.copy(letterSpacingEm = .20f)
            fun layout(width: Float, height: Float, config: ReaderTypographyConfig) =
                PageLayoutEngine.paginateChapter(doc.bookId, chapter, width, height, 3f, 3f, config, context, 72f)

            val baseWide = layout(1800f, 1200f, normal)
            val trackedWide = layout(1800f, 1200f, tracked)
            val normalShort = baseWide.flatMap { it.lines }.first { it.text.startsWith("甲乙ABC") }
            val trackedPage = trackedWide.first { p -> p.lines.any { it.text.startsWith("甲乙ABC") } }
            val spacedShort = trackedPage.lines.first { it.text.startsWith("甲乙ABC") }
            val trackingPx = normal.fontSizeSp * 3f * .20f
            fun gap(line: com.readingtogether.reader.reader.engine.LaidOutLine, i: Int) =
                line.charSlotXs[i + 1] - line.charSlotXs[i]
            assertEquals("CJK glyphs are moved by the requested measured em spacing", trackingPx,
                gap(spacedShort, 0) - gap(normalShort, 0), .15f)
            val latin = spacedShort.text.indexOf("ABC")
            assertEquals("Latin interletter tracking is real rather than a page transform", trackingPx,
                gap(spacedShort, latin) - gap(normalShort, latin), .15f)
            assertEquals(normalShort.charAdvances[0], spacedShort.charAdvances[0], .01f)
            val punctuation = spacedShort.text.indexOf("，。")
            assertTrue(punctuation >= 0)
            assertEquals("Consecutive optically compressed punctuation retains reduced tracking", trackingPx * .5f,
                gap(spacedShort, punctuation) - gap(normalShort, punctuation), .15f)
            assertEquals(normalShort.charXs[punctuation] - normalShort.charSlotXs[punctuation],
                spacedShort.charXs[punctuation] - spacedShort.charSlotXs[punctuation], .05f)

            val emoji = spacedShort.text.indexOf("🙂")
            assertTrue(emoji >= 0)
            assertEquals(emoji + 2, spacedShort.glyphEndAt(emoji))
            assertEquals(0, spacedShort.glyphEndAt(emoji + 1))
            assertEquals(spacedShort.charSlotXs[emoji], spacedShort.charSlotXs[emoji + 1], .001f)
            val actualHit = PageLayoutEngine.hitTestChar(trackedPage,
                spacedShort.charSlotXs[emoji] + spacedShort.charAdvances[emoji] / 2f,
                (spacedShort.topY + spacedShort.bottomY) / 2f)!!
            assertEquals(spacedShort.charStartOffset + emoji, actualHit.charOffset)
            assertEquals(actualHit.charOffset + 2, actualHit.charEndOffset)
            assertEquals("🙂", chapter.canonicalPlainText().substring(actualHit.charOffset, actualHit.charEndOffset))
            val completeEmojiRect = PageLayoutEngine.computeRangeRects(trackedPage, actualHit.charOffset, actualHit.charEndOffset).single().rect
            val secondUnitRect = PageLayoutEngine.computeRangeRects(trackedPage, actualHit.charOffset + 1, actualHit.charEndOffset).single().rect
            assertEquals(completeEmojiRect, secondUnitRect)
            assertEquals(actualHit.charOffset to actualHit.charEndOffset,
                PageLayoutEngine.glyphClusterRange(trackedPage, actualHit.charOffset + 1))
            val composed = spacedShort.text.indexOf("e\u0301")
            assertTrue(composed >= 0)
            assertEquals(composed + 2, spacedShort.glyphEndAt(composed))

            val narrow = layout(740f, 650f, normal)
            val spacedNarrow = layout(740f, 650f, tracked)
            assertTrue("Tracking must alter actual line wrapping, not just ink paint",
                spacedNarrow.flatMap { it.lines }.size > narrow.flatMap { it.lines }.size)
            assertTrue(narrow.size > 3 && spacedNarrow.size > 3)
            for (pages in listOf(narrow, spacedNarrow)) {
                pages.filter { it.lines.isNotEmpty() }.forEach { page ->
                    assertEquals(page.lines.first().charStartOffset, page.startCharOffset)
                    assertEquals(page.lines.last().charEndOffset, page.endCharOffset)
                    assertTrue(page.endCharOffset > page.startCharOffset)
                    assertEquals(page.pageIndexInChapter, PageLayoutEngine.pageForAnchor(pages, page.startCharOffset))
                }
                pages.zipWithNext().forEach { (previous, next) ->
                    assertTrue("Wrapped single-paragraph page ranges are monotonic and exclusive",
                        previous.endCharOffset <= next.startCharOffset)
                    assertEquals(next.pageIndexInChapter, PageLayoutEngine.pageForAnchor(pages, previous.endCharOffset))
                }
                assertEquals(pages.lastIndex, PageLayoutEngine.pageForAnchor(pages, chapter.totalChars))
            }
            val readingAnchor = narrow[narrow.size / 2].startCharOffset
            val reflowPage = spacedNarrow[PageLayoutEngine.pageForAnchor(spacedNarrow, readingAnchor)]
            assertTrue(readingAnchor in reflowPage.startCharOffset until reflowPage.endCharOffset)
            assertTrue("Most native justified Chinese lines reach their real right margin",
                spacedNarrow.flatMap { it.lines }.any { line ->
                    line.kind == LineKind.BODY && line.charSlotXs.size > 10 &&
                        abs(line.charSlotXs.last() + line.charAdvances.last() - (72f + 740f)) < 1.5f
                })
            val actualBitmap = PageSheetRenderer.renderPageToBitmap(1900, 1500, 102f, 84f, 42f, 72f,
                trackedPage, doc.title, 20f, "1/2", "12:00", tracked, emptyMap(), context, 3f, 3f)
            try {
                var ink = 0
                for (y in 150 until 1250 step 5) for (x in 80 until 1780 step 5) {
                    val color = actualBitmap.getPixel(x, y)
                    if (Color.red(color) < 120 && Color.green(color) < 120 && Color.blue(color) < 120) ink++
                }
                assertTrue("Actually rendered tracked glyphs remain visible on native bitmap", ink > 30)
            } finally { actualBitmap.recycle() }
        } finally {
            PageLayoutEngine.clearCache()
            source.delete()
        }
    }

    @Test fun importedEpubPaginatesAndRendersActualInkAtVivoViewport() {
        val context = RuntimeEnvironment.getApplication()
        val source = File.createTempFile("native_reader_", ".epub", context.cacheDir)
        try {
            ZipOutputStream(source.outputStream()).use { zip ->
                fun entry(name: String, text: String) {
                    zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
                }
                entry("mimetype", "application/epub+zip")
                entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>""")
                entry("content.opf", """<package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Native EPUB</dc:title></metadata><manifest><item id="one" href="one.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="one"/></spine></package>""")
                entry("one.xhtml", "<html><body><h1>Reading test</h1><blockquote><p>引言：书页的灯。</p></blockquote>" +
                    """<p>行内<sup><small id="ret"><a href="#filepos1">[1]</a></small></sup>注释</p>
                    <p id="filepos1"><a href="#ret">[1]</a>气泡正文</p>""" +
                    (1..45).joinToString("") { "<p>纸上有字，也有光。A book is open, paragraph $it.</p>" } + "</body></html>")
            }
            val doc = EpubParser.parseDocument(source.name, source).getOrThrow()
            val chapter = doc.chapters.first()
            val config = ReaderTypographyConfig()
            var cancellationChecks = 0
            try {
                PageLayoutEngine.paginateChapter(doc.bookId, chapter, 936f, 1900f, 3f, 3f, config, context, 72f,
                    checkCancelled = { if (++cancellationChecks >= 5) throw CancellationException("superseded") })
                fail("A superseded native layout must abort before publication")
            } catch (expected: CancellationException) {
                assertEquals(5, cancellationChecks)
            }
            assertNull(PageLayoutEngine.getCachedPages(doc.bookId, chapter.index, 936f, 1900f, config, 3f, 3f, 72f))
            val pages = PageLayoutEngine.paginateChapter(doc.bookId, chapter, 936f, 1900f, 3f, 3f, config, context, 72f)
            val badge = pages.flatMap { it.footnotes }.single()
            assertEquals("气泡正文", badge.content)
            assertTrue(badge.hitRect.contains(badge.centerX, badge.centerY))
            assertTrue("Actual text must paginate to multiple pages", pages.size > 1)
            val estimatedBytes = PageLayoutEngine.retainedLayoutBytes(pages)
            assertTrue("Glyph coordinate arrays and text must contribute to retained-byte estimate",
                estimatedBytes >= pages.sumOf { page -> page.lines.sumOf { 4L * it.charXs.size + 4L * it.charAdvances.size + 2L * it.text.length } })
            assertSame(pages, PageLayoutEngine.getCachedPages(doc.bookId, chapter.index, 936f, 1900f, config, 3f, 3f, 72f))
            val first = pages.first()
            assertTrue(first.lines.isNotEmpty())
            assertTrue("The configured citation font must still lay out quote blocks", first.lines.any { it.kind == LineKind.QUOTE })
            assertTrue(first.endCharOffset > first.startCharOffset)
            val bitmap: Bitmap = PageSheetRenderer.renderPageToBitmap(1080, 2200, 102f, 84f, 42f, 72f,
                first, doc.title, 10f, "1 /${pages.size}", "12:00", config, emptyMap(), context, 3f, 3f)
            try {
                assertEquals(1080, bitmap.width)
                assertEquals(2200, bitmap.height)
                // Sample interior pixels, excluding header/footer and decorative title bar.
                var inkPixels = 0
                for (y in 200 until 1800 step 7) {
                    for (x in 120 until 950 step 7) {
                        val pixel = bitmap.getPixel(x, y)
                        if (android.graphics.Color.red(pixel) < 130 &&
                            android.graphics.Color.green(pixel) < 130 &&
                            android.graphics.Color.blue(pixel) < 130) inkPixels++
                    }
                }
                assertTrue("Page bitmap must contain actual dark glyph pixels, not a blank surface", inkPixels > 25)
            } finally { bitmap.recycle() }
            PageLayoutEngine.clearCache()
            assertNull(PageLayoutEngine.getCachedPages(doc.bookId, chapter.index, 936f, 1900f, config, 3f, 3f, 72f))
        } finally {
            PageLayoutEngine.clearCache()
            source.delete()
        }
    }
}
