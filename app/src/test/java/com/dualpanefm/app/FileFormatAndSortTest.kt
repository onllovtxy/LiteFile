package com.dualpanefm.app

import com.dualpanefm.app.data.FileRepository
import com.dualpanefm.app.model.FileFormatters
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.SortField
import com.dualpanefm.app.model.SortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileFormatAndSortTest {

    @Test
    fun formatSizeFormatsExpectedUnits() {
        assertEquals("0 B", FileFormatters.formatSize(0))
        assertEquals("512 B", FileFormatters.formatSize(512))
        assertEquals("1.00 KB", FileFormatters.formatSize(1024))
        assertEquals("10.0 KB", FileFormatters.formatSize(10 * 1024))
        assertEquals("100 KB", FileFormatters.formatSize(100 * 1024))
        assertEquals("1.50 MB", FileFormatters.formatSize(1536 * 1024))
        assertEquals("2.00 GB", FileFormatters.formatSize(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun naturalCompareOrdersNumericSuffixesProperly() {
        val sorted = listOf("file10.txt", "file2.txt", "file1.txt", "File03.txt", "file20.txt")
            .sortedWith { a, b -> FileRepository.naturalCompare(a, b) }
        assertEquals(
            listOf("file1.txt", "file2.txt", "File03.txt", "file10.txt", "file20.txt"),
            sorted
        )
    }

    @Test
    fun sortItemsAlwaysKeepsFoldersFirst() {
        val items = listOf(
            fakeItem("z_file.txt", isDir = false, size = 10, modified = 100),
            fakeItem("b_dir", isDir = true, size = 0, modified = 200),
            fakeItem("a_file.txt", isDir = false, size = 500, modified = 50),
            fakeItem("a_dir", isDir = true, size = 0, modified = 300)
        )

        val byNameAsc = FileRepository.sortItems(items, SortField.NAME, SortOrder.ASC)
        assertEquals(listOf("a_dir", "b_dir", "a_file.txt", "z_file.txt"), byNameAsc.map { it.name })

        val bySizeDesc = FileRepository.sortItems(items, SortField.SIZE, SortOrder.DESC)
        assertEquals(listOf("a_dir", "b_dir", "a_file.txt", "z_file.txt"), bySizeDesc.map { it.name })

        val byTimeDesc = FileRepository.sortItems(items, SortField.TIME, SortOrder.DESC)
        assertEquals(listOf("a_dir", "b_dir", "z_file.txt", "a_file.txt"), byTimeDesc.map { it.name })
    }

    @Test
    fun validateEntryNameRejectsInvalidNames() {
        assertTrue(FileRepository.validateEntryName(" ").isFailure)
        assertTrue(FileRepository.validateEntryName(".").isFailure)
        assertTrue(FileRepository.validateEntryName("..").isFailure)
        assertTrue(FileRepository.validateEntryName("a/b").isFailure)
        assertTrue(FileRepository.validateEntryName("bad\u0000name").isFailure)
        assertEquals("hello.txt", FileRepository.validateEntryName(" hello.txt ").getOrThrow())
    }

    private fun fakeItem(name: String, isDir: Boolean, size: Long, modified: Long) = FileItem(
        path = "/tmp/$name",
        name = name,
        isDirectory = isDir,
        isSymlink = false,
        size = size,
        lastModified = modified
    )
}
