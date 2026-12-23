package com.dualpanefm.app

import com.dualpanefm.app.data.DirectoryListing
import com.dualpanefm.app.data.FileRepository
import com.dualpanefm.app.data.ShizukuFileReader
import com.dualpanefm.app.model.ConflictAction
import com.dualpanefm.app.model.ConflictDecision
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.PropertiesInfo
import com.dualpanefm.app.model.SortField
import com.dualpanefm.app.model.SortOrder
import com.dualpanefm.app.model.TextFileContent
import com.dualpanefm.app.model.TransferMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FileRepositoryTest {

    private lateinit var tempRoot: File
    private lateinit var leftDir: File
    private lateinit var rightDir: File
    private val repo = FileRepository()

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("dualpanefm_test_").toFile()
        leftDir = File(tempRoot, "left").apply { mkdirs() }
        rightDir = File(tempRoot, "right").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    @Test
    fun listDirectoryFiltersHiddenAndQuery() = runBlocking {
        File(leftDir, ".hidden").writeText("secret")
        File(leftDir, "alpha.txt").writeText("a")
        File(leftDir, "beta.log").writeText("b")
        File(leftDir, "sub").mkdir()

        val hiddenOff = repo.listDirectory(leftDir.path, SortField.NAME, SortOrder.ASC, showHidden = false).getOrThrow()
        assertEquals(listOf("sub", "alpha.txt", "beta.log"), hiddenOff.items.map { it.name })
        assertEquals(1, hiddenOff.folderCount)
        assertEquals(2, hiddenOff.fileCount)

        val hiddenOn = repo.listDirectory(leftDir.path, SortField.NAME, SortOrder.ASC, showHidden = true).getOrThrow()
        assertEquals(4, hiddenOn.items.size)

        val filtered = repo.listDirectory(leftDir.path, SortField.NAME, SortOrder.ASC, showHidden = false, filterQuery = "BET").getOrThrow()
        assertEquals(listOf("beta.log"), filtered.items.map { it.name })
    }

    @Test
    fun createRenameAndDeleteEntries() = runBlocking {
        val folder = repo.createFolder(leftDir.path, "docs").getOrThrow()
        val file = repo.createFile(folder.path, "note.txt").getOrThrow()
        file.writeText("hello")

        val renamed = repo.rename(file.path, "readme.txt").getOrThrow()
        assertEquals("readme.txt", renamed.name)
        assertTrue(renamed.exists())
        assertFalse(file.exists())

        val summary = repo.delete(listOf(folder.path))
        assertEquals(1, summary.succeeded)
        assertEquals(0, summary.failed)
        assertFalse(folder.exists())
    }

    @Test
    fun copyAndConflictRenameOverwriteSkip() = runBlocking {
        val src = File(leftDir, "data.txt").apply { writeText("new-content") }
        val existing = File(rightDir, "data.txt").apply { writeText("old-content") }

        val skipSummary = repo.transfer(
            sourcePaths = listOf(src.path),
            targetDirPath = rightDir.path,
            mode = TransferMode.COPY,
            onConflict = { ConflictDecision(ConflictAction.SKIP, false) }
        )
        assertEquals(1, skipSummary.skipped)
        assertEquals("old-content", existing.readText())

        val renameSummary = repo.transfer(
            sourcePaths = listOf(src.path),
            targetDirPath = rightDir.path,
            mode = TransferMode.COPY,
            onConflict = { ConflictDecision(ConflictAction.RENAME, false) }
        )
        assertEquals(1, renameSummary.succeeded)
        val duplicate = File(rightDir, "data (1).txt")
        assertTrue(duplicate.exists())
        assertEquals("new-content", duplicate.readText())

        val overwriteSummary = repo.transfer(
            sourcePaths = listOf(src.path),
            targetDirPath = rightDir.path,
            mode = TransferMode.COPY,
            onConflict = { ConflictDecision(ConflictAction.OVERWRITE, false) }
        )
        assertEquals(1, overwriteSummary.succeeded)
        assertEquals("new-content", existing.readText())
    }

    @Test
    fun copyIntoSameDirectoryNeverTruncatesSourceOnOverwrite() = runBlocking {
        val src = File(leftDir, "safe.txt").apply { writeText("important-data") }
        val summary = repo.transfer(
            sourcePaths = listOf(src.path),
            targetDirPath = leftDir.path,
            mode = TransferMode.COPY,
            onConflict = { ConflictDecision(ConflictAction.OVERWRITE, false) }
        )
        assertEquals(1, summary.skipped)
        assertEquals("important-data", src.readText())
    }

    @Test
    fun blocksCopyingOrMovingFolderIntoItselfOrDescendant() = runBlocking {
        val parent = File(leftDir, "parent").apply { mkdirs() }
        val child = File(parent, "child").apply { mkdirs() }
        File(parent, "a.txt").writeText("1")

        val copySelf = repo.transfer(listOf(parent.path), parent.path, TransferMode.COPY, { null })
        assertEquals(1, copySelf.failed)

        val moveDesc = repo.transfer(listOf(parent.path), child.path, TransferMode.MOVE, { null })
        assertEquals(1, moveDesc.failed)
        assertTrue(parent.exists())
    }

    @Test
    fun mergeDirectoryOnOverwritePreservesUnrelatedFiles() = runBlocking {
        val srcDir = File(leftDir, "bundle").apply { mkdirs() }
        File(srcDir, "common.txt").writeText("from-src")
        File(srcDir, "added.txt").writeText("new")

        val dstDir = File(rightDir, "bundle").apply { mkdirs() }
        File(dstDir, "common.txt").writeText("from-dst")
        File(dstDir, "keep.txt").writeText("stay")

        val summary = repo.transfer(
            sourcePaths = listOf(srcDir.path),
            targetDirPath = rightDir.path,
            mode = TransferMode.MOVE,
            onConflict = { ConflictDecision(ConflictAction.OVERWRITE, true) }
        )
        assertEquals(1, summary.succeeded)
        assertEquals(0, summary.failed)
        assertFalse(srcDir.exists())
        assertEquals("from-src", File(dstDir, "common.txt").readText())
        assertEquals("new", File(dstDir, "added.txt").readText())
        assertEquals("stay", File(dstDir, "keep.txt").readText())
    }

    @Test
    fun propertiesTextReadAndZipListing() = runBlocking {
        val file = File(leftDir, "config.ini").apply { writeText("k=v") }
        val props = repo.getProperties(listOf(leftDir.path)).getOrThrow()
        assertEquals(1, props.folderCount)
        assertEquals(1, props.fileCount)
        assertEquals(3L, props.totalSize)

        val read = repo.readTextFile(file.path).getOrThrow()
        assertEquals("k=v", read.text)
        assertFalse(read.isBinary)
        assertFalse(read.truncated)

        val zipFile = File(leftDir, "sample.zip")
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("docs/"))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("docs/hello.txt"))
            zos.write("hello zip".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val listing = repo.listZipEntries(zipFile.path).getOrThrow()
        assertEquals(2, listing.totalEntries)
        assertFalse(listing.truncated)
        assertTrue(listing.entries.first().isDirectory)
        assertEquals("docs/", listing.entries.first().name)
        assertEquals("docs/hello.txt", listing.entries[1].name)
    }

    @Test
    fun generateUniqueFileAppendsCounterBeforeExtension() {
        File(leftDir, "photo.jpg").writeText("1")
        File(leftDir, "photo (1).jpg").writeText("2")
        val next = FileRepository.generateUniqueFile(leftDir, "photo.jpg")
        assertEquals("photo (2).jpg", next.name)
    }

    @Test
    fun compressAndExtractRoundTripPreservesTreeAndEmptyDirs() = runBlocking {
        val docs = File(leftDir, "docs").apply { mkdirs() }
        File(docs, "笔记.txt").writeText("中文内容")
        File(docs, "empty").mkdirs()
        val standalone = File(leftDir, "root.log").apply { writeText("ok") }

        val zip = repo.compressToZip(
            sourcePaths = listOf(docs.path, standalone.path),
            outputDirPath = rightDir.path,
            archiveName = "bundle"
        ).getOrThrow()
        assertEquals("bundle.zip", zip.name)
        assertTrue(zip.exists())

        val listing = repo.listZipEntries(zip.path).getOrThrow()
        assertTrue(listing.entries.any { it.name == "docs/笔记.txt" && !it.isDirectory })
        assertTrue(listing.entries.any { it.name == "docs/empty/" && it.isDirectory })
        assertTrue(listing.entries.any { it.name == "root.log" && !it.isDirectory })

        val outDir = File(tempRoot, "extracted")
        val summary = repo.extractZip(
            zipPath = zip.path,
            targetDirPath = outDir.path,
            onConflict = { null }
        )
        assertEquals(0, summary.failed)
        assertEquals("中文内容", File(outDir, "docs/笔记.txt").readText())
        assertTrue(File(outDir, "docs/empty").isDirectory)
        assertEquals("ok", File(outDir, "root.log").readText())
    }

    @Test
    fun compressRejectsExistingTargetFile() = runBlocking {
        val src = File(leftDir, "a.txt").apply { writeText("hello") }
        File(leftDir, "a.zip").writeText("existing")

        val result = repo.compressToZip(listOf(src.path), leftDir.path, "a.zip")
        assertTrue(result.isFailure)
        assertEquals("existing", File(leftDir, "a.zip").readText())
    }

    @Test
    fun extractBlocksZipSlipAndHandlesConflicts() = runBlocking {
        val evilZip = File(leftDir, "evil.zip")
        ZipOutputStream(evilZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("../escaped.txt"))
            zos.write("bad".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("safe.txt"))
            zos.write("new-data".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val outDir = File(tempRoot, "safe_out").apply { mkdirs() }
        val existing = File(outDir, "safe.txt").apply { writeText("old-data") }

        val skipSummary = repo.extractZip(evilZip.path, outDir.path, { ConflictDecision(ConflictAction.SKIP, false) })
        assertEquals(1, skipSummary.failed)
        assertEquals(1, skipSummary.skipped)
        assertFalse(File(tempRoot, "escaped.txt").exists())
        assertEquals("old-data", existing.readText())

        val renameSummary = repo.extractZip(evilZip.path, outDir.path, { ConflictDecision(ConflictAction.RENAME, false) })
        assertEquals(1, renameSummary.failed)
        assertEquals(1, renameSummary.succeeded)
        assertEquals("new-data", File(outDir, "safe (1).txt").readText())
        assertEquals("old-data", existing.readText())

        val overwriteSummary = repo.extractZip(evilZip.path, outDir.path, { ConflictDecision(ConflictAction.OVERWRITE, false) })
        assertEquals(1, overwriteSummary.failed)
        assertEquals(1, overwriteSummary.succeeded)
        assertEquals("new-data", existing.readText())
    }

    @Test
    fun restrictedAndroidPathsUseShizukuReaderWhenAvailable() = runBlocking {
        assertTrue(FileRepository.isRestrictedAndroidPath("/storage/emulated/0/Android/data"))
        assertTrue(FileRepository.isRestrictedAndroidPath("/storage/emulated/0/Android/data/com.example/files"))
        assertTrue(FileRepository.isRestrictedAndroidPath("/storage/emulated/0/Android/obb/"))
        assertFalse(FileRepository.isRestrictedAndroidPath("/storage/emulated/0/Android/media"))
        assertFalse(FileRepository.isRestrictedAndroidPath("/storage/emulated/0/Download"))

        val fakeReader = object : ShizukuFileReader {
            override fun isAvailable(): Boolean = true
            override suspend fun isDirectory(path: String): Boolean = true
            override suspend fun listDirectory(
                dirPath: String,
                sortField: SortField,
                sortOrder: SortOrder,
                showHidden: Boolean,
                filterQuery: String
            ): Result<DirectoryListing> = Result.success(
                DirectoryListing(
                    path = dirPath,
                    items = listOf(
                        FileItem(
                            path = "$dirPath/com.example.app",
                            name = "com.example.app",
                            isDirectory = true,
                            isSymlink = false,
                            size = 0L,
                            lastModified = 100L
                        )
                    ),
                    folderCount = 1,
                    fileCount = 0,
                    totalSpaceBytes = 1000L,
                    freeSpaceBytes = 500L
                )
            )

            override suspend fun getProperties(paths: List<String>): Result<PropertiesInfo> =
                Result.success(
                    PropertiesInfo(
                        name = "com.example.app",
                        path = paths.first(),
                        isMultiple = false,
                        isDirectory = true,
                        totalSize = 42L,
                        fileCount = 1,
                        folderCount = 1,
                        lastModified = 100L,
                        permissions = "rwx",
                        isSymlink = false
                    )
                )

            override suspend fun readTextFile(path: String, maxBytes: Int): Result<TextFileContent> =
                Result.success(
                    TextFileContent(
                        path = path,
                        name = "cfg.txt",
                        text = "from-shizuku",
                        truncated = false,
                        isBinary = false,
                        sizeBytes = 12L
                    )
                )
        }

        val shizukuRepo = FileRepository(shizukuFileReader = fakeReader)
        val listing = shizukuRepo.listDirectory(
            dirPath = "/storage/emulated/0/Android/data",
            sortField = SortField.NAME,
            sortOrder = SortOrder.ASC,
            showHidden = false
        ).getOrThrow()
        assertEquals(listOf("com.example.app"), listing.items.map { it.name })

        val props = shizukuRepo.getProperties(listOf("/storage/emulated/0/Android/data/com.example.app")).getOrThrow()
        assertEquals(42L, props.totalSize)

        val text = shizukuRepo.readTextFile("/storage/emulated/0/Android/data/com.example.app/cfg.txt").getOrThrow()
        assertEquals("from-shizuku", text.text)
    }
}
