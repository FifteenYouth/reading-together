package com.readingtogether.reader.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.readingtogether.reader.reader.parser.FOOTNOTE_PLACEHOLDER_CHAR
import com.readingtogether.reader.reader.parser.ReaderDocument
import com.readingtogether.reader.reader.parser.canonicalPlainText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DengyeDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "dengye_reader.db", null, 4) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS annotations (
                id TEXT PRIMARY KEY,
                book_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                chapter_title TEXT NOT NULL,
                start_offset INTEGER NOT NULL,
                end_offset INTEGER NOT NULL,
                quote_text TEXT NOT NULL,
                note_text TEXT NOT NULL DEFAULT '',
                style_key TEXT NOT NULL,
                color_key TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT 'LOCAL',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_ann_book_ch ON annotations(book_id, chapter_index)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS bookmarks (
                id TEXT PRIMARY KEY,
                book_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                chapter_title TEXT NOT NULL,
                char_offset INTEGER NOT NULL,
                excerpt TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_bm_book_ch ON bookmarks(book_id, chapter_index)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS daily_reading_stats (
                date_key TEXT PRIMARY KEY,
                reader_seconds INTEGER NOT NULL DEFAULT 0,
                weread_seconds INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS book_reading_stats (
                book_id TEXT PRIMARY KEY,
                reader_seconds INTEGER NOT NULL DEFAULT 0,
                weread_seconds INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        createWeReadDailyTable(db)
        createCoReadTables(db)
        createCoReadRoundsTables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createWeReadDailyTable(db)
        }
        if (oldVersion < 3) {
            createCoReadTables(db)
        }
        if (oldVersion < 4) {
            createCoReadRoundsTables(db)
            runCatching { db.execSQL("ALTER TABLE coread_annotations ADD COLUMN round_id TEXT") }
        }
    }

    private fun createCoReadRoundsTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS coread_rounds (
                id TEXT PRIMARY KEY,
                book_id TEXT NOT NULL,
                round_number INTEGER NOT NULL,
                title TEXT NOT NULL,
                initiator_name TEXT NOT NULL,
                initiator_initial TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'ACTIVE',
                started_at INTEGER NOT NULL,
                finished_at INTEGER,
                note_count INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_rounds_book ON coread_rounds(book_id, round_number)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS coread_round_participants (
                round_id TEXT NOT NULL,
                user_id TEXT NOT NULL,
                name TEXT NOT NULL,
                initial TEXT NOT NULL,
                color_argb INTEGER NOT NULL,
                progress REAL NOT NULL DEFAULT 0,
                is_me INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (round_id, user_id)
            )
            """.trimIndent()
        )
    }

    private fun createCoReadTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS coread_annotations (
                id TEXT PRIMARY KEY,
                book_id TEXT NOT NULL,
                author_id TEXT NOT NULL,
                author_name TEXT NOT NULL,
                author_initial TEXT NOT NULL,
                author_color_argb INTEGER NOT NULL,
                chapter_index INTEGER NOT NULL,
                chapter_title TEXT NOT NULL,
                start_offset INTEGER NOT NULL,
                end_offset INTEGER NOT NULL,
                quote_text TEXT NOT NULL,
                thought_text TEXT NOT NULL,
                is_spoiler INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                round_id TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_coread_book_ch ON coread_annotations(book_id, chapter_index)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS coread_replies (
                id TEXT PRIMARY KEY,
                annotation_id TEXT NOT NULL,
                author_name TEXT NOT NULL,
                author_initial TEXT NOT NULL,
                author_color_argb INTEGER NOT NULL,
                is_me INTEGER NOT NULL DEFAULT 0,
                content TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_coread_reply_ann ON coread_replies(annotation_id)"
        )
    }

    private fun createWeReadDailyTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS weread_book_daily (
                book_id TEXT NOT NULL,
                date_key TEXT NOT NULL,
                weread_seconds INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (book_id, date_key)
            )
            """.trimIndent()
        )
    }
}

class AnnotationRepository(context: Context) {
    private val dbHelper = DengyeDatabaseHelper(context.applicationContext)

    suspend fun getAnnotationsForBook(bookId: String): List<BookAnnotation> = withContext(Dispatchers.IO) {
        val list = mutableListOf<BookAnnotation>()
        val db = dbHelper.readableDatabase
        db.rawQuery(
            """
            SELECT id, book_id, chapter_index, chapter_title, start_offset, end_offset,
                   quote_text, note_text, style_key, color_key, source, created_at, updated_at
            FROM annotations
            WHERE book_id = ?
            ORDER BY chapter_index ASC, start_offset ASC
            """.trimIndent(),
            arrayOf(bookId)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    BookAnnotation(
                        id = c.getString(0),
                        bookId = c.getString(1),
                        chapterIndex = c.getInt(2),
                        chapterTitle = c.getString(3),
                        startOffset = c.getInt(4),
                        endOffset = c.getInt(5),
                        quoteText = c.getString(6),
                        noteText = c.getString(7),
                        style = HighlightStyle.fromKey(c.getString(8)),
                        color = HighlightColor.fromKey(c.getString(9)),
                        source = c.getString(10),
                        createdAt = c.getLong(11),
                        updatedAt = c.getLong(12)
                    )
                )
            }
        }
        list
    }

    suspend fun upsertAnnotation(annotation: BookAnnotation) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put("id", annotation.id)
            put("book_id", annotation.bookId)
            put("chapter_index", annotation.chapterIndex)
            put("chapter_title", annotation.chapterTitle)
            put("start_offset", annotation.startOffset)
            put("end_offset", annotation.endOffset)
            put("quote_text", annotation.quoteText)
            put("note_text", annotation.noteText)
            put("style_key", annotation.style.key)
            put("color_key", annotation.color.key)
            put("source", annotation.source)
            put("created_at", annotation.createdAt)
            put("updated_at", annotation.updatedAt)
        }
        db.insertWithOnConflict("annotations", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun deleteAnnotation(id: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("annotations", "id = ?", arrayOf(id))
    }

    suspend fun replaceWeReadAnnotationsForBook(bookId: String, annotations: List<BookAnnotation>) =
        withContext(Dispatchers.IO) {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                db.delete("annotations", "book_id = ? AND source = 'WEREAD'", arrayOf(bookId))
                for (annotation in annotations) {
                    val values = ContentValues().apply {
                        put("id", annotation.id)
                        put("book_id", bookId)
                        put("chapter_index", annotation.chapterIndex)
                        put("chapter_title", annotation.chapterTitle)
                        put("start_offset", annotation.startOffset)
                        put("end_offset", annotation.endOffset)
                        put("quote_text", annotation.quoteText)
                        put("note_text", annotation.noteText)
                        put("style_key", annotation.style.key)
                        put("color_key", annotation.color.key)
                        put("source", "WEREAD")
                        put("created_at", annotation.createdAt)
                        put("updated_at", annotation.updatedAt)
                    }
                    db.insertWithOnConflict("annotations", null, values, SQLiteDatabase.CONFLICT_REPLACE)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    suspend fun upsertWeReadBookStats(
        bookId: String,
        totalWeReadSeconds: Long,
        dailySecondsByDate: Map<String, Long>
    ) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        val safeTotal = totalWeReadSeconds.coerceAtLeast(0L)

        db.beginTransaction()
        try {
            db.execSQL(
                """
                INSERT INTO book_reading_stats(book_id, reader_seconds, weread_seconds, updated_at)
                VALUES (?, 0, ?, ?)
                ON CONFLICT(book_id) DO UPDATE SET
                    weread_seconds = MAX(weread_seconds, excluded.weread_seconds),
                    updated_at = excluded.updated_at
                """.trimIndent(),
                arrayOf<Any>(bookId, safeTotal, now)
            )

            val affectedDates = linkedSetOf<String>()
            for ((dateKey, secs) in dailySecondsByDate) {
                if (secs < 0L || dateKey.isBlank()) continue
                affectedDates.add(dateKey)
                db.execSQL(
                    """
                    INSERT INTO weread_book_daily(book_id, date_key, weread_seconds, updated_at)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT(book_id, date_key) DO UPDATE SET
                        weread_seconds = excluded.weread_seconds,
                        updated_at = excluded.updated_at
                    """.trimIndent(),
                    arrayOf<Any>(bookId, dateKey, secs, now)
                )
            }

            if (affectedDates.isNotEmpty()) {
                val sumsByDate = mutableMapOf<String, Long>()
                db.rawQuery(
                    "SELECT date_key, COALESCE(SUM(weread_seconds), 0) FROM weread_book_daily GROUP BY date_key",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        sumsByDate[c.getString(0)] = c.getLong(1)
                    }
                }
                for (dateKey in affectedDates) {
                    val sumSec = sumsByDate[dateKey] ?: 0L
                    db.execSQL(
                        """
                        INSERT INTO daily_reading_stats(date_key, reader_seconds, weread_seconds, updated_at)
                        VALUES (?, 0, ?, ?)
                        ON CONFLICT(date_key) DO UPDATE SET
                            weread_seconds = excluded.weread_seconds,
                            updated_at = excluded.updated_at
                        """.trimIndent(),
                        arrayOf<Any>(dateKey, sumSec, now)
                    )
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun getBookmarksForBook(bookId: String): List<BookBookmark> = withContext(Dispatchers.IO) {
        val list = mutableListOf<BookBookmark>()
        val db = dbHelper.readableDatabase
        db.rawQuery(
            """
            SELECT id, book_id, chapter_index, chapter_title, char_offset, excerpt, created_at
            FROM bookmarks
            WHERE book_id = ?
            ORDER BY created_at DESC
            """.trimIndent(),
            arrayOf(bookId)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    BookBookmark(
                        id = c.getString(0),
                        bookId = c.getString(1),
                        chapterIndex = c.getInt(2),
                        chapterTitle = c.getString(3),
                        charOffset = c.getInt(4),
                        excerpt = c.getString(5),
                        createdAt = c.getLong(6)
                    )
                )
            }
        }
        list
    }

    suspend fun addBookmark(bookmark: BookBookmark) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id", bookmark.id)
            put("book_id", bookmark.bookId)
            put("chapter_index", bookmark.chapterIndex)
            put("chapter_title", bookmark.chapterTitle)
            put("char_offset", bookmark.charOffset)
            put("excerpt", bookmark.excerpt)
            put("created_at", bookmark.createdAt)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            "bookmarks", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    suspend fun deleteBookmark(id: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("bookmarks", "id = ?", arrayOf(id))
    }

    suspend fun recordReadingSeconds(bookId: String, deltaSeconds: Int) = withContext(Dispatchers.IO) {
        if (deltaSeconds <= 0) return@withContext
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        val todayKey = dateKeyOf(Date(now))

        db.beginTransaction()
        try {
            db.execSQL(
                """
                INSERT INTO daily_reading_stats(date_key, reader_seconds, weread_seconds, updated_at)
                VALUES (?, ?, 0, ?)
                ON CONFLICT(date_key) DO UPDATE SET
                    reader_seconds = reader_seconds + excluded.reader_seconds,
                    updated_at = excluded.updated_at
                """.trimIndent(),
                arrayOf<Any>(todayKey, deltaSeconds, now)
            )
            db.execSQL(
                """
                INSERT INTO book_reading_stats(book_id, reader_seconds, weread_seconds, updated_at)
                VALUES (?, ?, 0, ?)
                ON CONFLICT(book_id) DO UPDATE SET
                    reader_seconds = reader_seconds + excluded.reader_seconds,
                    updated_at = excluded.updated_at
                """.trimIndent(),
                arrayOf<Any>(bookId, deltaSeconds, now)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun loadProfileStats(): ProfileReadingStats = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val todayKey = dateKeyOf(Date())

        var localTotal = 0L
        var dailyWeReadSum = 0L
        var todayLocal = 0L
        val dailyCombinedMap = mutableMapOf<String, Long>()

        db.rawQuery(
            "SELECT date_key, reader_seconds, weread_seconds FROM daily_reading_stats",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val k = c.getString(0)
                val rSec = c.getLong(1).coerceAtLeast(0L)
                val wSec = c.getLong(2).coerceAtLeast(0L)
                dailyCombinedMap[k] = rSec + wSec
                localTotal += rSec
                dailyWeReadSum += wSec
                if (k == todayKey) todayLocal = rSec
            }
        }

        var bookWeReadSum = 0L
        db.rawQuery(
            "SELECT COALESCE(SUM(weread_seconds), 0) FROM book_reading_stats",
            null
        ).use { c ->
            if (c.moveToFirst()) bookWeReadSum = c.getLong(0).coerceAtLeast(0L)
        }
        val wereadTotal = maxOf(bookWeReadSum, dailyWeReadSum)

        var totalAnn = 0
        var totalNotes = 0
        db.rawQuery(
            "SELECT COUNT(*), SUM(CASE WHEN TRIM(note_text) != '' THEN 1 ELSE 0 END) FROM annotations",
            null
        ).use { c ->
            if (c.moveToFirst()) {
                totalAnn = c.getInt(0)
                totalNotes = if (c.isNull(1)) 0 else c.getInt(1)
            }
        }

        // 近 12 周（84 天）热力图：真实聚合本机 + 微信读书双源逐日读时
        val cal = Calendar.getInstance()
        val levels = IntArray(84)
        for (i in 83 downTo 0) {
            val key = dateKeyOf(cal.time)
            val combinedSec = dailyCombinedMap[key] ?: 0L
            levels[i] = when {
                combinedSec >= 3600 -> 4
                combinedSec >= 1800 -> 3
                combinedSec >= 600 -> 2
                combinedSec > 0 -> 1
                else -> 0
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }

        // 计算真实连续阅读天数（从今天开始；若今天尚未读则从昨天起算）
        val streakCal = Calendar.getInstance()
        var streak = 0
        val todayCombined = dailyCombinedMap[dateKeyOf(streakCal.time)] ?: 0L
        if (todayCombined <= 0L) {
            streakCal.add(Calendar.DAY_OF_YEAR, -1)
        }
        for (step in 0 until 365) {
            val key = dateKeyOf(streakCal.time)
            val sec = dailyCombinedMap[key] ?: 0L
            if (sec > 0L) {
                streak += 1
                streakCal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }

        ProfileReadingStats(
            localSeconds = localTotal,
            wereadSeconds = wereadTotal,
            todayLocalSeconds = todayLocal,
            streakDays = streak,
            totalAnnotations = totalAnn,
            totalNotes = totalNotes,
            heatmapLevels = levels.toList()
        )
    }

    // ==================== 阶段 5：共读层与书友回复 ====================

    suspend fun seedInitialCoReadIfNeeded(
        siddharthaDoc: ReaderDocument,
        invisibleCitiesDoc: ReaderDocument?
    ) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val existingCount = db.rawQuery("SELECT COUNT(*) FROM coread_annotations", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (existingCount > 0) return@withContext

        val now = System.currentTimeMillis()
        val hour = 3_600_000L

        fun insertAnchored(
            id: String,
            doc: ReaderDocument,
            chapterIdx: Int,
            authorId: String,
            authorName: String,
            authorInitial: String,
            authorColorArgb: Long,
            targetQuote: String,
            thought: String,
            isSpoiler: Boolean,
            createdAt: Long
        ): Boolean {
            val ch = doc.chapters.getOrNull(chapterIdx) ?: return false
            val plain = ch.canonicalPlainText()
            val idx = plain.indexOf(targetQuote)
            if (idx < 0) return false
            val values = ContentValues().apply {
                put("id", id)
                put("book_id", doc.bookId)
                put("author_id", authorId)
                put("author_name", authorName)
                put("author_initial", authorInitial)
                put("author_color_argb", authorColorArgb)
                put("chapter_index", ch.index)
                put("chapter_title", ch.title)
                put("start_offset", idx)
                put("end_offset", idx + targetQuote.length)
                put("quote_text", targetQuote)
                put("thought_text", thought)
                put("is_spoiler", if (isSpoiler) 1 else 0)
                put("created_at", createdAt)
            }
            db.insertWithOnConflict("coread_annotations", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            return true
        }

        db.beginTransaction()
        try {
            val insertedFirst = insertAnchored(
                id = "cr_sid_1",
                doc = siddharthaDoc,
                chapterIdx = 0,
                authorId = "u2",
                authorName = "林屿",
                authorInitial = "林",
                authorColorArgb = 0xFF2F7D63,
                targetQuote = "知识可以传授，智慧却不能；人们可以找到它，可以奉行它，却无法用言语教会别人。",
                thought = "读到这句忽然停了很久。大学时候总以为读够书单就能找到答案，后来才明白有些功课只能自己走一遍。",
                isSpoiler = false,
                createdAt = now - 26 * hour
            )
            if (insertedFirst) {
                val rv = ContentValues().apply {
                    put("id", "cr_reply_seed_1")
                    put("annotation_id", "cr_sid_1")
                    put("author_name", "沈清")
                    put("author_initial", "沈")
                    put("author_color_argb", 0xFF6DA7C9)
                    put("is_me", 0)
                    put("content", "同感，黑塞一开篇就把全书的题眼点透了。")
                    put("created_at", now - 20 * hour)
                }
                db.insertWithOnConflict("coread_replies", null, rv, SQLiteDatabase.CONFLICT_IGNORE)
            }

            insertAnchored(
                id = "cr_sid_2",
                doc = siddharthaDoc,
                chapterIdx = 0,
                authorId = "u2",
                authorName = "林屿",
                authorInitial = "林",
                authorColorArgb = 0xFF2F7D63,
                targetQuote = "若我不亲手触碰它，即使读完世间全部经卷，灵魂依然会在黑夜里干渴。",
                thought = "悉达多最打动人的地方就是这份决绝——哪怕已经站在婆罗门最体面的位置，也拒绝用别人的标准过完一生。",
                isSpoiler = false,
                createdAt = now - 18 * hour
            )

            insertAnchored(
                id = "cr_sid_3",
                doc = siddharthaDoc,
                chapterIdx = 0,
                authorId = "u3",
                authorName = "沈清",
                authorInitial = "沈",
                authorColorArgb = 0xFF6DA7C9,
                targetQuote = "夜露沾湿了他的发梢，远处的恒河传来低沉的回响。",
                thought = "这里其实已经埋下了全书结局的伏笔——后来悉达多真正悟道，正是回到这条恒河边跟摆渡人瓦苏德瓦一起听水声的千种声部。",
                isSpoiler = true,
                createdAt = now - 12 * hour
            )

            insertAnchored(
                id = "cr_sid_4",
                doc = siddharthaDoc,
                chapterIdx = 1,
                authorId = "u2",
                authorName = "林屿",
                authorInitial = "林",
                authorColorArgb = 0xFF2F7D63,
                targetQuote = "对它而言，只有当下，没有曾经，也没有将要发生的阴影。",
                thought = "重读第二卷才觉得瓦苏德瓦才是全书最松弛的智者，他从不讲大道理，只是把船撑稳。",
                isSpoiler = false,
                createdAt = now - 9 * hour
            )

            insertAnchored(
                id = "cr_sid_5",
                doc = siddharthaDoc,
                chapterIdx = 2,
                authorId = "u3",
                authorName = "沈清",
                authorInitial = "沈",
                authorColorArgb = 0xFF6DA7C9,
                targetQuote = "每一次迟疑与跌倒，都只是归途上必经的弯道。",
                thought = "合上书的那一刻居然很安静。谢谢这九天一起读完。",
                isSpoiler = false,
                createdAt = now - 4 * hour
            )

            if (invisibleCitiesDoc != null && invisibleCitiesDoc.chapters.isNotEmpty()) {
                val ch0 = invisibleCitiesDoc.chapters[0]
                val plain = ch0.canonicalPlainText()
                val titleLen = invisibleCitiesDoc.chapters[0].blocks
                    .firstOrNull()
                    ?.let { if (it is com.readingtogether.reader.reader.parser.ReaderBlock.ChapterTitle) it.title.length else 0 }
                    ?: 0
                val bodyStart = titleLen.coerceAtMost(plain.length)
                val bodyPart = plain.substring(bodyStart)
                val periodIdx = bodyPart.indexOf('。')
                if (periodIdx >= 6) {
                    val snippet = bodyPart.substring(0, (periodIdx + 1).coerceAtMost(48))
                        .replace(FOOTNOTE_PLACEHOLDER_CHAR.toString(), "")
                        .trim()
                    if (snippet.length >= 6) {
                        insertAnchored(
                            id = "cr_ic_1",
                            doc = invisibleCitiesDoc,
                            chapterIdx = 0,
                            authorId = "u3",
                            authorName = "沈清",
                            authorInitial = "沈",
                            authorColorArgb = 0xFF6DA7C9,
                            targetQuote = snippet,
                            thought = "卡尔维诺的节奏像微风穿过拱廊，读起来不舍得太快翻页。",
                            isSpoiler = false,
                            createdAt = now - 15 * hour
                        )
                    }
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun getCoReadAnnotationsForBook(bookId: String): List<CoReadAnnotation> =
        withContext(Dispatchers.IO) {
            val db = dbHelper.readableDatabase
            val annList = mutableListOf<CoReadAnnotation>()
            db.rawQuery(
                """
                SELECT id, book_id, author_id, author_name, author_initial, author_color_argb,
                       chapter_index, chapter_title, start_offset, end_offset, quote_text,
                       thought_text, is_spoiler, created_at
                FROM coread_annotations
                WHERE book_id = ?
                ORDER BY chapter_index ASC, start_offset ASC
                """.trimIndent(),
                arrayOf(bookId)
            ).use { c ->
                while (c.moveToNext()) {
                    annList.add(
                        CoReadAnnotation(
                            id = c.getString(0),
                            bookId = c.getString(1),
                            authorId = c.getString(2),
                            authorName = c.getString(3),
                            authorInitial = c.getString(4),
                            authorColorArgb = c.getLong(5),
                            chapterIndex = c.getInt(6),
                            chapterTitle = c.getString(7),
                            startOffset = c.getInt(8),
                            endOffset = c.getInt(9),
                            quoteText = c.getString(10),
                            thoughtText = c.getString(11),
                            isSpoiler = c.getInt(12) != 0,
                            createdAt = c.getLong(13)
                        )
                    )
                }
            }
            if (annList.isEmpty()) return@withContext emptyList()

            val ids = annList.map { it.id }
            val placeholders = ids.joinToString(",") { "?" }
            val repliesMap = mutableMapOf<String, MutableList<CoReadReply>>()
            db.rawQuery(
                """
                SELECT id, annotation_id, author_name, author_initial, author_color_argb,
                       is_me, content, created_at
                FROM coread_replies
                WHERE annotation_id IN ($placeholders)
                ORDER BY created_at ASC
                """.trimIndent(),
                ids.toTypedArray()
            ).use { c ->
                while (c.moveToNext()) {
                    val annId = c.getString(1)
                    repliesMap.getOrPut(annId) { mutableListOf() }.add(
                        CoReadReply(
                            id = c.getString(0),
                            annotationId = annId,
                            authorName = c.getString(2),
                            authorInitial = c.getString(3),
                            authorColorArgb = c.getLong(4),
                            isMe = c.getInt(5) != 0,
                            content = c.getString(6),
                            createdAt = c.getLong(7)
                        )
                    )
                }
            }

            annList.map { it.copy(replies = repliesMap[it.id].orEmpty()) }
        }

    suspend fun addCoReadReply(reply: CoReadReply) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id", reply.id)
            put("annotation_id", reply.annotationId)
            put("author_name", reply.authorName)
            put("author_initial", reply.authorInitial)
            put("author_color_argb", reply.authorColorArgb)
            put("is_me", if (reply.isMe) 1 else 0)
            put("content", reply.content)
            put("created_at", reply.createdAt)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            "coread_replies", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    suspend fun deleteCoReadReply(replyId: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("coread_replies", "id = ?", arrayOf(replyId))
    }

    // ==================== 问题 7 / 8：多轮共读记录、发起与加入 ====================

    suspend fun seedInitialCoReadRoundsIfNeeded() = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val count = db.rawQuery("SELECT COUNT(*) FROM coread_rounds", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (count > 0) return@withContext

        val now = System.currentTimeMillis()
        val day = 86_400_000L

        db.beginTransaction()
        try {
            fun insertRound(
                id: String, bookId: String, number: Int, title: String,
                initiator: String, initInitial: String, status: String,
                startedAt: Long, finishedAt: Long?, noteCount: Int
            ) {
                val cv = ContentValues().apply {
                    put("id", id)
                    put("book_id", bookId)
                    put("round_number", number)
                    put("title", title)
                    put("initiator_name", initiator)
                    put("initiator_initial", initInitial)
                    put("status", status)
                    put("started_at", startedAt)
                    if (finishedAt != null) put("finished_at", finishedAt) else putNull("finished_at")
                    put("note_count", noteCount)
                }
                db.insertWithOnConflict("coread_rounds", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }

            fun insertPart(
                roundId: String, userId: String, name: String, initial: String,
                colorArgb: Long, progress: Float, isMe: Boolean
            ) {
                val cv = ContentValues().apply {
                    put("round_id", roundId)
                    put("user_id", userId)
                    put("name", name)
                    put("initial", initial)
                    put("color_argb", colorArgb)
                    put("progress", progress.toDouble())
                    put("is_me", if (isMe) 1 else 0)
                }
                db.insertWithOnConflict("coread_round_participants", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }

            // 《悉达多》第 1 次共读（已结营）+ 第 2 次共读（进行中，我已加入）
            insertRound("rd_sid_1", "siddhartha", 1, "初读悉达多 · 夏夜卷", "周远", "周", "FINISHED", now - 68 * day, now - 49 * day, 12)
            insertPart("rd_sid_1", "u1", "周远", "周", 0xFFC95239, 100f, true)
            insertPart("rd_sid_1", "u2", "林屿", "林", 0xFF2F7D63, 100f, false)

            insertRound("rd_sid_2", "siddhartha", 2, "秋日重读 · 第二轮", "林屿", "林", "ACTIVE", now - 9 * day, null, 5)
            insertPart("rd_sid_2", "u2", "林屿", "林", 0xFF2F7D63, 64.0f, false)
            insertPart("rd_sid_2", "u3", "沈清", "沈", 0xFF6DA7C9, 48.5f, false)
            insertPart("rd_sid_2", "u1", "周远", "周", 0xFFC95239, 32.4f, true)

            // 《看不见的城市》第 1 次共读（进行中，我尚未加入 → 方便体验「加入共读」）
            insertRound("rd_ic_1", "invisible-cities", 1, "五十五座城 · 慢读营", "沈清", "沈", "ACTIVE", now - 6 * day, null, 1)
            insertPart("rd_ic_1", "u3", "沈清", "沈", 0xFF6DA7C9, 52.8f, false)

            // 把既有示范共读划线归入对应轮次
            db.execSQL("UPDATE coread_annotations SET round_id = 'rd_sid_2' WHERE book_id = 'siddhartha' AND round_id IS NULL")
            db.execSQL("UPDATE coread_annotations SET round_id = 'rd_ic_1' WHERE book_id = 'invisible-cities' AND round_id IS NULL")

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun getAllCoReadRounds(): List<CoReadRound> = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val partMap = mutableMapOf<String, MutableList<CoReadRoundParticipant>>()
        db.rawQuery(
            "SELECT round_id, user_id, name, initial, color_argb, progress, is_me FROM coread_round_participants ORDER BY is_me DESC, progress DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val rid = c.getString(0)
                partMap.getOrPut(rid) { mutableListOf() }.add(
                    CoReadRoundParticipant(
                        userId = c.getString(1),
                        name = c.getString(2),
                        initial = c.getString(3),
                        colorArgb = c.getLong(4),
                        progress = c.getDouble(5).toFloat(),
                        isMe = c.getInt(6) != 0
                    )
                )
            }
        }

        val rounds = mutableListOf<CoReadRound>()
        db.rawQuery(
            """
            SELECT id, book_id, round_number, title, initiator_name, initiator_initial,
                   status, started_at, finished_at, note_count
            FROM coread_rounds
            ORDER BY book_id ASC, round_number DESC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                rounds.add(
                    CoReadRound(
                        id = id,
                        bookId = c.getString(1),
                        roundNumber = c.getInt(2),
                        title = c.getString(3),
                        initiatorName = c.getString(4),
                        initiatorInitial = c.getString(5),
                        status = c.getString(6),
                        startedAt = c.getLong(7),
                        finishedAt = if (c.isNull(8)) null else c.getLong(8),
                        noteCount = c.getInt(9),
                        participants = partMap[id].orEmpty()
                    )
                )
            }
        }
        rounds
    }

    suspend fun createCoReadRound(
        bookId: String,
        title: String,
        initiatorName: String,
        initiatorInitial: String,
        initiatorColorArgb: Long,
        initiatorProgress: Float
    ): CoReadRound = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val maxNum = db.rawQuery(
            "SELECT COALESCE(MAX(round_number), 0) FROM coread_rounds WHERE book_id = ?",
            arrayOf(bookId)
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        val nextNum = maxNum + 1
        val id = "rd_${System.currentTimeMillis()}"
        val now = System.currentTimeMillis()
        val finalTitle = title.trim().ifBlank { "第 $nextNum 次共读" }

        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("id", id)
                put("book_id", bookId)
                put("round_number", nextNum)
                put("title", finalTitle)
                put("initiator_name", initiatorName)
                put("initiator_initial", initiatorInitial)
                put("status", "ACTIVE")
                put("started_at", now)
                putNull("finished_at")
                put("note_count", 0)
            }
            db.insertOrThrow("coread_rounds", null, cv)

            val pcv = ContentValues().apply {
                put("round_id", id)
                put("user_id", "u1")
                put("name", initiatorName)
                put("initial", initiatorInitial)
                put("color_argb", initiatorColorArgb)
                put("progress", initiatorProgress.toDouble())
                put("is_me", 1)
            }
            db.insertWithOnConflict("coread_round_participants", null, pcv, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        CoReadRound(
            id = id,
            bookId = bookId,
            roundNumber = nextNum,
            title = finalTitle,
            initiatorName = initiatorName,
            initiatorInitial = initiatorInitial,
            status = "ACTIVE",
            startedAt = now,
            finishedAt = null,
            noteCount = 0,
            participants = listOf(
                CoReadRoundParticipant("u1", initiatorName, initiatorInitial, initiatorColorArgb, initiatorProgress, true)
            )
        )
    }

    suspend fun joinCoReadRound(
        roundId: String,
        name: String,
        initial: String,
        colorArgb: Long,
        progress: Float
    ) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("round_id", roundId)
            put("user_id", "u1")
            put("name", name)
            put("initial", initial)
            put("color_argb", colorArgb)
            put("progress", progress.toDouble())
            put("is_me", 1)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            "coread_round_participants", null, cv, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    suspend fun leaveCoReadRound(roundId: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete(
            "coread_round_participants",
            "round_id = ? AND is_me = 1",
            arrayOf(roundId)
        )
    }

    suspend fun finishCoReadRound(roundId: String) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("status", "FINISHED")
            put("finished_at", System.currentTimeMillis())
        }
        dbHelper.writableDatabase.update("coread_rounds", cv, "id = ?", arrayOf(roundId))
    }

    // ==================== 问题 4：阅读器底栏阅读统计 ====================

    suspend fun loadBookReadingStatSummary(bookId: String): BookReadingStatSummary =
        withContext(Dispatchers.IO) {
            val db = dbHelper.readableDatabase
            val todayKey = dateKeyOf(Date())

            var bookLocal = 0L
            var bookWeRead = 0L
            db.rawQuery(
                "SELECT reader_seconds, weread_seconds FROM book_reading_stats WHERE book_id = ?",
                arrayOf(bookId)
            ).use { c ->
                if (c.moveToFirst()) {
                    bookLocal = c.getLong(0).coerceAtLeast(0L)
                    bookWeRead = c.getLong(1).coerceAtLeast(0L)
                }
            }

            var allLocal = 0L
            var allDailyWeRead = 0L
            var todaySec = 0L
            val dailyLocalMap = mutableMapOf<String, Long>()
            val dailyWeReadMap = mutableMapOf<String, Long>()

            db.rawQuery(
                "SELECT date_key, reader_seconds, weread_seconds FROM daily_reading_stats",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val k = c.getString(0)
                    val lSec = c.getLong(1).coerceAtLeast(0L)
                    val wSec = c.getLong(2).coerceAtLeast(0L)
                    dailyLocalMap[k] = lSec
                    dailyWeReadMap[k] = wSec
                    allLocal += lSec
                    allDailyWeRead += wSec
                    if (k == todayKey) todaySec = lSec + wSec
                }
            }

            var allBookWeRead = 0L
            db.rawQuery(
                "SELECT COALESCE(SUM(weread_seconds), 0) FROM book_reading_stats",
                null
            ).use { c ->
                if (c.moveToFirst()) allBookWeRead = c.getLong(0).coerceAtLeast(0L)
            }

            val cal = Calendar.getInstance()
            val labelFmt = SimpleDateFormat("M/d", Locale.US)
            val points = mutableListOf<DailyStatPoint>()
            cal.add(Calendar.DAY_OF_YEAR, -6)
            for (i in 0 until 7) {
                val dk = dateKeyOf(cal.time)
                val label = if (i == 6) "今日" else labelFmt.format(cal.time)
                points.add(
                    DailyStatPoint(
                        dateKey = dk,
                        label = label,
                        localSeconds = dailyLocalMap[dk] ?: 0L,
                        wereadSeconds = dailyWeReadMap[dk] ?: 0L
                    )
                )
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }

            BookReadingStatSummary(
                bookLocalSeconds = bookLocal,
                bookWeReadSeconds = bookWeRead,
                allLocalSeconds = allLocal,
                allWeReadSeconds = maxOf(allBookWeRead, allDailyWeRead),
                todaySeconds = todaySec,
                last7Days = points
            )
        }

    private fun dateKeyOf(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
}

object BookSearchEngine {
    fun search(doc: ReaderDocument, query: String, maxResults: Int = 80): List<SearchHit> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val hits = mutableListOf<SearchHit>()

        for (chapter in doc.chapters) {
            val canonical = chapter.canonicalPlainText()
            var fromIdx = 0
            while (fromIdx < canonical.length && hits.size < maxResults) {
                val found = canonical.indexOf(needle, startIndex = fromIdx, ignoreCase = true)
                if (found < 0) break
                val snipStart = (found - 16).coerceAtLeast(0)
                val snipEnd = (found + needle.length + 28).coerceAtMost(canonical.length)
                val rawBefore = canonical.substring(snipStart, found)
                    .replace(FOOTNOTE_PLACEHOLDER_CHAR.toString(), "")
                    .replace('\n', ' ')
                val rawMatch = canonical.substring(found, (found + needle.length).coerceAtMost(canonical.length))
                val rawAfter = canonical.substring((found + needle.length).coerceAtMost(canonical.length), snipEnd)
                    .replace(FOOTNOTE_PLACEHOLDER_CHAR.toString(), "")
                    .replace('\n', ' ')

                val prefix = if (snipStart > 0) "…" else ""
                val suffix = if (snipEnd < canonical.length) "…" else ""
                val snippet = "$prefix$rawBefore$rawMatch$rawAfter$suffix"
                val matchStart = prefix.length + rawBefore.length

                hits.add(
                    SearchHit(
                        chapterIndex = chapter.index,
                        chapterTitle = chapter.title,
                        charOffset = found,
                        matchLength = needle.length,
                        snippet = snippet,
                        snippetMatchStart = matchStart
                    )
                )
                fromIdx = found + needle.length.coerceAtLeast(1)
            }
            if (hits.size >= maxResults) break
        }
        return hits
    }
}
