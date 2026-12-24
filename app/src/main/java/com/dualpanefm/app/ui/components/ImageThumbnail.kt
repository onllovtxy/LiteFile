package com.dualpanefm.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.ImageThumbnailSizing
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt

private val thumbnailDispatcher = Executors.newFixedThreadPool(2) { runnable ->
    Thread(runnable, "image-thumbnail").apply { isDaemon = true }
}.asCoroutineDispatcher()

private val thumbnailMemoryCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

private val failedThumbnailKeys = object : LruCache<String, Boolean>(500) {}

@Composable
internal fun ImageThumbnail(
    item: FileItem,
    targetEdgePx: Int,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit
) {
    val cacheKey = remember(item.path, item.lastModified, item.size, targetEdgePx) {
        ImageThumbnailSizing.cacheKey(item.path, item.lastModified, item.size, targetEdgePx)
    }
    var bitmap by remember(cacheKey) { mutableStateOf(thumbnailMemoryCache.get(cacheKey)) }

    LaunchedEffect(cacheKey, targetEdgePx) {
        if (bitmap != null || failedThumbnailKeys.get(cacheKey) != null) return@LaunchedEffect
        val decoded = decodeThumbnail(item.path, targetEdgePx)
        if (decoded != null) {
            thumbnailMemoryCache.put(cacheKey, decoded)
            bitmap = decoded
        } else {
            failedThumbnailKeys.put(cacheKey, true)
        }
    }

    val current = bitmap
    if (current != null && !current.isRecycled) {
        Image(
            bitmap = current.asImageBitmap(),
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize()
        )
    } else {
        fallback()
    }
}

private suspend fun decodeThumbnail(path: String, targetEdgePx: Int): Bitmap? =
    withContext(thumbnailDispatcher) {
        if (!File(path).isFile) return@withContext null
        val target = targetEdgePx.coerceAtLeast(32)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val width = info.size.width
                    val height = info.size.height
                    val longest = maxOf(width, height)
                    if (longest > target) {
                        val scale = target.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (width * scale).roundToInt().coerceAtLeast(1),
                            (height * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (decoded != null) return@withContext decoded
        }

        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0)
            val options = BitmapFactory.Options().apply {
                inSampleSize = ImageThumbnailSizing.sampleSize(bounds.outWidth, bounds.outHeight, target)
            }
            val raw = BitmapFactory.decodeFile(path, options) ?: return@runCatching null
            applyExifOrientation(raw, path)
        }.getOrNull()
    }

private fun applyExifOrientation(bitmap: Bitmap, path: String): Bitmap {
    val orientation = runCatching {
        ExifInterface(path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        else -> return bitmap
    }
    return runCatching {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { result ->
            if (result !== bitmap) bitmap.recycle()
        }
    }.getOrDefault(bitmap)
}
