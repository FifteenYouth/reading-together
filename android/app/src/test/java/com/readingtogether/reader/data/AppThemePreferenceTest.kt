package com.readingtogether.reader.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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
class AppThemePreferenceTest {
    @get:Rule val temp = TemporaryFolder()
    private val oldKey = booleanPreferencesKey("is_dark")
    private val modeKey = stringPreferencesKey("theme_mode")

    private fun open(file: File) = CoroutineScope(SupervisorJob() + Dispatchers.IO).let { scope ->
        scope to PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
    }

    private suspend fun stop(scope: CoroutineScope) {
        val job = scope.coroutineContext[Job]!!
        scope.cancel()
        job.join()
    }

    @Test fun freshAndBothLegacyValuesMigrateWithoutMistakingFalseForMissing() = runBlocking {
        for (legacy in listOf(null, false, true)) {
            val file = File(temp.newFolder(), "theme.preferences_pb")
            val (scope, store) = open(file)
            try {
                store.edit { if (legacy != null) it[oldKey] = legacy }
                val prefs = AppPreferences(store)
                val expected = when (legacy) { true -> AppThemeMode.DARK; false -> AppThemeMode.LIGHT; null -> AppThemeMode.SYSTEM }
                assertEquals(expected, prefs.prefsFlow.first().themeMode)
                // A legacy false is an actual saved light preference, unlike a fresh device.
                if (legacy != null) {
                    assertEquals(expected, prefs.adoptAccountTheme(
                        if (legacy) "light" else "dark", registering = false))
                    assertEquals(expected.wireKey, store.data.first()[modeKey])
                }
            } finally { stop(scope) }
        }
    }

    @Test fun choosingSystemPersistsTheModeNotDeviceBrightnessAndSurvivesReopen() = runBlocking {
        val file = File(temp.newFolder(), "theme.preferences_pb")
        val (scope, store) = open(file)
        try {
            val prefs = AppPreferences(store)
            prefs.setThemeMode(AppThemeMode.DARK)
            assertEquals(true, store.data.first()[oldKey])
            prefs.setThemeMode(AppThemeMode.SYSTEM)
            assertEquals("system", store.data.first()[modeKey])
            assertNull(store.data.first()[oldKey])
        } finally { stop(scope) }

        val (nextScope, reopenedStore) = open(file)
        try {
            val reopened = AppPreferences(reopenedStore)
            assertEquals(AppThemeMode.SYSTEM, reopened.prefsFlow.first().themeMode)
            assertEquals(AppThemeMode.SYSTEM, reopened.adoptAccountTheme("light", registering = false))
            assertEquals("system", reopenedStore.data.first()[modeKey])
            assertNull(reopenedStore.data.first()[oldKey])
        } finally { stop(nextScope) }
    }

    @Test fun existingAccountMaySeedFreshDeviceButNewRegistrationDefaultsToSystem() = runBlocking {
        val (scope, store) = open(File(temp.newFolder(), "theme.preferences_pb"))
        try {
            val prefs = AppPreferences(store)
            assertEquals(AppThemeMode.DARK, prefs.adoptAccountTheme("dark", registering = false))
            prefs.setThemeMode(AppThemeMode.LIGHT)
            assertEquals(AppThemeMode.LIGHT, prefs.adoptAccountTheme("dark", registering = false))
            assertEquals("light", store.data.first()[modeKey])
        } finally { stop(scope) }

        val (newScope, newStore) = open(File(temp.newFolder(), "theme.preferences_pb"))
        try {
            val prefs = AppPreferences(newStore)
            assertEquals(AppThemeMode.SYSTEM, prefs.adoptAccountTheme("light", registering = true))
            assertEquals("system", newStore.data.first()[modeKey])
        } finally { stop(newScope) }
    }

    @Test fun onlySystemModeReactsToDeviceNightChangesAndExplicitModeWins() {
        val light = ReaderUiState(themeMode = AppThemeMode.SYSTEM, systemDark = false)
        assertFalse(light.isDark)
        assertTrue(light.copy(systemDark = true).isDark)
        assertFalse(light.copy(themeMode = AppThemeMode.LIGHT, systemDark = true).isDark)
        assertTrue(light.copy(themeMode = AppThemeMode.DARK, systemDark = false).isDark)
        // The actual server wire key for automatic mode is "system".
        assertEquals("system", AppThemeMode.SYSTEM.wireKey)
        assertEquals(AppThemeMode.DARK, AppThemeMode.restore("dark", false))
    }
}
