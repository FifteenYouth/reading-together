package com.readingtogether.reader.data

import android.content.Context
import android.os.Build
import android.os.Process
import android.util.AtomicFile
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Local-only, bounded exception receipt. We never persist exception messages,
 * user-provided thread names, paths, titles, URLs, credentials, request bodies,
 * source snippets or device identifiers; Android's original handler still runs.
 */
object ReaderCrashReceipt {
    private const val FILENAME = "last-android-error.txt"
    private const val MAX_CHARS = 12_000
    private val installed = AtomicBoolean()
    @Volatile private var phase = "application"

    fun markPreparing() { phase = "reader-preparing" }
    fun markReading() { phase = "reader-open" }
    fun markBrowsing() { phase = "application" }

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull().orEmpty()
        Thread.setDefaultUncaughtExceptionHandler { thread, failure ->
            try {
                val text = sanitized(failure, Build.VERSION.SDK_INT, version,
                    if (thread === android.os.Looper.getMainLooper().thread) "main" else "worker", phase)
                val atomic = AtomicFile(File(app.noBackupFilesDir, FILENAME))
                val out = atomic.startWrite()
                try {
                    out.write(text.toByteArray(Charsets.UTF_8))
                    atomic.finishWrite(out)
                } catch (e: Throwable) {
                    atomic.failWrite(out)
                }
            } catch (_: Throwable) {
                // A best-effort receipt must never interfere with the fatal handler.
            } finally {
                if (previous != null) previous.uncaughtException(thread, failure)
                else {
                    Process.killProcess(Process.myPid())
                    exitProcess(10)
                }
            }
        }
    }

    internal fun sanitized(failure: Throwable, api: Int, version: String, thread: String, phase: String): String {
        fun identifier(value: String) = value.take(180).filter { it.isLetterOrDigit() && it.code < 128 || it in "_.$<>" }
        val threadKind = if (thread == "main") "main" else "worker"
        val stage = if (phase == "reader-preparing" || phase == "reader-open") phase else "application"
        return buildString {
            appendLine("Verso Android error / API $api / ${identifier(version)}")
            appendLine("Thread: $threadKind / stage: $stage")
            var cursor: Throwable? = failure
            repeat(4) {
                val cause = cursor ?: return@repeat
                appendLine(identifier(cause.javaClass.name))
                cause.stackTrace.take(36).forEach { frame ->
                    if (length < MAX_CHARS - 500) {
                        append("  at ").append(identifier(frame.className)).append('.')
                            .append(identifier(frame.methodName)).append(':').appendLine(frame.lineNumber)
                    }
                }
                cursor = cause.cause.takeUnless { it === cause }
            }
        }.take(MAX_CHARS)
    }

    fun read(context: Context): String? = runCatching {
        val file = AtomicFile(File(context.noBackupFilesDir, FILENAME))
        file.openRead().bufferedReader().use { reader ->
            val chars = CharArray(MAX_CHARS)
            val count = reader.read(chars)
            if (count > 0) String(chars, 0, count).replaceFirst("Vreso Android error", "Verso Android error").takeIf { it.startsWith("Verso Android error") } else null
        }
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { AtomicFile(File(context.noBackupFilesDir, FILENAME)).delete() }
    }
}
