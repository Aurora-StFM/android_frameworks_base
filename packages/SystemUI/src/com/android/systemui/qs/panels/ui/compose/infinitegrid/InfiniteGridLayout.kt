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

package com.android.systemui.qs.panels.ui.compose.infinitegrid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.util.fastMap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.animation.scene.ContentScope
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.grid.ui.compose.VerticalSpannedGrid
import com.android.systemui.haptics.msdl.qs.TileHapticsViewModel
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.qs.panels.shared.model.SizedTileImpl
import com.android.systemui.qs.panels.ui.compose.EditTileListState
import com.android.systemui.qs.panels.ui.compose.PaginatableGridLayout
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.compose.bounceableInfo
import com.android.systemui.qs.panels.ui.viewmodel.BounceableTileViewModel
import com.android.systemui.qs.panels.ui.viewmodel.DetailsViewModel
import com.android.systemui.qs.panels.ui.viewmodel.EditTileViewModel
import com.android.systemui.qs.panels.ui.viewmodel.IconTilesViewModel
import com.android.systemui.qs.panels.ui.viewmodel.InfiniteGridViewModel
import com.android.systemui.qs.panels.ui.viewmodel.TextFeedbackContentViewModel
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.pipeline.shared.TileSpec
import com.android.systemui.qs.shared.ui.QuickSettings.Elements.toElementKey
import com.android.systemui.res.R
import com.android.systemui.somethingos.LocalSomethingQsSliders
import com.android.systemui.shade.shared.flag.DualShadeFlag
import javax.inject.Inject
import kotlinx.coroutines.launch

@SysUISingleton
class InfiniteGridLayout
@Inject
constructor(
    private val detailsViewModel: DetailsViewModel,
    private val iconTilesViewModel: IconTilesViewModel,
    override val viewModelFactory: InfiniteGridViewModel.Factory,
    private val textFeedbackContentViewModelFactory: TextFeedbackContentViewModel.Factory,
    private val tileHapticsViewModelFactory: TileHapticsViewModel.Factory,
) : PaginatableGridLayout {

    @Composable
    override fun ContentScope.TileGrid(
        tiles: List<TileViewModel>,
        modifier: Modifier,
        listening: () -> Boolean,
        enableRevealEffect: Boolean,
    ) {
        val viewModel =
            rememberViewModel(traceName = "InfiniteGridLayout.TileGrid") {
                viewModelFactory.create()
            }

        val context = LocalContext.current
        val textFeedbackViewModel =
            rememberViewModel(traceName = "InfiniteGridLayout.TileGrid", key = context) {
                textFeedbackContentViewModelFactory.create(context)
            }

        val columns = viewModel.columnsWithMediaViewModel.columns
        val largeTilesSpan = viewModel.columnsWithMediaViewModel.largeSpan
        val largeTiles by viewModel.iconTilesViewModel.largeTilesState
        // Tiles or largeTiles may be updated while this is composed, so listen to any changes
        val sizedTiles =
            remember(tiles, largeTiles, largeTilesSpan) {
                tiles.map {
                    SizedTileImpl(it, if (largeTiles.contains(it.spec)) largeTilesSpan else 1)
                }
            }
        val squishiness by viewModel.squishinessViewModel.squishiness.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()

        val bounceables =
            remember(sizedTiles) { List(sizedTiles.size) { BounceableTileViewModel() } }
        // SomethingOS: NothingOS's tall media volume and brightness sliders, in a block with the
        // first four small tiles (when Quick Settings provides them).
        val somethingSliders = LocalSomethingQsSliders.current
        val columnSpacing = dimensionResource(R.dimen.qs_tile_margin_horizontal)
        val rowSpacing = dimensionResource(R.dimen.qs_tile_margin_vertical)
        val items =
            remember(sizedTiles, columns, somethingSliders != null) {
                if (somethingSliders != null) somethingGridItems(sizedTiles.map { it.width }, columns)
                else sizedTiles.indices.map { SomethingGridItem(listOf(it), it, sizedTiles[it].width) }
            }
        val spans by remember(items) { derivedStateOf { items.fastMap { it.span } } }
        VerticalSpannedGrid(
            columns = columns,
            columnSpacing = columnSpacing,
            rowSpacing = rowSpacing,
            spans = spans,
            keys = { items[it].key(sizedTiles) },
            modifier = modifier,
        ) { spanIndex, column, isFirstInColumn, isLastInColumn ->
            val item = items[spanIndex]
            @Composable
            fun GridTile(tileIndex: Int, tileColumn: Int, first: Boolean, last: Boolean) {
                val it = sizedTiles[tileIndex]
                Element(it.tile.spec.toElementKey(), Modifier) {
                    Tile(
                        tile = it.tile,
                        iconOnly = iconTilesViewModel.isIconTile(it.tile.spec),
                        squishiness = { squishiness },
                        tileHapticsViewModelFactory = tileHapticsViewModelFactory,
                        coroutineScope = scope,
                        bounceableInfo =
                            bounceables.bounceableInfo(
                                it,
                                index = tileIndex,
                                column = tileColumn,
                                columns = columns,
                                isFirstInRow = first,
                                isLastInRow = last,
                            ),
                        detailsViewModel = detailsViewModel,
                        isVisible = listening,
                        requestToggleTextFeedback = textFeedbackViewModel::requestShowFeedback,
                        enableRevealEffect = enableRevealEffect,
                    )
                }
            }

            if (item.isSliderBlock && somethingSliders != null) {
                // 2x2 small tiles, then the two sliders, each one column wide and two rows tall.
                val tileIndices = item.tileIndices
                Row(
                    horizontalArrangement = Arrangement.spacedBy(columnSpacing),
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(CommonTileDefaults.TileHeight * 2 + rowSpacing),
                ) {
                    for (blockColumn in 0 until 2) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(rowSpacing),
                            modifier = Modifier.weight(1f),
                        ) {
                            for (blockRow in 0 until 2) {
                                val tileIndex = tileIndices.getOrNull(blockRow * 2 + blockColumn)
                                Box(Modifier.fillMaxWidth().height(CommonTileDefaults.TileHeight)) {
                                    if (tileIndex != null) {
                                        GridTile(tileIndex, blockColumn, blockColumn == 0, false)
                                    }
                                }
                            }
                        }
                    }
                    somethingSliders.mediaVolume(Modifier.weight(1f).fillMaxHeight())
                    somethingSliders.brightness(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                GridTile(item.tileIndices[0], column, isFirstInColumn, isLastInColumn)
            }
        }

        TileListener(tiles, listening)
    }

    @Composable
    override fun EditTileGrid(
        tiles: List<EditTileViewModel>,
        modifier: Modifier,
        onAddTile: (TileSpec, Int) -> Unit,
        onRemoveTile: (TileSpec) -> Unit,
        onSetTiles: (List<TileSpec>) -> Unit,
        onStopEditing: () -> Unit,
    ) {
        val viewModel =
            rememberViewModel(traceName = "InfiniteGridLayout.EditTileGrid") {
                viewModelFactory.create()
            }
        val columnsViewModel =
            rememberViewModel(traceName = "InfiniteGridLayout.EditTileGrid") {
                viewModel.columnsWithMediaViewModelFactory.createWithoutMediaTracking()
            }
        val snapshotViewModel =
            rememberViewModel("InfiniteGridLayout.EditTileGrid") {
                viewModel.snapshotViewModelFactory.create()
            }
        val topBarActionsViewModel =
            rememberViewModel("InfiniteGridLayout.EditTileGrid") {
                viewModel.editTopBarActionsViewModelFactory.create()
            }
        val scrollState = rememberScrollState()
        val coroutineScope = rememberCoroutineScope()
        val dialogDelegate =
            rememberViewModel("InfiniteGridLayout.EditTileGrid") {
                viewModel.resetDialogDelegateFactory.create {
                    // Clear the stack of snapshots on reset
                    snapshotViewModel.clearStack()

                    // Automatically scroll to the top on reset
                    coroutineScope.launch { scrollState.animateScrollTo(0) }
                }
            }
        val showDualShadeSetting =
            DualShadeFlag.isEnabled &&
                LocalResources.current.getBoolean(
                    com.android.settingslib.R.bool.config_useDualShadeSetting
                )
        val actions =
            remember(topBarActionsViewModel, showDualShadeSetting) {
                topBarActionsViewModel.actions(showDualShadeSetting).toMutableStateList()
            }
        val columns = columnsViewModel.columns
        val largeTilesSpan = columnsViewModel.largeSpan
        val largeTiles by viewModel.iconTilesViewModel.largeTilesState

        val currentTiles by rememberUpdatedState(tiles.filter { it.isCurrent })
        // SomethingOS: keep the tall sliders' place in edit mode when Quick Settings has them
        val withSliders = LocalSomethingQsSliders.current != null
        val listState =
            remember(columns, largeTilesSpan, withSliders) {
                EditTileListState(
                    currentTiles,
                    largeTiles,
                    columns = columns,
                    largeTilesSpan = largeTilesSpan,
                    withSliders = withSliders,
                )
            }
        LaunchedEffect(currentTiles, largeTiles) { listState.updateTiles(currentTiles, largeTiles) }

        // SomethingOS: NothingOS-style edit mode (was DefaultEditTileGrid)
        SomethingEditTileGrid(
            listState = listState,
            allTiles = tiles,
            modifier = modifier,
            scrollState = scrollState,
            onStopEditing = onStopEditing,
        ) { action ->
            // Opening the dialog doesn't require a snapshot
            if (action != EditAction.ResetGrid) {
                snapshotViewModel.takeSnapshot(currentTiles.map { it.tileSpec }, largeTiles)
            }

            when (action) {
                is EditAction.AddTile -> {
                    onAddTile(action.tileSpec, listState.tileSpecs().size)
                }
                is EditAction.InsertTile -> {
                    onAddTile(action.tileSpec, action.position)
                }
                is EditAction.RemoveTile -> {
                    onRemoveTile(action.tileSpec)
                }
                EditAction.ResetGrid -> {
                    dialogDelegate.showDialog()
                }
                is EditAction.ResizeTile -> {
                    iconTilesViewModel.resize(action.tileSpec, action.toIcon)
                }
                is EditAction.SetTiles -> {
                    onSetTiles(action.tileSpecs)
                }
            }
        }
    }
}

// SomethingOS: grid items for the slider block. An item is a single tile, or the block (span of
// four columns) made of up to four small tiles plus the sliders.
private data class SomethingGridItem(
    val tileIndices: List<Int>,
    val firstTileIndex: Int,
    val span: Int,
    val isSliderBlock: Boolean = false,
) {
    fun key(sizedTiles: List<SizedTileImpl<TileViewModel>>): Any =
        if (isSliderBlock) "somethingos_slider_block" else sizedTiles[firstTileIndex].tile.spec
}

/**
 * Groups the tiles for the grid: the first four small tiles that start a row become a block
 * with the sliders. If there's no such run, the block goes at the end with whatever small tiles
 * are left over at the end of the list (possibly none).
 */
private fun somethingGridItems(widths: List<Int>, columns: Int): List<SomethingGridItem> {
    val blockSpan = minOf(4, columns)
    val items = mutableListOf<SomethingGridItem>()
    var column = 0
    var index = 0
    var blockPlaced = false
    while (index < widths.size) {
        val width = widths[index]
        if (!blockPlaced && column == 0 && index + 3 < widths.size &&
                (0..3).all { widths[index + it] == 1 }) {
            items += SomethingGridItem((index..index + 3).toList(), index, blockSpan, true)
            blockPlaced = true
            column = blockSpan % columns
            index += 4
            continue
        }
        if (column + width > columns) column = 0
        items += SomethingGridItem(listOf(index), index, width)
        column = (column + width) % columns
        index++
    }
    if (!blockPlaced) {
        items += SomethingGridItem(emptyList(), -1, blockSpan, true)
    }
    return items
}
