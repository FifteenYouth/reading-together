package com.readingtogether.reader.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.readingtogether.reader.reader.engine.FooterSlot
import com.readingtogether.reader.reader.engine.HeaderSlot
import com.readingtogether.reader.reader.engine.PageNumberMode
import com.readingtogether.reader.reader.engine.PageTurnMode
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.engine.QuoteFont
import com.readingtogether.reader.reader.engine.ReaderFont
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.ui.theme.AccentLamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dengyeDataStore: DataStore<Preferences> by preferencesDataStore(name = "dengye_prefs")

data class StoredPrefs(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val accent: AccentLamp = AccentLamp.MAPLE,
    val shelfViewMode: String = "grid",
    val shelfColumns: Int = 3,
    val shelfVisibleRows: Int = 3,
    val shelfSortBy: String = "recent",
    val shelfHideHero: Boolean = false,
    val shelfHideCoreadBanner: Boolean = false,
    val shelfHideCoverMeta: Boolean = false,
    val hiddenBookIds: Set<String> = emptySet(),
    val shelfGroups: List<String> = emptyList(),
    val bookShelfGroupMap: Map<String, String> = emptyMap(),
    val defaultCoreadOn: Boolean = true,
    val isAdmin: Boolean = false,
    val isSuperAdmin: Boolean = false,
    val readerFontSizeSp: Float = 18.5f,
    val readerLetterSpacingEm: Float = 0f,
    val readerLineHeight: Float = 1.9f,
    val readerParagraphSpacingDp: Float = 8f,
    val readerHorizontalMarginDp: Float = 24f,
    val readerVerticalMarginDp: Float = 14f,
    val highlightPreferences: HighlightPreferences = HighlightPreferences(),
    val readerFontKey: String = "serif",
    val readerTitleFontKey: String = ReaderFont.SERIF.key,
    val readerTitleFontPath: String? = null,
    val readerQuoteFontKey: String = "kai",
    val readerCustomFontPath: String? = null,
    val readerCustomFontName: String = "",
    val readerImportedFonts: Map<String, String> = emptyMap(),
    val readerPaperKey: String = "paper",
    val readerLightPaperKey: String? = null,
    val readerDarkPaperKey: String? = null,
    val readerCustomBgPath: String? = null,
    val readerCustomBgDarkMode: Boolean = false,
    val readerCustomBgScrimAlpha: Float = 0.28f,
    val readerTurnMode: String = "simulation",
    val readerHeaderOffsetDp: Int = 0,
    val readerShowHeader: Boolean = true,
    val readerHeaderLeft: String = "chapter",
    val readerHeaderRight: String = "book",
    val readerFooterOffsetDp: Int = 0,
    val readerShowFooter: Boolean = true,
    val readerFooterLeft: String = "percent",
    val readerFooterCenter: String = "page",
    val readerFooterRight: String = "time",
    val readerPageNumberMode: String = "chapter_total",
    val wereadApiKey: String = "",
    val wereadGatewayUrl: String = DEFAULT_WEREAD_GATEWAY,
    val wereadUserName: String = "",
    val wereadLastSyncLabel: String = "尚未同步",
    val serverBaseUrl: String = "",
    val serverVerified: Boolean = false,
    val authToken: String = "",
    val currentUserId: String = "",
    val currentUsername: String = "",
    val currentDisplayName: String = "",
    val currentMotto: String = "",
    val currentAvatarUrl: String = "",
    val localAvatarPath: String = ""
) {
    companion object {
        const val DEFAULT_WEREAD_GATEWAY = "https://i.weread.qq.com/api/agent/gateway"
    }
}

/** Resolve independently remembered paper styles; an old paper key seeds its
 * matching appearance without pinning the whole reader to a legacy night toggle. */
internal fun StoredPrefs.toReaderTypographyConfig(): ReaderTypographyConfig {
    val legacy = PaperTheme.fromKey(readerPaperKey)
    fun preferred(key: String?, dark: Boolean): PaperTheme =
        PaperTheme.entries.firstOrNull { it.key == key && it.isDark == dark }
            ?: legacy.takeIf { it.isDark == dark }
            ?: if (dark) PaperTheme.INK else PaperTheme.PAPER
    return ReaderTypographyConfig(
        fontSizeSp = readerFontSizeSp,
        letterSpacingEm = readerLetterSpacingEm,
        lineHeightMultiplier = readerLineHeight,
        paragraphSpacingDp = readerParagraphSpacingDp,
        horizontalMarginDp = readerHorizontalMarginDp,
        verticalMarginDp = readerVerticalMarginDp,
        font = ReaderFont.fromKey(readerFontKey),
        titleFont = ReaderFont.fromKey(readerTitleFontKey).takeUnless {
            it == ReaderFont.CUSTOM && readerTitleFontPath !in readerImportedFonts
        } ?: ReaderFont.SERIF,
        titleFontPath = readerTitleFontPath?.takeIf { it in readerImportedFonts },
        quoteFont = QuoteFont.fromKey(readerQuoteFontKey),
        customFontPath = readerCustomFontPath,
        customFontName = readerCustomFontName,
        importedFonts = buildMap {
            putAll(readerImportedFonts)
            // Older installations only remembered the last selected file.
            readerCustomFontPath?.let { put(it, readerCustomFontName.ifBlank { "自定义" }) }
        },
        paper = legacy,
        lightPaper = preferred(readerLightPaperKey, false),
        darkPaper = preferred(readerDarkPaperKey, true),
        customBgImagePath = readerCustomBgPath,
        customBgDarkMode = readerCustomBgDarkMode,
        customBgScrimAlpha = readerCustomBgScrimAlpha,
        turnMode = PageTurnMode.fromKey(readerTurnMode),
        headerOffsetDp = readerHeaderOffsetDp.coerceIn(-14, 6),
        showHeader = readerShowHeader,
        headerLeft = HeaderSlot.fromKey(readerHeaderLeft, HeaderSlot.CHAPTER),
        headerRight = HeaderSlot.fromKey(readerHeaderRight, HeaderSlot.BOOK),
        footerOffsetDp = readerFooterOffsetDp.coerceIn(-10, 6),
        showFooter = readerShowFooter,
        footerLeft = FooterSlot.fromKey(readerFooterLeft, FooterSlot.PERCENT),
        footerCenter = FooterSlot.fromKey(readerFooterCenter, FooterSlot.PAGE),
        footerRight = FooterSlot.fromKey(readerFooterRight, FooterSlot.TIME),
        pageNumberMode = PageNumberMode.fromKey(readerPageNumberMode)
    )
}

private fun validReaderLetterSpacing(value: Float): Float =
    if (value.isFinite()) value.coerceIn(0f, .24f) else 0f

internal fun ReaderTypographyConfig.toJson(): JSONObject = JSONObject().apply {
    put("version", 1)
    put("fontSizeSp", fontSizeSp.toDouble())
    put("letterSpacingEm", effectiveLetterSpacingEm.toDouble())
    put("lineHeightMultiplier", lineHeightMultiplier.toDouble())
    put("paragraphSpacingDp", paragraphSpacingDp.toDouble())
    put("horizontalMarginDp", horizontalMarginDp.toDouble())
    put("verticalMarginDp", verticalMarginDp.toDouble())
    put("font", font.key)
    put("titleFont", titleFont.key)
    put("quoteFont", quoteFont.key)
    put("paper", lightPaper.key)
    put("darkPaper", darkPaper.key)
    put("customBgImagePath", customBgImagePath)
    put("customBgDarkMode", customBgDarkMode)
    put("customBgScrimAlpha", customBgScrimAlpha.toDouble())
    put("turnMode", turnMode.key)
    put("headerOffsetDp", headerOffsetDp)
    put("showHeader", showHeader)
    put("headerLeft", headerLeft.key)
    put("headerRight", headerRight.key)
    put("footerOffsetDp", footerOffsetDp)
    put("showFooter", showFooter)
    put("footerLeft", footerLeft.key)
    put("footerCenter", footerCenter.key)
    put("footerRight", footerRight.key)
    put("pageNumberMode", pageNumberMode.key)
}

private fun JSONObject.str(key: String, fallback: String): String = optString(key, fallback).trim().ifBlank { fallback }

internal fun configFromJson(json: JSONObject, base: ReaderTypographyConfig): ReaderTypographyConfig {
    // Custom font and background files are device-local. Only restore their
    // reference when the file still exists on this phone.
    val customBg = json.optString("customBgImagePath", "").trim().takeIf {
        it.isNotBlank() && java.io.File(it).isFile
    }
    val restoredPaper = PaperTheme.fromKey(json.str("paper", base.lightPaper.key)).takeUnless { it.isDark } ?: base.lightPaper
    val restoredDark = PaperTheme.fromKey(json.str("darkPaper", base.darkPaper.key)).takeIf { it.isDark } ?: base.darkPaper
    val requestedFont = ReaderFont.fromKey(json.str("font", base.font.key))
    val resolvedFont = if (requestedFont == ReaderFont.CUSTOM && base.customFontPath == null) base.font else requestedFont
    return base.copy(
        fontSizeSp = (if (json.has("fontSizeSp")) json.optDouble("fontSizeSp", base.fontSizeSp.toDouble()).toFloat() else base.fontSizeSp).coerceIn(12f, 32f),
        letterSpacingEm = validReaderLetterSpacing(if (json.has("letterSpacingEm")) json.optDouble("letterSpacingEm", base.letterSpacingEm.toDouble()).toFloat() else base.letterSpacingEm),
        lineHeightMultiplier = (if (json.has("lineHeightMultiplier")) json.optDouble("lineHeightMultiplier", base.lineHeightMultiplier.toDouble()).toFloat() else base.lineHeightMultiplier).coerceIn(1.2f, 2.8f),
        paragraphSpacingDp = (if (json.has("paragraphSpacingDp")) json.optDouble("paragraphSpacingDp", base.paragraphSpacingDp.toDouble()).toFloat() else base.paragraphSpacingDp).coerceIn(0f, 24f),
        horizontalMarginDp = (if (json.has("horizontalMarginDp")) json.optDouble("horizontalMarginDp", base.horizontalMarginDp.toDouble()).toFloat() else base.horizontalMarginDp).coerceIn(8f, 56f),
        verticalMarginDp = (if (json.has("verticalMarginDp")) json.optDouble("verticalMarginDp", base.verticalMarginDp.toDouble()).toFloat() else base.verticalMarginDp).coerceIn(8f, 64f),
        font = resolvedFont,
        titleFont = ReaderFont.fromKey(json.str("titleFont", base.titleFont.key)).takeUnless {
            it == ReaderFont.CUSTOM && base.titleFontPath == null
        } ?: base.titleFont,
        quoteFont = QuoteFont.fromKey(json.str("quoteFont", base.quoteFont.key)),
        paper = restoredPaper,
        lightPaper = restoredPaper,
        darkPaper = restoredDark,
        customBgImagePath = customBg ?: if (json.has("customBgImagePath")) null else base.customBgImagePath,
        customBgDarkMode = if (json.has("customBgDarkMode")) json.optBoolean("customBgDarkMode") else base.customBgDarkMode,
        customBgScrimAlpha = (if (json.has("customBgScrimAlpha")) json.optDouble("customBgScrimAlpha", base.customBgScrimAlpha.toDouble()).toFloat() else base.customBgScrimAlpha).coerceIn(.05f, .85f),
        turnMode = PageTurnMode.fromKey(json.str("turnMode", base.turnMode.key)),
        headerOffsetDp = json.optInt("headerOffsetDp", base.headerOffsetDp).coerceIn(-14, 6),
        showHeader = if (json.has("showHeader")) json.optBoolean("showHeader") else base.showHeader,
        headerLeft = HeaderSlot.fromKey(json.str("headerLeft", base.headerLeft.key), HeaderSlot.CHAPTER),
        headerRight = HeaderSlot.fromKey(json.str("headerRight", base.headerRight.key), HeaderSlot.BOOK),
        footerOffsetDp = json.optInt("footerOffsetDp", base.footerOffsetDp).coerceIn(-10, 6),
        showFooter = if (json.has("showFooter")) json.optBoolean("showFooter") else base.showFooter,
        footerLeft = FooterSlot.fromKey(json.str("footerLeft", base.footerLeft.key), FooterSlot.PERCENT),
        footerCenter = FooterSlot.fromKey(json.str("footerCenter", base.footerCenter.key), FooterSlot.PAGE),
        footerRight = FooterSlot.fromKey(json.str("footerRight", base.footerRight.key), FooterSlot.TIME),
        pageNumberMode = PageNumberMode.fromKey(json.str("pageNumberMode", base.pageNumberMode.key))
    )
}

class AppPreferences internal constructor(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.dengyeDataStore)

    private object Keys {
        val IS_DARK = booleanPreferencesKey("is_dark")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent")
        val SHELF_MODE = stringPreferencesKey("shelf_mode")
        val SHELF_COLUMNS = intPreferencesKey("shelf_columns")
        val SHELF_VISIBLE_ROWS = intPreferencesKey("shelf_visible_rows")
        val SHELF_SORT_BY = stringPreferencesKey("shelf_sort_by")
        val SHELF_HIDE_HERO = booleanPreferencesKey("shelf_hide_hero")
        val SHELF_HIDE_COREAD_BANNER = booleanPreferencesKey("shelf_hide_coread_banner")
        val SHELF_HIDE_COVER_META = booleanPreferencesKey("shelf_hide_cover_meta")
        val HIDDEN_BOOK_IDS = stringPreferencesKey("hidden_book_ids_csv")
        val SHELF_GROUPS_JSON = stringPreferencesKey("shelf_groups_json")
        val BOOK_SHELF_GROUPS_JSON = stringPreferencesKey("book_shelf_groups_json")
        val COREAD_ON = booleanPreferencesKey("default_coread_on")
        val IS_ADMIN = booleanPreferencesKey("is_admin")
        val IS_SUPER_ADMIN = booleanPreferencesKey("is_super_admin")
        val READER_FONT_SIZE = floatPreferencesKey("reader_font_size_sp")
        val READER_LETTER_SPACING = floatPreferencesKey("reader_letter_spacing_em")
        val READER_LINE_HEIGHT = floatPreferencesKey("reader_line_height")
        val READER_PARA_SPACING = floatPreferencesKey("reader_para_spacing_dp")
        val READER_H_MARGIN = floatPreferencesKey("reader_h_margin_dp")
        val READER_V_MARGIN = floatPreferencesKey("reader_v_margin_dp")
        val TITLE_FONT = stringPreferencesKey("reader_title_font")
        val TITLE_FONT_PATH = stringPreferencesKey("reader_title_font_path")
        val HIGHLIGHT_STYLE = stringPreferencesKey("reader_highlight_style")
        val HIGHLIGHT_COLOR = stringPreferencesKey("reader_highlight_color")
        val READER_FONT_KEY = stringPreferencesKey("reader_font_key")
        val READER_QUOTE_FONT_KEY = stringPreferencesKey("reader_quote_font_key")
        val READER_IMPORTED_FONTS = stringPreferencesKey("reader_imported_fonts")
        val READER_CUSTOM_FONT_PATH = stringPreferencesKey("reader_custom_font_path")
        val READER_CUSTOM_FONT_NAME = stringPreferencesKey("reader_custom_font_name")
        val READER_PAPER_KEY = stringPreferencesKey("reader_paper_key")
        val READER_LIGHT_PAPER = stringPreferencesKey("reader_light_paper_key")
        val READER_DARK_PAPER = stringPreferencesKey("reader_dark_paper_key")
        val READER_CUSTOM_BG_PATH = stringPreferencesKey("reader_custom_bg_path")
        val READER_CUSTOM_BG_DARK = booleanPreferencesKey("reader_custom_bg_dark")
        val READER_CUSTOM_BG_SCRIM = floatPreferencesKey("reader_custom_bg_scrim")
        val READER_TURN_MODE = stringPreferencesKey("reader_turn_mode")
        val READER_HEADER_OFFSET = intPreferencesKey("reader_header_offset_dp")
        val READER_SHOW_HEADER = booleanPreferencesKey("reader_show_header")
        val READER_HEADER_LEFT = stringPreferencesKey("reader_header_left")
        val READER_HEADER_RIGHT = stringPreferencesKey("reader_header_right")
        val READER_FOOTER_OFFSET = intPreferencesKey("reader_footer_offset_dp")
        val READER_SHOW_FOOTER = booleanPreferencesKey("reader_show_footer")
        val READER_FOOTER_LEFT = stringPreferencesKey("reader_footer_left")
        val READER_FOOTER_CENTER = stringPreferencesKey("reader_footer_center")
        val READER_FOOTER_RIGHT = stringPreferencesKey("reader_footer_right")
        val READER_PAGE_NUM_MODE = stringPreferencesKey("reader_page_num_mode")
        val WEREAD_API_KEY = stringPreferencesKey("weread_api_key")
        val WEREAD_GATEWAY_URL = stringPreferencesKey("weread_gateway_url")
        val WEREAD_USER_NAME = stringPreferencesKey("weread_user_name")
        val WEREAD_LAST_SYNC_LABEL = stringPreferencesKey("weread_last_sync_label")
        val SERVER_BASE_URL = stringPreferencesKey("server_base_url")
        val SERVER_VERIFIED = booleanPreferencesKey("server_verified")
        val AUTH_TOKEN = stringPreferencesKey("auth_token")
        val CURRENT_USER_ID = stringPreferencesKey("current_user_id")
        val CURRENT_USERNAME = stringPreferencesKey("current_username")
        val CURRENT_DISPLAY_NAME = stringPreferencesKey("current_display_name")
        val CURRENT_MOTTO = stringPreferencesKey("current_motto")
        val CURRENT_AVATAR_URL = stringPreferencesKey("current_avatar_url")
        val LOCAL_AVATAR_PATH = stringPreferencesKey("local_avatar_path")
    }

    // An explicitly disabled address stays disabled. Never bind orphaned credentials to a new host.
    private fun effectiveServerAddress(p: Preferences): String =
        p[Keys.SERVER_BASE_URL].orEmpty()

    val prefsFlow: Flow<StoredPrefs> = dataStore.data.map { p ->
        val hiddenCsv = p[Keys.HIDDEN_BOOK_IDS].orEmpty()
        val hiddenSet = hiddenCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val groupsList = runCatching {
            val raw = p[Keys.SHELF_GROUPS_JSON].orEmpty()
            if (raw.isBlank()) emptyList() else {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }.distinct()
            }
        }.getOrDefault(emptyList())
        val groupMap = runCatching {
            val raw = p[Keys.BOOK_SHELF_GROUPS_JSON].orEmpty()
            if (raw.isBlank()) emptyMap() else {
                val obj = JSONObject(raw)
                buildMap {
                    obj.keys().forEach { k ->
                        val v = obj.optString(k).trim()
                        if (v.isNotEmpty()) put(k, v)
                    }
                }
            }
        }.getOrDefault(emptyMap())
        StoredPrefs(
            themeMode = AppThemeMode.restore(p[Keys.THEME_MODE], p[Keys.IS_DARK]),
            accent = AccentLamp.fromKey(p[Keys.ACCENT]),
            shelfViewMode = p[Keys.SHELF_MODE] ?: "grid",
            shelfColumns = (p[Keys.SHELF_COLUMNS] ?: 3).coerceIn(2, 5),
            shelfVisibleRows = (p[Keys.SHELF_VISIBLE_ROWS] ?: 3).coerceIn(2, 4),
            shelfSortBy = p[Keys.SHELF_SORT_BY] ?: "recent",
            shelfHideHero = p[Keys.SHELF_HIDE_HERO] ?: false,
            shelfHideCoreadBanner = p[Keys.SHELF_HIDE_COREAD_BANNER] ?: false,
            shelfHideCoverMeta = p[Keys.SHELF_HIDE_COVER_META] ?: false,
            hiddenBookIds = hiddenSet,
            shelfGroups = groupsList,
            bookShelfGroupMap = groupMap,
            defaultCoreadOn = p[Keys.COREAD_ON] ?: true,
            isAdmin = p[Keys.IS_ADMIN] ?: false,
            isSuperAdmin = p[Keys.IS_SUPER_ADMIN] ?: false,
            readerFontSizeSp = (p[Keys.READER_FONT_SIZE] ?: 18.5f).coerceIn(12f, 32f),
            readerLetterSpacingEm = validReaderLetterSpacing(p[Keys.READER_LETTER_SPACING] ?: 0f),
            readerLineHeight = (p[Keys.READER_LINE_HEIGHT] ?: 1.9f).coerceIn(1.2f, 2.8f),
            readerParagraphSpacingDp = (p[Keys.READER_PARA_SPACING] ?: 8f).coerceIn(0f, 24f),
            readerHorizontalMarginDp = (p[Keys.READER_H_MARGIN] ?: 24f).coerceIn(8f, 56f),
            readerVerticalMarginDp = (p[Keys.READER_V_MARGIN] ?: 14f).coerceIn(8f, 64f),
            readerTitleFontKey = p[Keys.TITLE_FONT] ?: ReaderFont.SERIF.key,
            readerTitleFontPath = p[Keys.TITLE_FONT_PATH],
            highlightPreferences = HighlightPreferences(
                HighlightStyle.fromKey(p[Keys.HIGHLIGHT_STYLE]),
                p[Keys.HIGHLIGHT_COLOR]?.let { HighlightColor.fromKey(it) }
            ),
            readerFontKey = p[Keys.READER_FONT_KEY] ?: "serif",
            readerQuoteFontKey = p[Keys.READER_QUOTE_FONT_KEY] ?: "kai",
            readerCustomFontPath = p[Keys.READER_CUSTOM_FONT_PATH]?.takeIf { it.isNotBlank() },
            readerCustomFontName = p[Keys.READER_CUSTOM_FONT_NAME].orEmpty(),
            readerImportedFonts = runCatching {
                val fonts = JSONObject(p[Keys.READER_IMPORTED_FONTS] ?: "{}")
                fonts.keys().asSequence().associateWith { fonts.getString(it) }
            }.getOrDefault(emptyMap()),
            readerPaperKey = p[Keys.READER_PAPER_KEY] ?: "paper",
            readerLightPaperKey = p[Keys.READER_LIGHT_PAPER],
            readerDarkPaperKey = p[Keys.READER_DARK_PAPER],
            readerCustomBgPath = p[Keys.READER_CUSTOM_BG_PATH]?.takeIf { it.isNotBlank() },
            readerCustomBgDarkMode = p[Keys.READER_CUSTOM_BG_DARK] ?: false,
            readerCustomBgScrimAlpha = (p[Keys.READER_CUSTOM_BG_SCRIM] ?: 0.28f).coerceIn(0.05f, 0.85f),
            readerTurnMode = p[Keys.READER_TURN_MODE] ?: "simulation",
            readerHeaderOffsetDp = p[Keys.READER_HEADER_OFFSET] ?: 0,
            readerShowHeader = p[Keys.READER_SHOW_HEADER] ?: true,
            readerHeaderLeft = p[Keys.READER_HEADER_LEFT] ?: "chapter",
            readerHeaderRight = p[Keys.READER_HEADER_RIGHT] ?: "book",
            readerFooterOffsetDp = p[Keys.READER_FOOTER_OFFSET] ?: 0,
            readerShowFooter = p[Keys.READER_SHOW_FOOTER] ?: true,
            readerFooterLeft = p[Keys.READER_FOOTER_LEFT] ?: "percent",
            readerFooterCenter = p[Keys.READER_FOOTER_CENTER] ?: "page",
            readerFooterRight = p[Keys.READER_FOOTER_RIGHT] ?: "time",
            readerPageNumberMode = p[Keys.READER_PAGE_NUM_MODE] ?: "chapter_total",
            wereadApiKey = p[Keys.WEREAD_API_KEY] ?: "",
            wereadGatewayUrl = p[Keys.WEREAD_GATEWAY_URL]?.takeIf { it.isNotBlank() }
                ?: StoredPrefs.DEFAULT_WEREAD_GATEWAY,
            wereadUserName = p[Keys.WEREAD_USER_NAME] ?: "",
            wereadLastSyncLabel = p[Keys.WEREAD_LAST_SYNC_LABEL] ?: "尚未同步",
            serverBaseUrl = effectiveServerAddress(p),
            serverVerified = p[Keys.SERVER_VERIFIED] == true || !p[Keys.AUTH_TOKEN].isNullOrBlank(),
            authToken = p[Keys.AUTH_TOKEN] ?: "",
            currentUserId = p[Keys.CURRENT_USER_ID] ?: "",
            currentUsername = p[Keys.CURRENT_USERNAME] ?: "",
            currentDisplayName = run {
                val raw = p[Keys.CURRENT_DISPLAY_NAME].orEmpty()
                val hasToken = !p[Keys.AUTH_TOKEN].isNullOrBlank()
                if (!hasToken && raw == "周远") "" else raw
            },
            currentMotto = run {
                val raw = p[Keys.CURRENT_MOTTO].orEmpty()
                val hasToken = !p[Keys.AUTH_TOKEN].isNullOrBlank()
                if (!hasToken && raw == "阅读是对时间的重新切割。") "" else raw
            },
            currentAvatarUrl = p[Keys.CURRENT_AVATAR_URL] ?: "",
            localAvatarPath = p[Keys.LOCAL_AVATAR_PATH] ?: ""
        )
    }

    private fun writeTheme(p: MutablePreferences, mode: AppThemeMode) {
        p[Keys.THEME_MODE] = mode.wireKey
        // Preserve compatibility if the user returns to a previous APK;
        // never record the device's current brightness as an explicit choice.
        if (mode == AppThemeMode.SYSTEM) p.remove(Keys.IS_DARK)
        else p[Keys.IS_DARK] = mode == AppThemeMode.DARK
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { writeTheme(it, mode) }
    }

    /** Atomic adoption so concurrent sign-in and a local selection cannot erase the latter. */
    suspend fun adoptAccountTheme(remoteWireKey: String?, registering: Boolean): AppThemeMode {
        var resolved = AppThemeMode.SYSTEM
        dataStore.edit { p ->
            val local = AppThemeMode.savedMode(p[Keys.THEME_MODE], p[Keys.IS_DARK])
            resolved = AppThemeMode.forAccount(local, remoteWireKey, registering)
            writeTheme(p, resolved)
        }
        return resolved
    }

    suspend fun setAccent(lamp: AccentLamp) {
        dataStore.edit { it[Keys.ACCENT] = lamp.key }
    }

    suspend fun setShelfMode(mode: String) {
        dataStore.edit { it[Keys.SHELF_MODE] = mode }
    }

    suspend fun saveShelfLayout(
        columns: Int,
        visibleRows: Int,
        sortBy: String,
        hideHero: Boolean,
        hideCoreadBanner: Boolean,
        hideCoverMeta: Boolean
    ) {
        dataStore.edit {
            it[Keys.SHELF_COLUMNS] = columns.coerceIn(2, 5)
            it[Keys.SHELF_VISIBLE_ROWS] = visibleRows.coerceIn(2, 4)
            it[Keys.SHELF_SORT_BY] = sortBy
            it[Keys.SHELF_HIDE_HERO] = hideHero
            it[Keys.SHELF_HIDE_COREAD_BANNER] = hideCoreadBanner
            it[Keys.SHELF_HIDE_COVER_META] = hideCoverMeta
        }
    }

    suspend fun setHiddenBookIds(ids: Set<String>) {
        dataStore.edit {
            it[Keys.HIDDEN_BOOK_IDS] = ids.joinToString(",")
        }
    }

    suspend fun saveShelfGroups(groups: List<String>, mapping: Map<String, String>) {
        val arr = JSONArray()
        groups.distinct().forEach { arr.put(it) }
        val obj = JSONObject()
        mapping.forEach { (k, v) -> obj.put(k, v) }
        dataStore.edit {
            it[Keys.SHELF_GROUPS_JSON] = arr.toString()
            it[Keys.BOOK_SHELF_GROUPS_JSON] = obj.toString()
        }
    }

    suspend fun setDefaultCoreadOn(value: Boolean) {
        dataStore.edit { it[Keys.COREAD_ON] = value }
    }

    suspend fun setAdmin(value: Boolean) {
        dataStore.edit { it[Keys.IS_ADMIN] = value }
    }

    suspend fun setSuperAdmin(value: Boolean) {
        dataStore.edit {
            it[Keys.IS_SUPER_ADMIN] = value
            it[Keys.IS_ADMIN] = value || (it[Keys.IS_ADMIN] ?: false)
        }
    }

    suspend fun saveHighlightPreferences(value: HighlightPreferences) {
        dataStore.edit {
            it[Keys.HIGHLIGHT_STYLE] = value.style.key
            if (value.color == null) it.remove(Keys.HIGHLIGHT_COLOR)
            else it[Keys.HIGHLIGHT_COLOR] = value.color.key
        }
    }

    suspend fun saveReaderTypography(config: ReaderTypographyConfig) {
        dataStore.edit {
            it[Keys.READER_FONT_SIZE] = config.fontSizeSp.coerceIn(12f, 32f)
            it[Keys.READER_LETTER_SPACING] = validReaderLetterSpacing(config.letterSpacingEm)
            it[Keys.READER_LINE_HEIGHT] = config.lineHeightMultiplier.coerceIn(1.2f, 2.8f)
            it[Keys.READER_PARA_SPACING] = config.paragraphSpacingDp.coerceIn(0f, 24f)
            it[Keys.READER_H_MARGIN] = config.horizontalMarginDp.coerceIn(8f, 56f)
            it[Keys.READER_V_MARGIN] = config.verticalMarginDp.coerceIn(8f, 64f)
            it[Keys.READER_FONT_KEY] = config.font.key
            it[Keys.TITLE_FONT] = config.titleFont.key
            if (config.titleFontPath == null) it.remove(Keys.TITLE_FONT_PATH)
            else it[Keys.TITLE_FONT_PATH] = config.titleFontPath
            it[Keys.READER_QUOTE_FONT_KEY] = config.quoteFont.key
            if (config.customFontPath != null) it[Keys.READER_CUSTOM_FONT_PATH] = config.customFontPath else it.remove(Keys.READER_CUSTOM_FONT_PATH)
            it[Keys.READER_CUSTOM_FONT_NAME] = config.customFontName
            it[Keys.READER_IMPORTED_FONTS] = JSONObject(config.importedFonts).toString()
            // Persist preferences, not the transient resolved device brightness.
            it[Keys.READER_PAPER_KEY] = config.paper.key
            it[Keys.READER_LIGHT_PAPER] = config.lightPaper.takeUnless { it.isDark }?.key ?: PaperTheme.PAPER.key
            it[Keys.READER_DARK_PAPER] = config.darkPaper.takeIf { it.isDark }?.key ?: PaperTheme.INK.key
            if (config.customBgImagePath != null) it[Keys.READER_CUSTOM_BG_PATH] = config.customBgImagePath else it.remove(Keys.READER_CUSTOM_BG_PATH)
            it[Keys.READER_CUSTOM_BG_DARK] = config.customBgDarkMode
            it[Keys.READER_CUSTOM_BG_SCRIM] = config.customBgScrimAlpha
            it[Keys.READER_TURN_MODE] = config.turnMode.key
            it[Keys.READER_HEADER_OFFSET] = config.headerOffsetDp.coerceIn(-14, 6)
            it[Keys.READER_SHOW_HEADER] = config.showHeader
            it[Keys.READER_HEADER_LEFT] = config.headerLeft.key
            it[Keys.READER_HEADER_RIGHT] = config.headerRight.key
            it[Keys.READER_FOOTER_OFFSET] = config.footerOffsetDp.coerceIn(-10, 6)
            it[Keys.READER_SHOW_FOOTER] = config.showFooter
            it[Keys.READER_FOOTER_LEFT] = config.footerLeft.key
            it[Keys.READER_FOOTER_CENTER] = config.footerCenter.key
            it[Keys.READER_FOOTER_RIGHT] = config.footerRight.key
            it[Keys.READER_PAGE_NUM_MODE] = config.pageNumberMode.key
        }
    }

    suspend fun restoreCloudReaderTypography(remote: JSONObject?, current: ReaderTypographyConfig): ReaderTypographyConfig? {
        if (remote == null || remote.length() == 0) return null
        val resolved = runCatching { configFromJson(remote, current) }.getOrNull() ?: return null
        saveReaderTypography(resolved)
        return resolved
    }

    suspend fun setWeReadConfig(apiKey: String, gatewayUrl: String, userName: String) {
        val cleanUrl = gatewayUrl.trim().ifBlank { StoredPrefs.DEFAULT_WEREAD_GATEWAY }
        dataStore.edit {
            it[Keys.WEREAD_API_KEY] = apiKey.trim()
            it[Keys.WEREAD_GATEWAY_URL] = cleanUrl
            it[Keys.WEREAD_USER_NAME] = userName.trim()
        }
    }

    suspend fun setWeReadLastSyncLabel(label: String) {
        dataStore.edit { it[Keys.WEREAD_LAST_SYNC_LABEL] = label }
    }

    suspend fun clearWeReadConfig() {
        dataStore.edit {
            it.remove(Keys.WEREAD_API_KEY)
            it.remove(Keys.WEREAD_USER_NAME)
            it[Keys.WEREAD_LAST_SYNC_LABEL] = "尚未同步"
        }
    }

    /** Address + bearer are a pair. Enforce this inside the edit, not just on the Settings button. */
    suspend fun setServerBaseUrl(url: String, verified: Boolean = false): Boolean {
        val normalized = DengyeApiClient.normalizeBaseUrl(url)
        val after = dataStore.edit { p ->
            if (ServerAddressPolicy.canSaveAddress(effectiveServerAddress(p), !p[Keys.AUTH_TOKEN].isNullOrBlank(), normalized)) {
                val alreadyVerified = p[Keys.SERVER_VERIFIED] == true && effectiveServerAddress(p) == normalized
                p[Keys.SERVER_VERIFIED] = normalized.isNotBlank() && (verified || alreadyVerified)
                p[Keys.SERVER_BASE_URL] = normalized
            }
        }
        return effectiveServerAddress(after) == normalized
    }

    suspend fun markServerVerified(address: String) {
        dataStore.edit { p ->
            if (address.isNotBlank() && effectiveServerAddress(p) == address) p[Keys.SERVER_VERIFIED] = true
        }
    }

    suspend fun saveAuthSession(
        token: String,
        userId: String,
        username: String,
        displayName: String,
        motto: String,
        avatarUrl: String,
        isAdmin: Boolean,
        isSuperAdmin: Boolean = false,
        serverUrl: String? = null,
        expectedToken: String? = null
    ): Boolean {
        var saved = false
        dataStore.edit { p ->
            if (expectedToken != null && p[Keys.AUTH_TOKEN] != expectedToken) return@edit
            if (serverUrl != null) {
                val normalized = DengyeApiClient.normalizeBaseUrl(serverUrl)
                if (!ServerAddressPolicy.canSaveAddress(effectiveServerAddress(p), !p[Keys.AUTH_TOKEN].isNullOrBlank(), normalized)) return@edit
                p[Keys.SERVER_BASE_URL] = normalized
            } else if (p[Keys.SERVER_BASE_URL] == null) {
                p[Keys.SERVER_BASE_URL] = effectiveServerAddress(p)
            }
            p[Keys.SERVER_VERIFIED] = effectiveServerAddress(p).isNotBlank()
            p[Keys.AUTH_TOKEN] = token
            p[Keys.CURRENT_USER_ID] = userId
            p[Keys.CURRENT_USERNAME] = username
            p[Keys.CURRENT_DISPLAY_NAME] = displayName.ifBlank { username }
            p[Keys.CURRENT_MOTTO] = motto
            p[Keys.CURRENT_AVATAR_URL] = avatarUrl
            p[Keys.IS_ADMIN] = isAdmin
            p[Keys.IS_SUPER_ADMIN] = isSuperAdmin
            saved = true
        }
        return saved
    }

    suspend fun updateCachedProfile(
        displayName: String? = null,
        motto: String? = null,
        avatarUrl: String? = null,
        localAvatarPath: String? = null
    ) {
        dataStore.edit {
            if (displayName != null) it[Keys.CURRENT_DISPLAY_NAME] = displayName
            if (motto != null) it[Keys.CURRENT_MOTTO] = motto
            if (avatarUrl != null) it[Keys.CURRENT_AVATAR_URL] = avatarUrl
            if (localAvatarPath != null) it[Keys.LOCAL_AVATAR_PATH] = localAvatarPath
        }
    }

    suspend fun clearAuthSession() {
        dataStore.edit {
            it.remove(Keys.AUTH_TOKEN)
            it.remove(Keys.CURRENT_USER_ID)
            it.remove(Keys.CURRENT_USERNAME)
            it.remove(Keys.CURRENT_AVATAR_URL)
            it[Keys.IS_ADMIN] = false
            it[Keys.IS_SUPER_ADMIN] = false
            // WeRead access and imported history are local user data. Cloud logout
            // must not silently disconnect it or make the reader ask for the key again.
        }
    }
}
