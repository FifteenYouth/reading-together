package com.readingtogether.reader

import android.animation.ValueAnimator
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import com.readingtogether.reader.data.AppPreferences
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.ReaderViewModel
import com.readingtogether.reader.reader.parser.LocalBookRepository
import com.readingtogether.reader.reader.parser.SavedBookProgress
import com.readingtogether.reader.updates.CHANNEL_META
import com.readingtogether.reader.updates.CHANNEL_PACKAGE
import com.readingtogether.reader.updates.PreviewUpdater
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.io.File
import java.util.Base64

/**
 * Runs only in the real preview build variant. Package, manifest channel marker
 * and debug flag come from AGP; Robolectric alone needs the released PUBLIC
 * signing certificate in PackageManager because no APK is actually installed.
 * No private key or network is involved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h792dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class PreviewChannelStartupTest {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun upgradeColdLaunchCompletesSplashAndRestoresPrivateShelfWithUpdaterEnabled() {
        val app: Application = RuntimeEnvironment.getApplication()
        assertTrue(BuildConfig.PREVIEW_UPDATE_CHANNEL)
        assertEquals(CHANNEL_PACKAGE, app.packageName)
        val packageManager = app.packageManager
        val info = packageManager.getPackageInfo(app.packageName, PackageManager.GET_META_DATA)
        assertTrue(info.applicationInfo!!.metaData.getBoolean(CHANNEL_META))
        assertEquals(0, info.applicationInfo!!.flags and ApplicationInfo.FLAG_DEBUGGABLE)
        assertEquals("Vreso", info.applicationInfo!!.loadLabel(packageManager).toString())
        val signing = SigningInfo()
        val certificate = Signature(Base64.getMimeDecoder().decode(PUBLIC_TESTER_CERTIFICATE))
        shadowOf(signing).setSignatures(arrayOf(certificate))
        shadowOf(packageManager).getInternalMutablePackageInfo(app.packageName).signingInfo = signing

        // Persist actual V5 preferences and a local shelf book/progress. Recent
        // check prevents the automatic controller from contacting GitHub.
        val updates = app.getSharedPreferences("preview_update_state", Context.MODE_PRIVATE)
        assertTrue(updates.edit().putBoolean("enabled", true)
            .putLong("last_check", System.currentTimeMillis()).commit())
        val repository = LocalBookRepository(app)
        val source = File(app.cacheDir, "upgrade-private.txt").apply {
            writeText("书名：升级验证\n作者：测试\n第一章\n" + "纸上的灯火，本机阅读。\n".repeat(100))
        }
        val savedBook = runBlocking {
            val prefs = AppPreferences(app)
            prefs.setThemeMode(AppThemeMode.DARK)
            prefs.setShelfMode("spine") // legacy preference for the list view
            prefs.clearAuthSession()
            val book = repository.importPrivateFromUri(Uri.fromFile(source), emptyList()).getOrThrow()
            repository.saveState(listOf(book), mapOf(book.id to SavedBookProgress(0, 33, 37f, "保存的进度")))
            book
        }
        assertTrue(source.delete())
        assertTrue(ValueAnimator.areAnimatorsEnabled())
        ui.mainClock.autoAdvance = false

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var activity: MainActivity
            lateinit var vm: ReaderViewModel
            scenario.onActivity {
                activity = it
                vm = ViewModelProvider(it)[ReaderViewModel::class.java]
            }
            val updater = PreviewUpdater.get(app)
            assertTrue("Update path must have passed real signed-channel verification", updater.state.value.eligible)
            val splash = SemanticsMatcher("branded launch skip action") {
                it.config.getOrNull(SemanticsActions.OnClick)?.label == "跳过开场动画"
            }
            ui.mainClock.advanceTimeByFrame()
            ui.onNode(splash).assertExists()
            ui.mainClock.advanceTimeBy(1800L)
            ui.mainClock.autoAdvance = true
            ui.waitUntil(20_000L) {
                vm.uiState.value.books.any { it.id == savedBook.id && it.progress == 37f } &&
                    vm.uiState.value.themeMode == AppThemeMode.DARK && vm.uiState.value.shelfViewMode == "spine"
            }
            ui.onNode(splash).assertDoesNotExist()
            ui.onNodeWithTag("shelf-list-${savedBook.id}").assertIsDisplayed()
            assertTrue(vm.uiState.value.books.single { it.id == savedBook.id }.isPrivateImport)
            assertFalse(activity.isFinishing)
            assertFalse(activity.isDestroyed)

            scenario.onActivity { vm.openSettingsScreen() }
            ui.onNodeWithText("应用更新").performScrollTo().assertIsDisplayed().performClick()
            ui.onNodeWithText("自动更新测试版").assertIsOn()
            ui.onNodeWithText("当前版本 ${BuildConfig.VERSION_NAME} · 构建 ${BuildConfig.VERSION_CODE}").assertIsDisplayed()
        }
    }

    @Test fun optionalPlatformFailureDoesNotEscapeButCancellationDoes() {
        val failures = mutableListOf<Throwable>()
        assertNull(tryPreviewOperation(failures::add) { throw SecurityException("test") })
        assertNull(tryPreviewOperation(failures::add) { throw NoSuchMethodError("test") })
        assertEquals(2, failures.size)
        try {
            tryPreviewOperation(failures::add) { throw kotlinx.coroutines.CancellationException("test") }
            fail("Cancellation must propagate")
        } catch (_: kotlinx.coroutines.CancellationException) { }
        assertEquals(2, failures.size)
    }

    // Public certificate emitted by apksigner --print-certs-pem on V0.2.4.
    private companion object {
        const val PUBLIC_TESTER_CERTIFICATE = """
MIIC5DCCAcwCAQEwDQYJKoZIhvcNAQELBQAwNzEWMBQGA1UEAwwNQW5kcm9pZCBE
ZWJ1ZzEQMA4GA1UECgwHQW5kcm9pZDELMAkGA1UEBhMCVVMwIBcNMjYxMjI1MTAx
MzQzWhgPMjA1NjEyMTcxMDEzNDNaMDcxFjAUBgNVBAMMDUFuZHJvaWQgRGVidWcx
EDAOBgNVBAoMB0FuZHJvaWQxCzAJBgNVBAYTAlVTMIIBIjANBgkqhkiG9w0BAQEF
AAOCAQ8AMIIBCgKCAQEAvRMskoG+4UK3DsFFr+PcShylasLy3MTTtNB5OhyS214E
4yPRE3JxGOd8imFNW2ArrqgpPKOSQ1v1YTjqRW2NseWpLq6NtCbf6wdshNjjw4am
bGP5mAxBEJBLI68lTFXjsW0pwU9wkamPWw2temd8UdTdDgZMRRIrF5oYNxHQW0M2
MRqIVeJNj+nIbzL/sREzRQyLp7+LalczZQhaojyXf7wL7bdkG5lxeQ6+Jcg7fK92
kcXIdaVO10tXf8bFSu0D6zL4lhYzNizPEqS5ACdJqyL3civst+wE/hLCsMtYBnOk
DRLsBaIN4lZIjeRnTSfPD+3xtvuc0irMLYNb73eG9QIDAQABMA0GCSqGSIb3DQEB
CwUAA4IBAQAYGNg4LGpL6l1HHOaA+4YFq9tlUn1ozIHbIA2v2GhXOyi5/VIL2QfG
Ir2vIacWXDG+jayd1skFcwAiiz4Jn8HOpxNS/dTaNgTVqWvc5qdy6KGLoYXsYHWX
jDdc3EGfUrHclh+4LhS+wTXrItxkM5iDSznHGICATXWa2JgsiHAqH2EGl0koDdNH
J1PFY1kO878am+lTzaalRt9EYHXZmmiy2QkkKRQ5pNFg4vg3Jkqhppz6mFiVTMcN
U0cTfthb/exHGz57M4/8tLmLnbxcTxpjghJXy9Lqdf/tMaLWeki9TL6OTl8J76Bj
NVNTIObez8Mj/NDpxgWq1k57r8PtufVH
"""
    }
}
