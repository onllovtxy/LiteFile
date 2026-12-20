package com.dualpanefm.app.data

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.dualpanefm.app.model.QuickBookmark
import java.io.File
import java.util.Locale

object StorageHelper {

    fun primaryStoragePath(): String {
        return runCatching { Environment.getExternalStorageDirectory().absolutePath }
            .getOrDefault("/storage/emulated/0")
    }

    fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val readGranted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            val writeGranted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            readGranted && writeGranted
        }
    }

    fun createAllFilesPermissionIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
    }

    fun quickBookmarks(): List<QuickBookmark> {
        val root = primaryStoragePath()
        val candidates = listOf(
            "内部存储" to root,
            "下载 (Download)" to "$root/Download",
            "相册 (DCIM)" to "$root/DCIM",
            "图片 (Pictures)" to "$root/Pictures",
            "文档 (Documents)" to "$root/Documents",
            "音乐 (Music)" to "$root/Music",
            "视频 (Movies)" to "$root/Movies",
            "Android" to "$root/Android"
        )
        return candidates
            .filter { File(it.second).exists() || it.second == root }
            .map { QuickBookmark(label = it.first, path = it.second) }
    }

    fun formatDisplayPath(path: String): String {
        val root = primaryStoragePath()
        return when {
            path == root -> "/"
            path.startsWith("$root/") -> path.removePrefix(root)
            else -> path
        }
    }

    fun isAtStorageRoot(path: String): Boolean {
        val root = File(primaryStoragePath()).absolutePath.trimEnd('/')
        val current = File(path).absolutePath.trimEnd('/')
        return current == root || current == "/" || current.isEmpty()
    }

    fun parentPath(path: String): String? {
        val current = File(path)
        val parent = current.parentFile ?: return null
        return parent.absolutePath
    }

    fun guessMimeType(file: File): String {
        val ext = file.extension.lowercase(Locale.ROOT)
        if (ext.isEmpty()) return "*/*"
        return when (ext) {
            "apk" -> "application/vnd.android.package-archive"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "svg" -> "image/svg+xml"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "pdf" -> "application/pdf"
            "md", "log", "ini", "conf", "cfg", "properties", "prop", "kt", "java", "sh" -> "text/plain"
            "json" -> "application/json"
            "xml" -> "text/xml"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        }
    }

    fun openFileWithSystem(context: Context, file: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = guessMimeType(file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val chooser = Intent.createChooser(intent, "打开方式").apply {
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }

    fun shareFiles(context: Context, files: List<File>): Result<Unit> = runCatching {
        val shareable = files.filter { !it.isDirectory && it.exists() }
        require(shareable.isNotEmpty()) { "只能分享文件（不支持直接分享文件夹）" }
        val uris = ArrayList<Uri>(shareable.map { file ->
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        })
        val clip = ClipData.newRawUri(shareable.first().name, uris.first()).apply {
            for (i in 1 until uris.size) {
                addItem(ClipData.Item(uris[i]))
            }
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = guessMimeType(shareable.first())
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }.apply {
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享文件").apply {
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }
}
