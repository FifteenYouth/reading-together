package com.readingtogether.reader.reader.sync

import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.HighlightColor
import com.readingtogether.reader.data.HighlightPreferences
import com.readingtogether.reader.data.WeReadBookmarkItem
import com.readingtogether.reader.data.WeReadShelfBook
import com.readingtogether.reader.data.WeReadThoughtItem
import com.readingtogether.reader.reader.parser.FOOTNOTE_PLACEHOLDER_CHAR
import com.readingtogether.reader.reader.parser.ReaderDocument
import com.readingtogether.reader.reader.parser.canonicalPlainText
import java.util.Locale
import java.security.MessageDigest

data class MergedWeReadNote(
    val externalId: String,
    val chapterUid: Long?,
    val chapterTitle: String?,
    val quoteText: String,
    val noteText: String,
    val createdAtMs: Long
)

data class AnchorSyncSummary(
    val annotations: List<BookAnnotation>,
    val anchoredCount: Int,
    val unmatchedCount: Int
)

private data class NormalizedTextWithMap(
    val text: String,
    val normToOrig: IntArray
)

private data class NormalizedChapter(
    val chapterIndex: Int,
    val title: String,
    val normTitle: String,
    val origText: String,
    val norm: NormalizedTextWithMap
)

/**
 * 微信读书文本模糊锚定引擎：
 * 1. 对齐归档项目 web/lib/sync/dedupe.ts 的去重规则（同章同 range 或高度相似的划线+想法合并为一条）
 * 2. 归一化后精确匹配 → 失败则使用种子候选 + Bigram Dice 滑动窗口模糊匹配
 * 3. 仍未命中（如不同译本）的条目保留为 `chapterIndex = -1` 边注，绝不丢失数据
 */
object WeReadAnchoringEngine {

    fun mergeAndDedupe(
        bookmarks: List<WeReadBookmarkItem>,
        thoughts: List<WeReadThoughtItem>
    ): List<MergedWeReadNote> {
        val merged = mutableListOf<MergedWeReadNote>()
        val uniqueBookmarks = bookmarks.filter { it.markText.isNotBlank() }.distinctBy { it.bookmarkId }
        val uniqueThoughts = thoughts.filter { it.content.isNotBlank() }.distinctBy { it.reviewId }
        val usedThoughtIds = mutableSetOf<String>()

        // Link a thought only to one verified provider location. A range is
        // chapter-relative: two missing UIDs with an equal range are not evidence.
        // Similar quotes with conflicting chapter/range evidence must stay separate.
        val thoughtToBookmark = uniqueThoughts.mapNotNull { thought ->
            val sameLocation = uniqueBookmarks.filter { bm ->
                bm.chapterUid != null && bm.chapterUid == thought.chapterUid &&
                    !bm.range.isNullOrBlank() && bm.range == thought.range
            }
            val candidates = if (sameLocation.isNotEmpty()) sameLocation else uniqueBookmarks.filter { bm ->
                !thought.abstractText.isNullOrBlank() &&
                    (bm.chapterUid == null || thought.chapterUid == null || bm.chapterUid == thought.chapterUid) &&
                    (bm.chapterTitle.isNullOrBlank() || thought.chapterName.isNullOrBlank() ||
                        normalizeTitle(bm.chapterTitle) == normalizeTitle(thought.chapterName)) &&
                    (bm.range.isNullOrBlank() || thought.range.isNullOrBlank() || bm.range == thought.range) &&
                    bigramSimilarity(bm.markText, thought.abstractText) >= 0.82
            }
            candidates.singleOrNull()?.let { it.bookmarkId to thought }
        }.groupBy({ it.first }, { it.second })

        for (bm in uniqueBookmarks) {
            val cleanQuote = bm.markText.trim()
            // If multiple actual thoughts belong to one highlight, attach the
            // earliest stable item and keep every other thought as its own note.
            val matchingThought = thoughtToBookmark[bm.bookmarkId]?.minWithOrNull(
                compareBy<WeReadThoughtItem> { it.createTime }.thenBy { it.reviewId })
            if (matchingThought != null) usedThoughtIds.add(matchingThought.reviewId)
            merged.add(
                MergedWeReadNote(
                    externalId = "bm_${bm.bookmarkId}",
                    chapterUid = bm.chapterUid ?: matchingThought?.chapterUid,
                    chapterTitle = bm.chapterTitle ?: matchingThought?.chapterName,
                    quoteText = cleanQuote,
                    noteText = matchingThought?.content?.trim().orEmpty(),
                    createdAtMs = maxOf(bm.createTime, matchingThought?.createTime ?: 0L)
                        .takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            )
        }

        for (t in uniqueThoughts) {
            if (t.reviewId in usedThoughtIds) continue
            // Provider abstract/range are optional for general reviews. Never
            // substitute the user's commentary as an alleged source quotation.
            merged.add(
                MergedWeReadNote(
                    externalId = "rv_${t.reviewId}",
                    chapterUid = t.chapterUid,
                    chapterTitle = t.chapterName,
                    quoteText = t.abstractText?.trim().orEmpty(),
                    noteText = t.content.trim(),
                    createdAtMs = t.createTime.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            )
        }

        return merged
    }

    fun anchorNotesToDocument(
        bookId: String,
        doc: ReaderDocument,
        bookmarks: List<WeReadBookmarkItem>,
        thoughts: List<WeReadThoughtItem>,
        preferences: HighlightPreferences = HighlightPreferences()
    ): AnchorSyncSummary {
        val mergedNotes = mergeAndDedupe(bookmarks, thoughts)
        if (mergedNotes.isEmpty()) {
            return AnchorSyncSummary(emptyList(), 0, 0)
        }

        // Note-only reviews need no document normalization or source search.
        val normChapters by lazy(LazyThreadSafetyMode.NONE) {
            doc.chapters.map { ch ->
                val raw = ch.canonicalPlainText()
                NormalizedChapter(
                    chapterIndex = ch.index,
                    title = ch.title,
                    normTitle = normalizeTitle(ch.title),
                    origText = raw,
                    norm = normalizeWithMap(raw)
                )
            }
        }

        val now = System.currentTimeMillis()
        val results = mutableListOf<BookAnnotation>()
        var anchoredCount = 0
        var unmatchedCount = 0

        for (note in mergedNotes) {
            val normQuote = normalizeSimple(note.quoteText)
            var bestMatch: Triple<NormalizedChapter, Int, Int>? = null
            if (normQuote.length >= 2) {
                val orderedChapters = orderCandidateChapters(normChapters, note.chapterTitle)
                // Stage A: 归一化精确匹配
                for (ch in orderedChapters) {
                    val idx = ch.norm.text.indexOf(normQuote)
                    if (idx >= 0) {
                        val endIdx = (idx + normQuote.length - 1).coerceAtMost(ch.norm.normToOrig.lastIndex)
                        val startOrig = ch.norm.normToOrig[idx]
                        val endOrig = (ch.norm.normToOrig[endIdx] + 1).coerceAtMost(ch.origText.length)
                        if (endOrig > startOrig) {
                            bestMatch = Triple(ch, startOrig, endOrig)
                            break
                        }
                    }
                }

                // Stage B: 种子候选 + Bigram Dice 滑动窗口模糊匹配
                if (bestMatch == null && normQuote.length >= 6) {
                    var bestScore = 0.0
                    for (ch in orderedChapters) {
                        val candidate = fuzzyFindInChapter(ch, normQuote)
                        if (candidate != null && candidate.third > bestScore) {
                            bestScore = candidate.third
                            bestMatch = Triple(ch, candidate.first, candidate.second)
                            if (bestScore >= 0.88) break
                        }
                    }
                }
            }

            val id = "wr_${safeIdPart(bookId)}_${safeIdPart(note.externalId)}"
            if (bestMatch != null) {
                val (ch, startOrig, endOrig) = bestMatch
                val cleanSnippet = ch.origText.substring(startOrig, endOrig)
                    .replace(FOOTNOTE_PLACEHOLDER_CHAR.toString(), "")
                    .trim()
                    .ifBlank { note.quoteText }
                results.add(
                    BookAnnotation(
                        id = id,
                        bookId = bookId,
                        chapterIndex = ch.chapterIndex,
                        chapterTitle = ch.title,
                        startOffset = startOrig,
                        endOffset = endOrig,
                        quoteText = cleanSnippet,
                        noteText = note.noteText,
                        style = preferences.style,
                        color = preferences.color ?: HighlightColor.PINE,
                        source = "WEREAD",
                        createdAt = note.createdAtMs,
                        updatedAt = now
                    )
                )
                anchoredCount++
            } else {
                results.add(
                    BookAnnotation(
                        id = id,
                        bookId = bookId,
                        chapterIndex = -1,
                        chapterTitle = note.chapterTitle?.takeIf { it.isNotBlank() }
                            ?: if (note.quoteText.isBlank()) "微信读书想法 / 点评" else "微信读书边注",
                        startOffset = -1,
                        endOffset = -1,
                        quoteText = note.quoteText,
                        noteText = note.noteText,
                        style = preferences.style,
                        color = preferences.color ?: HighlightColor.PINE,
                        source = "WEREAD",
                        createdAt = note.createdAtMs,
                        updatedAt = now
                    )
                )
                unmatchedCount++
            }
        }

        return AnchorSyncSummary(results, anchoredCount, unmatchedCount)
    }

    fun matchWeReadProgressTarget(
        doc: ReaderDocument,
        wereadProgressPercent: Float,
        wereadChapterTitle: String?
    ): Pair<Int, Int> {
        if (doc.chapters.isEmpty()) return 0 to 0

        if (!wereadChapterTitle.isNullOrBlank()) {
            val targetTitle = normalizeTitle(wereadChapterTitle)
            if (targetTitle.isNotEmpty()) {
                val matched = doc.chapters.firstOrNull { ch ->
                    val ct = normalizeTitle(ch.title)
                    ct == targetTitle ||
                        (ct.length >= 2 && targetTitle.contains(ct)) ||
                        (targetTitle.length >= 2 && ct.contains(targetTitle))
                }
                if (matched != null) return matched.index to 0
            }
        }

        val ratio = (wereadProgressPercent / 100f).coerceIn(0f, 1f)
        val lengths = doc.chapters.map { it.canonicalPlainText().length.coerceAtLeast(1) }
        val total = lengths.sum().coerceAtLeast(1)
        val targetGlobal = (total * ratio).toInt().coerceIn(0, total - 1)
        var acc = 0
        for (i in doc.chapters.indices) {
            val len = lengths[i]
            if (targetGlobal < acc + len || i == doc.chapters.lastIndex) {
                return doc.chapters[i].index to (targetGlobal - acc).coerceIn(0, len - 1)
            }
            acc += len
        }
        return doc.chapters.last().index to 0
    }

    fun rankWeReadShelfMatches(
        localTitle: String,
        localAuthor: String,
        shelf: List<WeReadShelfBook>,
        filterQuery: String = ""
    ): List<WeReadShelfBook> {
        if (shelf.isEmpty()) return emptyList()
        val q = filterQuery.trim()
        val tTarget = normalizeBookTitle(if (q.isNotEmpty()) q else localTitle)
        val aLocal = normalizeSimple(localAuthor)

        fun scoreItem(item: WeReadShelfBook): Double {
            val tItem = normalizeBookTitle(item.title)
            val fullItem = normalizeSimple(item.title)
            var score = when {
                tTarget.isEmpty() -> 0.5
                tItem == tTarget || fullItem == tTarget -> 1.0
                tTarget.length >= 2 && (tItem.contains(tTarget) || fullItem.contains(tTarget)) -> 0.88
                tItem.length >= 2 && tTarget.contains(tItem) -> 0.84
                else -> maxOf(bigramSimilarity(tTarget, tItem), bigramSimilarity(tTarget, fullItem))
            }
            val aItem = normalizeSimple(item.author)
            if (q.isNotEmpty() && aItem.contains(normalizeSimple(q))) {
                score = maxOf(score, 0.72)
            }
            if (aLocal.isNotEmpty() && aItem.isNotEmpty() &&
                (aItem.contains(aLocal) || aLocal.contains(aItem) || bigramSimilarity(aLocal, aItem) >= 0.5)
            ) {
                score += 0.12
            }
            if (item.finishReading != 0) score += 0.03
            return score
        }

        val scored = shelf.map { it to scoreItem(it) }
        val filtered = if (q.isNotEmpty()) scored.filter { it.second >= 0.25 } else scored
        return filtered
            .sortedWith(compareByDescending<Pair<WeReadShelfBook, Double>> { it.second }.thenByDescending { it.first.readUpdateTime })
            .map { it.first }
    }

    fun findBestWeReadShelfMatch(
        localTitle: String,
        localAuthor: String,
        shelf: List<WeReadShelfBook>
    ): WeReadShelfBook? {
        if (shelf.isEmpty()) return null
        val tLocal = normalizeBookTitle(localTitle)
        val aLocal = normalizeSimple(localAuthor)
        if (tLocal.isEmpty()) return null

        var best: WeReadShelfBook? = null
        var bestScore = 0.0

        for (item in shelf) {
            val tItem = normalizeBookTitle(item.title)
            if (tItem.isEmpty()) continue
            var score = when {
                tItem == tLocal -> 1.0
                tLocal.length >= 2 && tItem.contains(tLocal) -> 0.86
                tItem.length >= 2 && tLocal.contains(tItem) -> 0.84
                else -> bigramSimilarity(tLocal, tItem)
            }
            val aItem = normalizeSimple(item.author)
            if (aLocal.isNotEmpty() && aItem.isNotEmpty() &&
                (aItem.contains(aLocal) || aLocal.contains(aItem) || bigramSimilarity(aLocal, aItem) >= 0.5)
            ) {
                score += 0.12
            }
            if (score >= 0.65 && score > bestScore) {
                bestScore = score
                best = item
            }
        }
        return best
    }

    fun bigramSimilarity(a: String, b: String): Double {
        val na = normalizeSimple(a)
        val nb = normalizeSimple(b)
        if (na.isEmpty() || nb.isEmpty()) return 0.0
        if (na == nb) return 1.0
        val ba = bigrams(na)
        val bb = bigrams(nb)
        if (ba.isEmpty() || bb.isEmpty()) return 0.0
        var inter = 0
        for (g in ba) if (g in bb) inter++
        return (2.0 * inter) / (ba.size + bb.size)
    }

    private fun bigrams(s: String): Set<String> {
        val out = HashSet<String>(s.length)
        for (i in 0 until s.length - 1) {
            out.add(s.substring(i, i + 2))
        }
        return out
    }

    private fun fuzzyFindInChapter(
        ch: NormalizedChapter,
        normQuote: String
    ): Triple<Int, Int, Double>? {
        val hay = ch.norm.text
        if (hay.length < 6) return null
        val qLen = normQuote.length
        val seedLen = 5.coerceAtMost(qLen)
        val seeds = listOf(
            0 to normQuote.substring(0, seedLen),
            ((qLen - seedLen) / 2) to normQuote.substring((qLen - seedLen) / 2, (qLen - seedLen) / 2 + seedLen),
            (qLen - seedLen) to normQuote.substring(qLen - seedLen, qLen)
        ).distinctBy { it.first }

        val candidateStarts = linkedSetOf<Int>()
        for ((offsetInQuote, seed) in seeds) {
            var from = 0
            var hits = 0
            while (from <= hay.length - seedLen && hits < 8) {
                val pos = hay.indexOf(seed, startIndex = from)
                if (pos < 0) break
                val startGuess = (pos - offsetInQuote).coerceIn(0, (hay.length - 1).coerceAtLeast(0))
                candidateStarts.add(startGuess)
                from = pos + seedLen
                hits++
            }
        }
        if (candidateStarts.isEmpty()) return null

        var bestStart = -1
        var bestEnd = -1
        var bestScore = 0.0
        val qBigrams = bigrams(normQuote)
        if (qBigrams.isEmpty()) return null

        for (startGuess in candidateStarts) {
            val endGuess = (startGuess + qLen).coerceAtMost(hay.length)
            if (endGuess <= startGuess) continue
            val window = hay.substring(startGuess, endGuess)
            val wBigrams = bigrams(window)
            if (wBigrams.isEmpty()) continue
            var inter = 0
            for (g in qBigrams) if (g in wBigrams) inter++
            val score = (2.0 * inter) / (qBigrams.size + wBigrams.size)
            if (score > bestScore) {
                bestScore = score
                bestStart = startGuess
                bestEnd = endGuess
            }
        }

        if (bestScore < 0.62 || bestStart < 0 || bestEnd <= bestStart) return null
        val startOrig = ch.norm.normToOrig[bestStart]
        val endNormIdx = (bestEnd - 1).coerceAtMost(ch.norm.normToOrig.lastIndex)
        val endOrig = (ch.norm.normToOrig[endNormIdx] + 1).coerceAtMost(ch.origText.length)
        return if (endOrig > startOrig) Triple(startOrig, endOrig, bestScore) else null
    }

    private fun orderCandidateChapters(
        chapters: List<NormalizedChapter>,
        chapterTitle: String?
    ): List<NormalizedChapter> {
        if (chapterTitle.isNullOrBlank()) return chapters
        val target = normalizeTitle(chapterTitle)
        if (target.isEmpty()) return chapters
        val prioritized = chapters.filter { ch ->
            ch.normTitle == target ||
                (ch.normTitle.length >= 2 && target.contains(ch.normTitle)) ||
                (target.length >= 2 && ch.normTitle.contains(target))
        }
        if (prioritized.isEmpty()) return chapters
        val prioIds = prioritized.map { it.chapterIndex }.toSet()
        return prioritized + chapters.filter { it.chapterIndex !in prioIds }
    }

    private fun normalizeWithMap(raw: String): NormalizedTextWithMap {
        val sb = StringBuilder(raw.length)
        val map = IntArray(raw.length)
        var outLen = 0
        for (i in raw.indices) {
            val mapped = normalizeChar(raw[i]) ?: continue
            sb.append(mapped)
            map[outLen++] = i
        }
        return NormalizedTextWithMap(sb.toString(), map.copyOf(outLen))
    }

    private fun normalizeSimple(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val mapped = normalizeChar(ch) ?: continue
            sb.append(mapped)
        }
        return sb.toString()
    }

    private fun normalizeChar(ch: Char): Char? {
        if (ch == FOOTNOTE_PLACEHOLDER_CHAR || ch.isWhitespace()) return null
        return when (ch) {
            '“', '”', '‘', '’', '「', '」', '『', '』', '"', '\'', '—', '–', '·', '…', '、' -> null
            '，' -> ','
            '。' -> '.'
            '！' -> '!'
            '？' -> '?'
            '；' -> ';'
            '：' -> ':'
            '（' -> '('
            '）' -> ')'
            in 'A'..'Z' -> ch.lowercaseChar()
            else -> ch
        }
    }

    private fun normalizeBookTitle(raw: String): String {
        val stripped = raw.trim()
            .replace(Regex("[《》「」『』]"), "")
            .replace(Regex("（[^）]*）"), "")
            .replace(Regex("\\([^)]*\\)"), "")
            .replace(Regex("【[^】]*】"), "")
            .replace(Regex("\\[[^\\]]*\\]"), "")
            .substringBefore('：')
            .substringBefore(':')
            .substringBefore("——")
        return normalizeSimple(stripped)
    }

    private fun normalizeTitle(raw: String): String {
        val unified = raw
            .replace('一', '1')
            .replace('二', '2')
            .replace('三', '3')
            .replace('四', '4')
            .replace('五', '5')
            .replace('六', '6')
            .replace('七', '7')
            .replace('八', '8')
            .replace('九', '9')
            .replace("零", "0")
            .lowercase(Locale.ROOT)
        return unified.filter { it.isLetterOrDigit() }
    }

    private fun safeIdPart(raw: String): String {
        // Retain historical IDs for ordinary provider identifiers. Opaque or
        // unusually long identifiers must not collapse to the same sanitized ID.
        if (raw.length <= 48 && raw.matches(Regex("[A-Za-z0-9_-]+"))) return raw
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            .take(12).joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 0xff) }
        return raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(23) + "_" + digest
    }
}
