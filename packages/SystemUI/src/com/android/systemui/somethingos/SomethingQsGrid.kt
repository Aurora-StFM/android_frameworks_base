/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/**
 * Whether tiles fill the cell they're given (true inside [SomethingQsGrid]) rather than taking
 * Android's fixed tile height.
 */
val LocalSomethingTileFillsCell = compositionLocalOf { false }

/**
 * Lays out Quick Settings pieces at their [placements] (one child per placement, in order):
 * equal columns with [columnSpacing] between them, rows of [rowHeight] with [rowSpacing]. A piece
 * spanning several cells also covers the gaps between them. Without a [rowHeight] the cells are
 * square, as in NothingOS, so small tiles are circles rather than slight ovals.
 */
@Composable
fun SomethingQsGrid(
    placements: List<SomethingPlacement>,
    columns: Int,
    columnSpacing: Dp,
    rowSpacing: Dp,
    rowHeight: Dp? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = { CompositionLocalProvider(LocalSomethingTileFillsCell provides true, content) },
        modifier = modifier,
    ) { measurables, constraints ->
        val columnGap = columnSpacing.roundToPx()
        val rowGap = rowSpacing.roundToPx()
        val width = constraints.maxWidth
        val cellWidth = ((width - columnGap * (columns - 1)) / columns).coerceAtLeast(0)
        val cellHeight = rowHeight?.roundToPx() ?: cellWidth
        val rows = placements.rowCount()
        val height = (cellHeight * rows + rowGap * (rows - 1)).coerceAtLeast(0)

        val placeables =
            measurables.mapIndexed { index, measurable ->
                val placement = placements.getOrNull(index)
                if (placement == null) {
                    measurable.measure(Constraints.fixed(0, 0))
                } else {
                    measurable.measure(
                        Constraints.fixed(
                            cellWidth * placement.width + columnGap * (placement.width - 1),
                            cellHeight * placement.height + rowGap * (placement.height - 1),
                        )
                    )
                }
            }
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                val placement = placements.getOrNull(index) ?: return@forEachIndexed
                // placeRelative mirrors the columns in right-to-left layouts
                placeable.placeRelative(
                    x = placement.column * (cellWidth + columnGap),
                    y = placement.row * (cellHeight + rowGap),
                )
            }
        }
    }
}
