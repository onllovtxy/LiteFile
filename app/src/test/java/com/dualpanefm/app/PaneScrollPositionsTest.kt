package com.dualpanefm.app

import com.dualpanefm.app.model.PaneScrollPositions
import com.dualpanefm.app.model.canSaveSettledScrollPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaneScrollPositionsTest {
    @Test
    fun keepsPositionsForMultipleDirectoriesAcrossRepeatedNavigation() {
        val positions = PaneScrollPositions()
        positions.save("/parent", 12, 4)
        repeat(6) { index ->
            val child = "/parent/child$index"
            assertEquals(12 to 4, positions.get("/parent"))
            positions.save(child, index, 0)
            assertEquals(index to 0, positions.get(child))
        }
        assertEquals(12 to 4, positions.get("/parent"))
    }

    @Test
    fun instancesKeepLeftAndRightPanesIndependent() {
        val left = PaneScrollPositions()
        val right = PaneScrollPositions()
        left.save("/dir", 8, 2)
        right.save("/dir", 3, 0)
        assertEquals(8 to 2, left.get("/dir"))
        assertEquals(3 to 0, right.get("/dir"))
    }

    @Test
    fun repeatedInterruptedNavigationNeverOverwritesParentPositionWithLoadingZero() {
        val positions = PaneScrollPositions()
        positions.save("/parent", 15, 6)

        repeat(6) {
            // Leaving /parent: child starts empty and loading at scroll index 0.
            assertEquals(false, canSaveSettledScrollPosition("/parent/child", "/parent/child", true, 0))
            assertEquals(false, canSaveSettledScrollPosition("/parent/child", "/parent", true, 0))
            // Interrupted child load returns to a parent that is still loading with an empty list.
            assertEquals(false, canSaveSettledScrollPosition("/parent", "/parent", true, 0))
            assertEquals(false, canSaveSettledScrollPosition("/parent", "/parent", false, 0))
            assertEquals(15 to 6, positions.get("/parent"))
        }
    }

    @Test
    fun ignoresNegativeOrInvalidPositionsAndUnknownPaths() {
        val positions = PaneScrollPositions()
        positions.save("/dir", -1, 0)
        positions.save("/dir", 2, -5)
        assertNull(positions.get("/dir"))
    }
}
