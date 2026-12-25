package com.readingtogether.reader.updates

import android.content.Context
import android.os.Looper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.UUID

/** Exercise the actual optional controller (true flag + exact pinned certificate), not just the
 * ordinary debug early exit. No GitHub request or system installer launch occurs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
@LooperMode(LooperMode.Mode.PAUSED)
class PreviewUpdaterStartupTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private val signed = ApkIdentity(CHANNEL_PACKAGE, 6L, "0.2.4", setOf(CHANNEL_SIGNER_SHA256), true, false)
    private fun prefs() = app.getSharedPreferences("updater-startup-${UUID.randomUUID()}", Context.MODE_PRIVATE)
    private fun await(condition: () -> Boolean) {
        val main = shadowOf(Looper.getMainLooper())
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8)
        while (System.nanoTime() < deadline) {
            main.idleFor(10, TimeUnit.MILLISECONDS)
            if (condition()) return
            Thread.sleep(5)
        }
        assertTrue("signed updater initialization/recovery timed out", condition())
    }

    @Test fun signedChannelDefersStartupAndRecoversExistingPreferenceNormally() {
        val stored = prefs().also { it.edit().putBoolean("enabled", false).commit() }
        val readCalled = AtomicBoolean(false)
        val updater = PreviewUpdater.createForTest(app, PreviewUpdaterStartup(channelEnabled = true,
            identity = { signed }, preferences = { readCalled.set(true); stored }))
        try {
            assertTrue(updater.state.value.eligible)
            assertFalse("preferences must not be read during Activity construction", readCalled.get())
            assertFalse(updater.state.value.enabled)
            updater.setCommitGuard { false }
            updater.setEnvironment(foreground = true, safeIdle = false)
            await { readCalled.get() && !updater.state.value.message.orEmpty().contains("正在准备") }
            assertEquals(UpdatePhase.IDLE, updater.state.value.phase)
            assertFalse(updater.state.value.enabled)
            assertEquals("0.2.4", updater.state.value.currentVersionName)
        } finally { updater.closeForTest() }
    }

    @Test fun signedChannelMalformedPreferenceFailsClosedAndCanRetryAfterRepair() {
        val stored = prefs().also { it.edit().putString("enabled", "corrupt old value").commit() }
        val updater = PreviewUpdater.createForTest(app, PreviewUpdaterStartup(channelEnabled = true,
            identity = { signed }, preferences = { stored }))
        try {
            await { updater.state.value.phase == UpdatePhase.ERROR }
            assertTrue(updater.state.value.eligible)
            assertFalse(updater.state.value.enabled)
            assertTrue(updater.state.value.message.orEmpty().contains("阅读不受影响"))
            // No lifecycle call, touch, or retrying the idle gate can enable a failed updater.
            updater.setCommitGuard { true }
            updater.setEnvironment(foreground = true, safeIdle = true)
            assertEquals(UpdatePhase.ERROR, updater.state.value.phase)
            updater.setEnvironment(foreground = false, safeIdle = false)
            stored.edit().putBoolean("enabled", false).commit()
            updater.retry()
            await { updater.state.value.phase == UpdatePhase.IDLE && !updater.state.value.message.orEmpty().contains("正在准备") }
            assertFalse(updater.state.value.enabled)
        } finally { updater.closeForTest() }
    }

    @Test fun signedChannelUncaughtRecoveryStorageFailureIsContainedAndRetryable() {
        val stored = prefs().also { it.edit().putBoolean("enabled", true).commit() }
        val diskFails = AtomicBoolean(true)
        val updater = PreviewUpdater.createForTest(app, PreviewUpdaterStartup(channelEnabled = true,
            identity = { signed }, preferences = { stored }, staging = {
                if (diskFails.get()) throw IOException("synthetic no-backup storage unavailable")
                PreviewStage(it)
            }))
        try {
            await { updater.state.value.phase == UpdatePhase.ERROR }
            assertTrue(updater.state.value.eligible); assertFalse(updater.state.value.enabled)
            // Persisted user choice isn't silently rewritten by a transient storage failure.
            assertTrue(stored.getBoolean("enabled", false))
            updater.setEnvironment(foreground = false, safeIdle = false)
            diskFails.set(false)
            updater.retry()
            await { updater.state.value.phase == UpdatePhase.IDLE && !updater.state.value.message.orEmpty().contains("正在准备") }
            assertTrue(updater.state.value.enabled)
        } finally { updater.closeForTest() }
    }

    @Test fun laterPumpPreferenceFailureCannotEscapeLifecycleCallback() {
        val stored = prefs().also { it.edit().putBoolean("enabled", false).commit() }
        val updater = PreviewUpdater.createForTest(app, PreviewUpdaterStartup(channelEnabled = true,
            identity = { signed }, preferences = { stored }))
        try {
            await { updater.state.value.phase == UpdatePhase.IDLE && !updater.state.value.message.orEmpty().contains("正在准备") }
            stored.edit().putString("last_check", "malformed legacy field").commit()
            updater.setCommitGuard { false }
            updater.setEnvironment(foreground = true, safeIdle = false)
            assertEquals(UpdatePhase.ERROR, updater.state.value.phase)
            updater.setEnvironment(foreground = false, safeIdle = false)
            stored.edit().putLong("last_check", 0L).commit()
            updater.retry()
            await { updater.state.value.phase == UpdatePhase.IDLE && !updater.state.value.message.orEmpty().contains("正在准备") }
            assertFalse(updater.state.value.enabled)
        } finally { updater.closeForTest() }
    }
}
