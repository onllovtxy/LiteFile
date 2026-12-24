package com.dualpanefm.app

import com.dualpanefm.app.model.PaneSide
import com.dualpanefm.app.model.RangeSelectionController
import org.junit.Assert.assertEquals
import org.junit.Test

class RangeSelectionControllerTest {
    private val paths = listOf("one", "two", "three", "four", "five")
    private val controller = RangeSelectionController()

    @Test
    fun twoRightSwipesSelectForwardRangeAndKeepExistingSelection() {
        val first = controller.select(PaneSide.LEFT, paths, setOf("other"), "one")
        assertEquals(setOf("other", "one"), first)

        val second = controller.select(PaneSide.LEFT, paths, first, "five")
        assertEquals(paths.toSet() + "other", second)
    }

    @Test
    fun reverseRangeAndRepeatedSelectionWork() {
        var selected = controller.select(PaneSide.LEFT, paths, emptySet(), "five")
        selected = controller.select(PaneSide.LEFT, paths, selected, "two")
        assertEquals(setOf("two", "three", "four", "five"), selected)

        selected = controller.select(PaneSide.LEFT, paths, selected, "one")
        selected = controller.select(PaneSide.LEFT, paths, selected, "one")
        assertEquals(paths.toSet(), selected)
    }

    @Test
    fun panesKeepIndependentAnchors() {
        var left = controller.select(PaneSide.LEFT, paths, emptySet(), "one")
        var right = controller.select(PaneSide.RIGHT, paths, emptySet(), "five")
        right = controller.select(PaneSide.RIGHT, paths, right, "four")
        left = controller.select(PaneSide.LEFT, paths, left, "two")

        assertEquals(setOf("one", "two"), left)
        assertEquals(setOf("four", "five"), right)
    }

    @Test
    fun clearingOnePaneResetsOnlyItsAnchor() {
        controller.select(PaneSide.LEFT, paths, emptySet(), "one")
        controller.select(PaneSide.RIGHT, paths, emptySet(), "two")
        controller.clear(PaneSide.LEFT)

        val left = controller.select(PaneSide.LEFT, paths, emptySet(), "five")
        val right = controller.select(PaneSide.RIGHT, paths, emptySet(), "four")
        assertEquals(setOf("five"), left)
        assertEquals(setOf("two", "three", "four"), right)
    }

    @Test
    fun missingPreviousAnchorStartsANewRange() {
        controller.select(PaneSide.LEFT, paths, emptySet(), "removed")
        val selected = controller.select(PaneSide.LEFT, paths, emptySet(), "three")
        assertEquals(setOf("three"), selected)
    }
}
