package com.readingtogether.reader.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

/** Private legacy annotations stay in their original table. Public book notes
 * are owned by a verified server/account, not merely the reusable book ID. */
internal object ScopedAnnotationStore {
    fun createTables(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS scoped_annotations (
                owner_key TEXT NOT NULL, id TEXT NOT NULL, book_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL, chapter_title TEXT NOT NULL, start_offset INTEGER NOT NULL,
                end_offset INTEGER NOT NULL, quote_text TEXT NOT NULL, note_text TEXT NOT NULL DEFAULT '',
                style_key TEXT NOT NULL, color_key TEXT NOT NULL, source TEXT NOT NULL DEFAULT 'LOCAL',
                created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL,
                PRIMARY KEY(owner_key,book_id,id)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS scoped_annotations_order ON scoped_annotations(owner_key,book_id,chapter_index,start_offset)")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS scoped_annotation_deletions (
                owner_key TEXT NOT NULL,book_id TEXT NOT NULL,id TEXT NOT NULL,
                PRIMARY KEY(owner_key,book_id,id)
            )
        """.trimIndent())
    }
    private fun table(owner:String?)=if(owner==null) "annotations" else "scoped_annotations"
    private fun clause(owner:String?)=if(owner==null) "book_id=?" else "book_id=? AND owner_key=?"
    private fun args(id:String,owner:String?)=if(owner==null) arrayOf(id) else arrayOf(id,owner)

    fun read(db:SQLiteDatabase,bookId:String,owner:String?):List<BookAnnotation> {
        owner?.let(::requireReadingStatsOwner)
        return buildList {
            db.rawQuery("""
                SELECT id,book_id,chapter_index,chapter_title,start_offset,end_offset,quote_text,note_text,
                    style_key,color_key,source,created_at,updated_at
                FROM ${table(owner)} WHERE ${clause(owner)} ORDER BY chapter_index,start_offset,id
            """.trimIndent(),args(bookId,owner)).use { c ->
                while(c.moveToNext()) add(BookAnnotation(c.getString(0),c.getString(1),c.getInt(2),c.getString(3),
                    c.getInt(4),c.getInt(5),c.getString(6),c.getString(7),HighlightStyle.fromKey(c.getString(8)),
                    HighlightColor.fromKey(c.getString(9)),c.getString(10),c.getLong(11),c.getLong(12)))
            }
        }
    }

    private fun clearTombstone(db:SQLiteDatabase,owner:String?,bookId:String,id:String) {
        if(owner!=null) db.delete("scoped_annotation_deletions","owner_key=? AND book_id=? AND id=?",arrayOf(owner,bookId,id))
    }
    private fun tombstone(db:SQLiteDatabase,owner:String?,bookId:String,id:String) {
        if(owner!=null) db.execSQL("INSERT OR IGNORE INTO scoped_annotation_deletions(owner_key,book_id,id) VALUES(?,?,?)",
            arrayOf(owner,bookId,id))
    }

    private fun save(db:SQLiteDatabase,annotation:BookAnnotation,owner:String?,clearDeleted:Boolean=true) {
        require(annotation.id.isNotBlank()&&annotation.bookId.isNotBlank())
        owner?.let(::requireReadingStatsOwner)
        // The old private table has a global ID. Never let a malformed row
        // overwrite a different book's existing private note.
        if(owner==null) {
            val existingBook=db.rawQuery("SELECT book_id FROM annotations WHERE id=?",arrayOf(annotation.id)).use {
                if(it.moveToFirst()) it.getString(0) else null
            }
            if(existingBook!=null&&existingBook!=annotation.bookId) return
        }
        val values=ContentValues().apply {
            if(owner!=null) put("owner_key",owner)
            put("id",annotation.id); put("book_id",annotation.bookId)
            put("chapter_index",annotation.chapterIndex);put("chapter_title",annotation.chapterTitle)
            put("start_offset",annotation.startOffset);put("end_offset",annotation.endOffset)
            put("quote_text",annotation.quoteText);put("note_text",annotation.noteText)
            put("style_key",annotation.style.key);put("color_key",annotation.color.key)
            put("source",annotation.source);put("created_at",annotation.createdAt);put("updated_at",annotation.updatedAt)
        }
        check(db.insertWithOnConflict(table(owner),null,values,SQLiteDatabase.CONFLICT_REPLACE)!=-1L) { "笔记未能保存" }
        if(clearDeleted) clearTombstone(db,owner,annotation.bookId,annotation.id)
    }

    fun upsert(db:SQLiteDatabase,annotation:BookAnnotation,owner:String?) {
        db.beginTransaction()
        try {
            save(db,annotation,owner)
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
    }

    fun delete(db:SQLiteDatabase,id:String,owner:String?,bookId:String?) {
        owner?.let(::requireReadingStatsOwner)
        if(owner!=null) require(!bookId.isNullOrBlank()) { "云端删除必须包含书目" }
        db.beginTransaction()
        try {
            if(owner==null) {
                if(bookId==null) db.delete("annotations","id=?",arrayOf(id))
                else db.delete("annotations","id=? AND book_id=?",arrayOf(id,bookId))
            } else {
                db.delete("scoped_annotations","owner_key=? AND book_id=? AND id=?",arrayOf(owner,bookId!!,id))
                tombstone(db,owner,bookId,id)
            }
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
    }

    /** A partially available endpoint cannot remove notes or erase a previously
     * verified thought/anchor. Complete verified import still replaces imported
     * rows only, leaving the reader's own local highlights untouched. */
    fun mergeWeRead(db:SQLiteDatabase,bookId:String,annotations:List<BookAnnotation>,complete:Boolean,owner:String?):List<BookAnnotation> {
        require(annotations.all { it.bookId==bookId && it.id.isNotBlank() })
        owner?.let(::requireReadingStatsOwner)
        db.beginTransaction()
        try {
            val old=read(db,bookId,owner).associateBy { it.id }
            if(complete) {
                val returned=annotations.map { it.id }.toSet()
                old.values.filter { it.isFromWeRead && it.id !in returned }.forEach { tombstone(db,owner,bookId,it.id) }
                db.delete(table(owner),"${clause(owner)} AND source='WEREAD'",args(bookId,owner))
            }
            for(raw in annotations) {
                val previous=old[raw.id]
                if(previous!=null&&!previous.isFromWeRead) continue
                val incoming=raw.copy(source="WEREAD")
                var merged=if(!complete&&previous!=null&&incoming.noteText.isBlank()&&previous.noteText.isNotBlank())
                    incoming.copy(noteText=previous.noteText) else incoming
                // The current document may be unavailable. Retain the previous
                // proven position only when the exact old quote is still the same.
                if(previous?.isAnchored==true&&!merged.isAnchored&&merged.quoteText==previous.quoteText)
                    merged=merged.copy(chapterIndex=previous.chapterIndex,chapterTitle=previous.chapterTitle,
                        startOffset=previous.startOffset,endOffset=previous.endOffset)
                save(db,merged,owner)
            }
            val actual=read(db,bookId,owner).filter { it.isFromWeRead }
            db.setTransactionSuccessful()
            return actual
        } finally {db.endTransaction()}
    }

    /** The server response is authenticated and exact-book scoped, yet may be
     * older than unacknowledged local edits. Merge with timestamps and tombstones
     * instead of replacing all device notes. */
    fun cacheVerifiedCloud(db:SQLiteDatabase,owner:String,bookId:String,annotations:List<BookAnnotation>) {
        requireReadingStatsOwner(owner);require(owner!=UNASSIGNED_REMOTE_STATS_OWNER)
        require(bookId.isNotBlank()&&annotations.all { it.bookId==bookId&&it.id.isNotBlank()&&
            it.source in setOf("LOCAL","WEREAD") }&&annotations.map { it.id }.distinct().size==annotations.size)
        db.beginTransaction()
        try {
            val old=read(db,bookId,owner).associateBy { it.id }
            val deleted=buildSet {
                db.rawQuery("SELECT id FROM scoped_annotation_deletions WHERE owner_key=? AND book_id=?",arrayOf(owner,bookId)).use { c->
                    while(c.moveToNext()) add(c.getString(0))
                }
            }
            for(row in annotations) if(row.id !in deleted && (old[row.id]?.updatedAt ?: Long.MIN_VALUE)<=row.updatedAt) {
                val previous=old[row.id]
                var merged=if(previous?.isAnchored==true&&!row.isAnchored&&previous.quoteText==row.quoteText)
                    row.copy(chapterIndex=previous.chapterIndex,chapterTitle=previous.chapterTitle,
                        startOffset=previous.startOffset,endOffset=previous.endOffset) else row
                if(previous?.isFromWeRead==true&&row.isFromWeRead&&row.noteText.isBlank()&&previous.noteText.isNotBlank())
                    merged=merged.copy(noteText=previous.noteText)
                save(db,merged,owner,false)
            }
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
    }

    fun hasUnassignedLegacyAnnotations(db:SQLiteDatabase,owner:String?):Boolean {
        val proof=if(owner==null) "" else """AND NOT EXISTS (
            SELECT 1 FROM scoped_annotations s WHERE s.owner_key=? AND s.book_id=a.book_id AND s.id=a.id
                AND s.source=a.source AND s.quote_text=a.quote_text AND s.note_text=a.note_text
        )"""
        return db.rawQuery("""
            SELECT 1 FROM annotations a WHERE NOT EXISTS
                (SELECT 1 FROM known_local_stats_books k WHERE k.book_id=a.book_id) $proof LIMIT 1
        """.trimIndent(),owner?.let { arrayOf(it) }).use { it.moveToFirst() }
    }

    fun tombstones(db: SQLiteDatabase, owner: String, bookId: String): Set<String> {
        requireReadingStatsOwner(owner)
        return buildSet {
            db.rawQuery("SELECT id FROM scoped_annotation_deletions WHERE owner_key=? AND book_id=?",
                arrayOf(owner, bookId)).use { c -> while (c.moveToNext()) add(c.getString(0)) }
        }
    }

    fun clearTombstones(db: SQLiteDatabase, owner: String, bookId: String, ids: Collection<String>) {
        if (ids.isEmpty()) return
        db.beginTransaction()
        try {
            for (id in ids) db.delete("scoped_annotation_deletions",
                "owner_key=? AND book_id=? AND id=?", arrayOf(owner, bookId, id))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun counts(db: SQLiteDatabase, owner: String?, excludedIds: Set<String> = emptySet()): Pair<Int, Int> {
        var total = 0
        var notes = 0
        fun count(source: String, args: Array<String>?) {
            db.rawQuery("""SELECT a.book_id, SUM(CASE WHEN TRIM(quote_text)!='' THEN 1 ELSE 0 END),
                SUM(CASE WHEN TRIM(note_text)!='' THEN 1 ELSE 0 END)
                FROM $source GROUP BY a.book_id""", args).use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(0) in excludedIds) continue
                    total += cursor.getInt(1)
                    notes += cursor.getInt(2)
                }
            }
        }
        count("annotations a JOIN known_local_stats_books k ON k.book_id=a.book_id", null)
        if (owner != null && owner != UNASSIGNED_REMOTE_STATS_OWNER)
            count("scoped_annotations a WHERE a.owner_key=?", arrayOf(owner))
        return total to notes
    }
}
