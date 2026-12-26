package com.readingtogether.reader.reader.parser

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class EpubFootnoteTest {
    @Test fun nestedCalibreReferencesKeepTheirTargetsAndContentsLinksStayPlain() {
        val file = File.createTempFile("footnote", ".epub")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                fun entry(name: String, body: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(body.toByteArray())
                    zip.closeEntry()
                }
                entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="book.opf"/></rootfiles></container>""")
                entry("book.opf", """<package><metadata/><manifest>
                    <item id="a" href="a.html" media-type="application/xhtml+xml"/>
                    <item id="b" href="b.html" media-type="application/xhtml+xml"/>
                    </manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
                entry("a.html", """<body><p>目录 Contents</p><ol><li><a href="b.html#filepos1">第一部</a></li></ol>
                    <p>原文<sup><small id="filepos2"><a href="#filepos3"><span>[1]</span></a></small></sup>。</p>
                    <p id="filepos3"><a href="#filepos2">[1]</a><span>注脚内容。</span></p>
                    <p>跨页<sup><a href="b.html#filepos3">2</a></sup>。</p>
                    <p>正文<sup class="suptext"><a id="fhzs1" href="a.html#zhushi1">〔1〕</a></sup>下文</p>
                    <p class="note">注释</p>
                    <p class="note1"><a id="zhushi1" href="a.html#fhzs1">〔1〕</a>　编号后面的内容。</p>
                    <p>缺失<sup><a href="missing.html#filepos3">3</a></sup>。</p></body>""")
                entry("b.html", """<body><p id="filepos1">第一部</p><aside role="doc-footnote" id="filepos3">另一条。</aside></body>""")
            }
            val doc = EpubParser.parseDocument("sample", file).getOrThrow()
            val paragraphs = doc.chapters.flatMap { it.blocks }.filterIsInstance<ReaderBlock.Paragraph>()
            assertEquals(listOf("注脚内容。", "另一条。", "编号后面的内容。"), paragraphs.flatMap { it.footnotes }.map { it.content })
            for (p in paragraphs) for (n in p.footnotes) assertEquals(FOOTNOTE_PLACEHOLDER_CHAR, p.text[n.charOffset])
            assertTrue(paragraphs.any { it.text == "第一部" && it.footnotes.isEmpty() })
            assertTrue(paragraphs.any { it.text == "缺失3。" })
            assertFalse(paragraphs.any { "编号后面" in it.text || it.text == "注释" })
            assertFalse(paragraphs.any { "注脚内容" in it.text })
        } finally {
            file.delete()
        }
    }
}
