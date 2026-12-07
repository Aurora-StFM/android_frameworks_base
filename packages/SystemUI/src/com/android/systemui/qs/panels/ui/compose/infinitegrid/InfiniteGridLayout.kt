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

import com.android.systemui.somethingos.SomethingBluetoothCardRepository
import com.android.systemui.somethingos.LocalSomethingBluetoothCard
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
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
import com.android.systemui.somethingos.SomethingQsGrid
import com.android.systemui.somethingos.SomethingQsLayoutRepository
import com.android.systemui.somethingos.SomethingQsPiece
import com.android.systemui.somethingos.SomethingTileSize
import com.android.systemui.somethingos.somethingDefaultSliderIndex
import com.android.systemui.somethingos.somethingPieces
import com.android.systemui.somethingos.somethingPlace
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
    // SomethingOS: card sizes and slider positions
    private val somethingQsLayoutRepository: SomethingQsLayoutRepository,
    // SomethingOS: devices for the 2x2 Bluetooth card
    private val somethingBluetoothCardRepository: SomethingBluetoothCardRepository,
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
        val somethingSliders = LocalSomethingQsSliders.current
        val columnSpacing = dimensionResource(R.dimen.qs_tile_margin_horizontal)
        val rowSpacing = dimensionResource(R.dimen.qs_tile_margin_vertical)

        @Composable
        fun GridTile(
            tileIndex: Int,
            tileColumn: Int,
            first: Boolean,
            last: Boolean,
            cardHeight: Dp? = null,
        ) {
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
                    cardHeight = cardHeight,
                )
            }
        }

        if (columns >= 4) {
            // SomethingOS: NothingOS's free-form grid (see SomethingQsLayout): 1x1, 2x1 and 2x2
            // tiles and the two 1x2 sliders, each in the first free space it fits, in order.
            // Without sliders (Combined panels, where brightness is a bar under the tiles) the
            // same layout without them.
            val layout by somethingQsLayoutRepository.layout.collectAsStateWithLifecycle()
            val tileSizes =
                sizedTiles.map {
                    when {
                        it.width == 1 -> SomethingTileSize.Small
                        it.tile.spec.spec in layout.cards -> SomethingTileSize.Card
                        else -> SomethingTileSize.Wide
                    }
                }
            val defaultSliderIndex = somethingDefaultSliderIndex(tileSizes, columns)
            val pieces =
                somethingPieces(
                    tileCount = sizedTiles.size,
                    volumeIndex =
                        if (somethingSliders == null) SomethingQsPiece.SLIDER_HIDDEN
                        else layout.volumeIndex.orDefaultSliderIndex(defaultSliderIndex),
                    brightnessIndex =
                        if (somethingSliders == null) SomethingQsPiece.SLIDER_HIDDEN
                        else layout.brightnessIndex.orDefaultSliderIndex(defaultSliderIndex),
                    brightnessFirst = layout.brightnessFirst,
                )
            val sizes =
                pieces.map {
                    when (it) {
                        is SomethingQsPiece.Tile -> tileSizes[it.index]
                        is SomethingQsPiece.Slider -> SomethingTileSize.Tall
                    }
                }
            val placements = somethingPlace(sizes, columns)
            val tileHeight = CommonTileDefaults.TileHeight
            CompositionLocalProvider(
                LocalSomethingBluetoothCard provides somethingBluetoothCardRepository
            ) {
                SomethingQsGrid(
                    placements = placements,
                    columns = columns,
                    columnSpacing = columnSpacing,
                    rowSpacing = rowSpacing,
                    // SomethingOS: square cells (rowHeight = column width), so small tiles are circles
                    modifier = modifier,
                ) {
                    pieces.forEachIndexed { i, piece ->
                        val placement = placements[i]
                        key(piece.gridKey(sizedTiles)) {
                            Box(propagateMinConstraints = true) {
                                when (piece) {
                                    is SomethingQsPiece.Tile ->
                                        GridTile(
                                            tileIndex = piece.index,
                                            tileColumn = placement.column,
                                            first = placement.column == 0,
                                            last = placement.column + placement.width == columns,
                                            cardHeight =
                                                if (sizes[i] == SomethingTileSize.Card) {
                                                    tileHeight * 2 + rowSpacing
                                                } else {
                                                    null
                                                },
                                        )
                                    is SomethingQsPiece.Slider ->
                                        if (piece.slider == SomethingQsPiece.MEDIA_VOLUME) {
                                            somethingSliders?.mediaVolume?.invoke(
                                                Modifier.fillMaxSize()
                                            )
                                        } else {
                                            somethingSliders?.brightness?.invoke(
                                                Modifier.fillMaxSize()
                                            )
                                        }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val spans by
                remember(sizedTiles) { derivedStateOf { sizedTiles.fastMap { it.width } } }
            VerticalSpannedGrid(
                columns = columns,
                columnSpacing = columnSpacing,
                rowSpacing = rowSpacing,
                spans = spans,
                keys = { sizedTiles[it].tile.spec },
                modifier = modifier,
            ) { spanIndex, column, isFirstInColumn, isLastInColumn ->
                GridTile(spanIndex, column, isFirstInColumn, isLastInColumn)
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
                    // SomethingOS: cards and slider positions back to default too
                    somethingQsLayoutRepository.reset()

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
        // SomethingOS: NothingOS's free-form edit mode when Quick Settings has the sliders
        val withSliders = LocalSomethingQsSliders.current != null
        val listState =
            remember(columns, largeTilesSpan) {
                EditTileListState(
                    currentTiles,
                    largeTiles,
                    columns = columns,
                    largeTilesSpan = largeTilesSpan,
                )
            }
        LaunchedEffect(currentTiles, largeTiles) { listState.updateTiles(currentTiles, largeTiles) }

        val onEditAction: (EditAction) -> Unit = { action ->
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

        if (withSliders && columns >= 4) {
            // SomethingOS: NothingOS's edit mode on the free-form grid (see SomethingQsLayout)
            val somethingLayout by somethingQsLayoutRepository.layout.collectAsStateWithLifecycle()
            SomethingFreeFormEditGrid(
                listState = listState,
                allTiles = tiles,
                largeTiles = largeTiles,
                columns = columns,
                layout = somethingLayout,
                modifier = modifier,
                onStopEditing = onStopEditing,
                onEditAction = onEditAction,
                onSetCard = { spec, isCard -> somethingQsLayoutRepository.setCard(spec.spec, isCard) },
                onSetSliderIndex = somethingQsLayoutRepository::setSliderIndex,
                onSetSliderPositions = somethingQsLayoutRepository::setSliderPositions,
            )
        } else {
            // SomethingOS: NothingOS-style edit mode (was DefaultEditTileGrid)
            SomethingEditTileGrid(
                listState = listState,
                allTiles = tiles,
                modifier = modifier,
                scrollState = scrollState,
                onStopEditing = onStopEditing,
                onEditAction = onEditAction,
            )
        }
    }
}

// SomethingOS: a stable key for each piece of the grid
private fun SomethingQsPiece.gridKey(sizedTiles: List<SizedTileImpl<TileViewModel>>): Any =
    when (this) {
        is SomethingQsPiece.Tile -> sizedTiles[index].tile.spec
        is SomethingQsPiece.Slider -> "somethingos_slider_$slider"
    }

// SomethingOS: a saved slider index, or the default position if it hasn't been moved
// (a removed slider stays negative, so it's left out)
internal fun Int.orDefaultSliderIndex(default: Int): Int =
    if (this == SomethingQsPiece.SLIDER_DEFAULT) default else this
