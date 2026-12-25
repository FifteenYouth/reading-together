package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.ui.components.AmbientBackdrop
import com.readingtogether.reader.ui.components.FloatingGlassTabBar
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import java.io.File

/** Shared synthetic artwork and actual screenshot host for device and JVM visual review. */
private val names = listOf("纸灯小径", "城南的光", "远山札记", "海岸线以外", "时间的背面", "雨夜的房间", "蓝色花园", "静默的地图", "漫游者之书")
private val authors = listOf("林舟", "方岚", "许澈", "周宁", "沈青", "江禾", "陈墨", "苏遥", "白川")
private val inks = listOf("#272E37", "#A5673D", "#B9C6C1", "#372B35", "#D9D1B5", "#344C59", "#708599", "#AD9887", "#5B5647")

internal fun editorialBooks(context: android.content.Context): List<BookItem> = names.mapIndexed { i, title ->
    val color = AndroidColor.parseColor(inks[i])
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val bitmap = Bitmap.createBitmap(180, 270, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.drawColor(color)
    val light = i in setOf(1, 2, 4, 7)
    paint.color = if (light) AndroidColor.rgb(34, 37, 40) else AndroidColor.rgb(244, 240, 226)
    val textColor = paint.color
    paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    paint.textSize = 12f
    canvas.drawText("VRESO · FICTION", 12f, 22f, paint)
    paint.textSize = 26f
    paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
    title.chunked(5).forEachIndexed { line, text -> canvas.drawText(text, 12f, 67f + line * 33f, paint) }
    paint.color = textColor
    paint.strokeWidth = 1f
    paint.alpha = 85
    for (line in 0..4) canvas.drawLine(13f + line * 8f, 160f + i * 2, 166f - line * 9f, 222f - line * 8f, paint)
    paint.alpha = 255
    paint.textSize = 16f
    paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    canvas.drawText(authors[i], 12f, 250f, paint)
    val cover = File(context.cacheDir, "editorial-fixture-$i.png")
    cover.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bitmap.recycle()
    BookItem(id = "editorial-$i", title = title, author = authors[i], publisher = "页间出版社",
        words = "${12 + i * 3}.4 万字", category = listOf("文学", "随笔", "哲学")[i % 3], kicker = "",
        bgTop = Color(color), bgBottom = Color(color), spineBg = Color(color), aura = Color(color),
        inShelf = true, progress = if (i == 0) 42f else if (i == 1) 8f else 0f,
        lastRead = if (i == 0) "今天 16:20" else "", currentChapter = if (i == 0) 2 else 0,
        intro = "一段从纸页之间展开的漫长旅途。沿海城市、旧信、傍晚的灯光与记忆彼此交织，组成一部关于日常秩序和时间的虚构作品。",
        coverImagePath = cover.absolutePath, chapterCount = 18, isRemoteBook = true)
}

@Composable
internal fun EditorialBrowsePreview(tab: AppTab, content: @Composable () -> Unit) {
    val backdrop = rememberMochiBackdrop(LocalDengyeColors.current.bg)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().mochiBackdropSource(backdrop)) {
            AmbientBackdrop()
            content()
        }
        FloatingGlassTabBar(tab, { tab.ordinal.toFloat() }, backdrop, {}, Modifier.align(Alignment.BottomCenter))
    }
}
