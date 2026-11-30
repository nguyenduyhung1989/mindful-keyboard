// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How the rows of a screen become rounded containers: which row is first, middle, last or alone. */
class GroupedRowsTest {
    private val heading1 = 1001
    private val heading2 = 1002

    @Test fun noRowsGiveNoPositions() {
        assertTrue(GroupedRows.positions(0).isEmpty())
    }

    @Test fun oneRowIsSingle() {
        assertEquals(listOf(RowPosition.SINGLE), GroupedRows.positions(1))
    }

    @Test fun twoRowsAreFirstAndLast() {
        assertEquals(listOf(RowPosition.FIRST, RowPosition.LAST), GroupedRows.positions(2))
    }

    @Test fun manyRowsHaveMiddleOnes() {
        assertEquals(
            listOf(RowPosition.FIRST, RowPosition.MIDDLE, RowPosition.MIDDLE, RowPosition.LAST),
            GroupedRows.positions(4)
        )
    }

    @Test fun aHeadingStartsANewContainer() {
        val groups = GroupedRows.group(listOf(heading1, "a", "b", heading2, "c", "d", "e"))
        assertEquals(2, groups.size)
        assertEquals(heading1, groups[0].titleRes)
        assertEquals(listOf<Any>("a", "b"), groups[0].rows)
        assertEquals(listOf(RowPosition.FIRST, RowPosition.LAST), groups[0].positions)
        assertEquals(heading2, groups[1].titleRes)
        assertEquals(listOf(RowPosition.FIRST, RowPosition.MIDDLE, RowPosition.LAST), groups[1].positions)
    }

    @Test fun rowsBeforeTheFirstHeadingFormAGroupWithoutTitle() {
        val groups = GroupedRows.group(listOf("a", "b", heading1, "c"))
        assertEquals(2, groups.size)
        assertNull(groups[0].titleRes)
        assertEquals(listOf(RowPosition.FIRST, RowPosition.LAST), groups[0].positions)
        assertEquals(listOf(RowPosition.SINGLE), groups[1].positions)
    }

    @Test fun hiddenRowsAreSkippedSoTheVisibleLastRowIsLast() {
        val groups = GroupedRows.group(listOf(heading1, "a", null, "b", null))
        assertEquals(1, groups.size)
        assertEquals(listOf<Any>("a", "b"), groups[0].rows)
        assertEquals(listOf(RowPosition.FIRST, RowPosition.LAST), groups[0].positions)
    }

    @Test fun aHeadingWithNoVisibleRowsIsDropped() {
        val groups = GroupedRows.group(listOf(heading1, null, heading2, "a"))
        assertEquals(1, groups.size)
        assertEquals(heading2, groups[0].titleRes)
        assertEquals(listOf(RowPosition.SINGLE), groups[0].positions)
    }

    @Test fun emptyScreenHasNoGroups() {
        assertTrue(GroupedRows.group(emptyList()).isEmpty())
        assertTrue(GroupedRows.group(listOf(null, null)).isEmpty())
    }

    @Test fun outerCornersAreBigAndInnerOnesSmall() {
        val outer = GroupedRows.OUTER_CORNER_DP
        val inner = GroupedRows.INNER_CORNER_DP
        assertTrue(outer > inner)
        fun corners(p: RowPosition) = GroupedRows.corners(p).let { it.topDp to it.bottomDp }
        assertEquals(outer to outer, corners(RowPosition.SINGLE))
        assertEquals(outer to inner, corners(RowPosition.FIRST))
        assertEquals(inner to inner, corners(RowPosition.MIDDLE))
        assertEquals(inner to outer, corners(RowPosition.LAST))
    }
}
