package com.readingtogether.reader.data

import java.text.Normalizer
import java.util.Locale

/** Only a unique normalized title AND known author permits automatic importing.
 * Similarity-ranked results remain available for an explicit manual choice. */
internal fun exactWeReadShelfMatch(title: String, author: String, shelf: List<WeReadShelfBook>): WeReadShelfBook? {
    fun key(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC)
        .trim().lowercase(Locale.ROOT).filterNot { it.isWhitespace() || it in "《》〈〉" }
    val t = key(title)
    val a = key(author)
    if (t.isBlank() || a.isBlank() || a in setOf("佚名", "未知作者", "未知", "unknown", "anonymous")) return null
    return shelf.filter { it.bookId.isNotBlank() && key(it.title) == t && key(it.author) == a }
        .distinctBy { it.bookId }.singleOrNull()
}
