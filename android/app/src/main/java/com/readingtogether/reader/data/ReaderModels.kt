package com.readingtogether.reader.data

import androidx.compose.ui.graphics.Color

enum class CoverMotif { RIVER, ARCH, SUN, WINDOW, ORBIT, MOON }

data class BookItem(
    val id: String,
    val title: String,
    val displayTitle: String = title,
    val author: String,
    val translator: String = "",
    val publisher: String,
    val words: String,
    val category: String,
    val kicker: String,
    val bgTop: Color,
    val bgBottom: Color,
    val spineBg: Color,
    val aura: Color,
    val lightInk: Boolean = false,
    val motif: CoverMotif = CoverMotif.RIVER,
    val inShelf: Boolean,
    val progress: Float,
    val lastRead: String,
    val currentChapter: Int = 0,
    val coread: Boolean = false,
    val coreadDay: Int = 0,
    val friendName: String = "",
    val friendInitial: String = "",
    val friendProgress: Float = 0f,
    val wereadProgress: Float = 0f,
    val wereadSyncAt: String = "未同步",
    val intro: String,
    val localFilePath: String? = null,
    val coverImagePath: String? = null,
    val format: String = "EPUB",
    val chapterCount: Int = 3,
    val currentCharOffset: Int = 0,
    val progressUpdatedAt: Long = 0L,
    val uploadedBy: String? = null,
    val wereadBookId: String? = null,
    val wereadChapterTitle: String? = null,
    val remoteCoverUrl: String? = null,
    val remoteFileUrl: String? = null,
    val isRemoteBook: Boolean = false,
    // Independent of whether a shared book has been downloaded for offline use.
    val isPrivateImport: Boolean = localFilePath != null && !isRemoteBook,
    val contentSha256: String? = null
)

data class ChapterPreview(
    val title: String,
    val noteCount: Int,
    val depth: Int = 0,
    val chapterIndex: Int = 0,
    val isSectionOnly: Boolean = false,
    val charOffset: Int = 0
)

data class MemberItem(
    val id: String,
    val name: String,
    val initial: String,
    val color: Color,
    val motto: String,
    val isAdmin: Boolean,
    val isMe: Boolean = false,
    val isSuperAdmin: Boolean = false,
    val isFriend: Boolean = false,
    val blocked: Boolean = false,
    val unread: Int = 0,
    val username: String = "",
    val avatarUrl: String? = null,
    val localAvatarPath: String? = null
)

enum class AppTab(val label: String) {
    SHELF("书架"),
    LIBRARY("书库"),
    PROFILE("我的")
}

data class MetadataScrapeOptions(
    val applyTitle: Boolean = true,
    val applyAuthor: Boolean = true,
    val applyPublisher: Boolean = true,
    val applyIntro: Boolean = false,
    val applyCover: Boolean = false,
    val bindWeReadId: Boolean = true
)

internal val LEGACY_DEMO_BOOK_IDS: Set<String> = setOf(
    "siddhartha",
    "invisible-cities",
    "arguna",
    "tokyo-8m",
    "stars-mankind",
    "fusheng",
    "walden",
    "plague"
)
