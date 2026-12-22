package com.dualpanefm.app.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dualpanefm.app.model.ArchiveListing
import com.dualpanefm.app.model.FileFormatters
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.TextFileContent
import com.dualpanefm.app.ui.theme.LocalPaneColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
private fun PreviewHeaderBar(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenWithSystem: () -> Unit,
    extraAction: (@Composable () -> Unit)? = null,
    darkStyle: Boolean = false
) {
    val bg = if (darkStyle) Color.Black.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surface
    val fg = if (darkStyle) Color.White else MaterialTheme.colorScheme.onSurface
    val sub = if (darkStyle) Color.White.copy(alpha = 0.72f) else LocalPaneColors.current.subtleText

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = fg)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = fg,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = sub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        extraAction?.invoke()
        IconButton(onClick = onShare) {
            Icon(Icons.Rounded.Share, contentDescription = "分享", tint = fg)
        }
        IconButton(onClick = onOpenWithSystem) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "系统应用打开", tint = fg)
        }
    }
}

@Suppress("DEPRECATION")
@Composable
fun TextPreviewDialog(
    content: TextFileContent,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onCopyAll: () -> Unit,
    onShare: () -> Unit,
    onOpenWithSystem: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val subtitle = buildString {
        append(FileFormatters.formatSize(content.sizeBytes))
        append(" · 只读预览")
        if (content.truncated) append("（前 512 KB）")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                PreviewHeaderBar(
                    title = content.name,
                    subtitle = subtitle,
                    onDismiss = onDismiss,
                    onShare = onShare,
                    onOpenWithSystem = onOpenWithSystem,
                    extraAction = {
                        if (!isLoading && !content.isBinary && content.text.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(content.text))
                                    onCopyAll()
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "复制文本",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                )
                HorizontalDivider()

                when {
                    isLoading -> PreviewLoadingState("正在读取文本...")
                    content.isBinary -> PreviewErrorState("检测到二进制内容，无法以纯文本预览，请点击右上角用系统应用打开。")
                    content.text.isEmpty() -> PreviewErrorState("（空文件）")
                    else -> {
                        SelectionContainer {
                            Text(
                                text = content.text,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PdfPreviewDialog(
    item: FileItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenWithSystem: () -> Unit
) {
    var rendererHolder by remember(item.path) { mutableStateOf<PdfSession?>(null) }
    var pageCount by remember(item.path) { mutableIntStateOf(0) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }
    var isLoading by remember(item.path) { mutableStateOf(true) }

    DisposableEffect(item.path) {
        onDispose {
            rendererHolder?.close()
            rendererHolder = null
        }
    }

    LaunchedEffect(item.path) {
        isLoading = true
        errorMessage = null
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(File(item.path), ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                PdfSession(pfd, renderer)
            }
        }
        opened.onSuccess { session ->
            rendererHolder = session
            pageCount = session.renderer.pageCount
        }.onFailure { err ->
            errorMessage = err.message ?: "无法打开 PDF（可能已加密或文件损坏）"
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
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF121212))
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = Color(0xFF121212)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                PreviewHeaderBar(
                    title = item.name,
                    subtitle = if (pageCount > 0) "PDF · 共 $pageCount 页 · ${FileFormatters.formatSize(item.size)}" else FileFormatters.formatSize(item.size),
                    onDismiss = onDismiss,
                    onShare = onShare,
                    onOpenWithSystem = onOpenWithSystem,
                    darkStyle = true
                )

                when {
                    isLoading -> PreviewLoadingState("正在加载 PDF...", dark = true)
                    errorMessage != null || rendererHolder == null -> {
                        PreviewErrorState(errorMessage ?: "无法预览该 PDF", dark = true)
                    }
                    else -> {
                        val session = rendererHolder!!
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item { Spacer(modifier = Modifier.height(4.dp)) }
                            items(pageCount) { pageIndex ->
                                PdfPageCard(session = session, pageIndex = pageIndex, totalPages = pageCount)
                            }
                            item { Spacer(modifier = Modifier.height(12.dp)) }
                        }
                    }
                }
            }
        }
    }
}

private class PdfSession(
    private val pfd: ParcelFileDescriptor,
    val renderer: PdfRenderer
) {
    private val lock = Any()
    @Volatile private var closed = false

    fun renderPage(index: Int, targetWidth: Int = 1200): Bitmap? = synchronized(lock) {
        if (closed || index < 0 || index >= renderer.pageCount) return null
        renderer.openPage(index).use { page ->
            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1).toFloat()
            val width = (page.width * scale).toInt().coerceIn(200, 1600)
            val height = (page.height * scale).toInt().coerceIn(200, 2400)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(AndroidColor.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }

    fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }
}

@Composable
private fun PdfPageCard(session: PdfSession, pageIndex: Int, totalPages: Int) {
    var bitmap by remember(session, pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(session, pageIndex) {
        bitmap = withContext(Dispatchers.IO) { runCatching { session.renderPage(pageIndex) }.getOrNull() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(6.dp))
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "第 ${pageIndex + 1} 页",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f))
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }
        Text(
            text = "${pageIndex + 1} / $totalPages",
            color = Color(0xFF666666),
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.End)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun AudioPreviewDialog(
    item: FileItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenWithSystem: () -> Unit
) {
    var player by remember(item.path) { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember(item.path) { mutableStateOf(false) }
    var durationMs by remember(item.path) { mutableIntStateOf(0) }
    var positionMs by remember(item.path) { mutableIntStateOf(0) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }
    var isReady by remember(item.path) { mutableStateOf(false) }

    DisposableEffect(item.path) {
        val mp = MediaPlayer()
        runCatching {
            mp.setDataSource(item.path)
            mp.setOnPreparedListener {
                durationMs = it.duration.coerceAtLeast(0)
                isReady = true
                it.start()
                isPlaying = true
            }
            mp.setOnCompletionListener {
                isPlaying = false
                positionMs = durationMs
            }
            mp.setOnErrorListener { _, _, _ ->
                errorMessage = "无法播放此音频文件"
                isPlaying = false
                true
            }
            mp.prepareAsync()
            player = mp
        }.onFailure { err ->
            errorMessage = err.message ?: "无法加载此音频文件"
            mp.release()
        }
        onDispose {
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.release() }
            player = null
        }
    }

    LaunchedEffect(isPlaying, player) {
        while (isPlaying) {
            player?.let { positionMs = runCatching { it.currentPosition }.getOrDefault(positionMs) }
            delay(250L)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(bottom = 18.dp)) {
                PreviewHeaderBar(
                    title = item.name,
                    subtitle = "音频预览 · ${FileFormatters.formatSize(item.size)}",
                    onDismiss = onDismiss,
                    onShare = onShare,
                    onOpenWithSystem = onOpenWithSystem
                )
                HorizontalDivider()

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(20.dp)
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Slider(
                            value = if (durationMs > 0) positionMs.toFloat().coerceIn(0f, durationMs.toFloat()) else 0f,
                            onValueChange = { value ->
                                positionMs = value.toInt()
                                player?.seekTo(positionMs)
                            },
                            valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                            enabled = isReady
                        )
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(formatDuration(positionMs), fontSize = 11.sp, color = LocalPaneColors.current.subtleText)
                            Text(formatDuration(durationMs), fontSize = 11.sp, color = LocalPaneColors.current.subtleText)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (!isReady) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        } else {
                            IconButton(
                                onClick = {
                                    val mp = player ?: return@IconButton
                                    if (isPlaying) {
                                        mp.pause()
                                        isPlaying = false
                                    } else {
                                        if (positionMs >= durationMs - 200 && durationMs > 0) {
                                            mp.seekTo(0)
                                        }
                                        mp.start()
                                        isPlaying = true
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp))
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "暂停" else "播放",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VideoPreviewDialog(
    item: FileItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenWithSystem: () -> Unit
) {
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }
    var videoViewRef by remember(item.path) { mutableStateOf<VideoView?>(null) }

    DisposableEffect(item.path) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            videoViewRef = null
        }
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
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (errorMessage != null) {
                PreviewErrorState(errorMessage!!, dark = true)
            } else {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoURI(Uri.fromFile(File(item.path)))
                            setOnPreparedListener { mp ->
                                mp.isLooping = false
                                start()
                            }
                            setOnErrorListener { _, _, _ ->
                                errorMessage = "系统播放器暂不支持此视频编码，请点击右上角用其他应用打开。"
                                true
                            }
                            videoViewRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                )
            }

            Box(modifier = Modifier.align(Alignment.TopCenter)) {
                PreviewHeaderBar(
                    title = item.name,
                    subtitle = "视频预览 · ${FileFormatters.formatSize(item.size)}",
                    onDismiss = onDismiss,
                    onShare = onShare,
                    onOpenWithSystem = onOpenWithSystem,
                    darkStyle = true
                )
            }
        }
    }
}

@Composable
fun ArchivePreviewDialog(
    item: FileItem,
    listing: ArchiveListing?,
    isLoading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onExtract: () -> Unit,
    onShare: () -> Unit,
    onOpenWithSystem: () -> Unit
) {
    val subtitle = when {
        listing != null -> "压缩包内容 · 共 ${listing.totalEntries} 项${if (listing.truncated) "（仅显示前 ${listing.entries.size} 项）" else ""} · ${FileFormatters.formatSize(listing.fileSizeBytes)}"
        else -> FileFormatters.formatSize(item.size)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                PreviewHeaderBar(
                    title = item.name,
                    subtitle = subtitle,
                    onDismiss = onDismiss,
                    onShare = onShare,
                    onOpenWithSystem = onOpenWithSystem,
                    extraAction = {
                        IconButton(onClick = onExtract) {
                            Icon(
                                imageVector = Icons.Rounded.Unarchive,
                                contentDescription = "解压",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )
                HorizontalDivider()

                when {
                    isLoading -> PreviewLoadingState("正在读取压缩包目录...")
                    error != null || listing == null -> PreviewErrorState(error ?: "无法读取该压缩包")
                    listing.entries.isEmpty() -> PreviewErrorState("压缩包为空")
                    else -> {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(
                                items = listing.entries,
                                key = { index, entry -> "${index}_${entry.name}" }
                            ) { _, entry ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = if (entry.isDirectory) MaterialTheme.colorScheme.onSurface else LocalPaneColors.current.subtleText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.name,
                                            fontSize = 12.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!entry.isDirectory) {
                                            Text(
                                                text = "${FileFormatters.formatSize(entry.size)}（压缩后 ${FileFormatters.formatSize(entry.compressedSize)}）",
                                                fontSize = 10.5.sp,
                                                color = LocalPaneColors.current.subtleText
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = LocalPaneColors.current.hairline)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewLoadingState(label: String, dark: Boolean = false) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = if (dark) Color(0xFFFFFFFF) else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            color = if (dark) Color(0xFFCCCCCC) else LocalPaneColors.current.subtleText
        )
    }
}

@Composable
private fun PreviewErrorState(message: String, dark: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            fontSize = 13.sp,
            color = if (dark) Color(0xFFCCCCCC) else LocalPaneColors.current.subtleText
        )
    }
}

private fun formatDuration(millis: Int): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
