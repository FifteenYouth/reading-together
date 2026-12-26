package com.readingtogether.reader.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.readingtogether.reader.reader.engine.FooterSlot
import com.readingtogether.reader.reader.engine.HeaderSlot
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.engine.ReaderFont
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ReaderTypographyPreferenceTest {
    @get:Rule val temp = TemporaryFolder()
    private val legacyPaper = stringPreferencesKey("reader_paper_key")
    private val letterSpacing = floatPreferencesKey("reader_letter_spacing_em")
    private val bgPath = stringPreferencesKey("reader_custom_bg_path")
    private fun open(file: File) = CoroutineScope(SupervisorJob() + Dispatchers.IO).let { scope ->
        scope to PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
    }
    private suspend fun stop(scope: CoroutineScope) {
        val job = scope.coroutineContext[Job]!!
        scope.cancel()
        job.join()
    }

    @Test fun legacyPaperMigratesIntoOnlyItsMatchingAppearanceAndFreshLetterSpacingIsZero() = runBlocking {
        for (legacy in listOf("mist", "starlight")) {
            val (scope, store) = open(File(temp.newFolder(), "reader.preferences_pb"))
            try {
                store.edit { it[legacyPaper] = legacy }
                val persisted = AppPreferences(store).prefsFlow.first()
                val config = persisted.toReaderTypographyConfig()
                assertEquals(AppThemeMode.SYSTEM, persisted.themeMode)
                assertEquals(0f, config.letterSpacingEm, 0f)
                assertEquals(if (legacy == "mist") PaperTheme.MIST else PaperTheme.PAPER,
                    config.copy(appAppearanceDark = false).effectivePaper)
                assertEquals(if (legacy == "starlight") PaperTheme.STARLIGHT else PaperTheme.INK,
                    config.copy(appAppearanceDark = true).effectivePaper)
            } finally { stop(scope) }
        }
    }

    @Test fun committedTypographyPaperSlotsBatteryOptionsAndCustomImageSurviveReopen() = runBlocking {
        val file = File(temp.newFolder(), "reader.preferences_pb")
        val (scope, store) = open(file)
        try {
            val prefs = AppPreferences(store)
            prefs.setThemeMode(AppThemeMode.SYSTEM)
            val config = ReaderTypographyConfig()
                .withPaperPreference(PaperTheme.SAGE)
                .withPaperPreference(PaperTheme.STARLIGHT)
                .copy(appAppearanceDark = true, letterSpacingEm = .17f,
                    font = ReaderFont.KAI, customBgImagePath = "saved-paper.png",
                    headerOffsetDp = -8, footerOffsetDp = 3,
                    headerRight = HeaderSlot.BATTERY, footerCenter = FooterSlot.CHAPTER,
                    footerRight = FooterSlot.BATTERY)
            prefs.saveReaderTypography(config)
            assertEquals(.17f, store.data.first()[letterSpacing]!!, .0001f)
            assertEquals("saved-paper.png", store.data.first()[bgPath])
        } finally { stop(scope) }
        val (nextScope, reopenedStore) = open(file)
        try {
            val prefs = AppPreferences(reopenedStore).prefsFlow.first()
            val reopened = prefs.toReaderTypographyConfig()
            assertEquals(AppThemeMode.SYSTEM, prefs.themeMode)
            assertNull(reopened.appAppearanceDark)
            assertEquals(.17f, reopened.letterSpacingEm, .0001f)
            assertEquals(ReaderFont.KAI, reopened.font)
            assertEquals("saved-paper.png", reopened.customBgImagePath)
            assertEquals(-8, reopened.headerOffsetDp)
            assertEquals(3, reopened.footerOffsetDp)
            assertEquals(HeaderSlot.BATTERY, reopened.headerRight)
            assertEquals(FooterSlot.BATTERY, reopened.footerRight)
            assertEquals(FooterSlot.CHAPTER, reopened.footerCenter)
            // Custom paper's text/UI appearance resolves from the actual app,
            // and the two underlying paper preferences both remain intact.
            assertFalse(reopened.copy(appAppearanceDark = prefs.themeMode.resolve(false)).effectiveIsDark)
            assertTrue(reopened.copy(appAppearanceDark = prefs.themeMode.resolve(true)).effectiveIsDark)
            val paperOnly = reopened.copy(customBgImagePath = null)
            assertEquals(PaperTheme.SAGE, paperOnly.copy(appAppearanceDark = false).effectivePaper)
            assertEquals(PaperTheme.STARLIGHT, paperOnly.copy(appAppearanceDark = true).effectivePaper)
            assertFalse(paperOnly.copy(appAppearanceDark = AppThemeMode.LIGHT.resolve(true)).effectiveIsDark)
            assertTrue(paperOnly.copy(appAppearanceDark = AppThemeMode.DARK.resolve(false)).effectiveIsDark)
        } finally { stop(nextScope) }
    }

    @Test fun malformedStoredLetterSpacingCannotCauseInvalidLayoutGeometry() = runBlocking {
        val (scope, store) = open(File(temp.newFolder(), "reader.preferences_pb"))
        try {
            val prefs = AppPreferences(store)
            for ((raw, expected) in listOf(Float.NaN to 0f, -1f to 0f, 9f to .24f)) {
                store.edit { it[letterSpacing] = raw }
                assertEquals(expected, prefs.prefsFlow.first().toReaderTypographyConfig().letterSpacingEm, 0f)
            }
        } finally { stop(scope) }
    }

    @Test fun cloudTypographyRoundTripsAndWithCurrentAppearancePaperKeepsSlots() = runBlocking {
        val base = ReaderTypographyConfig().withCurrentAppearancePaper(PaperTheme.SAGE)
            .copy(fontSizeSp = 19.5f, letterSpacingEm = .15f, lineHeightMultiplier = 1.9f, headerOffsetDp = 4, footerOffsetDp = -6)
        val darkBase = base.copy(appAppearanceDark = true).withCurrentAppearancePaper(PaperTheme.STARLIGHT)
        assertEquals(PaperTheme.SAGE, darkBase.lightPaper)
        assertEquals(PaperTheme.STARLIGHT, darkBase.darkPaper)
        val restored = configFromJson(darkBase.copy(customBgImagePath = null).toJson(), ReaderTypographyConfig())
        assertEquals(PaperTheme.SAGE, restored.lightPaper)
        assertEquals(PaperTheme.STARLIGHT, restored.darkPaper)
        assertEquals(19.5f, restored.fontSizeSp, .001f)
        assertEquals(.15f, restored.letterSpacingEm, .001f)
        assertEquals(4, restored.headerOffsetDp)
        assertEquals(-6, restored.footerOffsetDp)

        val file = File(temp.newFolder(), "reader.preferences_pb")
        val (scope, store) = open(file)
        try {
            val prefs = AppPreferences(store)
            assertNotNull(prefs.restoreCloudReaderTypography(darkBase.toJson(), ReaderTypographyConfig()))
            assertEquals(19.5f, prefs.prefsFlow.first().toReaderTypographyConfig().fontSizeSp, .001f)
        } finally { stop(scope) }
    }

    @Test fun clearingAuthSessionKeepsWeReadCredentials() = runBlocking {
        val (scope, store) = open(File(temp.newFolder(), "reader.preferences_pb"))
        try {
            val prefs = AppPreferences(store)
            prefs.setWeReadConfig("wrk-keep-me", "https://example.test/gw", "Reader")
            prefs.setAdmin(true)
            prefs.setSuperAdmin(true)
            prefs.clearAuthSession()
            val p = prefs.prefsFlow.first()
            assertEquals("wrk-keep-me", p.wereadApiKey)
            assertEquals("Reader", p.wereadUserName)
            assertFalse(p.isAdmin)
            assertFalse(p.isSuperAdmin)
        } finally { stop(scope) }
    }
}
