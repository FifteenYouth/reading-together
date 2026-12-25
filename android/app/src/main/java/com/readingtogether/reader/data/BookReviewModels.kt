package com.readingtogether.reader.data

/** Book-level reviews are not annotations, highlights or co-reading discussion messages. */
enum class ReviewKind(val key: String) {
    SHORT("short"), LONG("long");

    companion object {
        fun fromKey(key: String): ReviewKind? = entries.firstOrNull { it.key == key }
    }
}

data class BookReview(
    val id: String,
    val bookId: String,
    val kind: ReviewKind,
    val title: String,
    val content: String,
    val authorId: String,
    val authorName: String,
    val authorInitial: String,
    val authorAccentLamp: String = "maple",
    val authorAvatarUrl: String? = null,
    val isMine: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    val isLocal: Boolean = false
)

data class BookReviewPage(
    val reviews: List<BookReview> = emptyList(),
    val shortCount: Int = 0,
    val longCount: Int = 0,
    val nextOffset: Int? = null
)

object BookReviewValidation {
    const val SHORT_MAX = 500
    const val LONG_MAX = 12_000
    const val TITLE_MAX = 120
    const val DEFAULT_PAGE_SIZE = 30
    const val MAX_PAGE_SIZE = 100

    fun length(value: String): Int = value.codePointCount(0, value.length)

    fun validate(kind: ReviewKind, title: String, content: String): String? {
        val body = content.trim()
        val heading = title.trim()
        val max = if (kind == ReviewKind.SHORT) SHORT_MAX else LONG_MAX
        if (body.isEmpty() || length(body) > max || body.any { it.isISOControl() && it !in "\r\n\t" })
            return "点评正文须为 1–${max} 字的有效文本"
        if (kind == ReviewKind.SHORT && heading.isNotEmpty()) return "短评不需要标题"
        if (kind == ReviewKind.LONG && (heading.isEmpty() || length(heading) > TITLE_MAX ||
                heading.any { it.isISOControl() || it == '\u2028' || it == '\u2029' }))
            return "长评标题须为 1–${TITLE_MAX} 字的单行文本"
        return null
    }

    internal fun requireValid(kind: ReviewKind, title: String, content: String) {
        validate(kind, title, content)?.let { throw IllegalArgumentException(it) }
    }

    internal fun requirePage(offset: Int, limit: Int) {
        require(offset in 0..1_000_000 && limit in 1..MAX_PAGE_SIZE) { "点评分页参数超出范围" }
    }
}
