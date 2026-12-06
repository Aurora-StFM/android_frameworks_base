/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

/**
 * NothingOS's Quick Settings grid: a free-form grid of pieces in a fixed order, each with a size,
 * placed like CSS grid's (sparse) auto-placement: each piece goes into the first free space it
 * fits, scanning left to right and top to bottom from just after the previous piece.
 *
 * Pieces are the tiles (1x1 circle, 2x1 pill or 2x2 card, cycled in that order by the resize
 * button in edit mode; the ringer tile only switches between 1x1 and 2x1) and the media volume
 * and brightness sliders (1x2, fixed).
 */
enum class SomethingTileSize(val width: Int, val height: Int) {
    Small(1, 1),
    Wide(2, 1),
    Card(2, 2),
    Tall(1, 2);

    /** The next size for the resize button: small -> wide -> card -> small. */
    fun next(canBeCard: Boolean): SomethingTileSize =
        when (this) {
            Small -> Wide
            Wide -> if (canBeCard) Card else Small
            Card -> Small
            Tall -> Tall
        }
}

/** Where a piece is placed, in grid cells. */
data class SomethingPlacement(val column: Int, val row: Int, val width: Int, val height: Int)

/** Places pieces of the given [sizes] in a grid of [columns] columns, in order. */
fun somethingPlace(sizes: List<SomethingTileSize>, columns: Int): List<SomethingPlacement> {
    val occupied = mutableListOf<BooleanArray>()
    fun isFree(row: Int, column: Int) = row >= occupied.size || !occupied[row][column]
    fun fits(row: Int, column: Int, width: Int, height: Int): Boolean {
        for (r in row until row + height) {
            for (c in column until column + width) {
                if (!isFree(r, c)) return false
            }
        }
        return true
    }
    fun occupy(row: Int, column: Int, width: Int, height: Int) {
        while (occupied.size < row + height) occupied += BooleanArray(columns)
        for (r in row until row + height) {
            for (c in column until column + width) occupied[r][c] = true
        }
    }

    var cursorRow = 0
    var cursorColumn = 0
    return sizes.map { size ->
        val width = size.width.coerceAtMost(columns)
        val height = size.height
        var row = cursorRow
        var column = cursorColumn
        while (true) {
            if (column + width > columns) {
                row++
                column = 0
                continue
            }
            if (fits(row, column, width, height)) break
            column++
        }
        occupy(row, column, width, height)
        cursorRow = row
        cursorColumn = column + width
        SomethingPlacement(column, row, width, height)
    }
}

/** Number of rows used by [placements]. */
fun List<SomethingPlacement>.rowCount(): Int = maxOfOrNull { it.row + it.height } ?: 0

/** A piece of the grid: a tile (by its index in the tile list) or one of the two sliders. */
sealed interface SomethingQsPiece {
    data class Tile(val index: Int) : SomethingQsPiece

    data class Slider(val slider: Int) : SomethingQsPiece

    companion object {
        const val MEDIA_VOLUME = 0
        const val BRIGHTNESS = 1

        /** Slider index: not moved yet, use the default position. */
        const val SLIDER_DEFAULT = -1
        /** Slider index: removed in edit mode. */
        const val SLIDER_HIDDEN = -2
    }
}

/**
 * The pieces in order: the tiles, with each slider inserted before the tile at its saved index,
 * or at the end if its index is past the last tile. When both sliders have the same index, volume
 * comes first unless [brightnessFirst].
 */
fun somethingPieces(
    tileCount: Int,
    volumeIndex: Int,
    brightnessIndex: Int,
    brightnessFirst: Boolean = false,
): List<SomethingQsPiece> {
    val pieces = mutableListOf<SomethingQsPiece>()
    val volume = SomethingQsPiece.MEDIA_VOLUME to volumeIndex
    val brightness = SomethingQsPiece.BRIGHTNESS to brightnessIndex
    val sliders =
        (if (brightnessFirst) listOf(brightness, volume) else listOf(volume, brightness)).filter {
            it.second >= 0
        }
    for (index in 0..tileCount) {
        sliders.filter { it.second == index || (index == tileCount && it.second > tileCount) }
            .forEach { pieces += SomethingQsPiece.Slider(it.first) }
        if (index < tileCount) pieces += SomethingQsPiece.Tile(index)
    }
    return pieces
}

/**
 * Where the sliders go when the user hasn't moved them: beside the first four small tiles that
 * start a row, as NothingOS does by default (two small tiles, then the two sliders, so the next
 * two small tiles go under the first two). The returned index is used for both sliders.
 */
fun somethingDefaultSliderIndex(sizes: List<SomethingTileSize>, columns: Int): Int {
    if (columns < 4) return sizes.size
    val placements = somethingPlace(sizes, columns)
    for (i in 0..sizes.size - 4) {
        if (placements[i].column == 0 && (0..3).all { sizes[i + it] == SomethingTileSize.Small }) {
            return i + 2
        }
    }
    return sizes.size
}
