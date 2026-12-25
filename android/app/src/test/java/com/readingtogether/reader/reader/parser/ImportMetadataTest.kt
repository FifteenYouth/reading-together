package com.readingtogether.reader.reader.parser

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ImportMetadataTest {
    @get:Rule val temp = TemporaryFolder()

    private fun epub(title: String, body: Boolean, wrapper: Boolean = false): File = temp.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { z ->
            fun entry(name: String, s: String) {
                z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray()); z.closeEntry()
            }
            entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="OPS/title.opf"/></rootfiles></container>""")
            entry("OPS/title.opf", """
                <package xmlns:dc="http://purl.org/dc/elements/1.1/">
                  <metadata><dc:title>$title</dc:title><dc:creator>甲</dc:creator><dc:creator>乙</dc:creator>
                  <dc:creator id="tr">译者丙</dc:creator><meta refines="#tr" property="role">trl</meta>
                  ${if (wrapper) "" else """<meta name="cover" content="j"/>"""}</metadata>
                  <manifest><item id="c" href="text.xhtml" media-type="application/xhtml+xml"/>
                    <item id="j" href="img/art.png" media-type="image/png"/>
                    <item id="front" href="pages/front.xhtml" media-type="application/xhtml+xml"/></manifest>
                  <spine><itemref idref="c"/></spine>
                  ${if (wrapper) """<guide><reference type="cover" href="pages/front.xhtml"/></guide>""" else ""}
                </package>
            """.trimIndent())
            entry("OPS/img/art.png", "fixture-image-payload")
            if (wrapper) entry("OPS/pages/front.xhtml", """<html><body><svg><image xlink:href="../img/art.png"/></svg></body></html>""")
            if (body) entry("OPS/text.xhtml", "<html><body><p>编码与排印测试。</p></body></html>")
        }
    }

    @Test fun epub2CoverCreatorsAndDisplayNameFallback() {
        val meta = EpubParser.inspectMeta(epub("", true), "原文件名").getOrThrow()
        assertEquals("原文件名", meta.title)
        assertEquals("甲 / 乙", meta.author)
        assertEquals("fixture-image-payload", meta.coverBytes!!.decodeToString())
        assertEquals(1, meta.chapterCount)
        // An actual title of "book" must not be mistaken for an internal staging filename.
        assertEquals("book", EpubParser.inspectMeta(epub("book", true), "错误的文件名").getOrThrow().title)
    }

    @Test fun epubGuideResolvesCoverPageAndKeepsTranslatorSeparateFromAuthors() {
        val meta = EpubParser.inspectMeta(epub("译本", true, wrapper = true)).getOrThrow()
        assertEquals("甲 / 乙", meta.author)
        assertEquals("译者丙", meta.translator)
        assertEquals("fixture-image-payload", meta.coverBytes!!.decodeToString())
    }

    @Test fun unreadableEpubRejectedInsteadOfCreatingAnEmptyShelfRow() {
        assertTrue(EpubParser.inspectMeta(epub("元数据而已", false)).isFailure)
    }

    @Test fun utf16MetadataAndUnknownAuthorFallback() {
        val file = temp.newFile()
        file.writeBytes(byteArrayOf(0xff.toByte(), 0xfe.toByte()) +
            "Title: House on a Hill\nAuthor: Alex\n\nChapter One\nA new sentence.".toByteArray(Charsets.UTF_16LE))
        val meta = TxtParser.inspectMeta(file, "plain").getOrThrow()
        assertEquals("House on a Hill", meta.title); assertEquals("Alex", meta.author)
        file.writeText("只有正文，不猜测作者。")
        val plain = TxtParser.inspectMeta(file, "我的书").getOrThrow()
        assertEquals("我的书", plain.title); assertEquals("未知作者", plain.author)
        assertNull(plain.coverBytes)
    }
}
