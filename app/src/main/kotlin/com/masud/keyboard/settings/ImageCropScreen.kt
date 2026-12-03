package com.masud.keyboard.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R
import com.masud.keyboard.data.BackgroundImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pan and zoom a picked picture to choose the part shown behind the keys (FR-43). The frame
 * has the keyboard's shape; the saved picture is that crop, so it can't leak the rest of the
 * original photo into app storage.
 */
@Composable
fun ImageCropScreen(uri: Uri, aspectRatio: Float, onCancel: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source by produceState<Result<Bitmap>?>(null, uri) {
        value = withContext(Dispatchers.IO) { runCatching { decodeSampled(context, uri, 2048) } }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var frame by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }

    SettingsScaffold(R.string.crop_title, onBack = onCancel, scroll = false) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.crop_hint), style = MaterialTheme.typography.bodyMedium)
            val bitmap = source?.getOrNull()
            when {
                source == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                bitmap == null -> Text(stringResource(R.string.crop_failed), color = MaterialTheme.colorScheme.error)
                else -> {
                    val image = remember(bitmap) { bitmap.asImageBitmap() }
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(aspectRatio).clipToBounds()
                            .onSizeChanged { frame = it }
                            .pointerInput(bitmap) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    zoom = (zoom * gestureZoom).coerceIn(1f, 8f)
                                    // Clamp now, so dragging past an edge stops there.
                                    val crop = cropRect(bitmap, frame, zoom, offsetX + pan.x, offsetY + pan.y)
                                    offsetX = crop.offsetX
                                    offsetY = crop.offsetY
                                }
                            },
                    ) {
                        Canvas(Modifier.matchParentSize()) {
                            if (frame == IntSize.Zero) return@Canvas
                            val crop = cropRect(bitmap, frame, zoom, offsetX, offsetY)
                            drawImage(
                                image,
                                srcOffset = IntOffset(crop.left, crop.top),
                                srcSize = IntSize(crop.width, crop.height),
                                dstSize = frame,
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.align(Alignment.End)) {
                OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                Button(
                    enabled = bitmap != null && frame != IntSize.Zero && !saving,
                    onClick = {
                        val b = bitmap ?: return@Button
                        saving = true
                        val crop = cropRect(b, frame, zoom, offsetX, offsetY)
                        scope.launch {
                            val name = withContext(Dispatchers.IO) {
                                val cropped = Bitmap.createBitmap(b, crop.left, crop.top, crop.width, crop.height)
                                BackgroundImages.save(context, cropped)
                            }
                            onSaved(name)
                        }
                    },
                ) { Text(stringResource(R.string.ok)) }
            }
        }
    }
}

private class Crop(val left: Int, val top: Int, val width: Int, val height: Int, val offsetX: Float, val offsetY: Float)

/**
 * The part of [bitmap] visible in [frame]: the picture covers the frame at zoom 1, scaled by
 * [zoom] and moved by the offset, which is clamped so no gap shows.
 */
private fun cropRect(bitmap: Bitmap, frame: IntSize, zoom: Float, offsetX: Float, offsetY: Float): Crop {
    val frameW = frame.width.toFloat().coerceAtLeast(1f)
    val frameH = frame.height.toFloat().coerceAtLeast(1f)
    val scale = max(frameW / bitmap.width, frameH / bitmap.height) * zoom
    val maxX = (bitmap.width * scale - frameW) / 2
    val maxY = (bitmap.height * scale - frameH) / 2
    val ox = offsetX.coerceIn(-maxX, maxX)
    val oy = offsetY.coerceIn(-maxY, maxY)
    val left = ((maxX - ox) / scale).roundToInt()
    val top = ((maxY - oy) / scale).roundToInt()
    val width = (frameW / scale).roundToInt().coerceIn(1, bitmap.width - left.coerceAtMost(bitmap.width - 1))
    val height = (frameH / scale).roundToInt().coerceIn(1, bitmap.height - top.coerceAtMost(bitmap.height - 1))
    return Crop(left.coerceIn(0, bitmap.width - width), top.coerceIn(0, bitmap.height - height), width, height, ox, oy)
}

/**
 * Decodes [uri] downsampled so its longer side is at most about [maxSide] pixels. ImageDecoder
 * applies the photo's EXIF rotation; Android 8 falls back to BitmapFactory, which does not.
 */
private fun decodeSampled(context: Context, uri: Uri, maxSide: Int): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Software memory, so the picture can be cropped and compressed.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            var sample = 1
            while (max(info.size.width, info.size.height) / (sample * 2) >= maxSide) sample *= 2
            decoder.setTargetSampleSize(sample)
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
        ?: error("Not a picture")
}
