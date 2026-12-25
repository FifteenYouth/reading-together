package com.readingtogether.reader.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as BitmapCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.ui.components.GlassPanel
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import com.readingtogether.reader.ui.theme.VresoSans
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

@Composable
fun AvatarCropperOverlay(sourceUri: Uri?, onCancel: () -> Unit, onConfirm: (ByteArray) -> Unit) {
    if (sourceUri == null) return
    key(sourceUri) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var original by remember { mutableStateOf<Bitmap?>(null) }
        var rotation by remember { mutableIntStateOf(0) }
        var error by remember { mutableStateOf<String?>(null) }
        var saving by remember { mutableStateOf(false) }
        var zoom by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableStateOf(Offset.Zero) }
        var viewport by remember { mutableStateOf(IntSize.Zero) }
        var grid by remember { mutableStateOf(false) }
        val reset: () -> Unit = { zoom = 1f; pan = Offset.Zero; grid = false }
        LaunchedEffect(sourceUri) {
            original = withContext(Dispatchers.IO) { decodeAvatar(context, sourceUri) }
            if (original == null) error = "无法读取这张图片，请返回选择另一张。"
        }
        val image = remember(original, rotation) { original?.let {
            if (rotation == 0) it else Bitmap.createBitmap(it, 0, 0, it.width, it.height,
                Matrix().apply { postRotate(rotation.toFloat()) }, true)
        } }
        val frame = AvatarCropFrame.fit(viewport.width, viewport.height, image?.width ?: 1, image?.height ?: 1, zoom, pan.x, pan.y)
        val move: (Float, Offset) -> Unit = { nextZoom, nextPan ->
            val newZoom = nextZoom.coerceIn(1f, 5f)
            val clamped = AvatarCropFrame.fit(viewport.width, viewport.height, image?.width ?: 1, image?.height ?: 1,
                newZoom, nextPan.x, nextPan.y)
            zoom = newZoom; pan = Offset(clamped.dx, clamped.dy)
        }
        val latestMove by rememberUpdatedState(move)
        BackHandler { if (!saving) onCancel() }
        val c = LocalDengyeColors.current
        val white = Color(0xFFF3F0E8) // The crop ring and rule lines live on the photo, not on UI.
        val muted = c.text2
        val paper = rememberMochiBackdrop(c.bg)
        Box(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxSize().mochiBackdropSource(paper)
                .background(Brush.verticalGradient(listOf(c.bgSolid, c.bg))))
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassPanel(Modifier.fillMaxWidth(), radius = 28.dp, backdrop = paper, strong = true) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onCancel, enabled = !saving) { Text("取消", color = muted) }
                Text("裁剪头像", color = c.text, fontSize = 17.sp, fontFamily = VresoSans, fontWeight = FontWeight.Medium)
                TextButton(enabled = image != null && !saving && viewport.width > 0 && viewport.height > 0, onClick = {
                    val src = image ?: return@TextButton
                    val snapshot = frame
                    saving = true
                    scope.launch {
                        val bytes = withContext(Dispatchers.Default) { runCatching { cropJpeg(src, snapshot) }.getOrNull() }
                        saving = false
                        if (bytes != null) onConfirm(bytes) else error = "未能保存头像，请重试。"
                    }
                }) {
                    Text(if (saving) "保存中" else "完成", fontWeight = FontWeight.SemiBold, color = if (image != null && !saving) c.text else muted)
                }
            }
            }
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF111216)).onSizeChanged { viewport = it }, contentAlignment = Alignment.Center) {
                if (image != null) {
                    val bitmap = remember(image) { image.asImageBitmap() }
                    Canvas(Modifier.fillMaxSize().semantics { contentDescription = "头像预览。可拖动平移，双击或使用下方滑块缩放。" }
                        .pointerInput(image, saving) {
                            if (!saving) detectTransformGestures { _, drag, change, _ ->
                                grid = true
                                latestMove(zoom * change, pan + drag)
                            }
                        }.pointerInput(image, saving) {
                            if (!saving) detectTapGestures(onDoubleTap = { latestMove(if (zoom < 1.6f) 2.2f else 1f, pan) })
                        }) {
                        withTransform({
                            translate(center.x + frame.dx - bitmap.width * frame.scale / 2,
                                center.y + frame.dy - bitmap.height * frame.scale / 2)
                            scale(frame.scale, frame.scale, Offset.Zero)
                        }) { drawImage(bitmap) }
                        val radius = frame.diameter / 2
                        val circle = Rect(center, radius)
                        // Even-odd fill shades only the exterior, never the photograph inside the crop.
                        val shade = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(Offset.Zero, size)); addOval(circle)
                        }
                        drawPath(shade, Color(0xB0000000))
                        drawCircle(white.copy(alpha = .85f), radius, center, style = Stroke(1.dp.toPx()))
                        if (grid) clipPath(Path().apply { addOval(circle) }) {
                            for (n in 1..2) {
                                val x = circle.left + frame.diameter * n / 3
                                val y = circle.top + frame.diameter * n / 3
                                drawLine(white.copy(alpha = .34f), Offset(x, circle.top), Offset(x, circle.bottom), .7.dp.toPx())
                                drawLine(white.copy(alpha = .34f), Offset(circle.left, y), Offset(circle.right, y), .7.dp.toPx())
                            }
                        }
                    }
                } else if (error == null) CircularProgressIndicator(color = white, modifier = Modifier.size(26.dp))
            }
            GlassPanel(Modifier.fillMaxWidth(), radius = 30.dp, backdrop = paper, strong = true) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                error?.let { AccountError(it) }
                if (image != null) {
                    Text("拖动照片调整位置，双指或滑动下方刻度缩放。", color = muted, fontSize = 13.sp, lineHeight = 19.sp)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(String.format(java.util.Locale.getDefault(), "%.1f×", zoom), color = c.text, fontSize = 14.sp)
                        Slider(value = zoom, onValueChange = { grid = true; move(it, pan) }, enabled = !saving,
                            valueRange = 1f..5f, modifier = Modifier.weight(1f).semantics { contentDescription = "照片缩放" },
                            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.track))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(enabled = !saving, onClick = { rotation = (rotation + 90) % 360; reset() }) {
                            Text("向右旋转", color = c.text)
                        }
                        TextButton(enabled = !saving, onClick = { reset() }) { Text("重置位置", color = c.text) }
                    }
                }
            }
            }
        }
        }
    }
}

private fun decodeAvatar(context: Context, uri: Uri): Bitmap? = runCatching {
    // Reopen the SAF stream for bounds and decode; never allocate a byte array the size of a camera original.
    val resolver = context.contentResolver
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    if (options.outWidth <= 0 || options.outHeight <= 0) return@runCatching null
    var sample = 1
    while (max(options.outWidth, options.outHeight) / sample > 2048) sample *= 2
    val image = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return@runCatching null
    val orientation = runCatching { resolver.openInputStream(uri)?.use { ExifInterface(it)
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } }.getOrNull()
    val matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
            else -> Unit
        }
    }
    if (matrix.isIdentity) image else Bitmap.createBitmap(image, 0, 0, image.width, image.height, matrix, true)
}.getOrNull()

private fun cropJpeg(source: Bitmap, frame: AvatarCropFrame): ByteArray {
    val output = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    return try {
        val ratio = 512 / frame.diameter
        val scaled = frame.scale * ratio
        val matrix = Matrix().apply {
            setScale(scaled, scaled)
            postTranslate(256 + frame.dx * ratio - source.width * scaled / 2, 256 + frame.dy * ratio - source.height * scaled / 2)
        }
        BitmapCanvas(output).drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        ByteArrayOutputStream().use { stream ->
            check(output.compress(Bitmap.CompressFormat.JPEG, 90, stream))
            stream.toByteArray()
        }
    } finally { output.recycle() }
}
