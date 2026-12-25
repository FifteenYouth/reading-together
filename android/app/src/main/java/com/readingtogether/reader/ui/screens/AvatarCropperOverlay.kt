package com.readingtogether.reader.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.ui.components.CloseIcon
import com.readingtogether.reader.ui.components.RotateRightIcon
import com.readingtogether.reader.ui.components.tapScale
import com.readingtogether.reader.ui.theme.LocalDengyeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * 全屏暗房头像选区裁剪器：
 * - 自动纠正 EXIF 旋转，降采样防 OOM
 * - 支持双指缩放（1x..5x）、单指拖拽（边界严密防漏黑边）、双击切缩放、滑块微调、90° 旋转、居中重置
 * - 按当前视口几何 1:1 输出 512×512 JPEG
 */
@Composable
fun AvatarCropperOverlay(
    sourceUri: Uri?,
    onCancel: () -> Unit,
    onConfirm: (jpegBytes: ByteArray) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = LocalDengyeColors.current
    val scope = rememberCoroutineScope()

    var baseBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var rotationDeg by remember(sourceUri) { mutableIntStateOf(0) }
    var loadError by remember(sourceUri) { mutableStateOf<String?>(null) }
    var isSaving by remember(sourceUri) { mutableStateOf(false) }

    var userScale by remember(sourceUri) { mutableFloatStateOf(1f) }
    var offsetX by remember(sourceUri) { mutableFloatStateOf(0f) }
    var offsetY by remember(sourceUri) { mutableFloatStateOf(0f) }
    var showGrid by remember { mutableStateOf(false) }

    LaunchedEffect(sourceUri) {
        if (sourceUri == null) return@LaunchedEffect
        loadError = null
        val loaded = withContext(Dispatchers.IO) { decodeUriBitmapWithExif(context, sourceUri, maxDim = 2048) }
        if (loaded == null) {
            loadError = "无法读取所选图片"
        } else {
            baseBitmap = loaded
        }
    }

    val activeBitmap = remember(baseBitmap, rotationDeg) {
        val src = baseBitmap ?: return@remember null
        if (rotationDeg == 0) src else rotateBitmap(src, rotationDeg.toFloat())
    }

    AnimatedVisibility(
        visible = sourceUri != null,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090A0C))
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val containerW = with(density) { maxWidth.toPx() }
                val containerH = with(density) { maxHeight.toPx() }
                val cropSizePx = (minOf(containerW, containerH) * 0.78f).coerceAtLeast(180f)
                val cropRadius = cropSizePx * 0.5f

                val bmp = activeBitmap
                val bw = bmp?.width?.toFloat()?.coerceAtLeast(1f) ?: 1f
                val bh = bmp?.height?.toFloat()?.coerceAtLeast(1f) ?: 1f
                val baseScale = max(cropSizePx / bw, cropSizePx / bh)

                fun clampOffsets(rawX: Float, rawY: Float, scale: Float): Offset {
                    val drawW = bw * baseScale * scale
                    val drawH = bh * baseScale * scale
                    val maxX = ((drawW - cropSizePx) * 0.5f).coerceAtLeast(0f)
                    val maxY = ((drawH - cropSizePx) * 0.5f).coerceAtLeast(0f)
                    return Offset(rawX.coerceIn(-maxX, maxX), rawY.coerceIn(-maxY, maxY))
                }

                // 交互手势层：双指缩放 + 单指拖拽 + 双击切换 1.0x / 2.2x
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(bmp, cropSizePx) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                if (bmp == null) return@detectTransformGestures
                                showGrid = true
                                val nextScale = (userScale * zoom).coerceIn(1f, 5f)
                                val clamped = clampOffsets(offsetX + pan.x, offsetY + pan.y, nextScale)
                                userScale = nextScale
                                offsetX = clamped.x
                                offsetY = clamped.y
                            }
                        }
                        .pointerInput(bmp, cropSizePx) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (bmp == null) return@detectTapGestures
                                    val nextScale = if (userScale < 1.6f) 2.2f else 1f
                                    val clamped = clampOffsets(offsetX, offsetY, nextScale)
                                    userScale = nextScale
                                    offsetX = clamped.x
                                    offsetY = clamped.y
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (bmp != null) {
                        val imgBitmap = remember(bmp) { bmp.asImageBitmap() }
                        val renderW = with(density) { (bw * baseScale).toDp() }
                        val renderH = with(density) { (bh * baseScale).toDp() }
                        Image(
                            bitmap = imgBitmap,
                            contentDescription = "avatar-crop-preview",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .size(width = renderW, height = renderH)
                                .graphicsLayer {
                                    scaleX = userScale
                                    scaleY = userScale
                                    translationX = offsetX
                                    translationY = offsetY
                                }
                        )
                    } else if (loadError != null) {
                        Text(loadError!!, color = Color(0xFFD96857), fontSize = 14.sp)
                    } else {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                    }
                }

                // 圆形挖空暗房遮罩 + 锐利取景边 + 三分构图线
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                ) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    drawRect(Color(0xB8050608))
                    drawCircle(
                        color = Color.Transparent,
                        radius = cropRadius,
                        center = Offset(cx, cy),
                        blendMode = BlendMode.Clear
                    )
                    drawCircle(
                        color = Color(0xCCFFFFFF),
                        radius = cropRadius,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    // 外部十字对位短刻度（现代主义取景器语言）
                    val tick = 10.dp.toPx()
                    val gap = cropRadius + 6.dp.toPx()
                    drawLine(Color(0x66FFFFFF), Offset(cx - gap - tick, cy), Offset(cx - gap, cy), 0.8.dp.toPx())
                    drawLine(Color(0x66FFFFFF), Offset(cx + gap, cy), Offset(cx + gap + tick, cy), 0.8.dp.toPx())
                    drawLine(Color(0x66FFFFFF), Offset(cx, cy - gap - tick), Offset(cx, cy - gap), 0.8.dp.toPx())
                    drawLine(Color(0x66FFFFFF), Offset(cx, cy + gap), Offset(cx, cy + gap + tick), 0.8.dp.toPx())

                    if (showGrid) {
                        val boxRect = Rect(cx - cropRadius, cy - cropRadius, cx + cropRadius, cy + cropRadius)
                        val thirdW = cropSizePx / 3f
                        val gc = Color(0x45FFFFFF)
                        val gw = 0.6.dp.toPx()
                        drawLine(gc, Offset(boxRect.left + thirdW, boxRect.top + cropRadius * 0.14f), Offset(boxRect.left + thirdW, boxRect.bottom - cropRadius * 0.14f), gw)
                        drawLine(gc, Offset(boxRect.left + thirdW * 2, boxRect.top + cropRadius * 0.14f), Offset(boxRect.left + thirdW * 2, boxRect.bottom - cropRadius * 0.14f), gw)
                        drawLine(gc, Offset(boxRect.left + cropRadius * 0.14f, boxRect.top + thirdW), Offset(boxRect.right - cropRadius * 0.14f, boxRect.top + thirdW), gw)
                        drawLine(gc, Offset(boxRect.left + cropRadius * 0.14f, boxRect.top + thirdW * 2), Offset(boxRect.right - cropRadius * 0.14f, boxRect.top + thirdW * 2), gw)
                    }
                }

                // 顶部极简标题栏
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0x28FFFFFF))
                            .tapScale(onCancel),
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(tint = Color.White, size = 18.dp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "AVATAR / CROP",
                            color = Color(0x99FFFFFF),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.8.sp
                        )
                        Text(
                            text = "双指缩放 · 拖动选区",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0x28FFFFFF))
                            .tapScale {
                                rotationDeg = (rotationDeg + 90) % 360
                                userScale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        RotateRightIcon(tint = Color.White, size = 18.dp)
                    }
                }

                // 底部精细缩放条与确认动作
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = String.format(java.util.Locale.US, "%.1fx", userScale),
                            color = Color(0xCCFFFFFF),
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.width(34.dp)
                        )
                        Slider(
                            value = userScale,
                            onValueChange = { next ->
                                showGrid = true
                                val clamped = clampOffsets(offsetX, offsetY, next)
                                userScale = next
                                offsetX = clamped.x
                                offsetY = clamped.y
                            },
                            valueRange = 1f..5f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color(0x38FFFFFF)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "重置",
                            color = Color(0xCCFFFFFF),
                            fontSize = 12.sp,
                            modifier = Modifier.tapScale {
                                userScale = 1f
                                offsetX = 0f
                                offsetY = 0f
                                showGrid = false
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x1EFFFFFF))
                                .border(0.8.dp, Color(0x38FFFFFF), RoundedCornerShape(8.dp))
                                .tapScale(onCancel),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("取消", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.4f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.accent)
                                .tapScale {
                                    val target = activeBitmap ?: return@tapScale
                                    if (isSaving) return@tapScale
                                    isSaving = true
                                    scope.launch {
                                        val bytes = withContext(Dispatchers.IO) {
                                            renderCroppedJpeg(
                                                source = target,
                                                cropSizePx = cropSizePx,
                                                baseScale = baseScale,
                                                userScale = userScale,
                                                offsetX = offsetX,
                                                offsetY = offsetY,
                                                outputSize = 512
                                            )
                                        }
                                        isSaving = false
                                        onConfirm(bytes)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Text("使用头像", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun decodeUriBitmapWithExif(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            raw, 0, raw.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return@runCatching null

        val orientation = runCatching {
            raw.inputStream().use { ins ->
                ExifInterface(ins).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg != 0f) rotateBitmap(decoded, deg) else decoded
    }.getOrNull()
}

private fun rotateBitmap(src: Bitmap, degrees: Float): Bitmap {
    val m = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
}

private fun renderCroppedJpeg(
    source: Bitmap,
    cropSizePx: Float,
    baseScale: Float,
    userScale: Float,
    offsetX: Float,
    offsetY: Float,
    outputSize: Int
): ByteArray {
    val out = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val ratio = outputSize / cropSizePx.coerceAtLeast(1f)
    val finalScale = baseScale * userScale * ratio
    val matrix = Matrix().apply {
        postTranslate(-source.width * 0.5f, -source.height * 0.5f)
        postScale(finalScale, finalScale)
        postTranslate(outputSize * 0.5f + offsetX * ratio, outputSize * 0.5f + offsetY * ratio)
    }
    canvas.drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val bos = ByteArrayOutputStream()
    out.compress(Bitmap.CompressFormat.JPEG, 90, bos)
    out.recycle()
    return bos.toByteArray()
}
