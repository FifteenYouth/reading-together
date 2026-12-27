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
    SQLiteOpenHelper(context, "dengye_reader.db", null, 11) {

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

        createBookmarkTables(db)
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
        createScopedReadingStatsTables(db)
        createEditionTable(db)
        ReadingHistoryStore.createTables(db)
        ScopedAnnotationStore.createTables(db)
        createPendingUploadTables(db)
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
        if (oldVersion < 5) {
            purgeLegacyDemoRows(db)
        }
        if (oldVersion < 6) {
            runCatching { db.execSQL("ALTER TABLE coread_round_participants ADD COLUMN avatar_url TEXT") }
            runCatching { db.execSQL("ALTER TABLE coread_annotations ADD COLUMN author_avatar_url TEXT") }
            runCatching { db.execSQL("ALTER TABLE coread_replies ADD COLUMN author_avatar_url TEXT") }
        }
        if (oldVersion < 9) createEditionTable(db)
        if (oldVersion < 7) createScopedReadingStatsTables(db)
        if (oldVersion < 8) {
            ReadingHistoryStore.createTables(db)
            ScopedAnnotationStore.createTables(db)
        }
        if (oldVersion < 10) createPendingUploadTables(db)
        if (oldVersion < 11) createBookmarkTables(db)
    }

    private fun createBookmarkTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS bookmarks (
                id TEXT PRIMARY KEY,
                book_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                chapter_title TEXT NOT NULL,
                char_offset INTEGER NOT NULL,
                excerpt TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                owner_key TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_bm_book_ch ON bookmarks(book_id, chapter_index)")
        val columns = db.rawQuery("PRAGMA table_info(bookmarks)", null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(1)) }
        }
        if ("owner_key" !in columns) db.execSQL("ALTER TABLE bookmarks ADD COLUMN owner_key TEXT")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS scoped_bookmark_deletions (
                owner_key TEXT NOT NULL,
                book_id TEXT NOT NULL,
                id TEXT NOT NULL,
                PRIMARY KEY(owner_key, book_id, id)
            )
        """.trimIndent())
    }

    private fun createPendingUploadTables(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS pending_reading_uploads (
                operation_id TEXT PRIMARY KEY,
                owner_key TEXT NOT NULL,
                book_id TEXT NOT NULL,
                date_key TEXT NOT NULL,
                seconds INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
        """.trimIndent())
    }

    internal data class PendingReadingUpload(
        val operationId: String,
        val ownerKey: String,
        val bookId: String,
        val dateKey: String,
        val seconds: Int
    )

    private fun createEditionTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS selected_weread_edition (
            owner_key TEXT NOT NULL, book_id TEXT NOT NULL, edition_id TEXT NOT NULL,
            PRIMARY KEY(owner_key, book_id))""")
    }

    private fun createScopedReadingStatsTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS known_local_stats_books (book_id TEXT PRIMARY KEY)")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS private_import_reading_receipts (
                content_sha256 TEXT PRIMARY KEY,
                weread_book_id TEXT,
                weread_seconds INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS private_stats_identity (
                book_id TEXT PRIMARY KEY,
                content_sha256 TEXT NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS scoped_book_reading_stats (
                owner_key TEXT NOT NULL,
                book_id TEXT NOT NULL,
                reader_seconds INTEGER NOT NULL DEFAULT 0,
                weread_seconds INTEGER NOT NULL DEFAULT 0,
                cloud_reader_seconds INTEGER NOT NULL DEFAULT 0,
                cloud_weread_seconds INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (owner_key, book_id)
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS scoped_weread_book_daily (
                owner_key TEXT NOT NULL,
                book_id TEXT NOT NULL,
                date_key TEXT NOT NULL,
                weread_seconds INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (owner_key, book_id, date_key)
            )
        """.trimIndent())
    }

    internal fun purgeLegacyDemoRows(db: SQLiteDatabase) {
        val demoBookIds = LEGACY_DEMO_BOOK_IDS.toTypedArray()
        val ph = demoBookIds.joinToString(",") { "?" }
        runCatching { db.delete("annotations", "book_id IN ($ph)", demoBookIds) }
        runCatching { db.delete("bookmarks", "book_id IN ($ph)", demoBookIds) }
        runCatching { db.delete("book_reading_stats", "book_id IN ($ph)", demoBookIds) }
        runCatching { db.delete("weread_book_daily", "book_id IN ($ph)", demoBookIds) }
        runCatching {
            db.delete(
                "coread_replies",
                "id LIKE 'cr_reply_seed_%' OR annotation_id IN ('cr_sid_1','cr_sid_2','cr_sid_3','cr_sid_4','cr_sid_5','cr_ic_1')",
                null
            )
        }
        runCatching {
            db.delete(
                "coread_annotations",
                "book_id IN ($ph) OR id LIKE 'cr_sid_%' OR id LIKE 'cr_ic_%'",
                demoBookIds
            )
        }
        runCatching {
            db.delete(
                "coread_round_participants",
                "round_id IN ('rd_sid_1','rd_sid_2','rd_ic_1')",
                null
            )
        }
        runCatching {
            db.delete(
                "coread_rounds",
                "book_id IN ($ph) OR id IN ('rd_sid_1','rd_sid_2','rd_ic_1')",
                demoBookIds
            )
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
                avatar_url TEXT,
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
                round_id TEXT,
                author_avatar_url TEXT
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
                created_at INTEGER NOT NULL,
                author_avatar_url TEXT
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

internal fun selectedEdition(db: SQLiteDatabase, owner: String, bookId: String): String? =
    db.rawQuery("SELECT edition_id FROM selected_weread_edition WHERE owner_key=? AND book_id=?",
        arrayOf(owner, bookId)).use { if (it.moveToFirst()) it.getString(0) else null }

class AnnotationRepository(context: Context) {
    private val dbHelper = DengyeDatabaseHelper(context.applicationContext)

    suspend fun getAnnotationsForBook(bookId: String, cloudOwnerKey: String? = null): List<BookAnnotation> = withContext(Dispatchers.IO) {
        val db=dbHelper.writableDatabase
        if(cloudOwnerKey==null) markKnownLocal(db,setOf(bookId))
        ScopedAnnotationStore.read(db,bookId,cloudOwnerKey)
    }

    suspend fun upsertAnnotation(annotation: BookAnnotation, cloudOwnerKey: String? = null) = withContext(Dispatchers.IO) {
        val db=dbHelper.writableDatabase
        if(cloudOwnerKey==null) markKnownLocal(db,setOf(annotation.bookId))
        ScopedAnnotationStore.upsert(db,annotation,cloudOwnerKey)
    }

    suspend fun deleteAnnotation(id:String,cloudOwnerKey:String?=null,bookId:String?=null) = withContext(Dispatchers.IO) {
        ScopedAnnotationStore.delete(dbHelper.writableDatabase,id,cloudOwnerKey,bookId)
    }

    suspend fun replaceWeReadAnnotationsForBook(bookId:String,annotations:List<BookAnnotation>,cloudOwnerKey:String?=null) {
        mergeWeReadAnnotationsForBook(bookId,annotations,true,cloudOwnerKey)
    }

    suspend fun mergeWeReadAnnotationsForBook(bookId:String,annotations:List<BookAnnotation>,replaceComplete:Boolean,
        cloudOwnerKey:String?=null):List<BookAnnotation> = withContext(Dispatchers.IO) {
        val db=dbHelper.writableDatabase
        if(cloudOwnerKey==null) markKnownLocal(db,setOf(bookId))
        ScopedAnnotationStore.mergeWeRead(db,bookId,annotations,replaceComplete,cloudOwnerKey)
    }

    suspend fun cacheVerifiedCloudAnnotations(cloudOwnerKey:String,bookId:String,annotations:List<BookAnnotation>) = withContext(Dispatchers.IO) {
        ScopedAnnotationStore.cacheVerifiedCloud(dbHelper.writableDatabase,cloudOwnerKey,bookId,annotations)
    }

    suspend fun annotationTombstones(cloudOwnerKey: String, bookId: String): Set<String> =
        withContext(Dispatchers.IO) {
            ScopedAnnotationStore.tombstones(dbHelper.readableDatabase, cloudOwnerKey, bookId)
        }

    suspend fun clearAnnotationTombstones(cloudOwnerKey: String, bookId: String, ids: Collection<String>) =
        withContext(Dispatchers.IO) {
            ScopedAnnotationStore.clearTombstones(dbHelper.writableDatabase, cloudOwnerKey, bookId, ids)
        }

    suspend fun upsertWeReadBookStats(
        bookId: String,
        totalWeReadSeconds: Long?,
        dailySecondsByDate: Map<String, Long>,
        cloudOwnerKey: String? = null,
        bookTitle: String? = null,
        wereadBookId: String? = null,
        bookAuthor: String? = null
    ) = withContext(Dispatchers.IO) {
        writeWeReadStats(bookId, totalWeReadSeconds, dailySecondsByDate, cloudOwnerKey, bookTitle, wereadBookId, bookAuthor)
    }

    /** One account, one book, one transaction. MAX is only meaningful within an edition. */
    suspend fun switchWeReadEdition(
        book: BookItem, owner: String?, editionId: String, total: Long?, days: Map<String, Long>,
        notes: List<BookAnnotation>
    ): List<BookAnnotation> = withContext(Dispatchers.IO) {
        owner?.let(::requireReadingStatsOwner)
        require(editionId.isNotBlank() && editionId != book.wereadBookId)
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            if (owner == null) {
                db.execSQL("UPDATE book_reading_stats SET weread_seconds=0 WHERE book_id=?", arrayOf(book.id))
                db.delete("weread_book_daily", "book_id=?", arrayOf(book.id))
                if (book.isPrivateImport && !book.contentSha256.isNullOrBlank())
                    db.delete("private_import_reading_receipts", "content_sha256=?", arrayOf(book.contentSha256.lowercase(Locale.ROOT)))
            } else {
                val args = arrayOf(owner, book.id)
                db.execSQL("UPDATE scoped_book_reading_stats SET weread_seconds=0,cloud_weread_seconds=0 WHERE owner_key=? AND book_id=?", args)
                db.delete("scoped_weread_book_daily", "owner_key=? AND book_id=?", args)
                db.delete("verified_cloud_weread_daily", "owner_key=? AND book_id=?", args)
                db.execSQL("INSERT OR REPLACE INTO selected_weread_edition VALUES(?,?,?)", arrayOf(owner, book.id, editionId))
            }
            ReadingHistoryStore.rememberMetadata(db, owner, book.id, book.title, book.author, editionId, verifiedSource = true)
            writeWeReadStats(book.id, total, days, owner, book.title, editionId, book.author)
            val saved = ScopedAnnotationStore.mergeWeRead(db, book.id, notes, true, owner)
            db.setTransactionSuccessful()
            saved
        } finally { db.endTransaction() }
    }

    private fun writeWeReadStats(
        bookId: String,
        totalWeReadSeconds: Long?,
        dailySecondsByDate: Map<String, Long>,
        cloudOwnerKey: String? = null,
        bookTitle: String? = null,
        wereadBookId: String? = null,
        bookAuthor: String? = null
    ) {
        cloudOwnerKey?.let(::requireReadingStatsOwner)
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        val safeTotal = totalWeReadSeconds?.coerceAtLeast(0L)
        db.beginTransaction()
        try {
            if (cloudOwnerKey == null) markKnownLocal(db, setOf(bookId))
            ReadingHistoryStore.rememberMetadata(db, cloudOwnerKey, bookId, bookTitle, bookAuthor, wereadBookId,
                verifiedSource = (safeTotal ?: 0L) > 0L || dailySecondsByDate.values.any { it > 0L })
            if (safeTotal != null && cloudOwnerKey == null) {
                db.execSQL("""
                    INSERT INTO book_reading_stats(book_id, reader_seconds, weread_seconds, updated_at)
                    VALUES (?, 0, ?, ?)
                    ON CONFLICT(book_id) DO UPDATE SET
                        weread_seconds = MAX(weread_seconds, excluded.weread_seconds), updated_at = excluded.updated_at
                """.trimIndent(), arrayOf<Any>(bookId, safeTotal, now))
            } else if (safeTotal != null && cloudOwnerKey != null) db.execSQL("""
                INSERT INTO scoped_book_reading_stats(owner_key, book_id, weread_seconds, updated_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(owner_key, book_id) DO UPDATE SET
                    weread_seconds = MAX(weread_seconds, excluded.weread_seconds), updated_at = excluded.updated_at
            """.trimIndent(), arrayOf<Any>(cloudOwnerKey, bookId, safeTotal, now))

            for ((dateKey, secs) in dailySecondsByDate) {
                if (secs < 0L || !isReadingDateKey(dateKey)) continue
                if (cloudOwnerKey == null) {
                    db.execSQL("""
                        INSERT INTO weread_book_daily(book_id, date_key, weread_seconds, updated_at)
                        VALUES (?, ?, ?, ?)
                        ON CONFLICT(book_id, date_key) DO UPDATE SET
                            weread_seconds = MAX(weread_seconds, excluded.weread_seconds), updated_at = excluded.updated_at
                    """.trimIndent(), arrayOf<Any>(bookId, dateKey, secs, now))
                } else db.execSQL("""
                    INSERT INTO scoped_weread_book_daily(owner_key, book_id, date_key, weread_seconds, updated_at)
                    VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT(owner_key, book_id, date_key) DO UPDATE SET
                        weread_seconds = MAX(weread_seconds, excluded.weread_seconds), updated_at = excluded.updated_at
                """.trimIndent(), arrayOf<Any>(cloudOwnerKey, bookId, dateKey, secs, now))
            }
            // Legacy aggregate daily WeRead history is preserved verbatim, not overwritten by
            // a single account or treated as allocatable current-shelf reading time.
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** Public cloud counts are verified snapshots: cache separately from local seconds, never add
     * the same synchronized reading again or attribute an old unscoped public cache to a user. */
    suspend fun cacheVerifiedCloudBookTimes(cloudOwnerKey: String, bookTimes: Map<String, BookReadingTime>) = withContext(Dispatchers.IO) {
        requireReadingStatsOwner(cloudOwnerKey)
        require(cloudOwnerKey != UNASSIGNED_REMOTE_STATS_OWNER) { "未登录的书目不能缓存云端账号记录" }
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for ((id, time) in bookTimes) {
                if (id.isBlank()) continue
                val selected = selectedEdition(db, cloudOwnerKey, id)
                val imported = if (selected == null || selected == time.wereadBookId) time.wereadSeconds else 0L
                db.execSQL("""
                    INSERT INTO scoped_book_reading_stats(owner_key, book_id, cloud_reader_seconds, cloud_weread_seconds, updated_at)
                    VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT(owner_key, book_id) DO UPDATE SET
                        cloud_reader_seconds = MAX(cloud_reader_seconds, excluded.cloud_reader_seconds),
                        cloud_weread_seconds = MAX(cloud_weread_seconds, excluded.cloud_weread_seconds),
                        updated_at = excluded.updated_at
                """.trimIndent(), arrayOf<Any>(cloudOwnerKey, id, time.readerSeconds.coerceAtLeast(0), imported.coerceAtLeast(0), now))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    suspend fun loadLocalWereadDailyMap(cloudOwnerKey: String, bookId: String): Map<String, Long> =
        withContext(Dispatchers.IO) {
            requireReadingStatsOwner(cloudOwnerKey)
            val out = mutableMapOf<String, Long>()
            dbHelper.readableDatabase.rawQuery(
                "SELECT date_key, weread_seconds FROM scoped_weread_book_daily WHERE owner_key=? AND book_id=? AND weread_seconds>0",
                arrayOf(cloudOwnerKey, bookId)
            ).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getLong(1).coerceAtLeast(0L) }
            out
        }

    private fun markKnownLocal(db: SQLiteDatabase, ids: Set<String>) {
        if (ids.isEmpty()) return
        val ownTransaction = !db.inTransaction()
        if (ownTransaction) db.beginTransaction()
        try {
            db.compileStatement("INSERT OR IGNORE INTO known_local_stats_books(book_id) VALUES (?)").use { statement ->
                ids.filter(String::isNotBlank).forEach { id -> statement.bindString(1, id); statement.executeInsert() }
            }
            if (ownTransaction) db.setTransactionSuccessful()
        } finally { if (ownTransaction) db.endTransaction() }
    }

    private fun readBookTimes(db: SQLiteDatabase, ids: Set<String>, owner: String?): Map<String, BookReadingTime> = buildMap {
        owner?.let(::requireReadingStatsOwner)
        // Android SQLite's parameter limit varies by release; don't bind an unbounded library in one query.
        for (chunk in ids.filter(String::isNotBlank).chunked(400)) {
            val ph = chunk.joinToString(",") { "?" }
            val sql = if (owner == null) "SELECT book_id, reader_seconds, weread_seconds FROM book_reading_stats WHERE book_id IN ($ph)"
                else "SELECT book_id, MAX(reader_seconds, cloud_reader_seconds), MAX(weread_seconds, cloud_weread_seconds) FROM scoped_book_reading_stats WHERE owner_key = ? AND book_id IN ($ph)"
            val args = if (owner == null) chunk.toTypedArray() else (listOf(owner) + chunk).toTypedArray()
            db.rawQuery(sql, args).use { c ->
                while (c.moveToNext()) put(c.getString(0), BookReadingTime(c.getLong(1).coerceAtLeast(0L), c.getLong(2).coerceAtLeast(0L)))
            }
        }
    }

    /** Exact book identities only. Calling with known private/local IDs also establishes provenance
     * for their pre-upgrade records; unscoped legacy public rows are never assigned to an account. */
    suspend fun loadShelfBookTimes(localBookIds: Set<String>, sharedBookIds: Set<String>, cloudOwnerKey: String?): Map<String, BookReadingTime> = withContext(Dispatchers.IO) {
        cloudOwnerKey?.let(::requireReadingStatsOwner)
        val db = dbHelper.writableDatabase
        markKnownLocal(db, localBookIds)
        val shared = if (cloudOwnerKey != null) readBookTimes(db, sharedBookIds - localBookIds, cloudOwnerKey) else emptyMap()
        shared + readBookTimes(db, localBookIds, null)
    }

    /** A permanently deleted private file may later be imported with a different app UUID. The
     * exact content digest, never title/author similarity, enables restoring its prior imported total. */
    suspend fun archivePrivateImportReadingTime(contentSha256: String, bookId: String, wereadBookId: String?) = withContext(Dispatchers.IO) {
        val digest = contentSha256.lowercase(Locale.ROOT)
        require(Regex("[a-f0-9]{64}").matches(digest) && bookId.isNotBlank()) { "本机书籍指纹无效" }
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            markKnownLocal(db, setOf(bookId))
            val seconds = readBookTimes(db, setOf(bookId), null)[bookId]?.wereadSeconds ?: 0L
            db.execSQL("INSERT OR REPLACE INTO private_stats_identity(book_id, content_sha256) VALUES (?, ?)", arrayOf(bookId, digest))
            val linked = wereadBookId?.trim()?.takeIf(String::isNotBlank).orEmpty()
            if (seconds > 0L || linked.isNotBlank()) db.execSQL("""
                INSERT INTO private_import_reading_receipts(content_sha256, weread_book_id, weread_seconds, updated_at)
                VALUES (?, NULLIF(?, ''), ?, ?)
                ON CONFLICT(content_sha256) DO UPDATE SET
                    weread_book_id = COALESCE(excluded.weread_book_id, weread_book_id),
                    weread_seconds = MAX(weread_seconds, excluded.weread_seconds), updated_at = excluded.updated_at
            """.trimIndent(), arrayOf<Any>(digest, linked, seconds, System.currentTimeMillis()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** Restore only imported lifetime and its original link. Never copy active reader seconds,
     * historical days, bookmarks, reviews or progress to a new edition ID. Idempotent. */
    suspend fun restorePrivateImportReadingTime(contentSha256: String, newBookId: String): String? = withContext(Dispatchers.IO) {
        val digest = contentSha256.lowercase(Locale.ROOT)
        require(Regex("[a-f0-9]{64}").matches(digest) && newBookId.isNotBlank()) { "本机书籍指纹无效" }
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            markKnownLocal(db, setOf(newBookId))
            db.execSQL("INSERT OR REPLACE INTO private_stats_identity(book_id, content_sha256) VALUES (?, ?)", arrayOf(newBookId, digest))
            val prior = db.rawQuery("SELECT weread_book_id, weread_seconds FROM private_import_reading_receipts WHERE content_sha256 = ?", arrayOf(digest)).use { c ->
                if (c.moveToFirst()) (if (c.isNull(0)) null else c.getString(0)) to c.getLong(1).coerceAtLeast(0L) else null
            }
            if (prior != null) db.execSQL("""
                INSERT INTO book_reading_stats(book_id, reader_seconds, weread_seconds, updated_at)
                VALUES (?, 0, ?, ?)
                ON CONFLICT(book_id) DO UPDATE SET
                    weread_seconds = MAX(weread_seconds, excluded.weread_seconds), updated_at = excluded.updated_at
            """.trimIndent(), arrayOf<Any>(newBookId, prior.second, System.currentTimeMillis()))
            db.setTransactionSuccessful()
            prior?.first
        } finally { db.endTransaction() }
    }

    suspend fun getBookmarksForBook(bookId: String, cloudOwnerKey: String? = null): List<BookBookmark> = withContext(Dispatchers.IO) {
        val list = mutableListOf<BookBookmark>()
        val db = dbHelper.readableDatabase
        val selection = if (cloudOwnerKey == null) "book_id = ? AND owner_key IS NULL" else "book_id = ? AND owner_key = ?"
        val args = if (cloudOwnerKey == null) arrayOf(bookId) else arrayOf(bookId, cloudOwnerKey)
        db.rawQuery(
            """
            SELECT id, book_id, chapter_index, chapter_title, char_offset, excerpt, created_at
            FROM bookmarks
            WHERE $selection
            ORDER BY created_at DESC
            """.trimIndent(),
            args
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

    suspend fun addBookmark(bookmark: BookBookmark, cloudOwnerKey: String? = null) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id", bookmark.id)
            put("book_id", bookmark.bookId)
            put("chapter_index", bookmark.chapterIndex)
            put("chapter_title", bookmark.chapterTitle)
            put("char_offset", bookmark.charOffset)
            put("excerpt", bookmark.excerpt)
            put("created_at", bookmark.createdAt)
            put("owner_key", cloudOwnerKey)
        }
        val db = dbHelper.writableDatabase
        db.insertWithOnConflict("bookmarks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        if (cloudOwnerKey != null) db.delete("scoped_bookmark_deletions",
            "owner_key=? AND book_id=? AND id=?",
            arrayOf(cloudOwnerKey, bookmark.bookId, bookmark.id))
    }

    suspend fun deleteBookmark(id: String, cloudOwnerKey: String? = null, bookId: String? = null) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        if (cloudOwnerKey == null) db.delete("bookmarks", "id = ? AND owner_key IS NULL", arrayOf(id))
        else {
            db.delete("bookmarks", "id = ? AND owner_key = ?", arrayOf(id, cloudOwnerKey))
            if (!bookId.isNullOrBlank()) db.execSQL(
                "INSERT OR IGNORE INTO scoped_bookmark_deletions(owner_key, book_id, id) VALUES(?,?,?)",
                arrayOf(cloudOwnerKey, bookId, id)
            )
        }
    }

    /** Merges verified cloud bookmarks with local rows and tombstones. Returns
     * (rows still missing on the server, merged list for the UI). */
    suspend fun reconcileCloudBookmarks(
        bookId: String,
        cloudOwnerKey: String,
        remote: List<BookBookmark>
    ): Pair<List<BookBookmark>, List<BookBookmark>> = withContext(Dispatchers.IO) {
        requireReadingStatsOwner(cloudOwnerKey)
        val db = dbHelper.writableDatabase
        val deleted = buildSet {
            db.rawQuery("SELECT id FROM scoped_bookmark_deletions WHERE owner_key=? AND book_id=?",
                arrayOf(cloudOwnerKey, bookId)).use { c -> while (c.moveToNext()) add(c.getString(0)) }
        }
        val remoteById = remote.filter { it.bookId == bookId }.associateBy { it.id }
        for ((id, bm) in remoteById) {
            if (id !in deleted) {
                val values = ContentValues().apply {
                    put("id", bm.id); put("book_id", bm.bookId); put("chapter_index", bm.chapterIndex)
                    put("chapter_title", bm.chapterTitle); put("char_offset", bm.charOffset)
                    put("excerpt", bm.excerpt); put("created_at", bm.createdAt); put("owner_key", cloudOwnerKey)
                }
                db.insertWithOnConflict("bookmarks", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
        val localRows = getBookmarksForBook(bookId, cloudOwnerKey)
        val merged = (remoteById.values.filter { it.id !in deleted } + localRows).distinctBy { it.id }
            .sortedByDescending { it.createdAt }
        val toPush = localRows.filter { it.id !in remoteById }
        toPush to merged
    }

    suspend fun recordReadingSeconds(bookId: String, deltaSeconds: Int, cloudOwnerKey: String? = null,
        bookTitle: String? = null, dateKey: String = readingDateKey(), bookAuthor: String? = null,
        operationId: String = "rd_${java.util.UUID.randomUUID()}") = withContext(Dispatchers.IO) {
        if (deltaSeconds <= 0) return@withContext
        cloudOwnerKey?.let(::requireReadingStatsOwner)
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        require(isReadingDateKey(dateKey)) { "阅读日期无效" }
        val todayKey = dateKey
        val canUpload = cloudOwnerKey != null && cloudOwnerKey != UNASSIGNED_REMOTE_STATS_OWNER

        db.beginTransaction()
        try {
            if (canUpload) {
                db.execSQL("""
                    INSERT INTO pending_reading_uploads(operation_id,owner_key,book_id,date_key,seconds,created_at)
                    VALUES(?,?,?,?,?,?)
                """.trimIndent(), arrayOf<Any>(operationId, cloudOwnerKey!!, bookId, todayKey, deltaSeconds, now))
            }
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
            if (cloudOwnerKey == null) {
                markKnownLocal(db, setOf(bookId))
                db.execSQL("""
                    INSERT INTO book_reading_stats(book_id, reader_seconds, weread_seconds, updated_at)
                    VALUES (?, ?, 0, ?)
                    ON CONFLICT(book_id) DO UPDATE SET
                        reader_seconds = reader_seconds + excluded.reader_seconds, updated_at = excluded.updated_at
                """.trimIndent(), arrayOf<Any>(bookId, deltaSeconds, now))
            } else db.execSQL("""
                INSERT INTO scoped_book_reading_stats(owner_key, book_id, reader_seconds, updated_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(owner_key, book_id) DO UPDATE SET
                    reader_seconds = reader_seconds + excluded.reader_seconds, updated_at = excluded.updated_at
            """.trimIndent(), arrayOf<Any>(cloudOwnerKey, bookId, deltaSeconds, now))
            ReadingHistoryStore.recordReader(db,cloudOwnerKey,bookId,todayKey,deltaSeconds,now,bookTitle,bookAuthor)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    internal suspend fun pendingReadingUploads(ownerKey: String, limit: Int = 200): List<DengyeDatabaseHelper.PendingReadingUpload> =
        withContext(Dispatchers.IO) {
            requireReadingStatsOwner(ownerKey)
            if (ownerKey == UNASSIGNED_REMOTE_STATS_OWNER) return@withContext emptyList()
            val out = mutableListOf<DengyeDatabaseHelper.PendingReadingUpload>()
            dbHelper.readableDatabase.rawQuery("""
                SELECT operation_id,owner_key,book_id,date_key,seconds FROM pending_reading_uploads
                WHERE owner_key=? ORDER BY created_at ASC LIMIT ?
            """.trimIndent(), arrayOf(ownerKey, limit.toString())).use { c ->
                while (c.moveToNext()) out.add(DengyeDatabaseHelper.PendingReadingUpload(
                    c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4)))
            }
            out
        }

    suspend fun acknowledgeReadingUploads(operationIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (operationIds.isEmpty()) return@withContext
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            for (id in operationIds) db.delete("pending_reading_uploads", "operation_id=?", arrayOf(id))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    suspend fun loadReadingHistory(localBooks: List<BookItem>, sharedBooks: List<BookItem>,
        cloudOwnerKey: String?, endDateMillis: Long = System.currentTimeMillis(),
        excludedIds: Set<String> = emptySet()): ReadingHistory = withContext(Dispatchers.IO) {
        val db=dbHelper.writableDatabase
        markKnownLocal(db,localBooks.filter { !it.isRemoteBook || it.isPrivateImport }.map { it.id }.toSet())
        ReadingHistoryStore.load(db,localBooks,sharedBooks,cloudOwnerKey,endDateMillis,excludedIds)
    }

    suspend fun cacheVerifiedCloudDailyHistory(cloudOwnerKey: String, history: ServerReadingHistory) = withContext(Dispatchers.IO) {
        ReadingHistoryStore.cacheVerifiedCloud(dbHelper.writableDatabase,cloudOwnerKey,history)
    }

    private data class HistoricalReading(
        val readerByDate: Map<String, Long>,
        val wereadByDate: Map<String, Long>,
        val hasUnassignedWeReadHistory: Boolean
    )

    private fun historicalReading(db: SQLiteDatabase, owner: String?, excludedIds: Set<String>): HistoricalReading {
        val reader = linkedMapOf<String, Long>()
        val legacy = linkedMapOf<String, Long>()
        db.rawQuery("SELECT date_key, reader_seconds, weread_seconds FROM daily_reading_stats", null).use { c ->
            while (c.moveToNext()) {
                reader[c.getString(0)] = c.getLong(1).coerceAtLeast(0L)
                legacy[c.getString(0)] = c.getLong(2).coerceAtLeast(0L)
            }
        }
        ReadingHistoryStore.subtractExcludedReading(db, reader, excludedIds)
        val byBookDate = linkedMapOf<Pair<String, String>, Long>()
        val attributedLocal = linkedMapOf<String, Long>()
        // Only an exact known private/local ID may recover legacy per-book imported records.
        db.rawQuery("""
            SELECT COALESCE('sha:' || p.content_sha256, 'local:' || w.book_id) AS identity,
                w.date_key, MAX(w.weread_seconds), w.book_id
            FROM weread_book_daily w JOIN known_local_stats_books k ON k.book_id = w.book_id
            LEFT JOIN private_stats_identity p ON p.book_id = w.book_id
            GROUP BY identity, w.date_key, w.book_id
        """.trimIndent(), null).use { c ->
            while (c.moveToNext()) {
                val date = c.getString(1); val seconds = c.getLong(2).coerceAtLeast(0L)
                if (c.getString(3) !in excludedIds) {
                    val key = c.getString(0) to date
                    byBookDate[key] = maxOf(byBookDate[key] ?: 0L, seconds)
                }
                attributedLocal[date] = (attributedLocal[date] ?: 0L) + seconds
            }
        }
        owner?.let {
            requireReadingStatsOwner(it)
            db.rawQuery("""
                SELECT book_id,date_key,MAX(weread_seconds) FROM (
                    SELECT book_id,date_key,weread_seconds FROM scoped_weread_book_daily WHERE owner_key=?
                    UNION ALL SELECT book_id,date_key,weread_seconds FROM verified_cloud_weread_daily WHERE owner_key=?
                ) GROUP BY book_id,date_key
            """.trimIndent(), arrayOf(it,it)).use { c ->
                while (c.moveToNext()) {
                    if (c.getString(0) in excludedIds) continue
                    val key = ("shared:" + c.getString(0)) to c.getString(1)
                    byBookDate[key] = maxOf(byBookDate[key] ?: 0L, c.getLong(2).coerceAtLeast(0L))
                }
            }
        }
        val imported = byBookDate.entries.groupBy { it.key.second }.mapValues { (_, entries) -> entries.sumOf { it.value } }
        val unknownRows = db.rawQuery("""
            SELECT 1 FROM weread_book_daily w WHERE w.weread_seconds > 0 AND NOT EXISTS
                (SELECT 1 FROM known_local_stats_books k WHERE k.book_id = w.book_id) LIMIT 1
        """.trimIndent(), null).use { it.moveToFirst() }
        return HistoricalReading(reader, imported, unknownRows || legacy.any { (date, seconds) -> seconds > (attributedLocal[date] ?: 0L) })
    }

    suspend fun loadProfileStats(shelfBookIds: Set<String> = emptySet(), cloudOwnerKey: String? = null,
        excludedIds: Set<String> = emptySet()): ProfileReadingStats = withContext(Dispatchers.IO) {
        cloudOwnerKey?.let(::requireReadingStatsOwner)
        val db = dbHelper.writableDatabase
        if (cloudOwnerKey == null) markKnownLocal(db, shelfBookIds)
        val todayKey = dateKeyOf(Date())
        val history = historicalReading(db, cloudOwnerKey, excludedIds)
        val localTotal = history.readerByDate.values.sum()
        val todayLocal = history.readerByDate[todayKey] ?: 0L
        // This total consists only of the requested currently-visible shelf books; historical
        // activity never substitutes for a missing book total. Device reader time is independent.
        val wereadTotal = readBookTimes(db, shelfBookIds - excludedIds, cloudOwnerKey).values.sumOf { it.wereadSeconds }
        fun combined(date: String) = (history.readerByDate[date] ?: 0L) + (history.wereadByDate[date] ?: 0L)

        val (totalAnn,totalNotes)=ScopedAnnotationStore.counts(db,cloudOwnerKey,excludedIds)
        val cal = Calendar.getInstance()
        val levels = IntArray(84)
        for (i in 83 downTo 0) {
            val seconds = combined(dateKeyOf(cal.time))
            levels[i] = when {
                seconds >= 3600 -> 4
                seconds >= 1800 -> 3
                seconds >= 600 -> 2
                seconds > 0 -> 1
                else -> 0
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        // Historical activity is intentionally not restricted to the present-day shelf.
        val streakCal = Calendar.getInstance()
        var streak = 0
        if (combined(dateKeyOf(streakCal.time)) <= 0L) streakCal.add(Calendar.DAY_OF_YEAR, -1)
        for (step in 0 until 365) {
            if (combined(dateKeyOf(streakCal.time)) <= 0L) break
            streak += 1
            streakCal.add(Calendar.DAY_OF_YEAR, -1)
        }
        ProfileReadingStats(localSeconds = localTotal, wereadSeconds = wereadTotal, todayLocalSeconds = todayLocal,
            streakDays = streak, totalAnnotations = totalAnn, totalNotes = totalNotes, heatmapLevels = levels.toList(),
            hasUnassignedWeReadHistory = history.hasUnassignedWeReadHistory,
            hasUnassignedLegacyAnnotations = ScopedAnnotationStore.hasUnassignedLegacyAnnotations(db,cloudOwnerKey))
    }

    // ==================== 阶段 5：共读层与书友回复 ====================

    suspend fun purgeLegacyDemoData() = withContext(Dispatchers.IO) {
        dbHelper.purgeLegacyDemoRows(dbHelper.writableDatabase)
    }

    suspend fun getCoReadAnnotationsForBook(bookId: String): List<CoReadAnnotation> =
        withContext(Dispatchers.IO) {
            val db = dbHelper.readableDatabase
            val annList = mutableListOf<CoReadAnnotation>()
            db.rawQuery(
                """
                SELECT id, book_id, author_id, author_name, author_initial, author_color_argb,
                       chapter_index, chapter_title, start_offset, end_offset, quote_text,
                       thought_text, is_spoiler, created_at, round_id, author_avatar_url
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
                            createdAt = c.getLong(13),
                            roundId = if (c.isNull(14)) null else c.getString(14),
                            authorAvatarUrl = if (c.isNull(15)) null else c.getString(15)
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
                       is_me, content, created_at, author_avatar_url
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
                            createdAt = c.getLong(7),
                            authorAvatarUrl = if (c.isNull(8)) null else c.getString(8)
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
            if (!reply.authorAvatarUrl.isNullOrBlank()) put("author_avatar_url", reply.authorAvatarUrl)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            "coread_replies", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    suspend fun deleteCoReadReply(replyId: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("coread_replies", "id = ?", arrayOf(replyId))
    }

    // ==================== 问题 7 / 8：多轮共读记录、发起与加入 ====================

    suspend fun getAllCoReadRounds(): List<CoReadRound> = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val partMap = mutableMapOf<String, MutableList<CoReadRoundParticipant>>()
        db.rawQuery(
            "SELECT round_id, user_id, name, initial, color_argb, progress, is_me, avatar_url FROM coread_round_participants ORDER BY is_me DESC, progress DESC",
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
                        isMe = c.getInt(6) != 0,
                        avatarUrl = if (c.isNull(7)) null else c.getString(7)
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

    suspend fun loadBookReadingStatSummary(bookId: String, cloudOwnerKey: String? = null, excludedIds: Set<String> = emptySet()): BookReadingStatSummary =
        withContext(Dispatchers.IO) {
            cloudOwnerKey?.let(::requireReadingStatsOwner)
            val db = dbHelper.writableDatabase
            if (cloudOwnerKey == null) markKnownLocal(db, setOf(bookId))
            val book = readBookTimes(db, setOf(bookId), cloudOwnerKey)[bookId] ?: BookReadingTime(0L, 0L)
            val history = historicalReading(db, cloudOwnerKey, excludedIds)
            val todayKey = dateKeyOf(Date())
            val locals = linkedMapOf<String, Long>()
            db.rawQuery("""
                SELECT COALESCE('sha:' || p.content_sha256, 'local:' || s.book_id) AS identity, MAX(s.weread_seconds), s.book_id
                FROM book_reading_stats s JOIN known_local_stats_books k ON k.book_id=s.book_id
                LEFT JOIN private_stats_identity p ON p.book_id=s.book_id GROUP BY identity, s.book_id
            """.trimIndent(), null).use { c ->
                while (c.moveToNext()) if (c.getString(2) !in excludedIds) {
                    val key = c.getString(0)
                    locals[key] = maxOf(locals[key] ?: 0L, c.getLong(1))
                }
            }
            if (cloudOwnerKey != null) db.rawQuery("SELECT book_id, MAX(weread_seconds, cloud_weread_seconds) FROM scoped_book_reading_stats WHERE owner_key=?", arrayOf(cloudOwnerKey)).use { c ->
                while (c.moveToNext()) if (c.getString(0) !in excludedIds) locals["shared:" + c.getString(0)] = c.getLong(1).coerceAtLeast(0L)
            }
            val cal = Calendar.getInstance()
            val labelFmt = SimpleDateFormat("M/d", Locale.US)
            val points = mutableListOf<DailyStatPoint>()
            cal.add(Calendar.DAY_OF_YEAR, -6)
            for (i in 0 until 7) {
                val dk = dateKeyOf(cal.time)
                points.add(DailyStatPoint(dk, if (i == 6) "今日" else labelFmt.format(cal.time),
                    history.readerByDate[dk] ?: 0L, history.wereadByDate[dk] ?: 0L))
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            val device = if (cloudOwnerKey == null) book.readerSeconds else db.rawQuery(
                "SELECT reader_seconds FROM scoped_book_reading_stats WHERE owner_key=? AND book_id=?",
                arrayOf(cloudOwnerKey, bookId)
            ).use { if (it.moveToFirst()) it.getLong(0).coerceAtLeast(0L) else 0L }
            BookReadingStatSummary(bookLocalSeconds = book.readerSeconds, bookWeReadSeconds = book.wereadSeconds, deviceSeconds = device,
                allLocalSeconds = history.readerByDate.values.sum(), allWeReadSeconds = locals.values.sum(),
                todaySeconds = (history.readerByDate[todayKey] ?: 0L) + (history.wereadByDate[todayKey] ?: 0L), last7Days = points)
        }

    suspend fun deleteAllDataForBook(bookId: String) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("annotations", "book_id = ?", arrayOf(bookId))
            db.delete("bookmarks", "book_id = ?", arrayOf(bookId))
            // Reading history is lifetime provenance. Shelf removal/deletion changes the visible
            // ID set, never deletes the device's accrued seconds or known import history.
            db.execSQL(
                "DELETE FROM coread_replies WHERE annotation_id IN (SELECT id FROM coread_annotations WHERE book_id = ?)",
                arrayOf(bookId)
            )
            db.delete("coread_annotations", "book_id = ?", arrayOf(bookId))
            db.execSQL(
                "DELETE FROM coread_round_participants WHERE round_id IN (SELECT id FROM coread_rounds WHERE book_id = ?)",
                arrayOf(bookId)
            )
            db.delete("coread_rounds", "book_id = ?", arrayOf(bookId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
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
