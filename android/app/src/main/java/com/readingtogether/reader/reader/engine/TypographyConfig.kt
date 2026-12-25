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
    SANS("sans", "黑体");

    companion object {
        fun fromKey(key: String?): ReaderFont = entries.firstOrNull { it.key == key } ?: SERIF
    }
}

/**
 * 引言 / 题词 / 书信 / 落款独立字体：
 * - 正楷（FandolKai）：锋利秀挺的传统印刷楷体，贴近微信读书经典引文气质
 * - 仿宋（朱雀仿宋）：典雅挺拔的现代书刊仿宋（三联 / 译林文学风）
 * - 宋体（NotoSerifCJK）：与正文同系保持极致统一
 */
enum class QuoteFont(val key: String, val label: String) {
    KAI("kai", "正楷"),
    FANGSONG("fangsong", "仿宋"),
    SERIF("serif", "宋体");

    companion object {
        fun fromKey(key: String?): QuoteFont = entries.firstOrNull { it.key == key } ?: KAI
    }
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
    val isDark: Boolean
) {
    PAPER(
        key = "paper",
        label = "宣纸",
        bgColor = Color(0xFFF6F1E7),
        backFaceColor = Color(0xFFEEE6D6),
        textColor = Color(0xFF221E19),
        mutedColor = Color(0x8C221E19),
        quoteColor = Color(0xD9332A20),
        titleAccentColor = Color(0xFFB8741E),
        footnoteBgColor = Color(0xFFD97228),
        footnoteTextColor = Color(0xFFFFFBF5),
        popoverBgColor = Color(0xF0FFFDF9),
        popoverTextColor = Color(0xFF241F1A),
        popoverBorderColor = Color(0x22000000),
        dividerColor = Color(0x1C221E19),
        isDark = false
    ),
    WHITE(
        key = "white",
        label = "雾白",
        bgColor = Color(0xFFFAF9F7),
        backFaceColor = Color(0xFFF0EEEA),
        textColor = Color(0xFF1B1B1D),
        mutedColor = Color(0x871B1B1D),
        quoteColor = Color(0xD92E2E34),
        titleAccentColor = Color(0xFFB8741E),
        footnoteBgColor = Color(0xFFD97228),
        footnoteTextColor = Color(0xFFFFFFFF),
        popoverBgColor = Color(0xF2FFFFFF),
        popoverTextColor = Color(0xFF1D1D20),
        popoverBorderColor = Color(0x1F000000),
        dividerColor = Color(0x1A1B1B1D),
        isDark = false
    ),
    SAGE(
        key = "sage",
        label = "松烟",
        bgColor = Color(0xFFE7EDE6),
        backFaceColor = Color(0xFFDAE3D8),
        textColor = Color(0xFF1D251E),
        mutedColor = Color(0x8C1D251E),
        quoteColor = Color(0xD9263428),
        titleAccentColor = Color(0xFF337558),
        footnoteBgColor = Color(0xFF337558),
        footnoteTextColor = Color(0xFFF6FBF7),
        popoverBgColor = Color(0xF0F4F8F3),
        popoverTextColor = Color(0xFF1D251E),
        popoverBorderColor = Color(0x201D251E),
        dividerColor = Color(0x1E1D251E),
        isDark = false
    ),
    INK(
        key = "ink",
        label = "纯墨",
        bgColor = Color(0xFF111317),
        backFaceColor = Color(0xFF1B1E24),
        textColor = Color(0xFFDCD5C4),
        mutedColor = Color(0x8ADCD5C4),
        quoteColor = Color(0xCCE6DECC),
        titleAccentColor = Color(0xFFD99126),
        footnoteBgColor = Color(0xFFD9721F),
        footnoteTextColor = Color(0xFF1A1410),
        popoverBgColor = Color(0xED2B2E33),
        popoverTextColor = Color(0xFFEEE8DC),
        popoverBorderColor = Color(0x30FFFFFF),
        dividerColor = Color(0x24E6DEC8),
        isDark = true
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

@Immutable
data class ReaderTypographyConfig(
    val fontSizeSp: Float = 18.5f,
    val lineHeightMultiplier: Float = 1.9f,
    val font: ReaderFont = ReaderFont.SERIF,
    val quoteFont: QuoteFont = QuoteFont.KAI,
    val paper: PaperTheme = PaperTheme.PAPER,
    val turnMode: PageTurnMode = PageTurnMode.SIMULATION
)

/**
 * 原生字体加载与缓存：
 * - 宋体：系统内置 NotoSerifCJK-Regular.ttc（零 APK 体积）
 * - 正楷：FandolKai-Regular.otf（经典印刷楷体）
 * - 仿宋：朱雀仿宋 ZhuqueFangsong（SIL OFL 1.1 文学书刊仿宋）
 * - 黑体：系统 SANS_SERIF
 */
object ReaderTypefaceProvider {
    @Volatile
    private var cachedKai: Typeface? = null

    @Volatile
    private var cachedFangsong: Typeface? = null

    @Volatile
    private var cachedSerif: Typeface? = null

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

    fun sansTypeface(): Typeface = Typeface.SANS_SERIF

    fun bodyTypeface(context: Context, font: ReaderFont): Typeface = when (font) {
        ReaderFont.SERIF -> serifTypeface()
        ReaderFont.FANGSONG -> fangsongTypeface(context)
        ReaderFont.KAI -> kaiTypeface(context)
        ReaderFont.SANS -> sansTypeface()
    }

    fun quoteTypeface(context: Context, quoteFont: QuoteFont): Typeface = when (quoteFont) {
        QuoteFont.KAI -> kaiTypeface(context)
        QuoteFont.FANGSONG -> fangsongTypeface(context)
        QuoteFont.SERIF -> serifTypeface()
    }
}
