package com.dualpanefm.app.data

import com.dualpanefm.app.model.PropertiesInfo
import com.dualpanefm.app.model.SortField
import com.dualpanefm.app.model.SortOrder
import com.dualpanefm.app.model.TextFileContent

interface ShizukuFileReader {
    fun isAvailable(): Boolean
    suspend fun isDirectory(path: String): Boolean
    suspend fun listDirectory(
        dirPath: String,
        sortField: SortField,
        sortOrder: SortOrder,
        showHidden: Boolean,
        filterQuery: String
    ): Result<DirectoryListing>

    suspend fun getProperties(paths: List<String>): Result<PropertiesInfo>
    suspend fun readTextFile(path: String, maxBytes: Int): Result<TextFileContent>
}
