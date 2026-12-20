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
import java.nio.file.Files
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext

data class DirectoryListing(
    val path: String,
    val items: List<FileItem>,
    val folderCount: Int,
    val fileCount: Int,
    val totalSpaceBytes: Long,
    val freeSpaceBytes: Long
)

class FileRepository {

    suspend fun listDirectory(
        dirPath: String,
        sortField: SortField,
        sortOrder: SortOrder,
        showHidden: Boolean,
        filterQuery: String = ""
    ): Result<DirectoryListing> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(dirPath)
            if (!dir.exists()) {
                throw IOException("目录不存在：$dirPath")
            }
            if (!dir.isDirectory) {
                throw IOException("不是有效文件夹：$dirPath")
            }
            val rawChildren = dir.listFiles()
                ?: throw IOException("无权限访问此目录（可能受 Android 系统限制）")

            val trimmedQuery = filterQuery.trim().lowercase(Locale.ROOT)
            val allVisible = ArrayList<FileItem>(rawChildren.size)
            var folderCount = 0
            var fileCount = 0

            for (child in rawChildren) {
                coroutineContext.ensureActive()
                val name = child.name
                val hidden = name.startsWith(".")
                if (!showHidden && hidden) continue
                if (trimmedQuery.isNotEmpty() && !name.lowercase(Locale.ROOT).contains(trimmedQuery)) {
                    continue
                }
                val isDir = child.isDirectory
                val symlink = isSymlink(child)
                val item = FileItem(
                    path = child.absolutePath,
                    name = name,
                    isDirectory = isDir,
                    isSymlink = symlink,
                    size = if (isDir) 0L else child.length(),
                    lastModified = child.lastModified(),
                    childCount = if (isDir && child.canRead()) child.list()?.size else null,
                    isHidden = hidden,
                    canRead = child.canRead(),
                    canWrite = child.canWrite()
                )
                if (isDir) folderCount++ else fileCount++
                allVisible.add(item)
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
            runCatching {
                require(paths.isNotEmpty()) { "未选择文件" }
                var totalSize = 0L
                var fileCount = 0
                var folderCount = 0
                var latestModified = 0L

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
                    val children = file.listFiles() ?: return
                    for (child in children) {
                        walk(child)
                    }
                }

                paths.forEach { walk(File(it)) }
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
            runCatching {
                val file = File(path)
                if (!file.exists() || file.isDirectory) {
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
                ZipFile(file).use { zip ->
                    val allEntries = mutableListOf<ArchiveEntryItem>()
                    var total = 0
                    val enumeration = zip.entries()
                    while (enumeration.hasMoreElements()) {
                        coroutineContext.ensureActive()
                        val entry = enumeration.nextElement()
                        total++
                        if (allEntries.size < maxEntries) {
                            allEntries.add(
                                ArchiveEntryItem(
                                    name = entry.name,
                                    isDirectory = entry.isDirectory,
                                    size = entry.size.coerceAtLeast(0L),
                                    compressedSize = entry.compressedSize.coerceAtLeast(0L)
                                )
                            )
                        }
                    }
                    allEntries.sortWith(
                        compareByDescending<ArchiveEntryItem> { it.isDirectory }
                            .thenBy { it.name.lowercase(Locale.ROOT) }
                    )
                    ArchiveListing(
                        name = file.name,
                        path = file.absolutePath,
                        entries = allEntries,
                        totalEntries = total,
                        truncated = total > maxEntries,
                        fileSizeBytes = file.length()
                    )
                }
            }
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
