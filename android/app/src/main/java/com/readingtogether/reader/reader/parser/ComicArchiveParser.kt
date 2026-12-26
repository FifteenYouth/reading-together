package com.readingtogether.reader.reader.parser

import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

/**
 * 纯 Kotlin 漫画/画册压缩包解析器（CBZ）：
 * - 支持 JPG / JPEG / PNG / WebP / BMP 图片，自动排除 `__MACOSX` 与隐藏文件
 * - 自然排序算法（`ch2/page2.jpg` 排在 `ch2/page10.jpg` 与 `ch10/page1.jpg` 之前）
 * - 自动解析标准 `ComicInfo.xml` 元数据（Title / Series / Writer / Publisher / Summary）
 * - 按压缩包内子目录自动生成分话目录，提取第一张有效图片作为高清封面
 */
object ComicArchiveParser : BookFormatParser {

    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.CBZ)

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")

    private data class ComicInfoMeta(
        val title: String? = null,
        val writer: String? = null,
        val publisher: String? = null,
        val summary: String? = null
    )

    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> = runCatching {
        ZipFile(file).use { zip ->
            val pages = collectSortedImageEntries(zip)
            require(pages.isNotEmpty()) { "CBZ 漫画包中未找到有效图片页面" }
            val comicInfo = parseComicInfo(zip)
            val coverBytes = EpubParser.readEntryBytes(zip, pages.first().zipEntryPath)
            val title = comicInfo.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val author = comicInfo.writer?.takeIf { it.isNotBlank() } ?: "未知作者"
            val publisher = comicInfo.publisher?.takeIf { it.isNotBlank() } ?: "CBZ 漫画"
            val intro = comicInfo.summary?.takeIf { it.isNotBlank() }
                ?: "漫画画册，共 ${pages.size} 页，支持条漫滚动、日漫右翻与左翻模式。"
            ImportedBookMeta(
                title = title,
                author = author,
                publisher = publisher,
                intro = intro,
                wordCountText = "${pages.size} 页",
                chapterCount = pages.size,
                format = BookFormat.CBZ.code,
                coverBytes = coverBytes
            )
        }
    }

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> = runCatching {
        ZipFile(file).use { zip ->
            val pages = collectSortedImageEntries(zip)
            require(pages.isNotEmpty()) { "CBZ 漫画包中未找到有效图片页面" }
            val comicInfo = parseComicInfo(zip)
            val finalTitle = title.ifBlank { comicInfo.title ?: file.nameWithoutExtension }
            val finalAuthor = comicInfo.writer?.takeIf { it.isNotBlank() } ?: "未知作者"

            comicDocument(bookId, finalTitle, finalAuthor, pages, file.absolutePath, BookFormat.CBZ.code)
        }
    }

    internal fun comicDocument(
        bookId: String, finalTitle: String, finalAuthor: String, pages: List<ComicPageRef>, path: String, format: String
    ): ReaderDocument {
        val chapters = pages.map { p ->
            val label = if (p.chapterTitle.isNotBlank()) "${p.chapterTitle} · P${p.pageIndex + 1}" else "第 ${p.pageIndex + 1} 页"
            ParsedChapter(
                index = p.pageIndex,
                title = label,
                blocks = listOf(ReaderBlock.ImageBlock(zipEntryPath = p.zipEntryPath, caption = label)),
                totalChars = 1,
                depth = 0
            )
        }
        val toc = buildComicToc(pages)
        return ReaderDocument(
            bookId = bookId,
            title = finalTitle,
            author = finalAuthor,
            chapters = chapters,
            epubFilePath = if (format == BookFormat.CBZ.code) path else null,
            tocNodes = toc,
            format = format,
            renderMode = DocumentRenderMode.COMIC,
            sourceFilePath = path,
            totalPageCount = pages.size,
            comicPages = pages
        )
    }

    private fun collectSortedImageEntries(zip: ZipFile): List<ComicPageRef> {
        val names = mutableListOf<String>()
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            if (e.isDirectory) continue
            val name = e.name
            if (name.startsWith("__MACOSX/") || name.contains("/._") || name.substringAfterLast('/').startsWith(".")) continue
            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext in IMAGE_EXTENSIONS && e.size > 0L) {
                names.add(name)
            }
        }
        names.sortWith(NaturalOrderComparator)
        return names.mapIndexed { idx, entryPath ->
            val folder = entryPath.substringBeforeLast('/', "").substringAfterLast('/')
            ComicPageRef(
                pageIndex = idx,
                zipEntryPath = entryPath,
                chapterTitle = folder
            )
        }
    }

    private fun buildComicToc(pages: List<ComicPageRef>): List<TocNode> {
        val distinctFolders = pages.map { it.chapterTitle }.filter { it.isNotBlank() }.distinct()
        if (distinctFolders.size >= 2) {
            val nodes = mutableListOf<TocNode>()
            var lastFolder: String? = null
            for (p in pages) {
                val f = p.chapterTitle.ifBlank { "正文" }
                if (f != lastFolder) {
                    nodes.add(TocNode(title = f, chapterIndex = p.pageIndex, depth = 0))
                    lastFolder = f
                }
            }
            return nodes
        }
        if (pages.size <= 30) {
            return pages.map { TocNode("第 ${it.pageIndex + 1} 页", it.pageIndex, depth = 0) }
        }
        val out = mutableListOf<TocNode>()
        var start = 0
        while (start < pages.size) {
            val end = minOf(start + 20, pages.size)
            out.add(TocNode("第 ${start + 1}–$end 页", start, depth = 0))
            start = end
        }
        return out
    }

    private fun parseComicInfo(zip: ZipFile): ComicInfoMeta {
        val entry = zip.entries().asSequence().firstOrNull {
            !it.isDirectory && it.name.substringAfterLast('/').equals("ComicInfo.xml", ignoreCase = true)
        } ?: return ComicInfoMeta()
        val bytes = EpubParser.readEntryBytes(zip, entry.name) ?: return ComicInfoMeta()
        val doc = Jsoup.parse(bytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
        val series = doc.selectFirst("Series")?.text()?.trim().orEmpty()
        val title = doc.selectFirst("Title")?.text()?.trim().orEmpty()
        val number = doc.selectFirst("Number")?.text()?.trim().orEmpty()
        val combinedTitle = when {
            title.isNotEmpty() && series.isNotEmpty() && !title.equals(series, true) -> "$series · $title"
            title.isNotEmpty() -> title
            series.isNotEmpty() && number.isNotEmpty() -> "$series #$number"
            series.isNotEmpty() -> series
            else -> null
        }
        val writer = doc.selectFirst("Writer")?.text()?.trim().orEmpty()
            .ifBlank { doc.selectFirst("Penciller")?.text()?.trim().orEmpty() }
        val publisher = doc.selectFirst("Publisher")?.text()?.trim().orEmpty()
        val summary = doc.selectFirst("Summary")?.text()?.trim().orEmpty()
        return ComicInfoMeta(
            title = combinedTitle,
            writer = writer.takeIf { it.isNotEmpty() },
            publisher = publisher.takeIf { it.isNotEmpty() },
            summary = summary.takeIf { it.isNotEmpty() }
        )
    }

    /**
     * 自然排序比较器：按数字块数值大小比较（如 page2 < page10，Vol.2 < Vol.10）。
     */
    internal object NaturalOrderComparator : Comparator<String> {
        override fun compare(a: String, b: String): Int {
            var ia = 0
            var ib = 0
            val la = a.length
            val lb = b.length
            while (ia < la && ib < lb) {
                val ca = a[ia]
                val cb = b[ib]
                if (ca.isDigit() && cb.isDigit()) {
                    var za = ia
                    while (za < la && a[za] == '0') za++
                    var ea = za
                    while (ea < la && a[ea].isDigit()) ea++

                    var zb = ib
                    while (zb < lb && b[zb] == '0') zb++
                    var eb = zb
                    while (eb < lb && b[eb].isDigit()) eb++

                    val lenA = ea - za
                    val lenB = eb - zb
                    if (lenA != lenB) return lenA - lenB
                    for (k in 0 until lenA) {
                        val diff = a[za + k] - b[zb + k]
                        if (diff != 0) return diff
                    }
                    // 数值相等时比较原始前导零长度保证稳定排序
                    val rawLenA = ea - ia
                    val rawLenB = eb - ib
                    if (rawLenA != rawLenB) return rawLenA - rawLenB
                    ia = ea
                    ib = eb
                } else {
                    val diff = ca.lowercaseChar() - cb.lowercaseChar()
                    if (diff != 0) return diff
                    ia++
                    ib++
                }
            }
            return (la - ia) - (lb - ib)
        }
    }
}
