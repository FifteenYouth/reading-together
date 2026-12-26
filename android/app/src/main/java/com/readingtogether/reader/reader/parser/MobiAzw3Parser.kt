package com.readingtogether.reader.reader.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.Locale

/**
 * 纯 Kotlin MOBI / AZW3 (KF8) / PRC 解析器（零外部依赖）：
 * - 完整解析 PalmDB (PDB) 记录表与 MOBI / EXTH 头部
 * - 自动识别并拒绝 DRM 加密文件（明确告知用户，不伪造正文）
 * - 支持三种压缩模式：无压缩 (1)、PalmDOC LZ77 (2)、HUFF/CDIC 哈夫曼压缩 (17480)
 * - 自动检测复合 MOBI6 + KF8 (AZW3) 容器（EXTH 121 边界），优先解码高质量 KF8 正文
 * - 提取 EXTH 书名、作者、出版社、简介与真实封面，内嵌图通过 `mobi-img://<recordIndex>` 按需读取
 */
object MobiAzw3Parser : BookFormatParser {

    override val supportedFormats: Set<BookFormat> = setOf(BookFormat.MOBI, BookFormat.AZW3)
    const val IMAGE_URI_PREFIX = "mobi-img://"

    private data class RecordEntry(val offset: Long, val length: Int)

    private data class MobiHeader(
        val headerRecordIndex: Int,
        val compression: Int,
        val textRecordCount: Int,
        val encryptionType: Int,
        val encoding: Charset,
        val mobiVersion: Int,
        val firstImageIndex: Int,
        val huffRecordOffset: Int,
        val huffRecordCount: Int,
        val extraFlags: Int,
        val fullName: String,
        val exthTitle: String?,
        val exthAuthor: String?,
        val exthPublisher: String?,
        val exthDescription: String?,
        val coverOffset: Int?,
        val thumbOffset: Int?,
        val kf8Boundary: Int?
    )

    override fun inspectMeta(file: File, fallbackTitle: String): Result<ImportedBookMeta> = runCatching {
        val fmt = BookFormat.fromFileName(file.name)?.takeIf { it in supportedFormats } ?: BookFormat.MOBI
        RandomAccessFile(file, "r").use { raf ->
            val records = readPdbRecords(raf)
            val primary = parseMobiHeader(raf, records, 0)
            check(primary.encryptionType == 0) { "此 ${fmt.code} 文件受 DRM 加密保护，暂无法阅读" }

            // 若是复合 AZW3/KF8，读取 KF8 头合并元数据与正文
            val active = resolveActiveHeader(raf, records, primary)
            check(active.encryptionType == 0) { "此 ${fmt.code} 文件受 DRM 加密保护，暂无法阅读" }

            val html = decompressTextStream(raf, records, active)
            require(html.isNotBlank()) { "未能从 ${fmt.code} 中提取正文" }

            val title = active.exthTitle ?: primary.exthTitle
                ?: active.fullName.takeIf { it.isNotBlank() }
                ?: primary.fullName.takeIf { it.isNotBlank() }
                ?: fallbackTitle
            val author = active.exthAuthor ?: primary.exthAuthor ?: "未知作者"
            val publisher = active.exthPublisher ?: primary.exthPublisher ?: "${fmt.code} 电子书"
            val description = cleanHtmlFragment(active.exthDescription ?: primary.exthDescription)

            val doc = buildReaderDocument(
                bookId = "inspect",
                title = title,
                author = author,
                html = html,
                activeHeader = active,
                primaryHeader = primary,
                totalRecords = records.size,
                sourceFilePath = file.absolutePath,
                formatCode = fmt.code
            )
            val coverBytes = extractCoverBytes(raf, records, active, primary)
            val totalChars = doc.chapters.sumOf { it.totalChars }
            val firstPara = doc.chapters.asSequence()
                .flatMap { it.blocks.asSequence() }
                .filterIsInstance<ReaderBlock.Paragraph>()
                .map { it.text }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()

            ImportedBookMeta(
                title = title,
                author = author,
                publisher = publisher,
                intro = description.ifBlank { firstPara.take(120).ifBlank { "${fmt.code} 电子书，共 ${doc.chapters.size} 节。" } },
                wordCountText = if (doc.renderMode == DocumentRenderMode.COMIC) "${doc.totalPageCount} 页" else EpubParser.formatWordCount(totalChars),
                chapterCount = doc.chapters.size.coerceAtLeast(1),
                format = fmt.code,
                coverBytes = coverBytes
            )
        }
    }

    override fun parseDocument(bookId: String, title: String, file: File): Result<ReaderDocument> = runCatching {
        val fmt = BookFormat.fromFileName(file.name)?.takeIf { it in supportedFormats } ?: BookFormat.MOBI
        RandomAccessFile(file, "r").use { raf ->
            val records = readPdbRecords(raf)
            val primary = parseMobiHeader(raf, records, 0)
            check(primary.encryptionType == 0) { "此 ${fmt.code} 文件受 DRM 加密保护，暂无法阅读" }
            val active = resolveActiveHeader(raf, records, primary)
            check(active.encryptionType == 0) { "此 ${fmt.code} 文件受 DRM 加密保护，暂无法阅读" }

            val html = decompressTextStream(raf, records, active)
            require(html.isNotBlank()) { "未能从 ${fmt.code} 中提取正文" }

            val resolvedTitle = title.ifBlank {
                active.exthTitle ?: primary.exthTitle ?: active.fullName.ifBlank { file.nameWithoutExtension }
            }
            val author = active.exthAuthor ?: primary.exthAuthor ?: "未知作者"
            buildReaderDocument(
                bookId = bookId,
                title = resolvedTitle,
                author = author,
                html = html,
                activeHeader = active,
                primaryHeader = primary,
                totalRecords = records.size,
                sourceFilePath = file.absolutePath,
                formatCode = fmt.code
            )
        }
    }

    /**
     * 按需直接读取指定 PalmDB 图片记录，零中间磁盘解包。
     */
    fun readImageRecord(file: File, uriOrIndex: String): ByteArray? = runCatching {
        val idx = uriOrIndex.removePrefix(IMAGE_URI_PREFIX).toIntOrNull() ?: return null
        RandomAccessFile(file, "r").use { raf ->
            val records = readPdbRecords(raf)
            if (idx !in records.indices) return null
            val data = readRecord(raf, records[idx])
            if (looksLikeImage(data)) data else null
        }
    }.getOrNull()

    private fun buildReaderDocument(
        bookId: String,
        title: String,
        author: String,
        html: String,
        activeHeader: MobiHeader,
        primaryHeader: MobiHeader,
        totalRecords: Int,
        sourceFilePath: String,
        formatCode: String
    ): ReaderDocument {
        val firstImgBase = when {
            activeHeader.firstImageIndex in 1 until totalRecords -> activeHeader.firstImageIndex
            primaryHeader.firstImageIndex in 1 until totalRecords -> primaryHeader.firstImageIndex
            else -> -1
        }
        val jsoupDoc = Jsoup.parse(html, "", Parser.htmlParser())
        val body = jsoupDoc.body()
        val embed = Regex("""kindle:embed:([0-9a-v]+)""", RegexOption.IGNORE_CASE)
        fun imageIndex(img: Element): Int? {
            if (firstImgBase < 0) return null
            val rel = img.attr("recindex").trim().toIntOrNull()
                ?: embed.find(img.attr("src").ifBlank { img.attr("xlink:href").ifBlank { img.attr("href") } })
                    ?.groupValues?.get(1)?.toIntOrNull(32) ?: return null
            if (rel !in 1..(totalRecords - firstImgBase)) return null
            return firstImgBase + rel - 1
        }

        // Preserve markup order (not PalmDB resource order), including repeated pages.
        val images = body.select("img, image").mapNotNull(::imageIndex)
        val textLength = body.text().count { !it.isWhitespace() }
        if (images.size >= 2 && images.distinct().size >= 2 &&
            (textLength <= 24 || (images.size >= 4 && textLength <= images.size * 18))) {
            val pages = images.mapIndexed { index, record -> ComicPageRef(index, "$IMAGE_URI_PREFIX$record") }
            return ComicArchiveParser.comicDocument(bookId, title, author, pages, sourceFilePath, formatCode)
        }

        // MOBI6 often has a linked contents page, followed by centred bold
        // paragraphs rather than h1 elements. Don't promote the links themselves.
        val contents = body.select("a[filepos]").map { it.text().trim() }.filter { it.length in 1..64 }.toSet()
        val chapter = Regex("""第[零〇一二三四五六七八九十百千万两0-9０-９]+[章节回卷部篇集幕](?:[\s　：:·、].*)?""")
        var frontToc = false
        for (row in body.select("p")) {
            if (row.selectFirst("a, img, sup") != null || row.text().length > 64) continue
            val label = row.text().trim()
            val decorated = row.attr("align").equals("center", true) || row.selectFirst("b, strong, font[size]") != null
            if (!decorated) continue
            if (label == "目录" && contents.size >= 2) {
                frontToc = true
                row.tagName("h1")
            } else if (label in contents || chapter.matches(label)) {
                row.tagName("h1")
                val separator = row.previousElementSibling()?.takeIf { it.tagName() == "mbp:pagebreak" }
                val plate = separator?.previousElementSibling()
                if (plate != null && plate.text().isBlank() && plate.selectFirst("img") != null &&
                    plate.previousElementSibling()?.tagName() == "mbp:pagebreak") {
                    // A frontispiece between page breaks belongs with the chapter, not a new section.
                    plate.previousElementSibling()?.remove()
                    row.after(plate)
                }
                separator?.remove()
            }
        }
        val doc = HtmlParser.parseHtmlDocument(
            bookId = bookId, doc = jsoupDoc, fallbackTitle = title, sourceFilePath = sourceFilePath,
            formatCode = formatCode, explicitAuthor = author,
            imageResolver = { img ->
                imageIndex(img)?.let { ReaderBlock.ImageBlock("$IMAGE_URI_PREFIX$it", caption = img.attr("alt").trim()) }
            }
        )
        // Keep front matter addressable at its original index for existing bookmarks.
        val toc = if (frontToc) doc.tocNodes.filterNot { it.title == "目录" } else doc.tocNodes
        return doc.copy(title = title, tocNodes = toc.ifEmpty { doc.tocNodes })
    }

    private fun readPdbRecords(raf: RandomAccessFile): List<RecordEntry> {
        val fileLen = raf.length()
        require(fileLen >= 96L) { "MOBI/AZW3 文件过小或已损坏" }
        val header = ByteArray(78)
        raf.seek(0)
        raf.readFully(header)

        val ident = String(header, 60, 8, Charsets.ISO_8859_1)
        require(ident == "BOOKMOBI" || ident == "TEXtREAd") {
            "缺少 BOOKMOBI / TEXtREAd 标识，不是有效的 MOBI/AZW3 文件"
        }

        val numRecords = ((header[76].toInt() and 0xFF) shl 8) or (header[77].toInt() and 0xFF)
        require(numRecords in 2..200_000) { "PalmDB 记录数量异常" }
        require(78L + numRecords.toLong() * 8L <= fileLen) { "PalmDB 记录索引表被截断" }

        val offsets = LongArray(numRecords)
        val tableBytes = ByteArray(numRecords * 8)
        raf.readFully(tableBytes)
        val bb = ByteBuffer.wrap(tableBytes).order(ByteOrder.BIG_ENDIAN)
        for (i in 0 until numRecords) {
            offsets[i] = bb.int.toLong() and 0xFFFFFFFFL
            bb.int // attributes + uniqueId
        }

        val list = ArrayList<RecordEntry>(numRecords)
        for (i in 0 until numRecords) {
            val start = offsets[i]
            val end = if (i + 1 < numRecords) offsets[i + 1] else fileLen
            require(start in 0..fileLen && end >= start) { "PalmDB 记录偏移无效" }
            list.add(RecordEntry(start, (end - start).coerceAtMost(32L * 1024L * 1024L).toInt()))
        }
        return list
    }

    private fun readRecord(raf: RandomAccessFile, entry: RecordEntry): ByteArray {
        if (entry.length <= 0) return ByteArray(0)
        val buf = ByteArray(entry.length)
        raf.seek(entry.offset)
        raf.readFully(buf)
        return buf
    }

    private fun parseMobiHeader(raf: RandomAccessFile, records: List<RecordEntry>, headerRecordIdx: Int): MobiHeader {
        val rec0 = readRecord(raf, records[headerRecordIdx])
        require(rec0.size >= 16) { "PalmDOC 头部不完整" }
        val bb = ByteBuffer.wrap(rec0).order(ByteOrder.BIG_ENDIAN)
        val compression = bb.getShort(0).toInt() and 0xFFFF
        val textRecordCount = bb.getShort(8).toInt() and 0xFFFF
        val encryptionType = bb.getShort(12).toInt() and 0xFFFF

        val hasMobi = rec0.size >= 24 && String(rec0, 16, 4, Charsets.ISO_8859_1) == "MOBI"
        if (!hasMobi) {
            return MobiHeader(
                headerRecordIndex = headerRecordIdx,
                compression = compression,
                textRecordCount = textRecordCount,
                encryptionType = encryptionType,
                encoding = Charsets.UTF_8,
                mobiVersion = 0,
                firstImageIndex = -1,
                huffRecordOffset = -1,
                huffRecordCount = 0,
                extraFlags = 0,
                fullName = "",
                exthTitle = null,
                exthAuthor = null,
                exthPublisher = null,
                exthDescription = null,
                coverOffset = null,
                thumbOffset = null,
                kf8Boundary = null
            )
        }

        val mobiHeaderLen = bb.getInt(20)
        val textEncodingCode = if (rec0.size >= 32) bb.getInt(28) else 65001
        val encoding = if (textEncodingCode == 1252) Charset.forName("windows-1252") else Charsets.UTF_8
        val mobiVersion = if (rec0.size >= 40) bb.getInt(36) else 0
        val fullNameOffset = if (rec0.size >= 88) bb.getInt(84) else 0
        val fullNameLen = if (rec0.size >= 92) bb.getInt(88) else 0
        val firstImageIndex = if (rec0.size >= 112) bb.getInt(108) else -1
        val huffRecordOffset = if (rec0.size >= 116) bb.getInt(112) else -1
        val huffRecordCount = if (rec0.size >= 120) bb.getInt(116) else 0
        val exthFlags = if (rec0.size >= 132) bb.getInt(128) else 0
        val extraFlags = if (mobiHeaderLen >= 228 && rec0.size >= 244) bb.getShort(242).toInt() and 0xFFFF else 0

        val fullName = if (fullNameOffset > 0 && fullNameLen > 0 && fullNameOffset + fullNameLen <= rec0.size) {
            String(rec0, fullNameOffset, fullNameLen, encoding).trim()
        } else ""

        var exthTitle: String? = null
        var exthAuthor: String? = null
        var exthPublisher: String? = null
        var exthDescription: String? = null
        var coverOffset: Int? = null
        var thumbOffset: Int? = null
        var kf8Boundary: Int? = null

        if ((exthFlags and 0x40) != 0) {
            val exthStart = 16 + mobiHeaderLen
            if (exthStart + 12 <= rec0.size && String(rec0, exthStart, 4, Charsets.ISO_8859_1) == "EXTH") {
                val exthCount = bb.getInt(exthStart + 8)
                var pos = exthStart + 12
                val authors = mutableListOf<String>()
                for (i in 0 until exthCount.coerceAtMost(256)) {
                    if (pos + 8 > rec0.size) break
                    val type = bb.getInt(pos)
                    val len = bb.getInt(pos + 4)
                    if (len < 8 || pos + len > rec0.size) break
                    val dataStart = pos + 8
                    val dataLen = len - 8
                    when (type) {
                        100 -> String(rec0, dataStart, dataLen, encoding).trim().takeIf { it.isNotEmpty() }?.let { authors.add(it) }
                        101 -> exthPublisher = String(rec0, dataStart, dataLen, encoding).trim().takeIf { it.isNotEmpty() }
                        103 -> exthDescription = String(rec0, dataStart, dataLen, encoding).trim().takeIf { it.isNotEmpty() }
                        121 -> if (dataLen == 4) {
                            val boundary = bb.getInt(dataStart)
                            if (boundary in 1 until records.size) kf8Boundary = boundary
                        }
                        201 -> if (dataLen == 4) {
                            val v = bb.getInt(dataStart)
                            if (v >= 0) coverOffset = v
                        }
                        202 -> if (dataLen == 4) {
                            val v = bb.getInt(dataStart)
                            if (v >= 0) thumbOffset = v
                        }
                        503 -> exthTitle = String(rec0, dataStart, dataLen, encoding).trim().takeIf { it.isNotEmpty() }
                    }
                    pos += len
                }
                if (authors.isNotEmpty()) exthAuthor = authors.distinct().joinToString(" / ")
            }
        }

        return MobiHeader(
            headerRecordIndex = headerRecordIdx,
            compression = compression,
            textRecordCount = textRecordCount,
            encryptionType = encryptionType,
            encoding = encoding,
            mobiVersion = mobiVersion,
            firstImageIndex = firstImageIndex,
            huffRecordOffset = huffRecordOffset,
            huffRecordCount = huffRecordCount,
            extraFlags = extraFlags,
            fullName = fullName,
            exthTitle = exthTitle,
            exthAuthor = exthAuthor,
            exthPublisher = exthPublisher,
            exthDescription = exthDescription,
            coverOffset = coverOffset,
            thumbOffset = thumbOffset,
            kf8Boundary = kf8Boundary
        )
    }

    private fun resolveActiveHeader(raf: RandomAccessFile, records: List<RecordEntry>, primary: MobiHeader): MobiHeader {
        val boundary = primary.kf8Boundary ?: return primary
        if (boundary !in 1 until records.size) return primary
        return runCatching {
            val candidate = parseMobiHeader(raf, records, boundary)
            if (candidate.textRecordCount > 0 && candidate.mobiVersion >= 8) candidate else primary
        }.getOrDefault(primary)
    }

    private fun extractCoverBytes(
        raf: RandomAccessFile,
        records: List<RecordEntry>,
        active: MobiHeader,
        primary: MobiHeader
    ): ByteArray? {
        val base = when {
            active.firstImageIndex in 1 until records.size -> active.firstImageIndex
            primary.firstImageIndex in 1 until records.size -> primary.firstImageIndex
            else -> return null
        }
        val offsets = listOfNotNull(active.coverOffset, primary.coverOffset, active.thumbOffset, primary.thumbOffset, 0)
        for (rel in offsets) {
            val idx = base + rel
            if (idx in records.indices) {
                val bytes = readRecord(raf, records[idx])
                if (looksLikeImage(bytes)) return bytes
            }
        }
        return null
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        // JPEG
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) return true
        // PNG
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) return true
        // GIF
        if (bytes[0] == 0x47.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x46.toByte()) return true
        // WEBP
        if (bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() && bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte()) return true
        return false
    }

    private fun decompressTextStream(raf: RandomAccessFile, records: List<RecordEntry>, header: MobiHeader): String {
        val startRec = header.headerRecordIndex + 1
        val endRec = minOf(records.size - 1, startRec + header.textRecordCount - 1)
        require(startRec <= endRec) { "MOBI/AZW3 缺少正文记录" }

        val huffDecoder = if (header.compression == 17480) {
            buildHuffCdicDecoder(raf, records, header)
        } else null

        val out = ByteArrayOutputStream(minOf(header.textRecordCount * 4096, 8 * 1024 * 1024))
        val maxTextBytes = 48 * 1024 * 1024

        for (i in startRec..endRec) {
            val rawRec = readRecord(raf, records[i])
            val trimmedLen = computeTrimmedRecordLength(rawRec, header.extraFlags)
            if (trimmedLen <= 0) continue
            val chunk = when (header.compression) {
                1 -> rawRec.copyOf(trimmedLen)
                2 -> decompressPalmDocLz77(rawRec, trimmedLen)
                17480 -> huffDecoder!!.unpack(rawRec, trimmedLen)
                else -> throw IllegalArgumentException("不支持的 MOBI 压缩算法：${header.compression}")
            }
            require(out.size() + chunk.size <= maxTextBytes) { "MOBI/AZW3 解压后的正文体积超出上限" }
            out.write(chunk)
        }
        return out.toByteArray().toString(header.encoding)
    }

    /**
     * 剥离每条正文记录尾部的多字节重叠 / 附加索引字节（extraFlags bit 0..15）。
     */
    private fun computeTrimmedRecordLength(data: ByteArray, extraFlags: Int): Int {
        var end = data.size
        var flags = extraFlags shr 1
        while (flags != 0 && end > 0) {
            if ((flags and 1) != 0) {
                val trailSize = readTrailingVariableSize(data, end)
                if (trailSize <= 0 || trailSize > end) break
                end -= trailSize
            }
            flags = flags shr 1
        }
        if ((extraFlags and 1) != 0 && end > 0) {
            val overlap = (data[end - 1].toInt() and 0x03) + 1
            if (overlap <= end) end -= overlap
        }
        return end
    }

    private fun readTrailingVariableSize(data: ByteArray, end: Int): Int {
        var value = 0
        var shift = 0
        var pos = end - 1
        val minPos = (end - 4).coerceAtLeast(0)
        while (pos >= minPos) {
            val b = data[pos].toInt() and 0xFF
            value = value or ((b and 0x7F) shl shift)
            shift += 7
            if ((b and 0x80) != 0) return value
            pos--
        }
        return value
    }

    internal fun decompressPalmDocLz77(src: ByteArray, length: Int): ByteArray {
        val out = ByteArrayOutputStream(length * 2)
        var i = 0
        while (i < length) {
            val c = src[i++].toInt() and 0xFF
            when {
                c == 0 || c in 0x09..0x7F -> out.write(c)
                c in 0x01..0x08 -> {
                    val count = minOf(c, length - i)
                    out.write(src, i, count)
                    i += count
                }
                c >= 0xC0 -> {
                    out.write(' '.code)
                    out.write(c xor 0x80)
                }
                else -> {
                    if (i >= length) break
                    val next = src[i++].toInt() and 0xFF
                    val pair = ((c shl 8) or next)
                    val distance = (pair shr 3) and 0x07FF
                    val copyLen = (pair and 0x07) + 3
                    if (distance > 0) {
                        val current = out.toByteArray()
                        var srcPos = current.size - distance
                        if (srcPos >= 0) {
                            val ring = ByteArray(copyLen)
                            for (k in 0 until copyLen) {
                                val byteVal = if (srcPos < current.size) {
                                    current[srcPos]
                                } else {
                                    ring[srcPos - current.size]
                                }
                                ring[k] = byteVal
                                srcPos++
                            }
                            out.write(ring)
                        }
                    }
                }
            }
        }
        return out.toByteArray()
    }

    private class HuffCdicDecoder(
        private val dict1: IntArray,
        private val minCode: LongArray,
        private val maxCode: LongArray,
        private val dictionary: List<Pair<ByteArray, Boolean>>
    ) {
        fun unpack(data: ByteArray, length: Int): ByteArray {
            val out = ByteArrayOutputStream(length * 2)
            decodeSlice(data, 0, length, out, depth = 0)
            return out.toByteArray()
        }

        private fun decodeSlice(data: ByteArray, start: Int, len: Int, out: ByteArrayOutputStream, depth: Int) {
            require(depth < 32) { "HUFF/CDIC 嵌套层级过深" }
            var bitsLeft = len * 8
            var pos = start
            var x = readLongBe(data, pos, start + len)
            var n = 32
            while (bitsLeft > 0) {
                if (n <= 0) {
                    pos += 4
                    x = readLongBe(data, pos, start + len)
                    n += 32
                }
                val code = ((x ushr n) and 0xFFFFFFFFL)
                val entry = dict1[(code ushr 24).toInt() and 0xFF]
                var codeLen = entry and 0x1F
                require(codeLen > 0) { "HUFF 编码长度无效" }
                var maxC = (((entry ushr 8).toLong() + 1) shl (32 - codeLen)) - 1
                val isLeaf = (entry and 0x80) != 0
                if (!isLeaf) {
                    while (codeLen < 32 && code < minCode[codeLen]) codeLen++
                    maxC = maxCode[codeLen]
                }
                n -= codeLen
                bitsLeft -= codeLen
                if (bitsLeft < 0) break

                val r = ((maxC - code) ushr (32 - codeLen)).toInt()
                require(r in dictionary.indices) { "HUFF 词典索引无效" }
                val (slice, flag) = dictionary[r]
                if (flag) {
                    require(out.size() + slice.size <= 1024 * 1024) { "HUFF 单条正文记录过大" }
                    out.write(slice)
                } else {
                    decodeSlice(slice, 0, slice.size, out, depth + 1)
                }
            }
        }

        private fun readLongBe(data: ByteArray, pos: Int, end: Int): Long {
            var v = 0L
            for (k in 0 until 8) {
                v = (v shl 8) or (if (pos + k < end) (data[pos + k].toLong() and 0xFFL) else 0L)
            }
            return v
        }
    }

    private fun buildHuffCdicDecoder(raf: RandomAccessFile, records: List<RecordEntry>, header: MobiHeader): HuffCdicDecoder {
        require(header.huffRecordOffset in records.indices && header.huffRecordCount >= 2) {
            "缺少 HUFF/CDIC 哈夫曼压缩表"
        }
        val huff = readRecord(raf, records[header.huffRecordOffset])
        require(huff.size >= 24 && String(huff, 0, 4, Charsets.ISO_8859_1) == "HUFF") { "HUFF 表头损坏" }
        val hbb = ByteBuffer.wrap(huff).order(ByteOrder.BIG_ENDIAN)
        val off1 = hbb.getInt(8)
        val off2 = hbb.getInt(12)
        require(off1 + 256 * 4 <= huff.size && off2 + 64 * 4 <= huff.size) { "HUFF 表偏移越界" }

        val dict1 = IntArray(256)
        val codeBuf = ByteBuffer.wrap(huff, off1, 256 * 4).order(ByteOrder.BIG_ENDIAN)
        for (i in 0 until 256) dict1[i] = codeBuf.int

        val minCode = LongArray(33)
        val maxCode = LongArray(33)
        val dict2Buf = ByteBuffer.wrap(huff, off2, 64 * 4).order(ByteOrder.BIG_ENDIAN)
        for (i in 1..32) {
            val c1 = dict2Buf.int.toLong() and 0xFFFFFFFFL
            val c2 = dict2Buf.int.toLong() and 0xFFFFFFFFL
            minCode[i] = c1 shl (32 - i)
            maxCode[i] = ((c2 + 1L) shl (32 - i)) - 1L
        }

        val dictionary = mutableListOf<Pair<ByteArray, Boolean>>()
        for (idx in 1 until header.huffRecordCount) {
            val recIdx = header.huffRecordOffset + idx
            if (recIdx !in records.indices) break
            val cdic = readRecord(raf, records[recIdx])
            if (cdic.size < 16 || String(cdic, 0, 4, Charsets.ISO_8859_1) != "CDIC") continue
            val cbb = ByteBuffer.wrap(cdic).order(ByteOrder.BIG_ENDIAN)
            val phrases = cbb.getInt(8)
            val bits = cbb.getInt(12)
            val n = minOf(1 shl bits, phrases - dictionary.size)
            for (k in 0 until n) {
                val offPos = 16 + k * 2
                if (offPos + 2 > cdic.size) break
                val entryOff = 16 + (cbb.getShort(offPos).toInt() and 0xFFFF)
                if (entryOff + 2 > cdic.size) break
                val blen = cbb.getShort(entryOff).toInt() and 0xFFFF
                val sliceLen = blen and 0x7FFF
                val isPlain = (blen and 0x8000) != 0
                if (entryOff + 2 + sliceLen <= cdic.size) {
                    dictionary.add(cdic.copyOfRange(entryOff + 2, entryOff + 2 + sliceLen) to isPlain)
                }
            }
        }
        require(dictionary.isNotEmpty()) { "CDIC 词典为空" }
        return HuffCdicDecoder(dict1, minCode, maxCode, dictionary)
    }

    private fun cleanHtmlFragment(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return Jsoup.parse(raw).text().replace(Regex("\\s+"), " ").trim()
    }
}
