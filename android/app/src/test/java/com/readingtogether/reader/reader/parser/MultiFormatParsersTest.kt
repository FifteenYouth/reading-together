package com.readingtogether.reader.reader.parser

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MultiFormatParsersTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val tinyPngBytes: ByteArray = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
    )

    @Test
    fun markdownExtractsFrontMatterHierarchyCodeListAndFootnotes() {
        val md = temp.newFile("notes.md").apply {
            writeText(
                """
                ---
                title: 书海漫记
                author: 林清
                translator: 译者甲
                publisher: 纸页社
                description: 一份 Markdown 阅读测试样本。
                ---

                # 第一章 起点

                > 纸上有字，心中有光。
                > ——无名氏

                这是带脚注的正文[^1]，包含 **加粗** 与 [链接](https://example.com)。

                ## 第一节 代码与列表

                - [x] 支持多级目录
                - [ ] 保持文学质感
                1. 有序条目一

                ```kotlin
                fun greet() = println("hello")
                ```

                | 格式 | 类型 |
                | --- | --- |
                | MD | 流式 |

                [^1]: 脚注解释内容。
                """.trimIndent(),
                Charsets.UTF_8
            )
        }

        val meta = MarkdownParser.inspectMeta(md, "fallback").getOrThrow()
        assertEquals("书海漫记", meta.title)
        assertEquals("林清", meta.author)
        assertEquals("译者甲", meta.translator)
        assertEquals("纸页社", meta.publisher)
        assertEquals("MD", meta.format)
        assertEquals(2, meta.chapterCount)

        val doc = MarkdownParser.parseDocument("bk-md", meta.title, md).getOrThrow()
        assertEquals(DocumentRenderMode.FLOW, doc.renderMode)
        assertEquals(2, doc.chapters.size)
        assertEquals(0, doc.chapters[0].depth)
        assertEquals(1, doc.chapters[1].depth)

        val ch0 = doc.chapters[0]
        assertTrue(ch0.blocks.any { it is ReaderBlock.QuoteBlock })
        assertTrue(ch0.blocks.any { it is ReaderBlock.AttributionBlock })
        val fnPara = ch0.blocks.filterIsInstance<ReaderBlock.Paragraph>().first { it.footnotes.isNotEmpty() }
        assertEquals("脚注解释内容。", fnPara.footnotes.single().content)
        assertTrue(fnPara.text.contains("加粗"))
        assertFalse(fnPara.text.contains("**"))

        val ch1 = doc.chapters[1]
        assertTrue(ch1.blocks.any { it is ReaderBlock.ListItem && it.marker == "☑" })
        assertTrue(ch1.blocks.any { it is ReaderBlock.CodeBlock && it.code.contains("fun greet()") })
        assertTrue(ch1.canonicalPlainText().contains("fun greet()"))
    }

    @Test
    fun htmlSplitsChaptersExtractsMetadataAndFootnotes() {
        val html = temp.newFile("essay.html").apply {
            writeText(
                """
                <!doctype html>
                <html>
                <head>
                  <title>雨夜书话</title>
                  <meta name="author" content="周明" />
                  <meta name="description" content="一篇离线 HTML 随笔。" />
                </head>
                <body>
                  <h1>上篇</h1>
                  <p>窗外有雨声<sup><a href="#fn1">1</a></sup>。</p>
                  <blockquote><p>读书如见故人。</p></blockquote>
                  <h2>下篇</h2>
                  <ul><li>条理一</li><li>条理二</li></ul>
                  <aside epub:type="footnote" id="fn1">来自古诗意象。</aside>
                </body>
                </html>
                """.trimIndent()
            )
        }
        val meta = HtmlParser.inspectMeta(html, "fallback").getOrThrow()
        assertEquals("雨夜书话", meta.title)
        assertEquals("周明", meta.author)
        assertEquals("HTML", meta.format)
        assertEquals(2, meta.chapterCount)

        val doc = HtmlParser.parseDocument("bk-html", meta.title, html).getOrThrow()
        assertEquals(2, doc.chapters.size)
        val fnPara = doc.chapters[0].blocks.filterIsInstance<ReaderBlock.Paragraph>().first()
        assertEquals("来自古诗意象。", fnPara.footnotes.single().content)
        assertTrue(doc.chapters[1].blocks.any { it is ReaderBlock.ListItem })
    }

    @Test
    fun docxParsesCoreMetadataHeadingsFootnotesTableAndCoverImage() {
        val docx = temp.newFile("sample.docx")
        ZipOutputStream(docx.outputStream()).use { z ->
            fun addText(name: String, content: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(content.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            addText(
                "docProps/core.xml",
                """<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>山居手记</dc:title><dc:creator>顾远</dc:creator><dc:description>DOCX 完整解析样本。</dc:description></cp:coreProperties>"""
            )
            addText(
                "word/_rels/document.xml.rels",
                """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image1.png"/></Relationships>"""
            )
            addText(
                "word/footnotes.xml",
                """<w:footnotes xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:footnote w:id="2"><w:p><w:r><w:t>这是 DOCX 脚注说明。</w:t></w:r></w:p></w:footnote></w:footnotes>"""
            )
            addText(
                "word/document.xml",
                """
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <w:body>
                    <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>第一章 山雨</w:t></w:r></w:p>
                    <w:p><w:r><w:t>山中一夜雨</w:t><w:footnoteReference w:id="2"/></w:r></w:p>
                    <w:p><w:r><w:drawing><a:blip r:embed="rId1"/></w:drawing></w:r></w:p>
                    <w:p><w:pPr><w:pStyle w:val="Heading2"/></w:pPr><w:r><w:t>第二节 晨雾</w:t></w:r></w:p>
                    <w:tbl><w:tr><w:tc><w:p><w:r><w:t>时辰</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>天色</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
                  </w:body>
                </w:document>
                """.trimIndent()
            )
            z.putNextEntry(ZipEntry("word/media/image1.png"))
            z.write(tinyPngBytes)
            z.closeEntry()
        }

        val meta = DocxParser.inspectMeta(docx, "fallback").getOrThrow()
        assertEquals("山居手记", meta.title)
        assertEquals("顾远", meta.author)
        assertEquals("DOCX", meta.format)
        assertArrayEquals(tinyPngBytes, meta.coverBytes)
        assertEquals(2, meta.chapterCount)

        val doc = DocxParser.parseDocument("bk-docx", meta.title, docx).getOrThrow()
        assertEquals(2, doc.chapters.size)
        val p = doc.chapters[0].blocks.filterIsInstance<ReaderBlock.Paragraph>().first()
        assertEquals("这是 DOCX 脚注说明。", p.footnotes.single().content)
        assertTrue(doc.chapters[0].blocks.any { it is ReaderBlock.ImageBlock && it.zipEntryPath == "word/media/image1.png" })
        assertTrue(doc.chapters[1].blocks.any { it is ReaderBlock.CodeBlock && it.code.contains("时辰 ｜ 天色") })
    }

    @Test
    fun fb2AndFb2ZipParseMetadataCoverHierarchyNotesAndBinary() {
        val coverB64 = Base64.getEncoder().encodeToString(tinyPngBytes)
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
              <description>
                <title-info>
                  <author><first-name>列夫</first-name><last-name>托尔斯泰</last-name></author>
                  <translator><first-name>草婴</first-name></translator>
                  <book-title>雪原笔记</book-title>
                  <annotation><p>FB2 文学测试。</p></annotation>
                  <coverpage><image l:href="#cover.png"/></coverpage>
                </title-info>
                <publish-info><publisher>北国书局</publisher></publish-info>
              </description>
              <body>
                <section>
                  <title><p>第一卷</p></title>
                  <epigraph><p>白雪覆原野。</p><text-author>序诗</text-author></epigraph>
                  <section>
                    <title><p>第一章 风雪</p></title>
                    <p>远方传来铃声<a type="note" l:href="#n1">[1]</a>。</p>
                    <image l:href="#cover.png"/>
                  </section>
                </section>
              </body>
              <body name="notes">
                <section id="n1"><p>俄式马车铜铃。</p></section>
              </body>
              <binary id="cover.png" content-type="image/png">$coverB64</binary>
            </FictionBook>
        """.trimIndent()

        val fb2 = temp.newFile("snow.fb2").apply { writeText(xml, Charsets.UTF_8) }
        val meta = Fb2Parser.inspectMeta(fb2, "fallback").getOrThrow()
        assertEquals("雪原笔记", meta.title)
        assertEquals("列夫 托尔斯泰", meta.author)
        assertEquals("草婴", meta.translator)
        assertEquals("北国书局", meta.publisher)
        assertArrayEquals(tinyPngBytes, meta.coverBytes)

        val doc = Fb2Parser.parseDocument("bk-fb2", meta.title, fb2).getOrThrow()
        assertEquals(2, doc.chapters.size)
        assertEquals(0, doc.chapters[0].depth)
        assertEquals(1, doc.chapters[1].depth)
        val p = doc.chapters[1].blocks.filterIsInstance<ReaderBlock.Paragraph>().first()
        assertEquals("俄式马车铜铃。", p.footnotes.single().content)
        assertArrayEquals(tinyPngBytes, Fb2Parser.readEmbeddedBinary(fb2, "${Fb2Parser.BINARY_URI_PREFIX}cover.png"))

        // 验证 .fb2.zip 同样可读
        val fb2Zip = temp.newFile("snow.fb2.zip")
        ZipOutputStream(fb2Zip.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("snow.fb2"))
            z.write(xml.toByteArray(Charsets.UTF_8))
            z.closeEntry()
        }
        assertEquals("雪原笔记", Fb2Parser.inspectMeta(fb2Zip, "fallback").getOrThrow().title)
    }

    @Test
    fun mobiParsesLz77TextExthMetadataCoverAndRejectsDrm() {
        val html = "<html><body><h1>第一章 渡口</h1><p>河面起雾了，灯火在远岸闪烁。</p><img recindex=\"1\" alt=\"插画\"/></body></html>"
        val uncompressed = buildSyntheticMobi(
            title = "渡口灯火",
            author = "陈远",
            publisher = "南方印书馆",
            htmlBytes = html.toByteArray(Charsets.UTF_8),
            compression = 1,
            encryption = 0,
            coverBytes = tinyPngBytes
        )
        val mobiFile = temp.newFile("ferry.mobi").apply { writeBytes(uncompressed) }
        val meta = MobiAzw3Parser.inspectMeta(mobiFile, "fallback").getOrThrow()
        assertEquals("渡口灯火", meta.title)
        assertEquals("陈远", meta.author)
        assertEquals("南方印书馆", meta.publisher)
        assertEquals("MOBI", meta.format)
        assertArrayEquals(tinyPngBytes, meta.coverBytes)

        val doc = MobiAzw3Parser.parseDocument("bk-mobi", meta.title, mobiFile).getOrThrow()
        assertTrue(doc.chapters.first().canonicalPlainText().contains("河面起雾了"))
        val imgBlock = doc.chapters.first().blocks.filterIsInstance<ReaderBlock.ImageBlock>().single()
        assertArrayEquals(tinyPngBytes, MobiAzw3Parser.readImageRecord(mobiFile, imgBlock.zipEntryPath))

        // 验证 PalmDOC LZ77 解压器本身
        val compressedSample = byteArrayOf(
            'A'.code.toByte(), 'B'.code.toByte(), 'C'.code.toByte(), 'D'.code.toByte(),
            0x80.toByte(), 0x21.toByte() // distance=4, len=3+1=4 => 重复 ABCD
        )
        assertEquals("ABCDABCD", MobiAzw3Parser.decompressPalmDocLz77(compressedSample, compressedSample.size).toString(Charsets.UTF_8))

        // 验证 DRM 加密文件会被明确拒绝
        val drmBytes = buildSyntheticMobi(
            title = "加密书",
            author = "未知",
            publisher = "Test",
            htmlBytes = html.toByteArray(Charsets.UTF_8),
            compression = 1,
            encryption = 2,
            coverBytes = null
        )
        val drmFile = temp.newFile("locked.azw3").apply { writeBytes(drmBytes) }
        val err = MobiAzw3Parser.inspectMeta(drmFile, "locked").exceptionOrNull()
        assertNotNull(err)
        assertTrue(err!!.message.orEmpty().contains("DRM"))
    }

    @Test
    fun rtfDecodesChineseCodePageUnicodeAndInfoMetadata() {
        val gbkWord = "墨香".toByteArray(charset("GB18030"))
            .joinToString("") { "\\'%02x".format(it.toInt() and 0xFF) }
        val rtfContent = """{\rtf1\ansi\ansicpg936\uc1{\info{\title \u31179? \u22812?}{\author \u26446? \u30333?}}{\fonttbl{\f0 SimSun;}}第一章 夜读\par 书房里有$gbkWord 与微光。\par}"""
        val rtfFile = temp.newFile("night.rtf").apply { writeText(rtfContent, Charsets.ISO_8859_1) }
        val meta = RtfParser.inspectMeta(rtfFile, "fallback").getOrThrow()
        assertEquals("RTF", meta.format)
        assertTrue(meta.title.contains("秋"))
        assertTrue(meta.author.contains("李"))
        val doc = RtfParser.parseDocument("bk-rtf", meta.title, rtfFile).getOrThrow()
        val bodyText = doc.chapters.joinToString("\n") { it.canonicalPlainText() }
        assertTrue(bodyText.contains("墨香"))
    }

    @Test
    fun pdfValidatesStructureExtractsMetadataOutlinesAndRejectsTruncatedOrEncrypted() {
        val validPdf = temp.newFile("valid.pdf").apply { writeBytes(buildSyntheticPdf(pageCount = 2)) }
        val meta = PdfDocumentParser.inspectMeta(validPdf, "fallback").getOrThrow()
        assertEquals("PDF", meta.format)
        assertEquals("Sample PDF", meta.title)
        assertEquals("Alice", meta.author)
        assertEquals(2, meta.chapterCount)
        assertEquals("2 页", meta.wordCountText)

        val doc = PdfDocumentParser.parseDocument("bk-pdf", meta.title, validPdf).getOrThrow()
        assertEquals(DocumentRenderMode.FIXED_PDF, doc.renderMode)
        assertEquals(2, doc.totalPageCount)
        assertTrue(doc.tocNodes.any { it.title == "Intro" && it.chapterIndex == 0 })

        // 截断文件必须失败（与既有 PrivateShelfImportTest 断言完全一致）
        val truncated = temp.newFile("broken.pdf").apply { writeBytes("%PDF-1.7".toByteArray()) }
        assertTrue(PdfDocumentParser.inspectMeta(truncated, "broken").isFailure)

        // 加密 PDF 必须给出明确错误
        val encrypted = temp.newFile("encrypted.pdf").apply {
            writeText("%PDF-1.7\n1 0 obj << /Type /Pages /Count 1 >> endobj\ntrailer << /Encrypt 9 0 R >>\n%%EOF")
        }
        val encErr = PdfDocumentParser.inspectMeta(encrypted, "encrypted").exceptionOrNull()
        assertNotNull(encErr)
        assertTrue(encErr!!.message.orEmpty().contains("加密"))
    }

    @Test fun pdfInfoInMiddleStillSuppliesTheShelfTitle() {
        val file = temp.newFile("metadata.pdf")
        val padding = " ".repeat(150_000)
        file.writeText(buildSyntheticPdf(2).toString(Charsets.ISO_8859_1)
            .replace("9 0 obj", padding + "9 0 obj").replace("trailer", padding + "trailer"))
        assertEquals("Sample PDF", PdfDocumentParser.inspectMeta(file, "fallback").getOrThrow().title)
    }

    @Test fun pdfReaderDefersNamedBookmarksUntilNavigation() {
        val file = temp.newFile("textbook.pdf")
        file.writeText(buildSyntheticPdf(2).toString(Charsets.ISO_8859_1).replace("trailer", """
            12 0 obj <</Title(Section)/Parent 11 0 R/A<</S/GoTo/D(section.1.1)>>>> endobj
            13 0 obj <</Names[(section.1.1)14 0 R]>> endobj
            14 0 obj [4 0 R/XYZ 40 65 null] endobj
            trailer"""))
        val reader = PdfDocumentParser.openForReading("book", "Test", file)
        assertEquals(2, reader.totalPageCount)
        assertTrue(reader.tocNodes.isEmpty())
        val nav = PdfDocumentParser.withOutline(reader)
        assertEquals(listOf("Intro", "Section"), nav.tocNodes.map { it.title })
        assertEquals(1, nav.tocNodes.last().chapterIndex)
        assertEquals(1, nav.tocNodes.last().depth)
    }

    @Test(timeout = 5000)
    fun pdfWithImageAcrossScanBoundaryDoesNotSearchPixelsForObjectIds() {
        // The old 2 MiB tail sample starts inside image pixels. An unanchored
        // object regex retried the whole remaining digit run at every offset.
        val file = temp.newFile("scan-boundary.pdf")
        val header = buildSyntheticPdf(2).toString(Charsets.ISO_8859_1)
        val chunk = 2 * 1024 * 1024
        file.outputStream().buffered().use { out ->
            val front = header.substringBefore("trailer").padEnd(chunk, ' ')
            out.write(front.toByteArray())
            out.write("12 0 obj\n<< /Length 4200000 >>\nstream\n".toByteArray())
            out.write(ByteArray(4_200_000) { '3'.code.toByte() })
            out.write("\nendstream\nendobj\ntrailer".toByteArray())
            out.write(header.substringAfter("trailer").toByteArray())
        }
        assertEquals("Sample PDF", PdfDocumentParser.inspectMeta(file, "fallback").getOrThrow().title)
        val doc = PdfDocumentParser.parseDocument("scan", "", file).getOrThrow()
        assertEquals(2, doc.totalPageCount)
        assertEquals("Intro", doc.tocNodes.single().title)
    }

    @Test
    fun comicCbzSortsNaturallyReadsComicInfoAndBuildsChapterToc() {
        val cbz = temp.newFile("manga.cbz")
        ZipOutputStream(cbz.outputStream()).use { z ->
            fun add(name: String, bytes: ByteArray) {
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
            add(
                "ComicInfo.xml",
                "<ComicInfo><Series>星海旅人</Series><Title>第一卷</Title><Writer>佐藤</Writer><Publisher>星光社</Publisher><Summary>太空漫画。</Summary></ComicInfo>"
                    .toByteArray(Charsets.UTF_8)
            )
            add("__MACOSX/._junk.png", tinyPngBytes)
            add("Ch10/page1.png", tinyPngBytes)
            add("Ch2/page10.png", tinyPngBytes)
            add("Ch2/page2.png", tinyPngBytes)
        }

        val meta = ComicArchiveParser.inspectMeta(cbz, "fallback").getOrThrow()
        assertEquals("CBZ", meta.format)
        assertEquals("星海旅人 · 第一卷", meta.title)
        assertEquals("佐藤", meta.author)
        assertEquals("星光社", meta.publisher)
        assertEquals(3, meta.chapterCount)
        assertArrayEquals(tinyPngBytes, meta.coverBytes)

        val doc = ComicArchiveParser.parseDocument("bk-cbz", meta.title, cbz).getOrThrow()
        assertEquals(DocumentRenderMode.COMIC, doc.renderMode)
        assertEquals(
            listOf("Ch2/page2.png", "Ch2/page10.png", "Ch10/page1.png"),
            doc.comicPages.map { it.zipEntryPath }
        )
        assertEquals(listOf("Ch2", "Ch10"), doc.tocNodes.map { it.title })
        assertEquals(listOf(0, 2), doc.tocNodes.map { it.chapterIndex })
    }

    @Test
    fun formatRegistryDetectsAllSupportedFormatsAndRejectsUnknown() {
        assertEquals(BookFormat.EPUB, BookFormatRegistry.detectFormat("a.epub", null))
        assertEquals(BookFormat.TXT, BookFormatRegistry.detectFormat("a.txt", null))
        assertEquals(BookFormat.MD, BookFormatRegistry.detectFormat("notes.markdown", null))
        assertEquals(BookFormat.PDF, BookFormatRegistry.detectFormat("paper.pdf", null))
        assertEquals(BookFormat.MOBI, BookFormatRegistry.detectFormat("book.mobi", null))
        assertEquals(BookFormat.AZW3, BookFormatRegistry.detectFormat("book.azw3", null))
        assertEquals(BookFormat.DOCX, BookFormatRegistry.detectFormat("report.docx", null))
        assertEquals(BookFormat.FB2, BookFormatRegistry.detectFormat("novel.fb2.zip", null))
        assertEquals(BookFormat.HTML, BookFormatRegistry.detectFormat("page.xhtml", null))
        assertEquals(BookFormat.RTF, BookFormatRegistry.detectFormat("doc.rtf", null))
        assertEquals(BookFormat.CBZ, BookFormatRegistry.detectFormat("vol1.cbz", null))
        assertEquals(BookFormat.PDF, BookFormatRegistry.detectFormat("opaque", "application/pdf"))
        assertFalse(BookFormatRegistry.PICKER_MIME_TYPES.contains("*/*"))

        val unsupported = runCatching { BookFormatRegistry.detectFormat("movie.mp4", "video/mp4") }
        assertTrue(unsupported.isFailure)
    }

    @Test
    fun huffDictionaryDecodesCompressedAzw3AndRejectsZeroLengthCodes() {
        val huff = ByteBuffer.allocate(24 + 1024 + 256).apply {
            put("HUFF".toByteArray())
            putInt(24)
            putInt(24)
            putInt(24 + 1024)
            position(24)
            repeat(256) { putInt(0xff88) }
        }.array()
        val phrase = "<p>压缩正文</p>".toByteArray()
        val cdic = ByteBuffer.allocate(20 + phrase.size).apply {
            put("CDIC".toByteArray())
            putInt(16)
            putInt(1)
            putInt(1)
            putShort(2)
            putShort((0x8000 or phrase.size).toShort())
            put(phrase)
        }.array()
        val file = temp.newFile("compressed.azw3")
        fun writeBook() = file.writeBytes(buildSyntheticMobi(
            "样书", "作者", "出版", byteArrayOf(-1), 17480, 0, null, listOf(huff, cdic)
        ))
        writeBook()
        val doc = MobiAzw3Parser.parseDocument("azw", "样书", file).getOrThrow()
        assertEquals("AZW3", doc.format)
        assertTrue(doc.chapters.any { it.canonicalPlainText().contains("压缩正文") })
        ByteBuffer.wrap(huff).putInt(24 + 255 * 4, 0)
        writeBook()
        assertTrue(MobiAzw3Parser.parseDocument("azw", "样书", file).isFailure)
    }

    @Test
    fun markdownImagesStayWithinBookDirectory() {
        val dir = temp.newFolder("edition")
        File(dir, "inside.png").writeBytes(tinyPngBytes)
        temp.newFile("outside.png").writeBytes(tinyPngBytes)
        val file = File(dir, "sample.md").apply {
            writeText("# 标题\n\n![可见](inside.png)\n\n![越界](../outside.png)")
        }
        val doc = MarkdownParser.parseDocument("md", "标题", file).getOrThrow()
        val images = doc.chapters.flatMap { it.blocks }.filterIsInstance<ReaderBlock.ImageBlock>()
        assertEquals("inside.png", images.single().zipEntryPath)
    }

    @Test
    fun pickerExposesAllDeclaredMimesButRejectsUnknownArchives() {
        for (format in BookFormat.entries) {
            assertTrue(BookFormatRegistry.PICKER_MIME_TYPES.toSet().containsAll(format.acceptedMimes))
        }
        assertTrue("application/zip" in BookFormatRegistry.PICKER_MIME_TYPES)
        assertEquals(BookFormat.FB2, BookFormatRegistry.detectFormat("book.fb2.zip", "application/zip"))
        assertTrue(runCatching { BookFormatRegistry.detectFormat("other.zip", "application/zip") }.isFailure)
    }

    @Test fun mobiGuideAndBoldHeadingsDoNotMakeTheBookTitleChapterOne() {
        val html = """<html><body><p><b>目录</b></p>
            <p><a filepos="0000123">第一章</a></p><p><a filepos="0000456">第二章</a></p>
            <mbp:pagebreak/><p align="center"><font size="7"><b>第一章</b></font></p><p>第一段</p>
            <mbp:pagebreak/><p align="center"><b>　第二章</b></p><p>第二段</p></body></html>"""
        val file = temp.newFile("chapter.mobi")
        file.writeBytes(buildSyntheticMobi("样书", "作者", "社", html.toByteArray(), 1, 0, null))
        val doc = MobiAzw3Parser.parseDocument("sample", "样书", file).getOrThrow()
        assertEquals("样书", doc.title)
        assertEquals(listOf("第一章", "第二章"), doc.tocNodes.map { it.title })
        assertEquals(1, doc.chapters.last().blocks.filterIsInstance<ReaderBlock.ChapterTitle>().size)
    }

    @Test fun imageLedMobiUsesComicPagesInMarkupOrder() {
        val file = temp.newFile("album.mobi")
        val html = """<body><p><img recindex="00002"/></p><mbp:pagebreak/>
            <p><img recindex="00001"/></p><img src="kindle:embed:0003?mime=image/png"/></body>"""
        file.writeBytes(buildSyntheticMobi("图册", "作者", "社", html.toByteArray(), 1, 0, tinyPngBytes,
            extraImages = listOf(tinyPngBytes, tinyPngBytes)))
        val doc = MobiAzw3Parser.parseDocument("album", "图册", file).getOrThrow()
        assertEquals(DocumentRenderMode.COMIC, doc.renderMode)
        assertEquals(listOf("mobi-img://3", "mobi-img://2", "mobi-img://4"), doc.comicPages.map { it.zipEntryPath })
        assertEquals(3, MobiAzw3Parser.inspectMeta(file, "图册").getOrThrow().chapterCount)
        assertArrayEquals(tinyPngBytes, MobiAzw3Parser.readImageRecord(file, doc.comicPages.last().zipEntryPath))
    }

    private fun buildSyntheticMobi(
        title: String,
        author: String,
        publisher: String,
        htmlBytes: ByteArray,
        compression: Int,
        encryption: Int,
        coverBytes: ByteArray?,
        huffRecords: List<ByteArray> = emptyList(),
        extraImages: List<ByteArray> = emptyList()
    ): ByteArray {
        val fullNameBytes = title.toByteArray(Charsets.UTF_8)
        val exthOut = ByteArrayOutputStream()
        fun addExth(type: Int, payload: ByteArray) {
            val hdr = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putInt(type).putInt(8 + payload.size).array()
            exthOut.write(hdr)
            exthOut.write(payload)
        }
        addExth(100, author.toByteArray(Charsets.UTF_8))
        addExth(101, publisher.toByteArray(Charsets.UTF_8))
        addExth(503, title.toByteArray(Charsets.UTF_8))
        if (coverBytes != null) {
            addExth(201, ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(0).array())
        }
        val exthBody = exthOut.toByteArray()
        val exthCount = if (coverBytes != null) 4 else 3
        val exthBlock = ByteBuffer.allocate(12 + exthBody.size).order(ByteOrder.BIG_ENDIAN).apply {
            put("EXTH".toByteArray(Charsets.ISO_8859_1))
            putInt(12 + exthBody.size)
            putInt(exthCount)
            put(exthBody)
        }.array()

        val mobiHeaderLen = 232
        val fullNameOffset = 16 + mobiHeaderLen + exthBlock.size
        val rec0 = ByteBuffer.allocate(fullNameOffset + fullNameBytes.size + 2).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(compression.toShort()) // 0: compression
            putShort(0) // 2: unused
            putInt(htmlBytes.size) // 4: text length
            putShort(1) // 8: text record count
            putShort(4096) // 10: max record size
            putShort(encryption.toShort()) // 12: encryption
            putShort(0) // 14: unknown
            put("MOBI".toByteArray(Charsets.ISO_8859_1)) // 16
            putInt(mobiHeaderLen) // 20
            putInt(2) // 24: mobi type
            putInt(65001) // 28: UTF-8
            putInt(1) // 32: unique id
            putInt(6) // 36: version
            position(84)
            putInt(fullNameOffset) // 84: full name offset
            putInt(fullNameBytes.size) // 88: full name length
            position(108)
            putInt(if (coverBytes != null) 2 else -1) // 108: first image index
            if (huffRecords.isNotEmpty()) {
                putInt(2)
                putInt(huffRecords.size)
            }
            position(128)
            putInt(0x40) // 128: EXTH flags
            position(16 + mobiHeaderLen)
            put(exthBlock)
            put(fullNameBytes)
        }.array()

        val records = mutableListOf(rec0, htmlBytes)
        records.addAll(huffRecords)
        if (coverBytes != null) records.add(coverBytes)
        records.addAll(extraImages)

        val pdbHeaderLen = 78 + records.size * 8
        val out = ByteArrayOutputStream()
        val pdb = ByteArray(78)
        System.arraycopy("BOOKMOBI".toByteArray(Charsets.ISO_8859_1), 0, pdb, 60, 8)
        pdb[76] = ((records.size shr 8) and 0xFF).toByte()
        pdb[77] = (records.size and 0xFF).toByte()
        out.write(pdb)

        var offset = pdbHeaderLen
        for (idx in records.indices) {
            val entry = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putInt(offset).putInt(idx).array()
            out.write(entry)
            offset += records[idx].size
        }
        records.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun buildSyntheticPdf(pageCount: Int): ByteArray {
        val sb = StringBuilder()
        sb.append("%PDF-1.4\n")
        sb.append("1 0 obj << /Type /Catalog /Pages 2 0 R /Outlines 10 0 R >> endobj\n")
        val kids = (0 until pageCount).joinToString(" ") { "${3 + it} 0 R" }
        sb.append("2 0 obj << /Type /Pages /Kids [$kids] /Count $pageCount >> endobj\n")
        for (i in 0 until pageCount) {
            sb.append("${3 + i} 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] >> endobj\n")
        }
        sb.append("8 0 obj << /Title (Outline title) >> endobj\n")
        sb.append("9 0 obj << /Title (Sample PDF) /Author (Alice) >> endobj\n")
        sb.append("10 0 obj << /Type /Outlines /First 11 0 R /Last 11 0 R >> endobj\n")
        sb.append("11 0 obj << /Title (Intro) /Parent 10 0 R /Dest [3 0 R /Fit] >> endobj\n")
        sb.append("trailer << /Root 1 0 R /Info 9 0 R >>\n")
        sb.append("%%EOF\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }
}
