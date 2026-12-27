package com.readingtogether.reader.data

import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Seven actual calendar days of history, not a projection of marked shelf books. */
@Immutable
data class ReadingHistory(val days: List<ReadingHistoryDay> = emptyList())

@Immutable
data class ReadingHistoryDay(
    val dateKey: String,
    val label: String,
    val readerSeconds: Long = 0,
    val wereadSeconds: Long = 0,
    val unattributedReaderSeconds: Long = 0,
    val unattributedWeReadSeconds: Long = 0,
    val books: List<ReadingHistoryBook> = emptyList()
)

@Immutable
data class ReadingHistoryBook(
    val bookId: String,
    val title: String?,
    val author: String? = null,
    val readerSeconds: Long = 0,
    val wereadSeconds: Long = 0
)

data class ServerDailyBookTime(
    val dateKey: String,
    val bookId: String,
    val title: String?,
    val author: String? = null,
    val wereadBookId: String? = null,
    val readerSeconds: Long = 0,
    val wereadSeconds: Long = 0
)

data class ServerDailyReadingTotal(
    val dateKey: String,
    val readerSeconds: Long = 0,
    val wereadSeconds: Long = 0,
    val unattributedReaderSeconds: Long = 0,
    val unattributedWeReadSeconds: Long = 0
)

data class ServerReadingHistory(
    val days: List<ServerDailyReadingTotal>,
    val bookTimes: List<ServerDailyBookTime>
)

fun readingDateKey(epochMillis: Long = System.currentTimeMillis()): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()

internal fun isReadingDateKey(value: String): Boolean =
    value.length == 10 && runCatching { LocalDate.parse(value).let { it.year in 1..9999 && it.toString() == value } }.getOrDefault(false)

private const val DEVICE_HISTORY_OWNER = "device"
private fun historyOwner(cloudOwnerKey: String?): String = cloudOwnerKey ?: DEVICE_HISTORY_OWNER
private fun String?.present() = this?.trim()?.takeIf { it.isNotEmpty() }
private fun safeAdd(a: Long, b: Long) = a + b.coerceIn(0L, Long.MAX_VALUE - a)
private fun Iterable<Long>.safeSum() = fold(0L, ::safeAdd)

/** A separate ledger records only actual known date + exact book + source data.
 * Old aggregate daily and cumulative per-book counters cannot be multiplied into
 * invented daily allocations. Metadata is retained only for books with records.
 */
internal object ReadingHistoryStore {
    // Device totals include signed-out owners. Remove only attributable events,
    // before computing the unassigned remainder, without destroying old history.
    fun subtractExcludedReading(db: SQLiteDatabase, totals: MutableMap<String, Long>, ids: Set<String>) {
        if (ids.isEmpty() || totals.isEmpty()) return
        for (batch in ids.chunked(500)) {
            val placeholders = batch.joinToString(",") { "?" }
            db.rawQuery("""SELECT date_key, SUM(reader_seconds) FROM reader_book_daily
                WHERE book_id IN ($placeholders) AND date_key BETWEEN ? AND ? GROUP BY date_key""",
                (batch + totals.keys.min() + totals.keys.max()).toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    val date = cursor.getString(0)
                    totals[date]?.let { totals[date] = (it - cursor.getLong(1)).coerceAtLeast(0) }
                }
            }
        }
    }

    fun createTables(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS reader_book_daily (
                owner_key TEXT NOT NULL, book_id TEXT NOT NULL, date_key TEXT NOT NULL,
                reader_seconds INTEGER NOT NULL DEFAULT 0, updated_at INTEGER NOT NULL,
                PRIMARY KEY(owner_key,book_id,date_key)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS reader_book_daily_date ON reader_book_daily(date_key, owner_key)")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS reading_history_book_metadata (
                owner_key TEXT NOT NULL, book_id TEXT NOT NULL, title TEXT, author TEXT,
                weread_book_id TEXT, updated_at INTEGER NOT NULL, PRIMARY KEY(owner_key,book_id)
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS verified_cloud_weread_daily (
                owner_key TEXT NOT NULL, book_id TEXT NOT NULL, date_key TEXT NOT NULL,
                weread_seconds INTEGER NOT NULL, PRIMARY KEY(owner_key,book_id,date_key)
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS verified_cloud_daily_totals (
                owner_key TEXT NOT NULL, date_key TEXT NOT NULL, weread_seconds INTEGER NOT NULL,
                unattributed_weread_seconds INTEGER NOT NULL, PRIMARY KEY(owner_key,date_key)
            )
        """.trimIndent())
    }

    fun rememberMetadata(db: SQLiteDatabase, owner: String?, id: String, title: String?, author: String?, wereadBookId: String?, verifiedSource: Boolean = false) {
        if (id.isBlank() || (title.present() == null && author.present() == null && wereadBookId.present() == null)) return
        db.execSQL("""
            INSERT INTO reading_history_book_metadata(owner_key,book_id,title,author,weread_book_id,updated_at)
            VALUES(?,?,?,?,?,?)
            ON CONFLICT(owner_key,book_id) DO UPDATE SET
                title=COALESCE(excluded.title,title), author=COALESCE(excluded.author,author),
                weread_book_id=${if (verifiedSource) "COALESCE(excluded.weread_book_id,weread_book_id)" else "COALESCE(weread_book_id,excluded.weread_book_id)"}, updated_at=excluded.updated_at
        """.trimIndent(), arrayOf<Any?>(historyOwner(owner), id, title.present(), author.present(), wereadBookId.present(), System.currentTimeMillis()))
    }

    fun recordReader(db: SQLiteDatabase, owner: String?, id: String, date: String, seconds: Int, now: Long,
                     title: String?, author: String?) {
        if (id.isBlank()) return // aggregate device seconds remain real even if the book is unknown
        rememberMetadata(db, owner, id, title, author, null)
        db.execSQL("""
            INSERT INTO reader_book_daily(owner_key,book_id,date_key,reader_seconds,updated_at)
            VALUES(?,?,?,?,?)
            ON CONFLICT(owner_key,book_id,date_key) DO UPDATE SET
                reader_seconds=reader_seconds+excluded.reader_seconds, updated_at=excluded.updated_at
        """.trimIndent(), arrayOf<Any>(historyOwner(owner), id, date, seconds, now))
    }

    fun cacheVerifiedCloud(db: SQLiteDatabase, owner: String, history: ServerReadingHistory) {
        requireReadingStatsOwner(owner)
        require(owner != UNASSIGNED_REMOTE_STATS_OWNER)
        val dates = history.days.map { it.dateKey }.toSet()
        require(dates.size == history.days.size && dates.size in 1..7 && dates.all(::isReadingDateKey))
        require(history.bookTimes.map { it.dateKey to it.bookId }.distinct().size == history.bookTimes.size)
        require(history.bookTimes.all { it.dateKey in dates && it.bookId.isNotBlank() && it.readerSeconds >= 0 && it.wereadSeconds >= 0 })
        require(history.days.all { it.readerSeconds >= 0 && it.wereadSeconds >= 0 &&
            it.unattributedWeReadSeconds in 0..it.wereadSeconds && it.unattributedReaderSeconds in 0..it.readerSeconds })
        db.beginTransaction()
        try {
            for (row in history.bookTimes) {
                val selected = selectedEdition(db, owner, row.bookId)
                if (selected != null && selected != row.wereadBookId) continue
                rememberMetadata(db, owner, row.bookId, row.title, row.author, row.wereadBookId, verifiedSource = row.wereadSeconds > 0)
                // Server reader rows include the phone's uploaded heartbeat. They are
                // not independent device events and must never be added to device reading.
                db.execSQL("""
                    INSERT INTO verified_cloud_weread_daily(owner_key,book_id,date_key,weread_seconds) VALUES(?,?,?,?)
                    ON CONFLICT(owner_key,book_id,date_key) DO UPDATE SET
                        weread_seconds=MAX(weread_seconds,excluded.weread_seconds)
                """.trimIndent(), arrayOf<Any>(owner,row.bookId,row.dateKey,row.wereadSeconds))
            }
            for (day in history.days) db.execSQL("""
                INSERT INTO verified_cloud_daily_totals(owner_key,date_key,weread_seconds,unattributed_weread_seconds)
                VALUES(?,?,?,?)
                ON CONFLICT(owner_key,date_key) DO UPDATE SET
                    weread_seconds=excluded.weread_seconds, unattributed_weread_seconds=excluded.unattributed_weread_seconds
            """.trimIndent(), arrayOf<Any>(owner,day.dateKey,day.wereadSeconds,day.unattributedWeReadSeconds))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    private data class BookKey(val owner: String, val id: String)
    private data class Meta(val key: BookKey, val title: String?, val author: String?, val linked: String?, val sha: String?, val current: Boolean = false)
    private data class RowKey(val date: String, val key: BookKey)
    private data class ExactEntry(var meta: Meta, var reader: Long = 0L, var imported: Long = 0L)

    fun load(db: SQLiteDatabase, localBooks: List<BookItem>, sharedBooks: List<BookItem>, owner: String?,
             endMillis: Long, excludedIds: Set<String> = emptySet()): ReadingHistory {
        owner?.let(::requireReadingStatsOwner)
        val authenticatedOwner = owner?.takeUnless { it == UNASSIGNED_REMOTE_STATS_OWNER }
        val today = LocalDate.parse(readingDateKey(endMillis))
        val first = today.minusDays(6).toString()
        val last = today.toString()
        val deviceTotals = mutableMapOf<String,Long>()
        db.rawQuery("SELECT date_key,reader_seconds FROM daily_reading_stats WHERE date_key BETWEEN ? AND ?",arrayOf(first,last)).use { c ->
            while (c.moveToNext()) deviceTotals[c.getString(0)] = c.getLong(1).coerceAtLeast(0)
        }
        subtractExcludedReading(db, deviceTotals, excludedIds)
        val currentMeta = mutableMapOf<BookKey, BookItem>()
        for (book in localBooks.filter { !it.isRemoteBook || it.isPrivateImport }) currentMeta[BookKey(DEVICE_HISTORY_OWNER,book.id)] = book
        if (authenticatedOwner != null) for (book in sharedBooks.filter { it.isRemoteBook && !it.isPrivateImport })
            currentMeta[BookKey(authenticatedOwner,book.id)] = book

        val exact = linkedMapOf<RowKey, ExactEntry>()
        val metaCache = mutableMapOf<BookKey,Meta>()
        fun meta(key: BookKey): Meta = metaCache.getOrPut(key) {
            val saved = db.rawQuery("""
                SELECT title,author,weread_book_id FROM reading_history_book_metadata WHERE owner_key=? AND book_id=?
            """.trimIndent(),arrayOf(key.owner,key.id)).use { c ->
                if(c.moveToFirst()) Triple(c.getString(0),c.getString(1),c.getString(2)) else Triple(null,null,null)
            }
            val book = currentMeta[key]
            val sha = if(key.owner == DEVICE_HISTORY_OWNER) db.rawQuery("""
                SELECT p.content_sha256,r.weread_book_id FROM private_stats_identity p
                LEFT JOIN private_import_reading_receipts r ON r.content_sha256=p.content_sha256 WHERE p.book_id=?
            """.trimIndent(),arrayOf(key.id)).use { c ->
                if(c.moveToFirst()) c.getString(0) to c.getString(1) else null
            } else null
            val currentSha = book?.takeIf { it.isPrivateImport }?.contentSha256
                ?.lowercase(Locale.ROOT)?.takeIf { it.matches(Regex("[a-f0-9]{64}")) }
            val data = Meta(key,book?.title.present()?:saved.first.present(),book?.author.present()?:saved.second.present(),
                saved.third.present()?:sha?.second.present()?:book?.wereadBookId.present(),
                sha?.first ?: currentSha,book!=null)
            // Remember previously verified per-book history before it leaves the bookshelf.
            if(book!=null) {
                rememberMetadata(db,key.owner.takeUnless { it == DEVICE_HISTORY_OWNER },key.id,
                    data.title,data.author,data.linked)
                if(currentSha!=null) db.execSQL("INSERT OR IGNORE INTO private_stats_identity(book_id,content_sha256) VALUES(?,?)",
                    arrayOf(key.id,currentSha))
            }
            data
        }
        fun entry(date:String,key:BookKey) = exact.getOrPut(RowKey(date,key)) { ExactEntry(meta(key)) }

        // Device aggregate includes all device activity. Exact public rows only
        // reveal the active verified owner's titles; other-owner seconds stay unassigned.
        val owners = listOfNotNull(DEVICE_HISTORY_OWNER,authenticatedOwner)
        val marks = owners.joinToString(",") { "?" }
        db.rawQuery("SELECT owner_key,book_id,date_key,reader_seconds FROM reader_book_daily WHERE date_key BETWEEN ? AND ? AND owner_key IN ($marks)",
            (listOf(first,last)+owners).toTypedArray()).use { c ->
            while(c.moveToNext()) if(c.getLong(3)>0) entry(c.getString(2),BookKey(c.getString(0),c.getString(1))).reader=c.getLong(3)
        }
        // Only locally verified book IDs can recover unscoped pre-v7 imports.
        db.rawQuery("""
            SELECT w.book_id,w.date_key,w.weread_seconds FROM weread_book_daily w
            JOIN known_local_stats_books k ON k.book_id=w.book_id
            WHERE w.date_key BETWEEN ? AND ?
        """.trimIndent(),arrayOf(first,last)).use { c ->
            while(c.moveToNext()) if(c.getLong(2)>0) entry(c.getString(1),BookKey(DEVICE_HISTORY_OWNER,c.getString(0))).imported=c.getLong(2)
        }
        if(authenticatedOwner!=null) {
            // Same exact records may arrive from WeRead directly and later from the cloud.
            // Take a per-book/day maximum, not a sum of copies.
            db.rawQuery("""
                SELECT book_id,date_key,MAX(weread_seconds) FROM (
                    SELECT book_id,date_key,weread_seconds FROM scoped_weread_book_daily
                        WHERE owner_key=? AND date_key BETWEEN ? AND ?
                    UNION ALL
                    SELECT book_id,date_key,weread_seconds FROM verified_cloud_weread_daily
                        WHERE owner_key=? AND date_key BETWEEN ? AND ?
                ) GROUP BY book_id,date_key
            """.trimIndent(),arrayOf(authenticatedOwner,first,last,authenticatedOwner,first,last)).use { c ->
                while(c.moveToNext()) if(c.getLong(2)>0) entry(c.getString(1),BookKey(authenticatedOwner,c.getString(0))).imported=c.getLong(2)
            }
        }
        val remoteTotals = mutableMapOf<String,Pair<Long,Long>>()
        if(authenticatedOwner!=null) db.rawQuery("""
            SELECT date_key,weread_seconds,unattributed_weread_seconds FROM verified_cloud_daily_totals
            WHERE owner_key=? AND date_key BETWEEN ? AND ?
        """.trimIndent(),arrayOf(authenticatedOwner,first,last)).use { c ->
            while(c.moveToNext()) remoteTotals[c.getString(0)] = c.getLong(1).coerceAtLeast(0) to c.getLong(2).coerceAtLeast(0)
        }
        fun edition(meta:Meta):String = if(meta.sha!=null && meta.key.owner==DEVICE_HISTORY_OWNER) "sha:${meta.sha}"
            else "${meta.key.owner}:${meta.key.id}"
        fun importedIdentity(meta:Meta):String = meta.linked?.let { "weread:$it" } ?: edition(meta)
        fun preferMeta(old:Meta,new:Meta) = if(new.current && !old.current || old.title==null && new.title!=null) new else old
        val dateFormat=DateTimeFormatter.ofPattern("M/d",Locale.US)
        return ReadingHistory((0L..6L).map { offset ->
            val day=today.minusDays(6-offset)
            val date=day.toString()
            val originals=exact.filterKeys { it.date==date && it.key.id !in excludedIds }.values
            val grouped=linkedMapOf<String,ExactEntry>()
            // Actual device reading events are additive, including re-imported copies.
            for(row in originals) {
                val group=grouped.getOrPut(edition(row.meta)) { ExactEntry(row.meta) }
                group.reader=safeAdd(group.reader,row.reader)
                group.meta=preferMeta(group.meta,row.meta)
            }
            // If a replacement exact-SHA copy is currently available, its display title
            // and ID are the same edition's best surviving metadata.
            val currentShaByEdition=currentMeta.keys.filter { it.owner==DEVICE_HISTORY_OWNER && it.id !in excludedIds }.mapNotNull { key ->
                val current=currentMeta[key] ?: return@mapNotNull null
                current.contentSha256?.lowercase(Locale.ROOT)?.takeIf { current.isPrivateImport && it.matches(Regex("[a-f0-9]{64}")) }
                    ?.let { "sha:$it" to key }
            }.toMap()
            for((key,group) in grouped) currentShaByEdition[key]?.let { group.meta=preferMeta(group.meta,meta(it)) }
            // A verified source imported on two linked editions or two devices is one
            // WeRead history. Attribute its max to a single actual book, never duplicate it.
            val winningImports=originals.filter { it.imported>0 }.groupBy { importedIdentity(it.meta) }.values.map { same ->
                same.maxWithOrNull(compareBy<ExactEntry> { it.imported }.thenBy { it.meta.current }.thenBy { it.meta.title!=null })!!
            }
            for(row in winningImports) {
                val group=grouped.getOrPut(edition(row.meta)) { ExactEntry(row.meta) }
                group.imported=safeAdd(group.imported,row.imported)
            }
            val knownReader=grouped.values.map { it.reader }.safeSum()
            val knownImported=grouped.values.map { it.imported }.safeSum()
            val exactAccountImported=originals.filter { it.meta.key.owner==authenticatedOwner && it.imported>0 }
                .groupBy { importedIdentity(it.meta) }.values.map { rows -> rows.maxOf { it.imported } }.safeSum()
            val unknownImported=remoteTotals[date]?.let { (total,unattributed) ->
                minOf(unattributed,(total-exactAccountImported).coerceAtLeast(0))
            } ?: 0L
            val deviceTotal=maxOf(deviceTotals[date]?:0L,knownReader)
            val books=grouped.values.filter { it.reader>0 || it.imported>0 }.map {
                ReadingHistoryBook(it.meta.key.id,it.meta.title,it.meta.author,it.reader,it.imported)
            }.sortedWith(compareByDescending<ReadingHistoryBook> { safeAdd(it.readerSeconds,it.wereadSeconds) }.thenBy { it.title.orEmpty() })
            ReadingHistoryDay(date,if(day==today) "今日" else day.format(dateFormat),deviceTotal,
                safeAdd(knownImported,unknownImported),deviceTotal-knownReader,unknownImported,books)
        })
    }
}
