package com.dualpanefm.app.model

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PaneSide {
    LEFT,
    RIGHT;

    fun opposite(): PaneSide = if (this == LEFT) RIGHT else LEFT
    val label: String get() = if (this == LEFT) "左侧" else "右侧"
}

enum class SortField(val label: String) {
    NAME("名称"),
    TIME("时间"),
    SIZE("大小"),
    TYPE("类型")
}

enum class SortOrder(val label: String) {
    ASC("升序"),
    DESC("降序")
}

enum class FileCategory {
    FOLDER,
    APK,
    ARCHIVE,
    IMAGE,
    VIDEO,
    AUDIO,
    TEXT,
    PDF,
    DOC,
    OTHER
}

data class FileItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean,
    val size: Long,
    val lastModified: Long,
    val childCount: Int? = null,
    val isHidden: Boolean = name.startsWith("."),
    val extension: String = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT),
    val canRead: Boolean = true,
    val canWrite: Boolean = true
) {
    val category: FileCategory = when {
        isDirectory -> FileCategory.FOLDER
        extension == "apk" || extension == "apks" || extension == "xapk" -> FileCategory.APK
        extension in ARCHIVE_EXTS -> FileCategory.ARCHIVE
        extension in IMAGE_EXTS -> FileCategory.IMAGE
        extension in VIDEO_EXTS -> FileCategory.VIDEO
        extension in AUDIO_EXTS -> FileCategory.AUDIO
        extension == "pdf" -> FileCategory.PDF
        extension in DOC_EXTS -> FileCategory.DOC
        extension in TEXT_EXTS -> FileCategory.TEXT
        else -> FileCategory.OTHER
    }

    val isTextPreviewable: Boolean = !isDirectory && extension in TEXT_EXTS
    val isImagePreviewable: Boolean = !isDirectory && extension in RASTER_IMAGE_EXTS
    val isPdfPreviewable: Boolean = !isDirectory && extension == "pdf"
    val isAudioPreviewable: Boolean = !isDirectory && extension in AUDIO_EXTS
    val isVideoPreviewable: Boolean = !isDirectory && extension in VIDEO_EXTS
    val isArchivePreviewable: Boolean = !isDirectory && extension in ZIP_PREVIEW_EXTS
    val isPreviewable: Boolean = isTextPreviewable || isImagePreviewable || isPdfPreviewable ||
        isAudioPreviewable || isVideoPreviewable || isArchivePreviewable

    fun toFile(): File = File(path)

    companion object {
        val ARCHIVE_EXTS = setOf("zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "xz", "jar")
        val ZIP_PREVIEW_EXTS = setOf("zip", "jar", "apk", "apks", "xapk")
        val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic", "heif", "ico")
        val RASTER_IMAGE_EXTS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "ico")
        val VIDEO_EXTS = setOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "3gp", "ts")
        val AUDIO_EXTS = setOf("mp3", "flac", "wav", "aac", "ogg", "m4a", "wma", "opus", "amr")
        val DOC_EXTS = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods")
        val TEXT_EXTS = setOf(
            "txt", "log", "md", "json", "xml", "yml", "yaml", "toml", "ini", "cfg", "conf",
            "properties", "prop", "csv", "tsv", "sh", "bash", "bat", "kt", "kts", "java",
            "py", "js", "ts", "jsx", "tsx", "html", "htm", "css", "scss", "c", "cpp", "h",
            "hpp", "rs", "go", "sql", "gradle", "gitignore", "env", "smali"
        )
    }
}

enum class TransferMode(val label: String) {
    COPY("复制"),
    MOVE("移动")
}

enum class ConflictAction {
    OVERWRITE,
    SKIP,
    RENAME
}

data class ConflictDecision(
    val action: ConflictAction,
    val applyToAll: Boolean
)

data class ConflictPrompt(
    val fileName: String,
    val isDirectory: Boolean,
    val isSameLocation: Boolean,
    val sourceSize: Long,
    val sourceModified: Long,
    val targetSize: Long,
    val targetModified: Long,
    val mode: TransferMode
)

data class OperationProgress(
    val title: String,
    val currentName: String,
    val completedItems: Int,
    val totalItems: Int,
    val bytesCopied: Long,
    val totalBytes: Long
) {
    val fraction: Float
        get() = when {
            totalBytes > 0L -> (bytesCopied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            totalItems > 0 -> (completedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

data class OperationSummary(
    val succeeded: Int,
    val skipped: Int,
    val failed: Int,
    val errors: List<String> = emptyList()
)

data class PropertiesInfo(
    val name: String,
    val path: String,
    val isMultiple: Boolean,
    val isDirectory: Boolean,
    val totalSize: Long,
    val fileCount: Int,
    val folderCount: Int,
    val lastModified: Long,
    val permissions: String,
    val isSymlink: Boolean
)

data class TextFileContent(
    val path: String,
    val name: String,
    val text: String,
    val truncated: Boolean,
    val isBinary: Boolean,
    val sizeBytes: Long
)

data class ArchiveEntryItem(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val compressedSize: Long
)

data class ArchiveListing(
    val name: String,
    val path: String,
    val entries: List<ArchiveEntryItem>,
    val totalEntries: Int,
    val truncated: Boolean,
    val fileSizeBytes: Long
)

data class QuickBookmark(
    val label: String,
    val path: String
)

data class PaneState(
    val side: PaneSide,
    val currentPath: String,
    val items: List<FileItem> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val filterQuery: String = "",
    val isFilterVisible: Boolean = false,
    val folderCount: Int = 0,
    val fileCount: Int = 0,
    val freeSpaceText: String = "",
    val totalSpaceText: String = "",
    val refreshVersion: Int = 0
) {
    val isSelectionMode: Boolean get() = selectedPaths.isNotEmpty()
    val selectedItems: List<FileItem> get() = items.filter { it.path in selectedPaths }
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

object FileFormatters {
    private val dateFormatFull = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
    }
    private val dateFormatShort = ThreadLocal.withInitial {
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
    }
    private val dateFormatYear = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = -1
        while (value >= 1024.0 && unitIndex < units.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        return if (value >= 100.0) {
            String.format(Locale.US, "%.0f %s", value, units[unitIndex])
        } else if (value >= 10.0) {
            String.format(Locale.US, "%.1f %s", value, units[unitIndex])
        } else {
            String.format(Locale.US, "%.2f %s", value, units[unitIndex])
        }
    }

    fun formatCompactDate(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (millis <= 0L) return ""
        val calNow = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
        val calItem = java.util.Calendar.getInstance().apply { timeInMillis = millis }
        return if (calNow.get(java.util.Calendar.YEAR) == calItem.get(java.util.Calendar.YEAR)) {
            dateFormatShort.get()!!.format(Date(millis))
        } else {
            dateFormatYear.get()!!.format(Date(millis))
        }
    }

    fun formatFullDate(millis: Long): String {
        if (millis <= 0L) return "未知"
        return dateFormatFull.get()!!.format(Date(millis))
    }

    fun formatPermissions(file: File): String {
        val r = if (file.canRead()) "r" else "-"
        val w = if (file.canWrite()) "w" else "-"
        val x = if (file.canExecute()) "x" else "-"
        return "$r$w$x"
    }
}
