package com.readingtogether.reader.reader.parser

/** Positions use the same UTF-16 stream as selection, progress and pagination. */
data class BookLocation(val chapterIndex: Int, val charOffset: Int)

data class BookLink(
    val start: Int,
    val end: Int,
    val destination: BookLocation?,
    val opensContents: Boolean = false,
    val missingAnchor: Boolean = false
)

internal data class BlockLink(val block: Int, val start: Int, val end: Int, val key: String)

/** Bind file-relative positions after the parser has merged/split chapters and inserted titles. */
internal class EpubNavigation {
    val directories = mutableSetOf<String>()
    val original = mutableListOf<Pair<String, String>>()
    private val targets = mutableMapOf<String, BookLocation>()
    private val pending = mutableMapOf<Int, MutableList<BlockLink>>()

    fun bind(
        path: String, chapter: ParsedChapter, firstBlock: Int, count: Int, merged: Boolean,
        anchors: Map<String, Int>, offsets: Map<String, Int>, links: List<BlockLink>
    ) {
        val shift = chapter.blocks.size - count
        if (links.isEmpty() && anchors.isEmpty()) {
            targets.putIfAbsent("$path#", BookLocation(chapter.index,
                if (merged) blocksCharCount(chapter.blocks.take(shift)) else 0))
            return
        }
        val starts = IntArray(count + 1)
        starts[0] = blocksCharCount(chapter.blocks.take(shift))
        for (i in 0 until count) starts[i + 1] = starts[i] + blockCharCount(chapter.blocks[i + shift])
        val base = if (merged) starts[0] else 0
        targets.putIfAbsent("$path#", BookLocation(chapter.index, base))
        fun pos(block: Int, offset: Int): Int {
            val i = block - firstBlock
            return (starts[i] + offset).coerceAtMost(starts[i + 1])
        }
        val range = firstBlock until firstBlock + count
        for ((id, block) in anchors) if (block in range) {
            targets.putIfAbsent("$path#$id", BookLocation(chapter.index, pos(block, offsets[id] ?: 0)))
        }
        for (link in links) if (link.block in range) {
            val start = pos(link.block, link.start)
            val end = pos(link.block, link.end)
            if (start < end) pending.getOrPut(chapter.index) { mutableListOf() }
                .add(link.copy(start = start, end = end))
        }
    }

    private fun exact(key: String) = targets[key] ?: targets[key.lowercase()]
    fun resolve(key: String) = exact(key) ?: targets[key.substringBefore('#') + "#"]

    fun finish(chapter: ParsedChapter): ParsedChapter {
        val links = pending[chapter.index] ?: return chapter
        return chapter.copy(links = links.sortedBy { it.start }.map {
            val dest = resolve(it.key)
            BookLink(it.start, it.end, dest, it.key.substringBefore('#') in directories,
                dest != null && exact(it.key) == null)
        })
    }

    fun contents() = original.mapNotNull { (title, key) ->
        resolve(key)?.let { TocNode(title, it.chapterIndex, charOffset = it.charOffset) }
    }
}
