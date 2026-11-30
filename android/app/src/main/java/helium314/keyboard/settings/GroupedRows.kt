// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** Where a row sits inside its rounded container: it decides which corners are round. */
enum class RowPosition { SINGLE, FIRST, MIDDLE, LAST }

/** The rows of one container: the heading above it (if any) and the rows themselves. */
class RowGroup<T : Any>(@StringRes val titleRes: Int?, val rows: List<T>) {
    val positions: List<RowPosition> get() = GroupedRows.positions(rows.size)
}

/** The corner sizes of a row, in dp. */
class RowCorners(val topDp: Int, val bottomDp: Int)

/**
 * The rules that turn the rows of a screen into rounded containers (Material 3 Expressive "segmented list"):
 * one container per group, big outer corners, small inner corners. Pure, so it is tested without a screen.
 */
object GroupedRows {
    const val OUTER_CORNER_DP = 24
    const val INNER_CORNER_DP = 6
    const val GAP_DP = 2

    /** The positions of [count] rows that share one container; empty for no rows. */
    fun positions(count: Int): List<RowPosition> = List(count) { i ->
        when {
            count == 1 -> RowPosition.SINGLE
            i == 0 -> RowPosition.FIRST
            i == count - 1 -> RowPosition.LAST
            else -> RowPosition.MIDDLE
        }
    }

    /**
     * Splits the entries of a settings screen into groups. An [Int] is a heading (a string resource) and starts a new group;
     * `null` is a row that is hidden right now and is skipped, so a hidden last row never makes the visible last row a
     * middle one; anything else is a row. Rows before the first heading form a group without a heading; groups without rows are dropped.
     */
    fun group(entries: List<Any?>): List<RowGroup<Any>> {
        val groups = mutableListOf<RowGroup<Any>>()
        var title: Int? = null
        var rows = mutableListOf<Any>()
        fun flush() {
            if (rows.isNotEmpty()) groups += RowGroup(title, rows)
            rows = mutableListOf()
        }
        for (entry in entries) {
            when (entry) {
                null -> {}
                is Int -> { flush(); title = entry }
                else -> rows += entry
            }
        }
        flush()
        return groups
    }

    fun corners(position: RowPosition): RowCorners = when (position) {
        RowPosition.SINGLE -> RowCorners(OUTER_CORNER_DP, OUTER_CORNER_DP)
        RowPosition.FIRST -> RowCorners(OUTER_CORNER_DP, INNER_CORNER_DP)
        RowPosition.MIDDLE -> RowCorners(INNER_CORNER_DP, INNER_CORNER_DP)
        RowPosition.LAST -> RowCorners(INNER_CORNER_DP, OUTER_CORNER_DP)
    }
}

/** The colour group (see mkAccent) that the rows below belong to: it tints the icon badges and the section title. */
val LocalGroupAccent = compositionLocalOf { 0 }

/** One row of a rounded container: draws the container colour and the corners that go with [position]. */
@Composable
fun GroupedRow(position: RowPosition, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val corners = GroupedRows.corners(position)
    val shape = RoundedCornerShape(
        topStart = corners.topDp.dp, topEnd = corners.topDp.dp,
        bottomStart = corners.bottomDp.dp, bottomEnd = corners.bottomDp.dp,
    )
    val gap = if (position == RowPosition.FIRST || position == RowPosition.SINGLE) 0.dp else GroupedRows.GAP_DP.dp
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = gap)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) { content() }
}
