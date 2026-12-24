package com.dualpanefm.app.model

/** Tracks an independent two-step range selection for each pane. */
internal class RangeSelectionController {
    private val anchors = mutableMapOf<PaneSide, String>()

    fun select(
        side: PaneSide,
        visiblePaths: List<String>,
        selectedPaths: Set<String>,
        targetPath: String
    ): Set<String> {
        val anchor = anchors[side]
        val start = visiblePaths.indexOf(anchor)
        val end = visiblePaths.indexOf(targetPath)
        if (start < 0 || end < 0) {
            anchors[side] = targetPath
            return selectedPaths + targetPath
        }

        val range = visiblePaths.subList(minOf(start, end), maxOf(start, end) + 1)
        anchors.remove(side)
        return selectedPaths + range
    }

    fun clear(side: PaneSide) {
        anchors.remove(side)
    }
}
