/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.qs.panels.ui.model

import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.runtime.Immutable
import com.android.systemui.qs.panels.shared.model.SizedTile
import com.android.systemui.qs.panels.shared.model.splitInRowsSequence
import com.android.systemui.qs.panels.ui.viewmodel.EditTileViewModel
import com.android.systemui.qs.shared.model.CategoryAndName

/** Represents an item from a grid associated with a row and a span */
sealed interface GridCell {
    val row: Int
    val span: GridItemSpan
}

/**
 * Represents a [EditTileViewModel] from a grid associated with a tile format and the row and column
 * it's positioned at
 */
@Immutable
data class TileGridCell(
    override val tile: EditTileViewModel,
    override val row: Int,
    override val width: Int,
    override val span: GridItemSpan = GridItemSpan(width),
    val column: Int,
) : GridCell, SizedTile<EditTileViewModel>, CategoryAndName by tile {
    val key: String = "${tile.tileSpec.spec}-$row"

    constructor(
        sizedTile: SizedTile<EditTileViewModel>,
        row: Int,
        column: Int,
    ) : this(tile = sizedTile.tile, row = row, column = column, width = sizedTile.width)
}

/** Represents an empty space used to fill incomplete rows. Will always display as a 1x1 tile */
@Immutable
data class SpacerGridCell(
    override val row: Int,
    override val span: GridItemSpan = GridItemSpan(1),
) : GridCell

/**
 * Generates a list of [GridCell] from a list of [SizedTile]
 *
 * Builds rows based on the tiles' widths, and fill each hole with a [SpacerGridCell]
 *
 * @param startingRow The row index the grid is built from, used in cases where only end rows need
 *   to be regenerated
 */
fun List<SizedTile<EditTileViewModel>>.toGridCells(
    columns: Int,
    startingRow: Int = 0,
): List<GridCell> {
    return splitInRowsSequence(this, columns)
        .flatMapIndexed { rowIndex, sizedTiles ->
            val correctedRowIndex = rowIndex + startingRow
            var column = 0
            val row: List<GridCell> =
                sizedTiles.map {
                    TileGridCell(it, correctedRowIndex, column).also { cell ->
                        column += cell.width
                    }
                }

            // Fill the incomplete rows with spacers
            val numSpacers = columns - sizedTiles.sumOf { it.width }
            row.toMutableList().apply {
                repeat(numSpacers) { add(SpacerGridCell(correctedRowIndex)) }
            }
        }
        .toList()
}

// SomethingOS: NothingOS's tall media volume and brightness sliders in the edit grid.

/**
 * One cell of a tall slider: each slider is one column wide and two rows tall, so it takes a cell
 * in two consecutive rows. The top cell draws the whole slider; the bottom one is empty.
 *
 * @param slider 0 for media volume, 1 for brightness
 */
@Immutable
data class SomethingSliderCell(
    override val row: Int,
    val slider: Int,
    val isTop: Boolean,
    override val span: GridItemSpan = GridItemSpan(1),
) : GridCell

/**
 * Like [toGridCells], with the slider block placed as in Quick Settings (see InfiniteGridLayout):
 * the first four small tiles that start a row go into two rows of two, with the media volume and
 * brightness sliders in the next two columns of both rows. Without such a run, the block goes at
 * the end. Falls back to [toGridCells] if there are fewer than four columns.
 */
fun List<SizedTile<EditTileViewModel>>.somethingToGridCellsWithSliders(
    columns: Int
): List<GridCell> {
    if (columns < 4) return toGridCells(columns)
    val cells = mutableListOf<GridCell>()
    var row = 0
    var column = 0
    fun endRow() {
        while (column < columns) {
            cells += SpacerGridCell(row)
            column++
        }
        row++
        column = 0
    }
    fun blockRows(tiles: List<SizedTile<EditTileViewModel>>?) {
        for (blockRow in 0..1) {
            for (blockColumn in 0..1) {
                val tile = tiles?.get(blockRow * 2 + blockColumn)
                cells += if (tile != null) TileGridCell(tile, row, blockColumn) else SpacerGridCell(row)
            }
            cells += SomethingSliderCell(row, slider = 0, isTop = blockRow == 0)
            cells += SomethingSliderCell(row, slider = 1, isTop = blockRow == 0)
            column = 4
            endRow()
        }
    }

    var index = 0
    var blockPlaced = false
    while (index < size) {
        if (!blockPlaced && column == 0 && index + 3 < size &&
                (0..3).all { this[index + it].width == 1 }) {
            blockRows(subList(index, index + 4))
            blockPlaced = true
            index += 4
            continue
        }
        val width = this[index].width
        if (column + width > columns) endRow()
        cells += TileGridCell(this[index], row, column)
        column += width
        index++
        if (column == columns) {
            row++
            column = 0
        }
    }
    if (column > 0) endRow()
    if (!blockPlaced) blockRows(null)
    return cells
}
