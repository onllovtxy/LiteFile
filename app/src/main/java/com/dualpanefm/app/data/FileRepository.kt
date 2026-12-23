package com.dualpanefm.app.data

import com.dualpanefm.app.model.ArchiveEntryItem
import com.dualpanefm.app.model.ArchiveListing
import com.dualpanefm.app.model.ConflictAction
import com.dualpanefm.app.model.ConflictDecision
import com.dualpanefm.app.model.ConflictPrompt
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.OperationProgress
import com.dualpanefm.app.model.OperationSummary
import com.dualpanefm.app.model.PropertiesInfo
import com.dualpanefm.app.model.SortField
import com.dualpanefm.app.model.SortOrder
import com.dualpanefm.app.model.TextFileContent
import com.dualpanefm.app.model.TransferMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.Charset
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.NotDirectoryException
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

data class DirectoryListing(
    val path: String,
    val items: List<FileItem>,
    val folderCount: Int,
    val fileCount: Int,
    val totalSpaceBytes: Long,
    val freeSpaceBytes: Long
)

class FileRepository(
    private val shizukuFileReader: ShizukuFileReader? = null
) {

    suspend fun listDirectory(
        dirPath: String,
        sortField: SortField,
        sortOrder: SortOrder,
        showHidden: Boolean,
        filterQuery: String = ""
    ): Result<DirectoryListing> = withContext(Dispatchers.IO) {
        val shizuku = shizukuFileReader
        if (shizuku != null && shizuku.isAvailable() && isRestrictedAndroidPath(dirPath)) {
            val privileged = shizuku.listDirectory(dirPath, sortField, sortOrder, showHidden, filterQuery)
            if (privileged.isSuccess) return@withContext privileged
        }

        runCatching {
            val dir = File(dirPath)
            val dirNioPath = dir.toPath()
            if (!Files.exists(dirNioPath) || !Files.isDirectory(dirNioPath)) {
                if (shizuku != null && shizuku.isAvailable()) {
                    val privileged = shizuku.listDirectory(dirPath, sortField, sortOrder, showHidden, filterQuery)
                    if (privileged.isSuccess) return@runCatching privileged.getOrThrow()
                }
                if (!Files.exists(dirNioPath)) {
                    throw IOException("目录不存在：$dirPath")
                }
                throw IOException("不是有效文件夹：$dirPath")
            }

            val trimmedQuery = filterQuery.trim()
            val allVisible = ArrayList<FileItem>(64)
            var folderCount = 0
            var fileCount = 0

            try {
                Files.newDirectoryStream(dirNioPath).use { stream ->
                    for (entry in stream) {
                        coroutineContext.ensureActive()
                        val name = entry.fileName?.toString() ?: continue
                        val hidden = name.startsWith(".")
                        if (!showHidden && hidden) continue
                        if (trimmedQuery.isNotEmpty() && !name.contains(trimmedQuery, ignoreCase = true)) {
                            continue
                        }

                        // Single lstat syscall per entry instead of multiple File.* FUSE round-trips,
                        // and never call child.list() on subdirectories (unused in UI and very slow on FUSE).
                        val attrs = try {
                            Files.readAttributes(entry, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
                        } catch (_: NoSuchFileException) {
                            continue
                        } catch (_: IOException) {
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

                        val item = FileItem(
                            path = entry.toAbsolutePath().toString(),
                            name = name,
                            isDirectory = isDir,
                            isSymlink = symlink,
                            size = size,
                            lastModified = lastModified,
                            childCount = null,
                            isHidden = hidden
                        )
                        if (isDir) folderCount++ else fileCount++
                        allVisible.add(item)
                    }
                }
            } catch (_: AccessDeniedException) {
                if (shizuku != null && shizuku.isAvailable()) {
                    val privileged = shizuku.listDirectory(dirPath, sortField, sortOrder, showHidden, filterQuery)
                    if (privileged.isSuccess) return@runCatching privileged.getOrThrow()
                    throw privileged.exceptionOrNull()
                        ?: IOException("无权限访问此目录（即使通过 Shizuku 也受系统限制）")
                }
                throw IOException("无权限访问此目录（可能受 Android 系统限制，可在设置中开启 Shizuku 授权）")
            } catch (_: SecurityException) {
                if (shizuku != null && shizuku.isAvailable()) {
                    val privileged = shizuku.listDirectory(dirPath, sortField, sortOrder, showHidden, filterQuery)
                    if (privileged.isSuccess) return@runCatching privileged.getOrThrow()
                    throw privileged.exceptionOrNull()
                        ?: IOException("无权限访问此目录（即使通过 Shizuku 也受系统限制）")
                }
                throw IOException("无权限访问此目录（可能受 Android 系统限制，可在设置中开启 Shizuku 授权）")
            } catch (_: NoSuchFileException) {
                throw IOException("目录不存在：$dirPath")
            } catch (_: NotDirectoryException) {
                throw IOException("不是有效文件夹：$dirPath")
            }

            val sorted = sortItems(allVisible, sortField, sortOrder)
            DirectoryListing(
                path = dir.absolutePath,
                items = sorted,
                folderCount = folderCount,
                fileCount = fileCount,
                totalSpaceBytes = runCatching { dir.totalSpace }.getOrDefault(0L),
                freeSpaceBytes = runCatching { dir.usableSpace }.getOrDefault(0L)
            )
        }
    }

    suspend fun createFolder(parentPath: String, name: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = validateEntryName(name).getOrThrow()
                val parent = File(parentPath)
                if (!parent.isDirectory) throw IOException("父目录不存在")
                val target = File(parent, clean)
                if (target.exists()) throw IOException("已存在同名文件或文件夹：$clean")
                if (!target.mkdir()) throw IOException("创建文件夹失败（请检查存储权限）")
                target
            }
        }

    suspend fun createFile(parentPath: String, name: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = validateEntryName(name).getOrThrow()
                val parent = File(parentPath)
                if (!parent.isDirectory) throw IOException("父目录不存在")
                val target = File(parent, clean)
                if (target.exists()) throw IOException("已存在同名文件或文件夹：$clean")
                if (!target.createNewFile()) throw IOException("创建文件失败（请检查存储权限）")
                target
            }
        }

    suspend fun rename(path: String, newName: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = validateEntryName(newName).getOrThrow()
                val source = File(path)
                if (!source.exists()) throw IOException("原文件不存在")
                if (source.name == clean) return@runCatching source
                val parent = source.parentFile ?: throw IOException("无法重命名根目录")
                val target = File(parent, clean)
                val isCaseOnlyChange = source.name.equals(clean, ignoreCase = true)
                if (!isCaseOnlyChange && target.exists()) {
                    throw IOException("已存在同名项：$clean")
                }
                if (source.renameTo(target)) {
                    target
                } else {
                    // Android FAT/FUSE case-only rename fallback via temporary hop
                    if (isCaseOnlyChange) {
                        val temp = generateUniqueFile(parent, "${clean}.__renaming__")
                        if (source.renameTo(temp) && temp.renameTo(target)) {
                            return@runCatching target
                        }
                    }
                    throw IOException("重命名失败（请检查权限或文件是否被占用）")
                }
            }
        }

    suspend fun delete(
        paths: List<String>,
        onProgress: (OperationProgress) -> Unit = {}
    ): OperationSummary = withContext(Dispatchers.IO) {
        val total = paths.size
        var succeeded = 0
        var failed = 0
        val errors = mutableListOf<String>()

        paths.forEachIndexed { index, path ->
            coroutineContext.ensureActive()
            val file = File(path)
            onProgress(
                OperationProgress(
                    title = "正在删除",
                    currentName = file.name,
                    completedItems = index,
                    totalItems = total,
                    bytesCopied = 0L,
                    totalBytes = 0L
                )
            )
            try {
                deleteRecursivelySafe(file)
                succeeded++
            } catch (e: IOException) {
                failed++
                errors.add("${file.name}: ${e.message ?: "删除失败"}")
            }
        }

        OperationSummary(succeeded = succeeded, skipped = 0, failed = failed, errors = errors)
    }

    suspend fun transfer(
        sourcePaths: List<String>,
        targetDirPath: String,
        mode: TransferMode,
        onConflict: suspend (ConflictPrompt) -> ConflictDecision?,
        onProgress: (OperationProgress) -> Unit = {}
    ): OperationSummary = withContext(Dispatchers.IO) {
        val targetDir = File(targetDirPath)
        if (!targetDir.exists() || !targetDir.isDirectory) {
            return@withContext OperationSummary(
                succeeded = 0,
                skipped = 0,
                failed = sourcePaths.size,
                errors = listOf("目标目录不存在：$targetDirPath")
            )
        }

        val sources = sourcePaths.map { File(it) }
        val totalBytes = if (mode == TransferMode.COPY) {
            sources.sumOf { calculateBytesSafe(it) }
        } else {
            sources.sumOf { if (it.isDirectory) calculateBytesSafe(it) else it.length() }
        }
        val state = TransferCounters(
            title = if (mode == TransferMode.COPY) "正在复制" else "正在移动",
            totalItems = sources.size,
            totalBytes = totalBytes
        )
        var globalDecision: ConflictAction? = null

        suspend fun resolveConflict(source: File, target: File, isSameLocation: Boolean): ConflictAction? {
            globalDecision?.let { return it }
            val decision = onConflict(
                ConflictPrompt(
                    fileName = source.name,
                    isDirectory = source.isDirectory,
                    isSameLocation = isSameLocation,
                    sourceSize = if (source.isDirectory) 0L else source.length(),
                    sourceModified = source.lastModified(),
                    targetSize = if (target.isDirectory) 0L else target.length(),
                    targetModified = target.lastModified(),
                    mode = mode
                )
            ) ?: return null
            if (decision.applyToAll) {
                globalDecision = decision.action
            }
            return decision.action
        }

        for ((idx, source) in sources.withIndex()) {
            coroutineContext.ensureActive()
            state.completedItems = idx
            onProgress(state.toProgress(source.name))

            if (!source.exists()) {
                state.failed++
                state.errors.add("${source.name}: 源文件不存在")
                continue
            }

            if (source.isDirectory && isSameOrDescendant(source, targetDir)) {
                state.failed++
                state.errors.add("${source.name}: 不能${mode.label}到自身或子目录中")
                continue
            }

            val isSameParent = isSameCanonicalPath(source.parentFile, targetDir)
            if (mode == TransferMode.MOVE && isSameParent) {
                state.skipped++
                continue
            }

            var destination = File(targetDir, source.name)
            var mergeDirectory = false

            if (destination.exists() || isSymlink(destination)) {
                val action = resolveConflict(source, destination, isSameParent)
                if (action == null) {
                    // User cancelled from conflict dialog
                    state.errors.add("已取消操作")
                    break
                }
                when (action) {
                    ConflictAction.SKIP -> {
                        state.skipped++
                        continue
                    }

                    ConflictAction.RENAME -> {
                        destination = generateUniqueFile(targetDir, source.name)
                    }

                    ConflictAction.OVERWRITE -> {
                        if (isSameCanonicalPath(source, destination)) {
                            // Never overwrite a file with itself (would truncate to 0 bytes)
                            state.skipped++
                            continue
                        }
                        if (source.isDirectory && destination.isDirectory) {
                            mergeDirectory = true
                        } else if (!source.isDirectory && destination.isDirectory) {
                            state.failed++
                            state.errors.add("${source.name}: 目标是同名文件夹，无法用文件覆盖")
                            continue
                        } else if (source.isDirectory && !destination.isDirectory) {
                            state.failed++
                            state.errors.add("${source.name}: 目标是同名文件，无法用文件夹覆盖")
                            continue
                        }
                    }
                }
            }

            try {
                if (mode == TransferMode.MOVE && !mergeDirectory && !destination.exists()) {
                    val renamed = source.renameTo(destination)
                    if (renamed) {
                        state.bytesCopied += calculateBytesSafe(destination)
                        state.succeeded++
                        continue
                    }
                }

                if (mode == TransferMode.MOVE && !mergeDirectory && destination.exists() && !source.isDirectory && !destination.isDirectory) {
                    val deletedTarget = destination.delete()
                    if (deletedTarget && source.renameTo(destination)) {
                        state.bytesCopied += destination.length()
                        state.succeeded++
                        continue
                    }
                }

                // Fallback / regular copy (and copy-then-delete for cross-mount move or dir merge)
                copyEntrySafe(source, destination, mergeDirectory, state, onProgress)
                if (mode == TransferMode.MOVE) {
                    deleteRecursivelySafe(source)
                }
                state.succeeded++
            } catch (e: IOException) {
                state.failed++
                state.errors.add("${source.name}: ${e.message ?: "${mode.label}失败"}")
            }
        }

        state.completedItems = sources.size
        onProgress(state.toProgress(""))

        OperationSummary(
            succeeded = state.succeeded,
            skipped = state.skipped,
            failed = state.failed,
            errors = state.errors
        )
    }

    suspend fun getProperties(paths: List<String>): Result<PropertiesInfo> =
        withContext(Dispatchers.IO) {
            val shizuku = shizukuFileReader
            if (shizuku != null && shizuku.isAvailable() &&
                paths.any { isRestrictedAndroidPath(it) || !File(it).exists() || !File(it).canRead() }
            ) {
                val privileged = shizuku.getProperties(paths)
                if (privileged.isSuccess) return@withContext privileged
            }

            runCatching {
                require(paths.isNotEmpty()) { "未选择文件" }
                var totalSize = 0L
                var fileCount = 0
                var folderCount = 0
                var latestModified = 0L
                var encounteredUnreadable = false

                fun walk(file: File) {
                    val symlink = isSymlink(file)
                    if (file.lastModified() > latestModified) {
                        latestModified = file.lastModified()
                    }
                    if (symlink || !file.isDirectory) {
                        fileCount++
                        totalSize += file.length()
                        return
                    }
                    folderCount++
                    val children = file.listFiles()
                    if (children == null) {
                        encounteredUnreadable = true
                        return
                    }
                    for (child in children) {
                        walk(child)
                    }
                }

                paths.forEach { walk(File(it)) }
                if (encounteredUnreadable && shizuku != null && shizuku.isAvailable()) {
                    val privileged = shizuku.getProperties(paths)
                    if (privileged.isSuccess) return@runCatching privileged.getOrThrow()
                }
                val first = File(paths.first())
                val isMultiple = paths.size > 1
                PropertiesInfo(
                    name = if (isMultiple) "${paths.size} 个项目" else first.name,
                    path = if (isMultiple) (first.parent ?: first.absolutePath) else first.absolutePath,
                    isMultiple = isMultiple,
                    isDirectory = !isMultiple && first.isDirectory,
                    totalSize = totalSize,
                    fileCount = fileCount,
                    folderCount = folderCount,
                    lastModified = if (isMultiple) latestModified else first.lastModified(),
                    permissions = if (isMultiple) "-" else buildPermissionString(first),
                    isSymlink = !isMultiple && isSymlink(first)
                )
            }
        }

    suspend fun readTextFile(path: String, maxBytes: Int = 512 * 1024): Result<TextFileContent> =
        withContext(Dispatchers.IO) {
            val shizuku = shizukuFileReader
            val localFile = File(path)
            if (shizuku != null && shizuku.isAvailable() &&
                (isRestrictedAndroidPath(path) || !localFile.exists() || !localFile.canRead())
            ) {
                val privileged = shizuku.readTextFile(path, maxBytes)
                if (privileged.isSuccess) return@withContext privileged
            }

            runCatching {
                val file = File(path)
                if (!file.exists() || file.isDirectory) {
                    if (shizuku != null && shizuku.isAvailable()) {
                        val privileged = shizuku.readTextFile(path, maxBytes)
                        if (privileged.isSuccess) return@runCatching privileged.getOrThrow()
                    }
                    throw IOException("无法读取该文件")
                }
                val fileSize = file.length()
                val toRead = minOf(fileSize, maxBytes.toLong()).toInt()
                val buffer = ByteArray(toRead)
                var readTotal = 0
                FileInputStream(file).use { input ->
                    while (readTotal < toRead) {
                        val n = input.read(buffer, readTotal, toRead - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                }
                val sampleSize = minOf(readTotal, 8192)
                val isBinary = (0 until sampleSize).any { buffer[it].toInt() == 0 }
                val text = if (isBinary) "" else String(buffer, 0, readTotal, Charsets.UTF_8)
                TextFileContent(
                    path = file.absolutePath,
                    name = file.name,
                    text = text,
                    truncated = fileSize > maxBytes.toLong(),
                    isBinary = isBinary,
                    sizeBytes = fileSize
                )
            }
        }

    suspend fun listZipEntries(path: String, maxEntries: Int = 500): Result<ArchiveListing> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(path)
                if (!file.exists() || file.isDirectory) {
                    throw IOException("无法读取该压缩包")
                }
                val (zip, rawEntries) = openZipWithFallback(file)
                zip.use {
                    val allEntries = rawEntries
                        .take(maxEntries)
                        .map { entry ->
                            ArchiveEntryItem(
                                name = entry.name,
                                isDirectory = entry.isDirectory,
                                size = entry.size.coerceAtLeast(0L),
                                compressedSize = entry.compressedSize.coerceAtLeast(0L)
                            )
                        }
                        .sortedWith(
                            compareByDescending<ArchiveEntryItem> { it.isDirectory }
                                .thenBy { it.name.lowercase(Locale.ROOT) }
                        )
                    ArchiveListing(
                        name = file.name,
                        path = file.absolutePath,
                        entries = allEntries,
                        totalEntries = rawEntries.size,
                        truncated = rawEntries.size > maxEntries,
                        fileSizeBytes = file.length()
                    )
                }
            }
        }

    suspend fun compressToZip(
        sourcePaths: List<String>,
        outputDirPath: String,
        archiveName: String,
        onProgress: (OperationProgress) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourcePaths.isNotEmpty()) { "未选择要压缩的项目" }
            val cleanBase = validateEntryName(archiveName).getOrThrow()
            val finalName = if (cleanBase.lowercase(Locale.ROOT).endsWith(".zip")) {
                cleanBase
            } else {
                "$cleanBase.zip"
            }
            val outputDir = File(outputDirPath)
            if (!outputDir.exists() && !outputDir.mkdirs()) {
                throw IOException("无法创建目标目录：$outputDirPath")
            }
            if (!outputDir.isDirectory) {
                throw IOException("目标路径不是文件夹：$outputDirPath")
            }
            val outputFile = File(outputDir, finalName)
            if (outputFile.exists() || isSymlink(outputFile)) {
                throw IOException("已存在同名文件：$finalName")
            }

            val sources = sourcePaths.map { File(it) }
            val existingSources = sources.filter { it.exists() || isSymlink(it) }
            if (existingSources.isEmpty()) {
                throw IOException("所选文件不存在")
            }

            val totalBytes = existingSources.sumOf { calculateBytesSafe(it) }
            val state = TransferCounters(
                title = "正在压缩",
                totalItems = existingSources.size,
                totalBytes = totalBytes
            )
            val tempFile = generateUniqueFile(outputDir, ".$finalName.${System.currentTimeMillis()}.tmp")
            val buffer = ByteArray(64 * 1024)
            var lastEmit = 0L
            val writtenNames = HashSet<String>()

            suspend fun writeEntry(
                zos: ZipOutputStream,
                file: File,
                entryPath: String
            ) {
                coroutineContext.ensureActive()
                if (isSymlink(file)) return
                if (isSameCanonicalPath(file, outputFile) || isSameCanonicalPath(file, tempFile)) return

                val normalized = entryPath.replace('\\', '/').trimStart('/')
                if (normalized.isEmpty()) return

                if (file.isDirectory) {
                    val dirEntryName = if (normalized.endsWith('/')) normalized else "$normalized/"
                    val children = file.listFiles()
                        ?: throw IOException("无权限读取目录：${file.name}")
                    if (children.isEmpty()) {
                        if (writtenNames.add(dirEntryName)) {
                            val entry = ZipEntry(dirEntryName).apply {
                                time = file.lastModified().coerceAtLeast(0L)
                            }
                            zos.putNextEntry(entry)
                            zos.closeEntry()
                        }
                    } else {
                        for (child in children) {
                            coroutineContext.ensureActive()
                            writeEntry(zos, child, "$normalized/${child.name}")
                        }
                    }
                    return
                }

                if (!writtenNames.add(normalized)) return
                val entry = ZipEntry(normalized).apply {
                    time = file.lastModified().coerceAtLeast(0L)
                }
                zos.putNextEntry(entry)
                FileInputStream(file).use { input ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count <= 0) break
                        zos.write(buffer, 0, count)
                        state.bytesCopied += count
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 80L) {
                            lastEmit = now
                            onProgress(state.toProgress(file.name))
                        }
                    }
                }
                zos.closeEntry()
            }

            try {
                ZipOutputStream(FileOutputStream(tempFile, false).buffered()).use { zos ->
                    existingSources.forEachIndexed { index, source ->
                        coroutineContext.ensureActive()
                        state.completedItems = index
                        onProgress(state.toProgress(source.name))
                        writeEntry(zos, source, source.name)
                    }
                }
                if (!tempFile.renameTo(outputFile)) {
                    tempFile.copyTo(outputFile, overwrite = false)
                    tempFile.delete()
                }
                state.completedItems = existingSources.size
                onProgress(state.toProgress(finalName))
                outputFile
            } catch (t: Throwable) {
                runCatching { tempFile.delete() }
                throw t
            }
        }
    }

    suspend fun extractZip(
        zipPath: String,
        targetDirPath: String,
        onConflict: suspend (ConflictPrompt) -> ConflictDecision?,
        onProgress: (OperationProgress) -> Unit = {}
    ): OperationSummary = withContext(Dispatchers.IO) {
        val zipFile = File(zipPath)
        if (!zipFile.exists() || zipFile.isDirectory) {
            return@withContext OperationSummary(
                succeeded = 0,
                skipped = 0,
                failed = 1,
                errors = listOf("压缩包不存在或无法读取")
            )
        }
        val targetDir = File(targetDirPath)
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return@withContext OperationSummary(
                succeeded = 0,
                skipped = 0,
                failed = 1,
                errors = listOf("无法创建目标目录：$targetDirPath")
            )
        }
        if (!targetDir.isDirectory) {
            return@withContext OperationSummary(
                succeeded = 0,
                skipped = 0,
                failed = 1,
                errors = listOf("目标路径不是文件夹：$targetDirPath")
            )
        }

        val (zip, entries) = try {
            openZipWithFallback(zipFile)
        } catch (e: Exception) {
            coroutineContext.ensureActive()
            return@withContext OperationSummary(
                succeeded = 0,
                skipped = 0,
                failed = 1,
                errors = listOf(e.message ?: "无法打开压缩包")
            )
        }

        val canonicalDir = runCatching { targetDir.canonicalPath }.getOrDefault(targetDir.absolutePath)
        val canonicalPrefix = if (canonicalDir.endsWith(File.separator)) canonicalDir else canonicalDir + File.separator
        val totalBytes = entries.sumOf { if (it.isDirectory) 0L else it.size.coerceAtLeast(0L) }
        val state = TransferCounters(
            title = "正在解压",
            totalItems = entries.size,
            totalBytes = totalBytes
        )
        var globalDecision: ConflictAction? = null
        val buffer = ByteArray(64 * 1024)
        var lastEmit = 0L

        suspend fun resolveConflict(entryName: String, entrySize: Long, entryTime: Long, target: File): ConflictAction? {
            globalDecision?.let { return it }
            val decision = onConflict(
                ConflictPrompt(
                    fileName = entryName,
                    isDirectory = false,
                    isSameLocation = false,
                    sourceSize = entrySize.coerceAtLeast(0L),
                    sourceModified = entryTime.coerceAtLeast(0L),
                    targetSize = target.length(),
                    targetModified = target.lastModified(),
                    mode = TransferMode.COPY
                )
            ) ?: return null
            if (decision.applyToAll) {
                globalDecision = decision.action
            }
            return decision.action
        }

        zip.use { openZip ->
            for ((index, entry) in entries.withIndex()) {
                coroutineContext.ensureActive()
                state.completedItems = index
                val rawName = entry.name
                val cleanRelative = rawName.replace('\\', '/')
                onProgress(state.toProgress(cleanRelative))

                if (cleanRelative.contains('\u0000') ||
                    cleanRelative.startsWith('/') ||
                    Regex("^[A-Za-z]:").containsMatchIn(cleanRelative)
                ) {
                    state.failed++
                    state.errors.add("$rawName: 非法路径，已跳过")
                    continue
                }

                val candidate = File(targetDir, cleanRelative)
                val canonicalTarget = runCatching { candidate.canonicalPath }.getOrDefault("")
                val insideTarget = if (entry.isDirectory) {
                    canonicalTarget == canonicalDir || canonicalTarget.startsWith(canonicalPrefix)
                } else {
                    canonicalTarget.startsWith(canonicalPrefix)
                }
                if (!insideTarget) {
                    state.failed++
                    state.errors.add("$rawName: 检测到越界路径，已阻止")
                    continue
                }

                if (entry.isDirectory) {
                    if (!candidate.exists() && !candidate.mkdirs()) {
                        state.failed++
                        state.errors.add("$rawName: 无法创建目录")
                    } else if (candidate.exists() && !candidate.isDirectory) {
                        state.failed++
                        state.errors.add("$rawName: 目标存在同名文件")
                    } else {
                        state.succeeded++
                    }
                    continue
                }

                var actualTarget = candidate
                if (actualTarget.exists() || isSymlink(actualTarget)) {
                    if (actualTarget.isDirectory) {
                        state.failed++
                        state.errors.add("$rawName: 目标存在同名文件夹")
                        continue
                    }
                    val action = resolveConflict(
                        entryName = actualTarget.name,
                        entrySize = entry.size,
                        entryTime = entry.time,
                        target = actualTarget
                    )
                    if (action == null) {
                        state.errors.add("已取消解压")
                        break
                    }
                    when (action) {
                        ConflictAction.SKIP -> {
                            state.skipped++
                            continue
                        }

                        ConflictAction.RENAME -> {
                            val parent = actualTarget.parentFile ?: targetDir
                            actualTarget = generateUniqueFile(parent, actualTarget.name)
                        }

                        ConflictAction.OVERWRITE -> Unit
                    }
                }

                val parentDir = actualTarget.parentFile
                if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
                    state.failed++
                    state.errors.add("$rawName: 无法创建父目录")
                    continue
                }
                if (parentDir != null && !parentDir.isDirectory) {
                    state.failed++
                    state.errors.add("$rawName: 父路径是同名文件")
                    continue
                }

                var createdTarget = false
                try {
                    createdTarget = !actualTarget.exists()
                    openZip.getInputStream(entry).use { input ->
                        FileOutputStream(actualTarget, false).use { output ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val count = input.read(buffer)
                                if (count <= 0) break
                                output.write(buffer, 0, count)
                                state.bytesCopied += count
                                val now = System.currentTimeMillis()
                                if (now - lastEmit > 80L) {
                                    lastEmit = now
                                    onProgress(state.toProgress(actualTarget.name))
                                }
                            }
                        }
                    }
                    if (entry.time > 0L) {
                        runCatching { actualTarget.setLastModified(entry.time) }
                    }
                    state.succeeded++
                } catch (c: kotlinx.coroutines.CancellationException) {
                    if (createdTarget) runCatching { actualTarget.delete() }
                    throw c
                } catch (e: IOException) {
                    if (createdTarget) runCatching { actualTarget.delete() }
                    state.failed++
                    val reason = if (e.message?.contains("encrypt", ignoreCase = true) == true) {
                        "暂不支持加密压缩包"
                    } else {
                        e.message ?: "解压失败"
                    }
                    state.errors.add("${actualTarget.name}: $reason")
                }
            }
        }

        state.completedItems = entries.size
        onProgress(state.toProgress(""))

        OperationSummary(
            succeeded = state.succeeded,
            skipped = state.skipped,
            failed = state.failed,
            errors = state.errors
        )
    }

    private suspend fun openZipWithFallback(file: File): Pair<ZipFile, List<ZipEntry>> {
        val charsets = listOf(Charsets.UTF_8, Charset.forName("GBK"))
        var lastError: Exception? = null
        for (charset in charsets) {
            var zip: ZipFile? = null
            try {
                zip = ZipFile(file, charset)
                val list = mutableListOf<ZipEntry>()
                val enumeration = zip.entries()
                while (enumeration.hasMoreElements()) {
                    coroutineContext.ensureActive()
                    list.add(enumeration.nextElement())
                }
                return zip to list
            } catch (e: IllegalArgumentException) {
                runCatching { zip?.close() }
                lastError = e
            } catch (t: Throwable) {
                runCatching { zip?.close() }
                throw t
            }
        }
        throw IOException("无法解析压缩包文件名编码", lastError)
    }

    private suspend fun copyEntrySafe(
        source: File,
        target: File,
        overwriteExistingDir: Boolean,
        state: TransferCounters,
        onProgress: (OperationProgress) -> Unit
    ) {
        coroutineContext.ensureActive()
        if (isSymlink(source)) {
            if (!target.exists() && !isSymlink(target)) {
                val linkTarget = Files.readSymbolicLink(source.toPath())
                Files.createSymbolicLink(target.toPath(), linkTarget)
            }
            return
        }

        if (source.isDirectory) {
            if (!target.exists()) {
                if (!target.mkdirs()) throw IOException("无法创建目录：${target.name}")
            } else if (!overwriteExistingDir && !target.isDirectory) {
                throw IOException("目标已存在同名文件：${target.name}")
            }
            val children = source.listFiles() ?: throw IOException("无权限读取目录：${source.name}")
            for (child in children) {
                coroutineContext.ensureActive()
                val childTarget = File(target, child.name)
                copyEntrySafe(child, childTarget, overwriteExistingDir = true, state, onProgress)
            }
            return
        }

        if (isSameCanonicalPath(source, target)) return
        target.parentFile?.let { if (!it.exists() && !it.mkdirs()) throw IOException("无法创建目标目录") }

        val buffer = ByteArray(64 * 1024)
        var lastEmit = 0L
        FileInputStream(source).use { input ->
            FileOutputStream(target, false).use { output ->
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count <= 0) break
                    output.write(buffer, 0, count)
                    state.bytesCopied += count
                    val now = System.currentTimeMillis()
                    if (now - lastEmit > 80L) {
                        lastEmit = now
                        onProgress(state.toProgress(source.name))
                    }
                }
            }
        }
        runCatching { target.setLastModified(source.lastModified()) }
    }

    private suspend fun deleteRecursivelySafe(file: File) {
        coroutineContext.ensureActive()
        if (!file.exists() && !isSymlink(file)) return
        if (!isSymlink(file) && file.isDirectory) {
            val children = file.listFiles()
                ?: throw IOException("无权限读取目录：${file.name}")
            for (child in children) {
                deleteRecursivelySafe(child)
            }
        }
        if (!file.delete()) {
            throw IOException("无法删除：${file.name}")
        }
    }

    private fun calculateBytesSafe(file: File): Long {
        if (isSymlink(file)) return 0L
        if (!file.isDirectory) return file.length()
        val children = file.listFiles() ?: return 0L
        var sum = 0L
        for (child in children) {
            sum += calculateBytesSafe(child)
        }
        return sum
    }

    private fun buildPermissionString(file: File): String {
        val r = if (file.canRead()) "r" else "-"
        val w = if (file.canWrite()) "w" else "-"
        val x = if (file.canExecute()) "x" else "-"
        return "$r$w$x"
    }

    private fun isSymlink(file: File): Boolean =
        runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

    private data class TransferCounters(
        val title: String,
        val totalItems: Int,
        val totalBytes: Long,
        var completedItems: Int = 0,
        var bytesCopied: Long = 0L,
        var succeeded: Int = 0,
        var skipped: Int = 0,
        var failed: Int = 0,
        val errors: MutableList<String> = mutableListOf()
    ) {
        fun toProgress(currentName: String): OperationProgress = OperationProgress(
            title = title,
            currentName = currentName,
            completedItems = completedItems,
            totalItems = totalItems,
            bytesCopied = bytesCopied,
            totalBytes = totalBytes
        )
    }

    companion object {
        private val ILLEGAL_CHARS = charArrayOf('/', '\u0000')
        private val RESTRICTED_ANDROID_REGEX = Regex(".*/Android/(data|obb)(/.*)?$")

        fun isRestrictedAndroidPath(path: String): Boolean {
            val normalized = path.replace('\\', '/').trimEnd('/')
            return RESTRICTED_ANDROID_REGEX.matches(normalized)
        }

        fun defaultArchiveName(items: List<FileItem>, parentDirPath: String): String {
            return if (items.size == 1) {
                val item = items.first()
                if (item.isDirectory) {
                    "${item.name}.zip"
                } else {
                    val base = item.name.substringBeforeLast('.').ifEmpty { item.name }
                    "$base.zip"
                }
            } else {
                val folderName = File(parentDirPath).name.takeIf { it.isNotBlank() && it != "/" } ?: "archive"
                "$folderName.zip"
            }
        }

        fun defaultExtractFolderName(archiveName: String): String {
            val dotIndex = archiveName.lastIndexOf('.')
            val base = if (dotIndex > 0) archiveName.substring(0, dotIndex) else "${archiveName}_extracted"
            return base.ifBlank { "extracted" }
        }

        fun validateEntryName(rawName: String): Result<String> {
            val name = rawName.trim()
            if (name.isEmpty()) {
                return Result.failure(IllegalArgumentException("名称不能为空"))
            }
            if (name == "." || name == "..") {
                return Result.failure(IllegalArgumentException("名称不能为 . 或 .."))
            }
            if (ILLEGAL_CHARS.any { name.contains(it) }) {
                return Result.failure(IllegalArgumentException("名称不能包含 / 或空字符"))
            }
            return Result.success(name)
        }

        fun generateUniqueFile(parentDir: File, originalName: String): File {
            val candidate = File(parentDir, originalName)
            if (!candidate.exists()) return candidate

            val isDir = candidate.isDirectory
            val dotIndex = if (isDir) -1 else originalName.lastIndexOf('.')
            val baseName: String
            val ext: String
            if (dotIndex > 0) {
                baseName = originalName.substring(0, dotIndex)
                ext = originalName.substring(dotIndex)
            } else {
                baseName = originalName
                ext = ""
            }

            var index = 1
            while (index < 10_000) {
                val next = File(parentDir, "$baseName ($index)$ext")
                if (!next.exists()) return next
                index++
            }
            return File(parentDir, "${baseName}_${System.currentTimeMillis()}$ext")
        }

        fun isSameOrDescendant(sourceDir: File, targetDir: File): Boolean {
            val src = runCatching { sourceDir.canonicalPath }.getOrDefault(sourceDir.absolutePath)
            val dst = runCatching { targetDir.canonicalPath }.getOrDefault(targetDir.absolutePath)
            if (dst == src) return true
            val prefix = if (src.endsWith(File.separator)) src else src + File.separator
            return dst.startsWith(prefix)
        }

        fun isSameCanonicalPath(a: File?, b: File?): Boolean {
            if (a == null || b == null) return false
            val pa = runCatching { a.canonicalPath }.getOrDefault(a.absolutePath)
            val pb = runCatching { b.canonicalPath }.getOrDefault(b.absolutePath)
            return pa == pb
        }

        fun sortItems(
            items: List<FileItem>,
            sortField: SortField,
            sortOrder: SortOrder
        ): List<FileItem> {
            val baseComparator = Comparator<FileItem> { a, b ->
                val raw = when (sortField) {
                    SortField.NAME -> naturalCompare(a.name, b.name)
                    SortField.TIME -> a.lastModified.compareTo(b.lastModified)
                    SortField.SIZE -> a.size.compareTo(b.size)
                    SortField.TYPE -> {
                        val extCmp = a.extension.compareTo(b.extension)
                        if (extCmp != 0) extCmp else naturalCompare(a.name, b.name)
                    }
                }
                val directed = if (sortOrder == SortOrder.ASC) raw else -raw
                if (directed != 0) directed else naturalCompare(a.name, b.name)
            }

            return items.sortedWith { a, b ->
                // Folders always stay above files, matching MT / NP Manager convention.
                when {
                    a.isDirectory && !b.isDirectory -> -1
                    !a.isDirectory && b.isDirectory -> 1
                    else -> baseComparator.compare(a, b)
                }
            }
        }

        /**
         * Natural alphanumeric comparator so "file2.txt" sorts before "file10.txt".
         */
        fun naturalCompare(a: String, b: String): Int {
            var ia = 0
            var ib = 0
            val la = a.length
            val lb = b.length

            while (ia < la && ib < lb) {
                val ca = a[ia]
                val cb = b[ib]
                if (ca.isDigit() && cb.isDigit()) {
                    var ea = ia
                    while (ea < la && a[ea].isDigit()) ea++
                    var eb = ib
                    while (eb < lb && b[eb].isDigit()) eb++

                    // Skip leading zeros for numeric magnitude comparison
                    var sa = ia
                    while (sa < ea && a[sa] == '0') sa++
                    var sb = ib
                    while (sb < eb && b[sb] == '0') sb++

                    val lenA = ea - sa
                    val lenB = eb - sb
                    if (lenA != lenB) return lenA.compareTo(lenB)

                    var k = 0
                    while (k < lenA) {
                        val diff = a[sa + k].compareTo(b[sb + k])
                        if (diff != 0) return diff
                        k++
                    }

                    // Equal numeric values: compare raw digit length to break ties deterministically
                    val rawLenCmp = (ea - ia).compareTo(eb - ib)
                    if (rawLenCmp != 0) return rawLenCmp

                    ia = ea
                    ib = eb
                } else {
                    val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                    if (cmp != 0) return cmp
                    ia++
                    ib++
                }
            }
            return (la - ia).compareTo(lb - ib)
        }
    }
}
