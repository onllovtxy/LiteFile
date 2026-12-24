package com.dualpanefm.app.model

internal fun canSaveSettledScrollPosition(
    currentPath: String,
    expectedPath: String,
    isLoading: Boolean,
    itemCount: Int
): Boolean = currentPath == expectedPath && !isLoading && itemCount > 0

/** Stores settled LazyList positions outside high-frequency UI state updates. */
internal class PaneScrollPositions {
    private val positions = mutableMapOf<String, Pair<Int, Int>>()

    fun get(path: String): Pair<Int, Int>? = positions[path]

    fun save(path: String, index: Int, offset: Int) {
        if (index >= 0 && offset >= 0) {
            positions[path] = index to offset
        }
    }
}
