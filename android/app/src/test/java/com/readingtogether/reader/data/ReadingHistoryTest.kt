package com.readingtogether.reader.data

import android.content.Context
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28],manifest=Config.NONE)
class ReadingHistoryTest {
    private val app:Context get()=RuntimeEnvironment.getApplication()
    private val a=readingStatsOwnerKey("https://example.invalid","a")!!
    private val b=readingStatsOwnerKey("https://example.invalid","b")!!
    private val other=readingStatsOwnerKey("https://different.invalid","a")!!
    private val day="2026-12-24"
    private val end="2026-12-25"
    private val endMillis get()=LocalDate.parse(end).atStartOfDay(ZoneId.systemDefault()).plusHours(12).toInstant().toEpochMilli()
    private fun book(id:String,title:String,remote:Boolean=false,linked:String?=null,sha:String?=null)=BookItem(
        id=id,title=title,author="作者",publisher="",words="",category="",kicker="",
        bgTop=Color.Black,bgBottom=Color.Gray,spineBg=Color.Gray,aura=Color.Black,
        inShelf=true,progress=0f,lastRead="",intro="",wereadBookId=linked,isRemoteBook=remote,
        isPrivateImport=!remote,contentSha256=sha
    )
    private fun days()=(6L downTo 0L).map { LocalDate.parse(end).minusDays(it).toString() }

    @Test fun hiddenBooksAreSubtractedFromDailyHistoryTotalsAndNotesWithoutErasure() = runBlocking {
        val repo = AnnotationRepository(app)
        val today = readingDateKey()
        val privateBook = book("secret", "private book")
        val publicBook = book("shared", "visible", true)
        repo.recordReadingSeconds(privateBook.id, 100, bookTitle = privateBook.title)
        repo.recordReadingSeconds(publicBook.id, 12, a, bookTitle = publicBook.title)
        repo.upsertWeReadBookStats(privateBook.id, 1200L, mapOf(today to 1200L))
        repo.upsertAnnotation(BookAnnotation("mark", privateBook.id, 1, "chapter", 1, 3, "quote", "note"))
        val hidden = setOf(privateBook.id)
        val day = repo.loadReadingHistory(listOf(privateBook), listOf(publicBook), a, excludedIds = hidden).days.last()
        assertEquals(listOf(publicBook.id), day.books.map { it.bookId })
        assertEquals(12L, day.readerSeconds)
        assertEquals(0L, day.unattributedReaderSeconds)
        assertEquals(0L, day.wereadSeconds)
        val filtered = repo.loadProfileStats(hidden, a, hidden)
        assertEquals(12L, filtered.localSeconds)
        assertEquals(0, filtered.totalNotes)
        assertEquals(1, filtered.heatmapLevels.last())
        val restored = repo.loadProfileStats(hidden, a)
        assertEquals(112L, restored.localSeconds)
        assertEquals(1, restored.totalNotes)
        assertEquals(2, restored.heatmapLevels.last())
    }

    @Test fun v7AggregateRemainsUnallocatedAndNewHeartbeatKeepsExactDailyBook()=runBlocking {
        val helper=DengyeDatabaseHelper(app)
        val db=helper.writableDatabase
        listOf("reader_book_daily","reading_history_book_metadata","verified_cloud_weread_daily",
            "verified_cloud_daily_totals","scoped_annotations","scoped_annotation_deletions").forEach { db.execSQL("DROP TABLE $it") }
        db.execSQL("INSERT INTO daily_reading_stats VALUES(?,?,?,?)",arrayOf<Any>(day,600,9000,1))
        db.execSQL("INSERT INTO weread_book_daily VALUES(?,?,?,?)",arrayOf<Any>("private-one",day,120,1))
        db.execSQL("INSERT INTO weread_book_daily VALUES(?,?,?,?)",arrayOf<Any>("unknown-public",day,1000,1))
        db.version=7;helper.close()
        val repo=AnnotationRepository(app)
        val local=book("private-one","有效私人书目")
        val shared=book("unknown-public","其他账户旧目录",true)
        var history=repo.loadReadingHistory(listOf(local),listOf(shared),a,endMillis)
        assertEquals(days(),history.days.map { it.dateKey })
        val before=history.days[5]
        assertEquals(600L,before.readerSeconds);assertEquals(600L,before.unattributedReaderSeconds)
        assertEquals(120L,before.wereadSeconds);assertEquals(0L,before.unattributedWeReadSeconds)
        assertEquals(listOf(local.id),before.books.map { it.bookId })
        assertEquals(local.title,before.books.single().title)
        repo.recordReadingSeconds(local.id,30,bookTitle=local.title,dateKey=day,bookAuthor=local.author)
        repo.recordReadingSeconds(local.id,20,bookTitle=local.title,dateKey=end)
        repo.recordReadingSeconds(shared.id,40,a,bookTitle=shared.title,dateKey=day)
        repo.recordReadingSeconds(shared.id,50,b,bookTitle="另一个成员目录",dateKey=day)
        repo.recordReadingSeconds(shared.id,7,other,dateKey=day)
        repo.upsertWeReadBookStats(shared.id,null,mapOf(day to 60L),a,shared.title,"wr-1",shared.author)
        // Daily-only is not an invented lifetime total.
        assertEquals(0L,repo.loadShelfBookTimes(emptySet(),setOf(shared.id),a)[shared.id]?.wereadSeconds)
        history=repo.loadReadingHistory(listOf(local),listOf(shared),a,endMillis)
        val current=history.days[5]
        assertEquals(727L,current.readerSeconds)
        assertEquals(657L,current.unattributedReaderSeconds) // legacy + other-account device seconds
        assertEquals(180L,current.wereadSeconds)
        assertEquals(30L,current.books.single { it.bookId==local.id }.readerSeconds)
        assertEquals(40L,current.books.single { it.bookId==shared.id }.readerSeconds)
        assertEquals(20L,history.days.last().readerSeconds)
        val offline=repo.loadReadingHistory(listOf(local),emptyList(),null,endMillis).days[5]
        assertEquals(727L,offline.readerSeconds);assertEquals(697L,offline.unattributedReaderSeconds)
        assertEquals(120L,offline.wereadSeconds);assertEquals(listOf(local.id),offline.books.map { it.bookId })
        repo.deleteAllDataForBook(local.id)
        val retired=AnnotationRepository(app).loadReadingHistory(emptyList(),emptyList(),a,endMillis).days[5]
        assertEquals(local.title,retired.books.single { it.bookId==local.id }.title)
        assertEquals(current.readerSeconds,retired.readerSeconds)
        assertEquals(current.wereadSeconds,retired.wereadSeconds)
    }

    @Test fun verifiedDailyCloudAndExactPrivateReimportDoNotDuplicateReadingOrImportHistory()=runBlocking {
        val repo=AnnotationRepository(app)
        val sha="a".repeat(64)
        val original=book("original","初版",linked="private-source",sha=sha)
        val replacement=book("replacement","同字节新编号",linked="private-source",sha=sha)
        val shared=book("shared","云端书目",true,"shared-source")
        val sibling=book("sibling","同一微信读书来源",true,"shared-source")
        repo.recordReadingSeconds(original.id,11,bookTitle=original.title,dateKey=day)
        repo.upsertWeReadBookStats(original.id,150L,mapOf(day to 90L),bookTitle=original.title,wereadBookId=original.wereadBookId)
        repo.loadReadingHistory(listOf(original),emptyList(),null,endMillis)
        repo.archivePrivateImportReadingTime(sha,original.id,original.wereadBookId)
        repo.deleteAllDataForBook(original.id)
        repo.restorePrivateImportReadingTime(sha,replacement.id)
        repo.recordReadingSeconds(replacement.id,7,bookTitle=replacement.title,dateKey=day)
        repo.upsertWeReadBookStats(replacement.id,150L,mapOf(day to 90L),bookTitle=replacement.title,wereadBookId=replacement.wereadBookId)

        repo.recordReadingSeconds(shared.id,20,a,bookTitle=shared.title,dateKey=day)
        repo.upsertWeReadBookStats(shared.id,300L,mapOf(day to 120L),a,shared.title,shared.wereadBookId)
        val cloudDays=days().map { date -> if(date==day) ServerDailyReadingTotal(date,990,280,90,100) else ServerDailyReadingTotal(date) }
        val remote=ServerReadingHistory(cloudDays,listOf(
            ServerDailyBookTime(day,shared.id,shared.title,shared.author,shared.wereadBookId,400,170),
            ServerDailyBookTime(day,sibling.id,sibling.title,sibling.author,sibling.wereadBookId,500,180)))
        repo.cacheVerifiedCloudDailyHistory(a,remote);repo.cacheVerifiedCloudDailyHistory(a,remote)
        repo.cacheVerifiedCloudDailyHistory(b,ServerReadingHistory(cloudDays.map { ServerDailyReadingTotal(it.dateKey) },emptyList()))
        val dayRow=repo.loadReadingHistory(listOf(replacement),listOf(shared,sibling),a,endMillis).days[5]
        assertEquals(38L,dayRow.readerSeconds) // no cloud reader total added
        assertEquals(370L,dayRow.wereadSeconds) // 90 exact SHA + max(170,180) + verified unknown100
        assertEquals(100L,dayRow.unattributedWeReadSeconds)
        assertEquals(0L,dayRow.unattributedReaderSeconds)
        assertEquals(18L,dayRow.books.single { it.bookId==replacement.id }.readerSeconds)
        assertEquals(90L,dayRow.books.single { it.bookId==replacement.id }.wereadSeconds)
        assertFalse(dayRow.books.any { it.bookId==original.id })
        val otherOwner=repo.loadReadingHistory(listOf(replacement),listOf(shared,sibling),b,endMillis).days[5]
        assertEquals(90L,otherOwner.wereadSeconds);assertEquals(20L,otherOwner.unattributedReaderSeconds)
        assertTrue(otherOwner.books.none { it.bookId in setOf(shared.id,sibling.id) })
        val shelved=repo.loadReadingHistory(listOf(replacement.copy(inShelf=false)),listOf(shared.copy(inShelf=false),sibling),a,endMillis)
        assertEquals(dayRow,shelved.days[5])
    }

    @Test fun recordingCalendarUsesLocalDateAcrossShanghaiBoundary() {
        val previous=TimeZone.getDefault()
        try {
            val epoch=Instant.parse("2026-12-24T16:30:00Z").toEpochMilli()
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            assertEquals("2026-12-24",readingDateKey(epoch))
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
            assertEquals("2026-12-25",readingDateKey(epoch))
            assertTrue(isReadingDateKey("2028-02-29"));assertFalse(isReadingDateKey("2026-02-29"))
        } finally {TimeZone.setDefault(previous)}
    }

    @Test fun ownerScopedAnnotationsPreserveOldPrivateAndUnknownLegacyAndPartialImport()=runBlocking {
        val helper=DengyeDatabaseHelper(app);val db=helper.writableDatabase
        listOf("scoped_annotations","scoped_annotation_deletions").forEach {db.execSQL("DROP TABLE $it")}
        fun legacy(id:String,bookId:String) {
            db.execSQL("INSERT INTO annotations VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                arrayOf<Any>(id,bookId,0,"章节",0,2,"旧引文","旧笔记","wave","lamp","WEREAD",1,1))
        }
        legacy("private-old","private");legacy("public-unknown","shared")
        db.version=7;helper.close()
        val repo=AnnotationRepository(app)
        val privateBook=book("private","私人")
        val sharedBook=book("shared","共享",true)
        repo.loadReadingHistory(listOf(privateBook),listOf(sharedBook),a,endMillis)
        assertEquals(listOf("private-old"),repo.getAnnotationsForBook(privateBook.id).map { it.id })
        assertTrue(repo.getAnnotationsForBook(sharedBook.id,a).isEmpty())
        assertTrue(repo.loadProfileStats(emptySet(),a).hasUnassignedLegacyAnnotations)

        val imported=BookAnnotation("external",sharedBook.id,0,"章节",0,3,"原始引文","保留真实想法",source="WEREAD",updatedAt=5)
        repo.mergeWeReadAnnotationsForBook(sharedBook.id,listOf(imported),true,a)
        repo.mergeWeReadAnnotationsForBook(sharedBook.id,listOf(imported.copy(noteText="",chapterIndex=-1,startOffset=-1,endOffset=-1,updatedAt=6)),false,a)
        val restored=repo.getAnnotationsForBook(sharedBook.id,a).single()
        assertEquals(imported.noteText,restored.noteText);assertTrue(restored.isAnchored)
        val noteOnly=BookAnnotation("standalone",sharedBook.id,-1,"", -1,-1,"","真实独立想法",source="WEREAD",updatedAt=7)
        repo.cacheVerifiedCloudAnnotations(a,sharedBook.id,listOf(noteOnly))
        repo.cacheVerifiedCloudAnnotations(b,sharedBook.id,listOf(imported.copy(noteText="另一账户")))
        assertEquals(2,repo.getAnnotationsForBook(sharedBook.id,a).size)
        assertEquals("另一账户",repo.getAnnotationsForBook(sharedBook.id,b).single().noteText)
        assertEquals(2,repo.loadProfileStats(emptySet(),a).totalAnnotations) // one private old + one anchored shared
        assertEquals(3,repo.loadProfileStats(emptySet(),a).totalNotes) // includes standalone thought
        assertTrue(runCatching { repo.cacheVerifiedCloudAnnotations(a,sharedBook.id,listOf(noteOnly.copy(bookId="other"))) }.isFailure)
        repo.deleteAnnotation(imported.id,a,sharedBook.id)
        AnnotationRepository(app).cacheVerifiedCloudAnnotations(a,sharedBook.id,listOf(imported.copy(updatedAt=100)))
        assertEquals(listOf(noteOnly.id),repo.getAnnotationsForBook(sharedBook.id,a).map { it.id })
        assertEquals(listOf(imported.id),repo.getAnnotationsForBook(sharedBook.id,b).map { it.id })
        val legacyDb=DengyeDatabaseHelper(app).readableDatabase
        legacyDb.rawQuery("SELECT COUNT(*) FROM annotations WHERE id='public-unknown'",null).use {
            assertTrue(it.moveToFirst());assertEquals(1,it.getInt(0))
        }
    }

    @Test fun malformedCloudHistoryAndNotesNeverBecomeVerifiedEmpty()=runBlocking {
        val mode=java.util.concurrent.atomic.AtomicReference("legacy")
        val fixture=LoopbackJsonServer { call ->
            assertTrue(call.hasAuthorization)
            if(call.path.contains("/annotations")) 200 to when(mode.get()) {
                "missing"->"{}"
                "wrongBook"->"""{"annotations":[{"id":"a","bookId":"another","source":"WEREAD"}]}"""
                "ghost"->"""{"annotations":[{"id":"a","bookId":"shared","source":"WEREAD"}]}"""
                "partialAnchor"->"""{"annotations":[{"id":"a","bookId":"shared","source":"WEREAD","quoteText":"实际引文","chapterIndex":0,"startOffset":3}]}"""
                "badAnchor"->"""{"annotations":[{"id":"a","bookId":"shared","source":"WEREAD","quoteText":"实际引文","chapterIndex":0,"startOffset":4,"endOffset":3}]}"""
                "fakeQuote"->"""{"annotations":[{"id":"a","bookId":"shared","source":"WEREAD","quoteText":123}]}"""
                "anchoredThought"->"""{"annotations":[{"id":"a","bookId":"shared","source":"WEREAD","noteText":"真实想法","chapterIndex":0,"startOffset":0,"endOffset":3}]}"""
                "legacyQuote"->"""{"annotations":[{"id":"a","bookId":"shared","source":"WEREAD","quoteText":"旧版真实引文"}]}"""
                "legacyAnchored"->"""{"annotations":[{"id":"a","bookId":"shared","source":"WEREAD","quoteText":"旧版真实引文","chapterIndex":0,"startOffset":0,"endOffset":3}]}"""
                "thought"->"""{"annotations":[{"id":"a","bookId":"shared","source":"WEREAD","noteText":"真实想法","chapterIndex":-1,"startOffset":-1,"endOffset":-1}]}"""
                else->"""{"annotations":[]}"""
            } else {
                val last=call.rawTarget.substringAfter("endDate=")
                val dates=(6L downTo 0L).map { LocalDate.parse(last).minusDays(it).toString() }
                val rows=dates.joinToString(",") { """{"dateKey":"$it","readerSeconds":0,"wereadSeconds":0,"unattributedReaderSeconds":0,"unattributedWeReadSeconds":0}""" }
                val optional=when(mode.get()) {
                    "valid"->""","dailyTotals":[$rows],"dailyBookTimes":[]"""
                    "bad"->""","dailyTotals":[$rows],"dailyBookTimes":[{"bookId":"wrong","dateKey":"2001-01-01","readerSeconds":12,"wereadSeconds":0}]"""
                    else->""
                }
                200 to """{"stats":{"localSeconds":500$optional}}"""
            }
        }
        try {
            val client=DengyeApiClient(fixture.url,"fixture")
            assertNull(client.fetchProfileStats().dailyHistory)
            mode.set("valid");assertEquals(7,client.fetchProfileStats().dailyHistory?.days?.size)
            mode.set("bad");val malformed=client.fetchProfileStats();assertEquals(500L,malformed.localSeconds);assertNull(malformed.dailyHistory)
            mode.set("missing");assertTrue(runCatching { client.fetchAnnotations("shared") }.isFailure)
            mode.set("wrongBook");assertTrue(runCatching { client.fetchAnnotations("shared") }.isFailure)
            for (bad in listOf("ghost","partialAnchor","badAnchor","fakeQuote","anchoredThought")) {
                mode.set(bad);assertTrue("Reject $bad",runCatching { client.fetchAnnotations("shared") }.isFailure)
            }
            mode.set("legacyQuote");val legacy=client.fetchAnnotations("shared").single()
            assertEquals("旧版真实引文",legacy.quoteText);assertFalse(legacy.isAnchored)
            mode.set("legacyAnchored");assertTrue(client.fetchAnnotations("shared").single().isAnchored)
            mode.set("thought");val thought=client.fetchAnnotations("shared").single()
            assertTrue(thought.quoteText.isBlank());assertEquals("真实想法",thought.noteText);assertFalse(thought.isAnchored)
            mode.set("valid");assertTrue(client.fetchAnnotations("shared").isEmpty())
        } finally {fixture.close()}
    }
}
