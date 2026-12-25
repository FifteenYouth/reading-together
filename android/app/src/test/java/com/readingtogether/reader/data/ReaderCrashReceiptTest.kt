package com.readingtogether.reader.data

import org.junit.Assert.*
import org.junit.Test

class ReaderCrashReceiptTest {
    @Test fun receiptOmitsMessagesPathsAndThreadNamesAndKeepsUsefulStackFrames() {
        val cause = IllegalStateException("private note at /sdcard/book.epub Bearer secret https://example.invalid")
        cause.stackTrace = arrayOf(StackTraceElement("com.readingtogether.Reader", "renderPage", "/sdcard/private-book.kt", 340))
        val failure = RuntimeException("user book title", cause)
        failure.stackTrace = Array(250) { StackTraceElement("com.readingtogether.Main", "read", "/secret/private.kt", 42) }
        val receipt = ReaderCrashReceipt.sanitized(failure, 34, "0.2.3", "private thread title", "reader-open")
        assertTrue(receipt.contains("API 34 / 0.2.3"))
        assertTrue(receipt.contains("Thread: worker / stage: reader-open"))
        assertTrue(receipt.contains("IllegalStateException"))
        assertTrue(receipt.contains("com.readingtogether.Reader.renderPage:340"))
        assertTrue(receipt.length <= 12_000)
        listOf("private note", "private thread", "/sdcard", "/secret", "Bearer", "example.invalid", "book title", "private.kt").forEach {
            assertFalse("Leaked $it", receipt.contains(it))
        }
    }
}
