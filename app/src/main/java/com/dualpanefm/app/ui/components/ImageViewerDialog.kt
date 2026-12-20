package com.dualpanefm.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dualpanefm.app.model.FileFormatters
import com.dualpanefm.app.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private sealed interface PreviewMedia {
    val originalWidth: Int
    val originalHeight: Int

    data class StaticBitmap(
        val bitmap: Bitmap,
        override val originalWidth: Int,
        override val originalHeight: Int
    ) : PreviewMedia

    data class AnimatedDrawable(
        val drawable: Drawable,
        override val originalWidth: Int,
        override val originalHeight: Int
    ) : PreviewMedia
}

@Composable
fun ImageViewerDialog(
    item: FileItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenWithSystem: () -> Unit
) {
    var media by remember(item.path) { mutableStateOf<PreviewMedia?>(null) }
    var isLoading by remember(item.path) { mutableStateOf(true) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }

    var scale by remember(item.path) { mutableFloatStateOf(1f) }
    var offset by remember(item.path) { mutableStateOf(Offset.Zero) }

    DisposableEffect(media) {
        val current = media
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                current is PreviewMedia.AnimatedDrawable &&
                current.drawable is AnimatedImageDrawable
            ) {
                runCatching { current.drawable.stop() }
            }
        }
    }

    LaunchedEffect(item.path) {
        isLoading = true
        errorMessage = null
        val result = withContext(Dispatchers.IO) { decodeImageSafely(item.path) }
        result.onSuccess {
            media = it
        }.onFailure { err ->
            errorMessage = err.message ?: "无法解码该图片"
        }
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0E11))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Image viewport with pinch-to-zoom, pan, and double-tap zoom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.path) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    }
                    .pointerInput(item.path) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = nextScale
                            offset = if (nextScale > 1f) {
                                offset + pan
                            } else {
                                Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(
                            color = Color(0xFF2DD4BF),
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    errorMessage != null || media == null -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BrokenImage,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = errorMessage ?: "无法预览该图片",
                                color = Color(0xFFCBD5E1),
                                fontSize = 13.5.sp
                            )
                        }
                    }

                    media is PreviewMedia.AnimatedDrawable -> {
                        val anim = media as PreviewMedia.AnimatedDrawable
                        AndroidView(
                            factory = { ctx ->
                                ImageView(ctx).apply {
                                    scaleType = ImageView.ScaleType.FIT_CENTER
                                    adjustViewBounds = false
                                    setImageDrawable(anim.drawable)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                                        anim.drawable is AnimatedImageDrawable
                                    ) {
                                        anim.drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                                        anim.drawable.start()
                                    }
                                }
                            },
                            update = { view ->
                                if (view.drawable !== anim.drawable) {
                                    view.setImageDrawable(anim.drawable)
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                                    anim.drawable is AnimatedImageDrawable &&
                                    !anim.drawable.isRunning
                                ) {
                                    anim.drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                                    anim.drawable.start()
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    }

                    else -> {
                        val staticMedia = media as PreviewMedia.StaticBitmap
                        Image(
                            bitmap = staticMedia.bitmap.asImageBitmap(),
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    }
                }
            }

            // Translucent overlay header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        media?.let {
                            if (it is PreviewMedia.AnimatedDrawable) append("动图 · ")
                            append("${it.originalWidth} × ${it.originalHeight} · ")
                        }
                        append(FileFormatters.formatSize(item.size))
                    }
                    Text(
                        text = meta,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "分享",
                        tint = Color.White
                    )
                }
                IconButton(onClick = onOpenWithSystem) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "系统应用打开",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

private fun decodeImageSafely(path: String, maxEdgePx: Int = 2048): Result<PreviewMedia> =
    runCatching {
        val file = File(path)
        val ext = file.extension.lowercase(Locale.ROOT)

        // Use ImageDecoder on Android 9+ for animated GIF / WebP (and fallback cleanly if unsupported)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && (ext == "gif" || ext == "webp")) {
            val decodedAnimated = runCatching {
                var origW = 0
                var origH = 0
                val source = ImageDecoder.createSource(file)
                val drawable = ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                    origW = info.size.width
                    origH = info.size.height
                    if (origW > maxEdgePx || origH > maxEdgePx) {
                        val scale = maxEdgePx.toFloat() / maxOf(origW, origH).toFloat()
                        decoder.setTargetSize(
                            (origW * scale).toInt().coerceAtLeast(1),
                            (origH * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
                if (drawable is AnimatedImageDrawable) {
                    PreviewMedia.AnimatedDrawable(drawable, origW, origH)
                } else {
                    null
                }
            }.getOrNull()

            if (decodedAnimated != null) {
                return@runCatching decodedAnimated
            }
        }

        // Static image path (JPG, PNG, BMP, static WebP, HEIC, ICO, and API 26-27 fallback)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        require(rawW > 0 && rawH > 0) { "不支持或已损坏的图片格式" }

        var sampleSize = 1
        while (rawW / sampleSize > maxEdgePx * 2 || rawH / sampleSize > maxEdgePx * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val rawBitmap = BitmapFactory.decodeFile(path, decodeOpts)
            ?: error("无法解码该图片")

        val rotationDegrees = readExifRotationDegrees(path)
        val finalBitmap = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            val rotated = Bitmap.createBitmap(
                rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true
            )
            if (rotated !== rawBitmap) rawBitmap.recycle()
            rotated
        } else {
            rawBitmap
        }

        val displayW = if (rotationDegrees == 90f || rotationDegrees == 270f) rawH else rawW
        val displayH = if (rotationDegrees == 90f || rotationDegrees == 270f) rawW else rawH
        PreviewMedia.StaticBitmap(finalBitmap, displayW, displayH)
    }

private fun readExifRotationDegrees(path: String): Float = runCatching {
    val exif = ExifInterface(path)
    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
}.getOrDefault(0f)
