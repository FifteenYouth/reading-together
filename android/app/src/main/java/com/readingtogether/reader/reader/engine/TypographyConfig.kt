package com.readingtogether.reader.reader.engine

import android.content.Context
import android.graphics.Typeface
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import java.io.File

enum class ReaderFont(val key: String, val label: String) {
    SERIF("serif", "宋体"),
    FANGSONG("fangsong", "仿宋"),
    KAI("kai", "正楷"),
    SANS_LIGHT("sans_light", "细黑"),
    SANS("sans", "黑体"),
    MONO("mono", "等宽"),
    SOURCE_SERIF("source_han_serif", "思源宋体"),
    SOURCE_SANS("source_han_sans", "思源黑体"),
    ROUNDED("resource_rounded", "资源圆体"),
    CUSTOM("custom", "自定义");

    companion object {
        fun fromKey(key: String?): ReaderFont = when (key) {
            "lxgw_wenkai", "zcool_xiaowei", "ma_shan_zheng" -> SOURCE_SERIF
            else -> entries.firstOrNull { it.key == key } ?: SERIF
        }
    }
}

enum class QuoteFont(val key: String, val label: String) {
    KAI("kai", "正楷"),
    FANGSONG("fangsong", "仿宋"),
    SERIF("serif", "宋体"),
    SANS_LIGHT("sans_light", "细黑"),
    FOLLOW_BODY("follow", "同正文");

    companion object {
        fun fromKey(key: String?): QuoteFont = entries.firstOrNull { it.key == key } ?: KAI
    }
}

enum class PaperTextureStyle {
    NONE,
    PARCHMENT_GRAIN,
    VINTAGE_VIGNETTE,
    SILK_WAVE,
    MIST_MOUNTAIN,
    STARRY_PEAK
}

enum class PaperTheme(
    val key: String,
    val label: String,
    val bgColor: Color,
    val backFaceColor: Color,
    val textColor: Color,
    val mutedColor: Color,
    val quoteColor: Color,
    val titleAccentColor: Color,
    val footnoteBgColor: Color,
    val footnoteTextColor: Color,
    val popoverBgColor: Color,
    val popoverTextColor: Color,
    val popoverBorderColor: Color,
    val dividerColor: Color,
    val isDark: Boolean,
    val textureStyle: PaperTextureStyle = PaperTextureStyle.NONE
) {
    PAPER(
        key = "paper",
        label = "素纸",
        bgColor = Color(0xFFF4F4F0),
        backFaceColor = Color(0xFFE9E9E4),
        textColor = Color(0xFF17181B),
        mutedColor = Color(0x8217181B),
        quoteColor = Color(0xCC24262B),
        titleAccentColor = Color(0xFFD63E26),
        footnoteBgColor = Color(0xFFD63E26),
        footnoteTextColor = Color(0xFFFFFFFF),
        popoverBgColor = Color(0xF2FAFAFA),
        popoverTextColor = Color(0xFF151618),
        popoverBorderColor = Color(0x1E000000),
        dividerColor = Color(0x1A17181B),
        isDark = false,
        textureStyle = PaperTextureStyle.PARCHMENT_GRAIN
    ),
    WHITE(
        key = "white",
        label = "纯白",
        bgColor = Color(0xFFFCFCFA),
        backFaceColor = Color(0xFFF1F1EE),
        textColor = Color(0xFF141518),
        mutedColor = Color(0x7E141518),
        quoteColor = Color(0xCC26282E),
        titleAccentColor = Color(0xFF1E4DD8),
        footnoteBgColor = Color(0xFF1E4DD8),
        footnoteTextColor = Color(0xFFFFFFFF),
        popoverBgColor = Color(0xF5FFFFFF),
        popoverTextColor = Color(0xFF141518),
        popoverBorderColor = Color(0x1C000000),
        dividerColor = Color(0x18141518),
        isDark = false,
        textureStyle = PaperTextureStyle.NONE
    ),
    PARCHMENT(
        key = "parchment",
        label = "暖灰",
        bgColor = Color(0xFFE8E6E0),
        backFaceColor = Color(0xFFDCDAD2),
        textColor = Color(0xFF201F1D),
        mutedColor = Color(0x8A201F1D),
        quoteColor = Color(0xD42E2C29),
        titleAccentColor = Color(0xFF9C4221),
        footnoteBgColor = Color(0xFF9C4221),
        footnoteTextColor = Color(0xFFFAFAF8),
        popoverBgColor = Color(0xF0F4F3EF),
        popoverTextColor = Color(0xFF201F1D),
        popoverBorderColor = Color(0x201D1C1A),
        dividerColor = Color(0x1D201F1D),
        isDark = false,
        textureStyle = PaperTextureStyle.VINTAGE_VIGNETTE
    ),
    SAGE(
        key = "sage",
        label = "冷雾",
        bgColor = Color(0xFFE7ECEB),
        backFaceColor = Color(0xFFDADFE0),
        textColor = Color(0xFF192120),
        mutedColor = Color(0x84192120),
        quoteColor = Color(0xD1222E2C),
        titleAccentColor = Color(0xFF1E6B52),
        footnoteBgColor = Color(0xFF1E6B52),
        footnoteTextColor = Color(0xFFF6FBF9),
        popoverBgColor = Color(0xF0F4F7F6),
        popoverTextColor = Color(0xFF192120),
        popoverBorderColor = Color(0x1C192120),
        dividerColor = Color(0x1A192120),
        isDark = false,
        textureStyle = PaperTextureStyle.SILK_WAVE
    ),
    MIST(
        key = "mist",
        label = "青灰",
        bgColor = Color(0xFFE9EEF3),
        backFaceColor = Color(0xFFDBE3EB),
        textColor = Color(0xFF18202B),
        mutedColor = Color(0x8218202B),
        quoteColor = Color(0xD1232E3C),
        titleAccentColor = Color(0xFF1E4DD8),
        footnoteBgColor = Color(0xFF1E4DD8),
        footnoteTextColor = Color(0xFFF5F8FD),
        popoverBgColor = Color(0xF0F4F7FB),
        popoverTextColor = Color(0xFF18202B),
        popoverBorderColor = Color(0x1C18202B),
        dividerColor = Color(0x1A18202B),
        isDark = false,
        textureStyle = PaperTextureStyle.MIST_MOUNTAIN
    ),
    BLUSH(
        key = "blush",
        label = "陶土",
        bgColor = Color(0xFFF0E9E7),
        backFaceColor = Color(0xFFE5DBD8),
        textColor = Color(0xFF231C1B),
        mutedColor = Color(0x84231C1B),
        quoteColor = Color(0xD4332826),
        titleAccentColor = Color(0xFF9E344B),
        footnoteBgColor = Color(0xFF9E344B),
        footnoteTextColor = Color(0xFFFFF8F7),
        popoverBgColor = Color(0xF0F8F3F2),
        popoverTextColor = Color(0xFF231C1B),
        popoverBorderColor = Color(0x1C231C1B),
        dividerColor = Color(0x1A231C1B),
        isDark = false,
        textureStyle = PaperTextureStyle.PARCHMENT_GRAIN
    ),
    STARLIGHT(
        key = "starlight",
        label = "暗蓝",
        bgColor = Color(0xFF0E1219),
        backFaceColor = Color(0xFF161C26),
        textColor = Color(0xFFE0E2E6),
        mutedColor = Color(0x86E0E2E6),
        quoteColor = Color(0xCCE8EAEF),
        titleAccentColor = Color(0xFF6B93FF),
        footnoteBgColor = Color(0xFF5B87FF),
        footnoteTextColor = Color(0xFF0B0E14),
        popoverBgColor = Color(0xED171D28),
        popoverTextColor = Color(0xFFECEEF2),
        popoverBorderColor = Color(0x28FFFFFF),
        dividerColor = Color(0x20DCE1EA),
        isDark = true,
        textureStyle = PaperTextureStyle.STARRY_PEAK
    ),
    INK(
        key = "ink",
        label = "纯黑",
        bgColor = Color(0xFF0B0C0E),
        backFaceColor = Color(0xFF15171B),
        textColor = Color(0xFFE4E3DE),
        mutedColor = Color(0x82E4E3DE),
        quoteColor = Color(0xCCEEECE7),
        titleAccentColor = Color(0xFFF05A40),
        footnoteBgColor = Color(0xFFF05A40),
        footnoteTextColor = Color(0xFF0E0F11),
        popoverBgColor = Color(0xED1B1D22),
        popoverTextColor = Color(0xFFF2F1EC),
        popoverBorderColor = Color(0x28FFFFFF),
        dividerColor = Color(0x20FFFFFF),
        isDark = true,
        textureStyle = PaperTextureStyle.NONE
    );

    companion object {
        fun fromKey(key: String?): PaperTheme = entries.firstOrNull { it.key == key } ?: PAPER
    }
}

enum class PageTurnMode(val key: String, val label: String) {
    SIMULATION("simulation", "仿真"),
    COVER("cover", "覆盖"),
    SLIDE("slide", "平移"),
    SCROLL("scroll", "滚动");

    companion object {
        fun fromKey(key: String?): PageTurnMode = entries.firstOrNull { it.key == key } ?: SIMULATION
    }
}

enum class HeaderSlot(val key: String, val label: String) {
    CHAPTER("chapter", "章名"),
    BOOK("book", "书名"),
    TIME("time", "时间"),
    BATTERY("battery", "电量"),
    NONE("none", "隐藏");

    companion object {
        fun fromKey(key: String?, fallback: HeaderSlot): HeaderSlot =
            entries.firstOrNull { it.key == key } ?: fallback
    }
}

enum class FooterSlot(val key: String, val label: String) {
    PERCENT("percent", "百分比"),
    PAGE("page", "页数"),
    TIME("time", "时间"),
    CHAPTER("chapter", "章名"),
    BATTERY("battery", "电量"),
    NONE("none", "隐藏");

    companion object {
        fun fromKey(key: String?, fallback: FooterSlot): FooterSlot =
            entries.firstOrNull { it.key == key } ?: fallback
    }
}

enum class PageNumberMode(val key: String, val label: String) {
    CHAPTER_TOTAL("chapter_total", "本章总页"),
    CHAPTER_REMAINING("chapter_remaining", "本章剩余"),
    BOOK_TOTAL("book_total", "全书总页");

    companion object {
        fun fromKey(key: String?): PageNumberMode =
            entries.firstOrNull { it.key == key } ?: CHAPTER_TOTAL
    }
}

@Immutable
data class ReaderTypographyConfig(
    val fontSizeSp: Float = 18.5f,
    val lineHeightMultiplier: Float = 1.9f,
    val paragraphSpacingDp: Float = 8f,
    val horizontalMarginDp: Float = 24f,
    val verticalMarginDp: Float = 14f,
    val font: ReaderFont = ReaderFont.SERIF,
    val titleFont: ReaderFont = ReaderFont.SERIF,
    val titleFontPath: String? = null,
    val quoteFont: QuoteFont = QuoteFont.KAI,
    val customFontPath: String? = null,
    val customFontName: String = "",
    val importedFonts: Map<String, String> = emptyMap(),
    val paper: PaperTheme = PaperTheme.PAPER,
    val customBgImagePath: String? = null,
    val customBgDarkMode: Boolean = false,
    val customBgScrimAlpha: Float = 0.28f,
    val turnMode: PageTurnMode = PageTurnMode.SIMULATION,
    // Display offsets only. Positive moves down, without changing pagination.
    val headerOffsetDp: Int = 0,
    val footerOffsetDp: Int = 0,
    val showHeader: Boolean = true,
    val headerLeft: HeaderSlot = HeaderSlot.CHAPTER,
    val headerRight: HeaderSlot = HeaderSlot.BOOK,
    val showFooter: Boolean = true,
    val footerLeft: FooterSlot = FooterSlot.PERCENT,
    val footerCenter: FooterSlot = FooterSlot.PAGE,
    val footerRight: FooterSlot = FooterSlot.TIME,
    val pageNumberMode: PageNumberMode = PageNumberMode.CHAPTER_TOTAL,
    /** Actual additional distance between glyphs as a fraction of the current em. */
    val letterSpacingEm: Float = 0f,
    /** Null only for standalone/legacy callers; the live application supplies resolved appearance. */
    val appAppearanceDark: Boolean? = null,
    val lightPaper: PaperTheme = if (!paper.isDark) paper else PaperTheme.PAPER,
    val darkPaper: PaperTheme = if (paper.isDark) paper else PaperTheme.INK
) {
    val effectiveLetterSpacingEm: Float
        get() = letterSpacingEm.takeIf { it.isFinite() }?.coerceIn(0f, .24f) ?: 0f

    private val selectedPaper: PaperTheme
        get() = when (appAppearanceDark) {
            true -> darkPaper.takeIf { it.isDark } ?: PaperTheme.INK
            false -> lightPaper.takeUnless { it.isDark } ?: PaperTheme.PAPER
            null -> paper
        }

    val effectiveIsDark: Boolean
        get() = appAppearanceDark ?: if (customBgImagePath != null) customBgDarkMode else paper.isDark

    val effectiveCustomBgScrimAlpha: Float
        get() {
            val chosen = customBgScrimAlpha.takeIf { it.isFinite() }?.coerceIn(.05f, .85f) ?: .28f
            // A bright photograph must not defeat resolved app Dark, and a
            // previously dark-treated image needs a light veil when the app
            // resolves Light. Preserve the explicitly stored slider/path.
            val requiresContrastVeil = customBgImagePath != null &&
                (appAppearanceDark == true || (appAppearanceDark == false && customBgDarkMode))
            return if (requiresContrastVeil) chosen.coerceAtLeast(.82f) else chosen
        }

    val effectiveTextColor: Color
        get() = if (customBgImagePath != null) {
            if (effectiveIsDark) Color(0xFFEEE8DA) else Color(0xFF1F1B16)
        } else selectedPaper.textColor

    val effectiveMutedColor: Color
        get() = if (customBgImagePath != null) {
            if (effectiveIsDark) Color(0xB8EEE8DA) else Color(0xAD1F1B16)
        } else selectedPaper.mutedColor

    val effectiveQuoteColor: Color
        get() = if (customBgImagePath != null) {
            if (effectiveIsDark) Color(0xE0F2EBD9) else Color(0xDE2C241B)
        } else selectedPaper.quoteColor

    fun selectImportedFont(path: String, forTitle: Boolean = false) = if (forTitle) {
        require(path in importedFonts)
        copy(titleFont = ReaderFont.CUSTOM, titleFontPath = path)
    } else copy(
        font = ReaderFont.CUSTOM, customFontPath = path, customFontName = importedFonts.getValue(path)
    )

    fun removeImportedFont(path: String): ReaderTypographyConfig {
        val remaining = copy(
            importedFonts = importedFonts - path,
            titleFont = if (titleFontPath == path && titleFont == ReaderFont.CUSTOM) ReaderFont.SERIF else titleFont,
            titleFontPath = titleFontPath?.takeUnless { it == path }
        )
        if (customFontPath != path) return remaining
        return remaining.copy(
            font = if (font == ReaderFont.CUSTOM) ReaderFont.SERIF else font,
            customFontPath = null, customFontName = ""
        )
    }

    val effectivePaper: PaperTheme
        get() = if (customBgImagePath != null) {
            if (effectiveIsDark) PaperTheme.INK else PaperTheme.PAPER
        } else selectedPaper

    /** Retain the independently chosen material for both appearance slots. */
    fun withPaperPreference(preferred: PaperTheme): ReaderTypographyConfig =
        if (preferred.isDark) copy(paper = preferred, darkPaper = preferred)
        else copy(paper = preferred, lightPaper = preferred)

    /** Paper chosen for the currently visible appearance always belongs to that slot. */
    fun withCurrentAppearancePaper(preferred: PaperTheme): ReaderTypographyConfig {
        val isDarkSlot = appAppearanceDark ?: effectiveIsDark
        return if (isDarkSlot) copy(paper = preferred, darkPaper = preferred.takeIf { it.isDark } ?: darkPaper)
        else copy(paper = preferred, lightPaper = preferred.takeUnless { it.isDark } ?: lightPaper)
    }

    /** Apply geometry only after matching actual glyph layout has been published. */
    fun withLayoutFrom(applied: ReaderTypographyConfig): ReaderTypographyConfig = copy(
        fontSizeSp = applied.fontSizeSp,
        lineHeightMultiplier = applied.lineHeightMultiplier,
        paragraphSpacingDp = applied.paragraphSpacingDp,
        horizontalMarginDp = applied.horizontalMarginDp,
        verticalMarginDp = applied.verticalMarginDp,
        font = applied.font,
        titleFont = applied.titleFont,
        titleFontPath = applied.titleFontPath,
        quoteFont = applied.quoteFont,
        customFontPath = applied.customFontPath,
        customFontName = applied.customFontName,
        showHeader = applied.showHeader,
        showFooter = applied.showFooter,
        letterSpacingEm = applied.letterSpacingEm
    )
}

/**
 * 原生字体加载与缓存：
 * - 宋体：系统内置 NotoSerifCJK-Regular.ttc（零 APK 体积）
 * - 正楷：FandolKai-Regular.otf
 * - 仿宋：朱雀仿宋 ZhuqueFangsong
 * - 细黑 / 黑体 / 等宽：系统矢量字体
 * - 自定义：用户从本地导入的 .ttf / .otf 字体
 */
object ReaderTypefaceProvider {
    @Volatile
    private var cachedKai: Typeface? = null

    @Volatile
    private var cachedFangsong: Typeface? = null

    @Volatile
    private var cachedSerif: Typeface? = null

    @Volatile
    private var cachedSansLight: Typeface? = null

    private val customCache = android.util.LruCache<String, Typeface>(4)

    fun forgetCustomFont(path: String) {
        synchronized(customCache) { customCache.remove(path) }
    }

    fun kaiTypeface(context: Context): Typeface {
        cachedKai?.let { return it }
        synchronized(this) {
            cachedKai?.let { return it }
            val loaded = runCatching {
                Typeface.createFromAsset(context.assets, "fonts/fandol_kai.otf")
            }.getOrElse { Typeface.SERIF }
            cachedKai = loaded
            return loaded
        }
    }

    fun fangsongTypeface(context: Context): Typeface {
        cachedFangsong?.let { return it }
        synchronized(this) {
            cachedFangsong?.let { return it }
            val loaded = runCatching {
                Typeface.createFromAsset(context.assets, "fonts/zhuque_fangsong.ttf")
            }.getOrElse { Typeface.SERIF }
            cachedFangsong = loaded
            return loaded
        }
    }

    fun serifTypeface(): Typeface {
        cachedSerif?.let { return it }
        synchronized(this) {
            cachedSerif?.let { return it }
            val serifFile = File("/system/fonts/NotoSerifCJK-Regular.ttc")
            val loaded = if (serifFile.exists()) {
                runCatching { Typeface.createFromFile(serifFile) }.getOrElse { Typeface.SERIF }
            } else {
                Typeface.SERIF
            }
            cachedSerif = loaded
            return loaded
        }
    }

    fun sansLightTypeface(): Typeface {
        cachedSansLight?.let { return it }
        synchronized(this) {
            cachedSansLight?.let { return it }
            val loaded = runCatching {
                Typeface.create("sans-serif-light", Typeface.NORMAL)
            }.getOrElse { Typeface.SANS_SERIF }
            cachedSansLight = loaded
            return loaded
        }
    }

    fun sansTypeface(): Typeface = Typeface.SANS_SERIF

    fun monoTypeface(): Typeface = Typeface.MONOSPACE

    fun customTypeface(path: String?): Typeface {
        if (path.isNullOrBlank()) return serifTypeface()
        synchronized(customCache) {
            customCache[path]?.let { return it }
            val file = File(path)
            if (!file.exists()) return serifTypeface()
            val loaded = runCatching { Typeface.createFromFile(file) }.getOrElse { serifTypeface() }
            customCache.put(path, loaded)
            return loaded
        }
    }

    private val bundledFonts = mutableMapOf<String, Typeface>()

    private fun bundled(context: Context, file: String): Typeface = synchronized(bundledFonts) {
        bundledFonts.getOrPut(file) {
            runCatching { Typeface.createFromAsset(context.assets, "fonts/$file") }
                .getOrElse { serifTypeface() }
        }
    }

    fun bodyTypeface(context: Context, font: ReaderFont, customPath: String? = null): Typeface = when (font) {
        ReaderFont.SERIF -> serifTypeface()
        ReaderFont.SOURCE_SERIF -> bundled(context, "SourceHanSerifCN-Regular.otf")
        ReaderFont.SOURCE_SANS -> bundled(context, "SourceHanSansCN-Regular.otf")
        ReaderFont.ROUNDED -> bundled(context, "ResourceHanRoundedCN-Regular.ttf")
        ReaderFont.FANGSONG -> fangsongTypeface(context)
        ReaderFont.KAI -> kaiTypeface(context)
        ReaderFont.SANS_LIGHT -> sansLightTypeface()
        ReaderFont.SANS -> sansTypeface()
        ReaderFont.MONO -> monoTypeface()
        ReaderFont.CUSTOM -> customTypeface(customPath)
    }

    fun titleTypeface(context: Context, config: ReaderTypographyConfig): Typeface =
        if (config.titleFont == ReaderFont.SERIF) Typeface.create(serifTypeface(), Typeface.BOLD)
        else bodyTypeface(context, config.titleFont, config.titleFontPath)

    fun bodyTypeface(context: Context, config: ReaderTypographyConfig): Typeface =
        bodyTypeface(context, config.font, config.customFontPath)

    fun quoteTypeface(context: Context, config: ReaderTypographyConfig): Typeface = when (config.quoteFont) {
        QuoteFont.KAI -> kaiTypeface(context)
        QuoteFont.FANGSONG -> fangsongTypeface(context)
        QuoteFont.SERIF -> serifTypeface()
        QuoteFont.SANS_LIGHT -> sansLightTypeface()
        QuoteFont.FOLLOW_BODY -> bodyTypeface(context, config)
    }
}
