package com.readingtogether.reader.data

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class HighlightStyle(val key: String, val label: String) {
    MARKER("marker", "底纹"),
    UNDERLINE("underline", "直线"),
    WAVE("wave", "波浪");

    companion object {
        fun fromKey(key: String?): HighlightStyle = entries.firstOrNull { it.key == key } ?: WAVE
    }
}

enum class HighlightColor(
    val key: String,
    val label: String,
    val lightColor: Color,
    val darkColor: Color
) {
    LAMP("lamp", "灯黄", Color(0xFFD98A2B), Color(0xFFE5A44D)),
    MAPLE("maple", "枫红", Color(0xFFC95239), Color(0xFFE0745A)),
    PINE("pine", "松绿", Color(0xFF2F7D63), Color(0xFF6CB596)),
    CYAN("cyan", "霁青", Color(0xFF2E6F95), Color(0xFF6DA7C9)),
    DUSK("dusk", "暮紫", Color(0xFF7B5EA7), Color(0xFFA88BC4));

    fun color(isDark: Boolean): Color = if (isDark) darkColor else lightColor

    companion object {
        fun fromKey(key: String?): HighlightColor = entries.firstOrNull { it.key == key } ?: LAMP
    }
}

/** Device-local choices. Until a color is chosen, keep each source's original tint. */
@Immutable
data class HighlightPreferences(
    val style: HighlightStyle = HighlightStyle.WAVE,
    val color: HighlightColor? = null
)

@Immutable
data class BookAnnotation(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val startOffset: Int,
    val endOffset: Int,
    val quoteText: String,
    val noteText: String = "",
    val style: HighlightStyle = HighlightStyle.WAVE,
    val color: HighlightColor = HighlightColor.LAMP,
    val source: String = "LOCAL", // LOCAL / WEREAD / FRIEND（为阶段 4/5 预留）
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt
) {
    val isAnchored: Boolean
        get() = chapterIndex >= 0 && startOffset >= 0 && endOffset > startOffset

    val isFromWeRead: Boolean
        get() = source.equals("WEREAD", ignoreCase = true)
}

@Immutable
data class BookBookmark(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val charOffset: Int,
    val excerpt: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Immutable
data class SearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val charOffset: Int,
    val matchLength: Int,
    val snippet: String,
    val snippetMatchStart: Int
)

@Immutable
data class ProfileReadingStats(
    val localSeconds: Long = 0L,
    val wereadSeconds: Long = 0L,
    val todayLocalSeconds: Long = 0L,
    val streakDays: Int = 0,
    val totalAnnotations: Int = 0,
    val totalNotes: Int = 0,
    val heatmapLevels: List<Int> = List(84) { 0 },
    // Old aggregate imported history remains on disk but cannot be attributed to a signed-in account.
    val hasUnassignedWeReadHistory: Boolean = false,
    val hasUnassignedLegacyAnnotations: Boolean = false
)

@Immutable
data class CoReadReply(
    val id: String,
    val annotationId: String,
    val authorName: String,
    val authorInitial: String,
    val authorColorArgb: Long,
    val isMe: Boolean,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val authorAvatarUrl: String? = null,
    val authorLocalAvatarPath: String? = null
)

@Immutable
data class CoReadAnnotation(
    val id: String,
    val bookId: String,
    val authorId: String,
    val authorName: String,
    val authorInitial: String,
    val authorColorArgb: Long,
    val chapterIndex: Int,
    val chapterTitle: String,
    val startOffset: Int,
    val endOffset: Int,
    val quoteText: String,
    val thoughtText: String,
    val isSpoiler: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val replies: List<CoReadReply> = emptyList(),
    val roundId: String? = null,
    val authorAvatarUrl: String? = null,
    val authorLocalAvatarPath: String? = null
) {
    val isAnchored: Boolean
        get() = chapterIndex >= 0 && startOffset >= 0 && endOffset > startOffset
}

@Immutable
data class CoReadRoundParticipant(
    val userId: String,
    val name: String,
    val initial: String,
    val colorArgb: Long,
    val progress: Float,
    val isMe: Boolean,
    val avatarUrl: String? = null,
    val localAvatarPath: String? = null
)

@Immutable
data class CoReadRound(
    val id: String,
    val bookId: String,
    val roundNumber: Int,
    val title: String,
    val initiatorName: String,
    val initiatorInitial: String,
    val status: String, // ACTIVE / FINISHED
    val startedAt: Long,
    val finishedAt: Long? = null,
    val noteCount: Int = 0,
    val participants: List<CoReadRoundParticipant> = emptyList(),
    val initiatorAvatarUrl: String? = null,
    val initiatorLocalAvatarPath: String? = null
) {
    val isActive: Boolean get() = status.equals("ACTIVE", ignoreCase = true)
    val hasMeJoined: Boolean get() = participants.any { it.isMe }
}

@Immutable
data class DailyStatPoint(
    val dateKey: String,
    val label: String,
    val localSeconds: Long,
    val wereadSeconds: Long
) {
    val totalSeconds: Long get() = localSeconds + wereadSeconds
}

@Immutable
data class BookReadingStatSummary(
    val bookLocalSeconds: Long = 0L,
    val bookWeReadSeconds: Long = 0L,
    val allLocalSeconds: Long = 0L,
    val allWeReadSeconds: Long = 0L,
    val todaySeconds: Long = 0L,
    val last7Days: List<DailyStatPoint> = emptyList(),
    // A verified server maximum can include another device's reading.
    val deviceSeconds: Long = bookLocalSeconds
)

/** Both histories may contain the same synchronized reading events. Merge per
 * provenance conservatively; never add overlapping server and local counters. */
internal fun BookReadingStatSummary.mergeVerifiedReadingTime(remote: BookReadingTime): BookReadingStatSummary =
    copy(bookLocalSeconds = maxOf(bookLocalSeconds, remote.readerSeconds.coerceAtLeast(0L)),
        bookWeReadSeconds = maxOf(bookWeReadSeconds, remote.wereadSeconds.coerceAtLeast(0L)))

fun rangesOverlap(s1: Int, e1: Int, s2: Int, e2: Int): Boolean = s1 < e2 && s2 < e1
