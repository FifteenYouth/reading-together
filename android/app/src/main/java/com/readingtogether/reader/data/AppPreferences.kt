package com.readingtogether.reader.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.readingtogether.reader.ui.theme.AccentLamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dengyeDataStore: DataStore<Preferences> by preferencesDataStore(name = "dengye_prefs")

data class StoredPrefs(
    val isDark: Boolean = false,
    val accent: AccentLamp = AccentLamp.MAPLE,
    val shelfViewMode: String = "grid",
    val defaultCoreadOn: Boolean = true,
    val isAdmin: Boolean = true,
    val readerFontSizeSp: Float = 18.5f,
    val readerLineHeight: Float = 1.9f,
    val readerFontKey: String = "serif",
    val readerQuoteFontKey: String = "kai",
    val readerPaperKey: String = "paper",
    val readerTurnMode: String = "simulation",
    val wereadApiKey: String = "",
    val wereadGatewayUrl: String = DEFAULT_WEREAD_GATEWAY,
    val wereadUserName: String = "",
    val wereadLastSyncLabel: String = "尚未同步"
) {
    companion object {
        const val DEFAULT_WEREAD_GATEWAY = "https://i.weread.qq.com/api/agent/gateway"
    }
}

class AppPreferences(private val context: Context) {
    private object Keys {
        val IS_DARK = booleanPreferencesKey("is_dark")
        val ACCENT = stringPreferencesKey("accent")
        val SHELF_MODE = stringPreferencesKey("shelf_mode")
        val COREAD_ON = booleanPreferencesKey("default_coread_on")
        val IS_ADMIN = booleanPreferencesKey("is_admin")
        val READER_FONT_SIZE = floatPreferencesKey("reader_font_size_sp")
        val READER_LINE_HEIGHT = floatPreferencesKey("reader_line_height")
        val READER_FONT_KEY = stringPreferencesKey("reader_font_key")
        val READER_QUOTE_FONT_KEY = stringPreferencesKey("reader_quote_font_key")
        val READER_PAPER_KEY = stringPreferencesKey("reader_paper_key")
        val READER_TURN_MODE = stringPreferencesKey("reader_turn_mode")
        val WEREAD_API_KEY = stringPreferencesKey("weread_api_key")
        val WEREAD_GATEWAY_URL = stringPreferencesKey("weread_gateway_url")
        val WEREAD_USER_NAME = stringPreferencesKey("weread_user_name")
        val WEREAD_LAST_SYNC_LABEL = stringPreferencesKey("weread_last_sync_label")
    }

    val prefsFlow: Flow<StoredPrefs> = context.dengyeDataStore.data.map { p ->
        StoredPrefs(
            isDark = p[Keys.IS_DARK] ?: false,
            accent = AccentLamp.fromKey(p[Keys.ACCENT]),
            shelfViewMode = p[Keys.SHELF_MODE] ?: "grid",
            defaultCoreadOn = p[Keys.COREAD_ON] ?: true,
            isAdmin = p[Keys.IS_ADMIN] ?: true,
            readerFontSizeSp = p[Keys.READER_FONT_SIZE] ?: 18.5f,
            readerLineHeight = p[Keys.READER_LINE_HEIGHT] ?: 1.9f,
            readerFontKey = p[Keys.READER_FONT_KEY] ?: "serif",
            readerQuoteFontKey = p[Keys.READER_QUOTE_FONT_KEY] ?: "kai",
            readerPaperKey = p[Keys.READER_PAPER_KEY] ?: "paper",
            readerTurnMode = p[Keys.READER_TURN_MODE] ?: "simulation",
            wereadApiKey = p[Keys.WEREAD_API_KEY] ?: "",
            wereadGatewayUrl = p[Keys.WEREAD_GATEWAY_URL]?.takeIf { it.isNotBlank() }
                ?: StoredPrefs.DEFAULT_WEREAD_GATEWAY,
            wereadUserName = p[Keys.WEREAD_USER_NAME] ?: "",
            wereadLastSyncLabel = p[Keys.WEREAD_LAST_SYNC_LABEL] ?: "尚未同步"
        )
    }

    suspend fun setDark(value: Boolean) {
        context.dengyeDataStore.edit { it[Keys.IS_DARK] = value }
    }

    suspend fun setAccent(lamp: AccentLamp) {
        context.dengyeDataStore.edit { it[Keys.ACCENT] = lamp.key }
    }

    suspend fun setShelfMode(mode: String) {
        context.dengyeDataStore.edit { it[Keys.SHELF_MODE] = mode }
    }

    suspend fun setDefaultCoreadOn(value: Boolean) {
        context.dengyeDataStore.edit { it[Keys.COREAD_ON] = value }
    }

    suspend fun setAdmin(value: Boolean) {
        context.dengyeDataStore.edit { it[Keys.IS_ADMIN] = value }
    }

    suspend fun setReaderFontSize(value: Float) {
        context.dengyeDataStore.edit { it[Keys.READER_FONT_SIZE] = value }
    }

    suspend fun setReaderLineHeight(value: Float) {
        context.dengyeDataStore.edit { it[Keys.READER_LINE_HEIGHT] = value }
    }

    suspend fun setReaderFontKey(value: String) {
        context.dengyeDataStore.edit { it[Keys.READER_FONT_KEY] = value }
    }

    suspend fun setReaderQuoteFontKey(value: String) {
        context.dengyeDataStore.edit { it[Keys.READER_QUOTE_FONT_KEY] = value }
    }

    suspend fun setReaderPaperKey(value: String) {
        context.dengyeDataStore.edit { it[Keys.READER_PAPER_KEY] = value }
    }

    suspend fun setReaderTurnMode(value: String) {
        context.dengyeDataStore.edit { it[Keys.READER_TURN_MODE] = value }
    }

    suspend fun setWeReadConfig(apiKey: String, gatewayUrl: String, userName: String) {
        val cleanUrl = gatewayUrl.trim().ifBlank { StoredPrefs.DEFAULT_WEREAD_GATEWAY }
        context.dengyeDataStore.edit {
            it[Keys.WEREAD_API_KEY] = apiKey.trim()
            it[Keys.WEREAD_GATEWAY_URL] = cleanUrl
            it[Keys.WEREAD_USER_NAME] = userName.trim()
        }
    }

    suspend fun setWeReadLastSyncLabel(label: String) {
        context.dengyeDataStore.edit { it[Keys.WEREAD_LAST_SYNC_LABEL] = label }
    }

    suspend fun clearWeReadConfig() {
        context.dengyeDataStore.edit {
            it.remove(Keys.WEREAD_API_KEY)
            it.remove(Keys.WEREAD_USER_NAME)
            it[Keys.WEREAD_LAST_SYNC_LABEL] = "尚未同步"
        }
    }
}
