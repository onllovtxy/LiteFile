package com.dualpanefm.app.shizuku

import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.Keep
import java.io.File
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.NotDirectoryException
import java.nio.file.attribute.BasicFileAttributes
import kotlin.system.exitProcess

@Keep
class ShizukuFileService @Keep constructor() : IShizukuFileService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun getUid(): Int = Process.myUid()

    override fun isDirectory(path: String): Boolean {
        return runCatching {
            val file = File(path)
            file.exists() && file.isDirectory
        }.getOrDefault(false)
    }

    override fun listDirectory(dirPath: String, showHidden: Boolean, filterQuery: String): Bundle {
        val result = Bundle()
        try {
            val dir = File(dirPath)
            val dirNioPath = dir.toPath()
            if (!Files.exists(dirNioPath)) {
                result.putString(KEY_ERROR, "目录不存在：$dirPath")
                return result
            }
            if (!Files.isDirectory(dirNioPath)) {
                result.putString(KEY_ERROR, "不是有效文件夹：$dirPath")
                return result
            }

            val trimmedQuery = filterQuery.trim()
            val names = ArrayList<String>(64)
            val isDirs = ArrayList<Boolean>(64)
            val isSymlinks = ArrayList<Boolean>(64)
            val sizes = ArrayList<Long>(64)
            val lastModifieds = ArrayList<Long>(64)
            val canReads = ArrayList<Boolean>(64)
            val canWrites = ArrayList<Boolean>(64)
            var folderCount = 0
            var fileCount = 0
            var truncated = false

            Files.newDirectoryStream(dirNioPath).use { stream ->
                for (entry in stream) {
                    val name = entry.fileName?.toString() ?: continue
                    val hidden = name.startsWith(".")
                    if (!showHidden && hidden) continue
                    if (trimmedQuery.isNotEmpty() && !name.contains(trimmedQuery, ignoreCase = true)) {
                        continue
                    }
                    if (names.size >= MAX_LIST_ENTRIES) {
                        truncated = true
                        break
                    }

                    val attrs = try {
                        Files.readAttributes(
                            entry,
                            BasicFileAttributes::class.java,
                            LinkOption.NOFOLLOW_LINKS
                        )
                    } catch (_: NoSuchFileException) {
                        continue
                    } catch (_: Exception) {
                        null
                    }

                    val symlink = attrs?.isSymbolicLink == true
                    val isDir = when {
                        attrs == null -> false
                        symlink -> runCatching { Files.isDirectory(entry) }.getOrDefault(false)
                        else -> attrs.isDirectory
                    }
                    val size = if (isDir || attrs == null) 0L else attrs.size()
                    val lastModified = attrs?.lastModifiedTime()?.toMillis() ?: 0L

                    names.add(name)
                    isDirs.add(isDir)
                    isSymlinks.add(symlink)
                    sizes.add(size)
                    lastModifieds.add(lastModified)
                    canReads.add(runCatching { Files.isReadable(entry) }.getOrDefault(true))
                    canWrites.add(runCatching { Files.isWritable(entry) }.getOrDefault(false))
                    if (isDir) folderCount++ else fileCount++
                }
            }

            result.putString(KEY_RESOLVED_PATH, dir.absolutePath)
            result.putStringArrayList(KEY_NAMES, names)
            result.putBooleanArray(KEY_IS_DIRS, isDirs.toBooleanArray())
            result.putBooleanArray(KEY_IS_SYMLINKS, isSymlinks.toBooleanArray())
            result.putLongArray(KEY_SIZES, sizes.toLongArray())
            result.putLongArray(KEY_LAST_MODIFIEDS, lastModifieds.toLongArray())
            result.putBooleanArray(KEY_CAN_READS, canReads.toBooleanArray())
            result.putBooleanArray(KEY_CAN_WRITES, canWrites.toBooleanArray())
            result.putInt(KEY_FOLDER_COUNT, folderCount)
            result.putInt(KEY_FILE_COUNT, fileCount)
            result.putLong(KEY_TOTAL_SPACE, runCatching { dir.totalSpace }.getOrDefault(0L))
            result.putLong(KEY_FREE_SPACE, runCatching { dir.usableSpace }.getOrDefault(0L))
            result.putBoolean(KEY_TRUNCATED, truncated)
        } catch (_: AccessDeniedException) {
            result.putString(KEY_ERROR, "无权限访问此目录（即使通过 Shizuku 也受系统限制）")
        } catch (_: SecurityException) {
            result.putString(KEY_ERROR, "无权限访问此目录（即使通过 Shizuku 也受系统限制）")
        } catch (_: NoSuchFileException) {
            result.putString(KEY_ERROR, "目录不存在：$dirPath")
        } catch (_: NotDirectoryException) {
            result.putString(KEY_ERROR, "不是有效文件夹：$dirPath")
        } catch (e: Throwable) {
            result.putString(KEY_ERROR, e.message ?: "通过 Shizuku 读取目录失败")
        }
        return result
    }

    override fun getProperties(paths: Array<out String>?): Bundle {
        val result = Bundle()
        if (paths.isNullOrEmpty()) {
            result.putString(KEY_ERROR, "未选择文件")
            return result
        }
        try {
            var totalSize = 0L
            var fileCount = 0
            var folderCount = 0
            var latestModified = 0L

            fun isSymlink(file: File): Boolean =
                runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

            fun walk(file: File) {
                val symlink = isSymlink(file)
                val modified = runCatching { file.lastModified() }.getOrDefault(0L)
                if (modified > latestModified) {
                    latestModified = modified
                }
                if (symlink || !file.isDirectory) {
                    fileCount++
                    totalSize += runCatching { file.length() }.getOrDefault(0L)
                    return
                }
                folderCount++
                val children = runCatching { file.listFiles() }.getOrNull() ?: return
                for (child in children) {
                    walk(child)
                }
            }

            paths.forEach { walk(File(it)) }
            val first = File(paths.first())
            val isMultiple = paths.size > 1
            val perms = if (isMultiple) {
                "-"
            } else {
                val r = if (first.canRead()) "r" else "-"
                val w = if (first.canWrite()) "w" else "-"
                val x = if (first.canExecute()) "x" else "-"
                "$r$w$x"
            }

            result.putString(KEY_PROP_NAME, if (isMultiple) "${paths.size} 个项目" else first.name)
            result.putString(
                KEY_PROP_PATH,
                if (isMultiple) (first.parent ?: first.absolutePath) else first.absolutePath
            )
            result.putBoolean(KEY_PROP_IS_MULTIPLE, isMultiple)
            result.putBoolean(KEY_PROP_IS_DIR, !isMultiple && first.isDirectory)
            result.putLong(KEY_PROP_TOTAL_SIZE, totalSize)
            result.putInt(KEY_PROP_FILE_COUNT, fileCount)
            result.putInt(KEY_PROP_FOLDER_COUNT, folderCount)
            result.putLong(
                KEY_PROP_LAST_MODIFIED,
                if (isMultiple) latestModified else runCatching { first.lastModified() }.getOrDefault(0L)
            )
            result.putString(KEY_PROP_PERMISSIONS, perms)
            result.putBoolean(KEY_PROP_IS_SYMLINK, !isMultiple && isSymlink(first))
        } catch (e: Throwable) {
            result.putString(KEY_ERROR, e.message ?: "读取属性失败")
        }
        return result
    }

    override fun getFileInfo(path: String): Bundle {
        val result = Bundle()
        try {
            val file = File(path)
            if (!file.exists() || file.isDirectory) {
                result.putString(KEY_ERROR, "无法读取该文件")
                return result
            }
            result.putString(KEY_RESOLVED_PATH, file.absolutePath)
            result.putString(KEY_PROP_NAME, file.name)
            result.putLong(KEY_PROP_TOTAL_SIZE, file.length())
        } catch (e: Throwable) {
            result.putString(KEY_ERROR, e.message ?: "无法读取文件信息")
        }
        return result
    }

    override fun openReadOnly(path: String): ParcelFileDescriptor? {
        return runCatching {
            val file = File(path)
            if (!file.exists() || file.isDirectory) return null
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }.getOrNull()
    }

    companion object {
        const val MAX_LIST_ENTRIES = 4000

        const val KEY_ERROR = "error"
        const val KEY_RESOLVED_PATH = "resolved_path"
        const val KEY_NAMES = "names"
        const val KEY_IS_DIRS = "is_dirs"
        const val KEY_IS_SYMLINKS = "is_symlinks"
        const val KEY_SIZES = "sizes"
        const val KEY_LAST_MODIFIEDS = "last_modifieds"
        const val KEY_CAN_READS = "can_reads"
        const val KEY_CAN_WRITES = "can_writes"
        const val KEY_FOLDER_COUNT = "folder_count"
        const val KEY_FILE_COUNT = "file_count"
        const val KEY_TOTAL_SPACE = "total_space"
        const val KEY_FREE_SPACE = "free_space"
        const val KEY_TRUNCATED = "truncated"

        const val KEY_PROP_NAME = "prop_name"
        const val KEY_PROP_PATH = "prop_path"
        const val KEY_PROP_IS_MULTIPLE = "prop_is_multiple"
        const val KEY_PROP_IS_DIR = "prop_is_dir"
        const val KEY_PROP_TOTAL_SIZE = "prop_total_size"
        const val KEY_PROP_FILE_COUNT = "prop_file_count"
        const val KEY_PROP_FOLDER_COUNT = "prop_folder_count"
        const val KEY_PROP_LAST_MODIFIED = "prop_last_modified"
        const val KEY_PROP_PERMISSIONS = "prop_permissions"
        const val KEY_PROP_IS_SYMLINK = "prop_is_symlink"
    }
}
