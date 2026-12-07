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

@file:OptIn(ExperimentalFoundationApi::class)

package com.android.systemui.qs.panels.ui.compose.infinitegrid

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.clipScrollableContainer
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.fastMap
import androidx.compose.ui.zIndex
import com.android.compose.gesture.effect.rememberOffsetOverscrollEffectFactory
import com.android.compose.modifiers.height
import com.android.compose.modifiers.thenIf
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.load
import com.android.systemui.common.ui.icons.Undo
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.qs.panels.shared.model.SizedTileImpl
import com.android.systemui.qs.panels.ui.compose.DragAndDropState
import com.android.systemui.qs.panels.ui.compose.DragType
import com.android.systemui.qs.panels.ui.compose.EditTileListState
import com.android.systemui.qs.panels.ui.compose.EditTileListState.Companion.INVALID_INDEX
import com.android.systemui.qs.panels.ui.compose.dragAndDropRemoveZone
import com.android.systemui.qs.panels.ui.compose.dragAndDropTileList
import com.android.systemui.qs.panels.ui.compose.dragAndDropTileSource
import com.android.systemui.qs.panels.ui.compose.infinitegrid.CommonTileDefaults.InactiveTileCornerRadius
import com.android.systemui.qs.panels.ui.compose.infinitegrid.CommonTileDefaults.TileArrangementPadding
import com.android.systemui.qs.panels.ui.compose.infinitegrid.CommonTileDefaults.TileHeight
import com.android.systemui.qs.panels.ui.compose.infinitegrid.CommonTileDefaults.ToggleTargetSize
import com.android.systemui.qs.panels.ui.compose.infinitegrid.EditModeTileDefaults.AUTO_SCROLL_DISTANCE
import com.android.systemui.qs.panels.ui.compose.infinitegrid.EditModeTileDefaults.AUTO_SCROLL_SPEED
import com.android.systemui.qs.panels.ui.compose.infinitegrid.EditModeTileDefaults.AUTO_SELECT_DEBOUNCE_MILLIS
import com.android.systemui.qs.panels.ui.compose.infinitegrid.EditModeTileDefaults.AVAILABLE_TILES_GRID_ALPHA
import com.android.systemui.qs.panels.ui.compose.infinitegrid.EditModeTileDefaults.AvailableTilesGridMinHeight
import com.android.systemui.qs.panels.ui.compose.infinitegrid.EditModeTileDefaults.CurrentTilesGridPadding
import com.android.systemui.qs.panels.ui.compose.infinitegrid.EditModeTileDefaults.GridBackgroundCornerRadius
import com.android.systemui.qs.panels.ui.compose.infinitegrid.EditModeTileDefaults.TilePlacementSpec
import com.android.systemui.qs.panels.ui.compose.selection.InteractiveTileContainer
import com.android.systemui.qs.panels.ui.compose.selection.MutableSelectionState
import com.android.systemui.qs.panels.ui.compose.selection.QSDragAnchorsData
import com.android.systemui.qs.panels.ui.compose.selection.ResizingState
import com.android.systemui.qs.panels.ui.compose.selection.ResizingState.ResizeOperation
import com.android.systemui.qs.panels.ui.compose.selection.ResizingState.ResizeOperation.FinalResizeOperation
import com.android.systemui.qs.panels.ui.compose.selection.ResizingState.ResizeOperation.TemporaryResizeOperation
import com.android.systemui.qs.panels.ui.compose.selection.StaticTileBadge
import com.android.systemui.qs.panels.ui.compose.selection.TileState
import com.android.systemui.qs.panels.ui.compose.selection.rememberResizingState
import com.android.systemui.qs.panels.ui.compose.selection.rememberSelectionState
import com.android.systemui.qs.panels.ui.compose.selection.selectableTile
import com.android.systemui.qs.panels.ui.model.GridCell
import com.android.systemui.qs.panels.ui.model.SpacerGridCell
import com.android.systemui.qs.panels.ui.model.TileGridCell
import com.android.systemui.qs.panels.ui.viewmodel.EditTileViewModel
import com.android.systemui.qs.panels.ui.viewmodel.EditTileViewModelConstants.APP_ICON_INLINE_CONTENT_ID
import com.android.systemui.qs.panels.ui.viewmodel.EditTopBarActionViewModel
import com.android.systemui.qs.panels.ui.viewmodel.InfiniteGridSnapshotViewModel
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.pipeline.shared.TileSpec
import com.android.systemui.qs.shared.model.TileCategory
import com.android.systemui.qs.shared.model.groupAndSort
import com.android.systemui.qs.ui.compose.borderOnFocus
import com.android.systemui.res.R
import com.android.systemui.somethingos.LocalSomethingLiveTiles
import com.android.systemui.somethingos.LocalSomethingQsSliders
import com.android.systemui.somethingos.SomethingPlacement
import com.android.systemui.somethingos.SomethingQsLayoutModel
import com.android.systemui.somethingos.SomethingQsPiece
import com.android.systemui.somethingos.SomethingQsSliderContent
import com.android.systemui.somethingos.SomethingTileSize
import com.android.systemui.somethingos.rowCount
import com.android.systemui.somethingos.somethingDefaultSliderIndex
import com.android.systemui.somethingos.somethingPieces
import com.android.systemui.somethingos.somethingPlace
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

object TileType

sealed interface EditAction {
    data class AddTile(val tileSpec: TileSpec) : EditAction

    data class InsertTile(val tileSpec: TileSpec, val position: Int) : EditAction

    data class RemoveTile(val tileSpec: TileSpec) : EditAction

    data class SetTiles(val tileSpecs: List<TileSpec>) : EditAction

    data class ResizeTile(val tileSpec: TileSpec, val toIcon: Boolean) : EditAction

    data object ResetGrid : EditAction
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DefaultEditTileGrid(
    listState: EditTileListState,
    allTiles: List<EditTileViewModel>,
    snapshotViewModel: InfiniteGridSnapshotViewModel,
    topBarActions: SnapshotStateList<EditTopBarActionViewModel>,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    onStopEditing: () -> Unit = {},
    onEditAction: (EditAction) -> Unit = {},
) {
    val selectionState = rememberSelectionState()

    AutoSelectTiles(listState, selectionState)

    LaunchedEffect(selectionState.placementEvent) {
        selectionState.placementEvent?.let { event ->
            listState
                .targetIndexForPlacement(event)
                .takeIf { it != INVALID_INDEX }
                ?.let { onEditAction(EditAction.InsertTile(event.movingSpec, it)) }
        }
    }

    val undoAction: @Composable RowScope.() -> Unit = {
        AnimatedVisibility(snapshotViewModel.canUndo, enter = fadeIn(), exit = fadeOut()) {
            IconButton(
                enabled = snapshotViewModel.canUndo,
                onClick = snapshotViewModel::undo,
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor = LocalAndroidColorScheme.current.surfaceEffect1,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            ) {
                Icon(
                    Undo,
                    contentDescription = stringResource(id = com.android.internal.R.string.undo),
                )
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    // Using current and available tiles to avoid the remove button's state rapidly toggling off and
    // on when adding a new tile
    val isTileRemovable: (TileSpec) -> Boolean by rememberUpdatedState { spec ->
        allTiles.find { it.tileSpec == spec }?.isRemovable ?: false
    }
    Scaffold(
        modifier =
            modifier
                .consumeWindowInsets(WindowInsets.displayCutout)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .sysuiResTag(EDIT_MODE_ROOT_TEST_TAG),
        containerColor = Color.Transparent,
        topBar = {
            EditModeExpandableTopBar(
                onStopEditing = onStopEditing,
                subtitle = { expanded: Boolean ->
                    if (expanded) {
                        TopBarSubtitle(
                            listState,
                            selectionState,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                modifier = Modifier.statusBarsPadding(),
                scrollBehavior = scrollBehavior,
                collapsibleActions = topBarActions,
                actions = {
                    undoAction()

                    RemoveButton(
                        enabled = selectionState.selection?.let { isTileRemovable(it) } ?: false
                    ) {
                        selectionState.selection?.let { currentSelection ->
                            // Auto-select an adjacent tile when removing the selection,
                            // prioritizing the next tile and falling back to the previous tile
                            listState
                                .findNeighboringTile(currentSelection)
                                ?.let(selectionState::select)
                            onEditAction(EditAction.RemoveTile(currentSelection))
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        CompositionLocalProvider(
            LocalOverscrollFactory provides rememberOffsetOverscrollEffectFactory()
        ) {
            AutoScrollGrid(listState, scrollState, innerPadding)

            LaunchedEffect(listState.dragType) {
                // Only scroll to the top when adding a new tile, not when reordering existing ones
                if (listState.dragInProgress && listState.dragType == DragType.Add) {
                    scrollState.animateScrollTo(0)
                }
            }

            NavBarInsetScrollZone {
                EditModeScrollableColumn(
                    listState = listState,
                    selectionState = selectionState,
                    innerPadding = innerPadding,
                    scrollState = scrollState,
                    onEditAction = onEditAction,
                ) {
                    Spacer(Modifier.height(16.dp))

                    CurrentTilesGrid(
                        listState = listState,
                        selectionState = selectionState,
                        onEditAction = onEditAction,
                    )

                    // Only show available tiles when a drag or placement isn't in progress, OR the
                    // drag is within the current tiles grid
                    AnimatedAvailableTilesGrid(
                        allTiles = allTiles,
                        listState = listState,
                        selectionState = selectionState,
                        onEditAction = onEditAction,
                        canLayoutTile = true,
                        showAvailableTiles =
                            !(listState.dragInProgress || selectionState.placementEnabled) ||
                                listState.dragType == DragType.Move,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditModeScrollableColumn(
    listState: EditTileListState,
    selectionState: MutableSelectionState,
    innerPadding: PaddingValues,
    scrollState: ScrollState,
    onEditAction: (EditAction) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        verticalArrangement = spacedBy(dimensionResource(id = R.dimen.qs_label_container_margin)),
        modifier =
            modifier
                .fillMaxSize()
                // Apply top padding before the scroll so the scrollable doesn't show under
                // the top bar
                .padding(top = innerPadding.calculateTopPadding())
                .clipScrollableContainer(Orientation.Vertical)
                .verticalScroll(scrollState)
                .dragAndDropRemoveZone(listState) { spec, removalEnabled ->
                    if (removalEnabled) {
                        // If removal is enabled, remove the tile
                        onEditAction(EditAction.RemoveTile(spec))
                    } else {
                        // Otherwise submit the new tile ordering
                        onEditAction(EditAction.SetTiles(listState.tileSpecs()))
                        selectionState.select(spec)
                    }
                },
    ) {
        content()

        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.systemBars))
    }
}

@Composable
private fun NavBarInsetScrollZone(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth()) {
        content()

        // Adding a scrollable box the size of the navigation bar at the bottom of the screen and
        // with a higher zIndex than the scrollable list of tiles.
        // This box intercepts scroll gestures in the navigation bar area without consuming them to
        // allow STL to handle them.
        Box(
            Modifier.align(Alignment.BottomCenter)
                .zIndex(2f)
                .fillMaxWidth()
                .windowInsetsBottomHeight(WindowInsets.navigationBars)
                .scrollable(rememberScrollableState { 0f }, orientation = Orientation.Vertical)
        )
    }
}

/**
 * Auto-selects the first tile when needed
 *
 * This automatically selects the first tile if there's no current selections OR the current
 * selection was removed from the grid.
 */
@Composable
private fun AutoSelectTiles(listState: EditTileListState, selectionState: MutableSelectionState) {
    val specs = listState.tileSpecs()
    val selection = selectionState.selection

    LaunchedEffect(listState.dragInProgress, selection, specs) {
        // Avoid changing the selection while a drag is in progress
        if (listState.dragInProgress) return@LaunchedEffect

        // Select the first tile if:
        // - Nothing is selected
        // - The selection was removed
        val selectFirstTile = selection == null || selection !in specs

        if (selectFirstTile) {
            // Debounce specs updates
            // We're delaying for a short moment to make sure we're selecting the first tile when
            // the grid is idle, in case we received multiple updates in rapid succession.
            // This would ideally be tied to the animation speed for correctness.
            delay(AUTO_SELECT_DEBOUNCE_MILLIS)
            specs.firstOrNull()?.let { firstSpec -> selectionState.select(firstSpec) }
        }
    }
}

@Composable
private fun AutoScrollGrid(
    listState: EditTileListState,
    scrollState: ScrollState,
    padding: PaddingValues,
) {
    val density = LocalDensity.current
    val (top, bottom) =
        remember(density) {
            with(density) {
                padding.calculateTopPadding().roundToPx() to
                    padding.calculateBottomPadding().roundToPx()
            }
        }
    val scrollTarget by
        remember(listState, scrollState, top, bottom) {
            derivedStateOf {
                val position = listState.draggedPosition
                if (position.isSpecified) {
                    // Return the scroll target needed based on the position of the drag movement,
                    // or null if we don't need to scroll
                    val y = position.y.roundToInt()
                    when {
                        y < AUTO_SCROLL_DISTANCE + top -> 0
                        y > scrollState.viewportSize - bottom - AUTO_SCROLL_DISTANCE ->
                            scrollState.maxValue
                        else -> null
                    }
                } else {
                    null
                }
            }
        }
    LaunchedEffect(scrollTarget) {
        scrollTarget?.let {
            // Change the duration of the animation based on the distance to maintain the
            // same scrolling speed
            val distance = abs(it - scrollState.value)
            scrollState.animateScrollTo(
                it,
                animationSpec =
                    tween(durationMillis = distance * AUTO_SCROLL_SPEED, easing = LinearEasing),
            )
        }
    }
}

private enum class EditModeHeaderState {
    Place,
    Idle,
}

@Composable
private fun rememberEditModeState(
    listState: EditTileListState,
    selectionState: MutableSelectionState,
): State<EditModeHeaderState> {
    val editGridHeaderState = remember { mutableStateOf(EditModeHeaderState.Idle) }
    LaunchedEffect(
        listState.dragInProgress,
        selectionState.selected,
        selectionState.placementEnabled,
    ) {
        editGridHeaderState.value =
            when {
                selectionState.placementEnabled -> EditModeHeaderState.Place
                else -> EditModeHeaderState.Idle
            }
    }

    return editGridHeaderState
}

@Composable
private fun TopBarSubtitle(
    listState: EditTileListState,
    selectionState: MutableSelectionState,
    modifier: Modifier = Modifier,
) {
    val editGridHeaderState by rememberEditModeState(listState, selectionState)

    AnimatedContent(
        targetState = editGridHeaderState,
        label = "EditModeTopBarSubtitle",
        modifier = modifier,
    ) { state ->
        val text =
            when (state) {
                EditModeHeaderState.Place -> stringResource(id = R.string.tap_to_position_tile)
                EditModeHeaderState.Idle -> stringResource(id = R.string.select_to_rearrange_tiles)
            }
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RemoveButton(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val enabledTransition = updateTransition(enabled, "QSEditModeRemoveButton")
    val backgroundColor by
        enabledTransition.animateColor(transitionSpec = { tween() }) {
            if (it) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = .1f)
            }
        }
    val contentColor by
        enabledTransition.animateColor(transitionSpec = { tween() }) {
            if (it) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
        }

    // Using a Box instead of a Button to animate the colors
    Box(
        modifier
            .drawBehind {
                drawRoundRect(
                    color = backgroundColor,
                    cornerRadius = CornerRadius(size.height / 2f),
                )
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(10.dp)
    ) {
        BasicText(
            text = stringResource(R.string.qs_customize_remove),
            color = { contentColor },
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun CurrentTilesGrid(
    listState: EditTileListState,
    selectionState: MutableSelectionState,
    onEditAction: (EditAction) -> Unit,
    // SomethingOS: NothingOS shows the tiles without a framed box
    framed: Boolean = true,
) {
    val currentListState by rememberUpdatedState(listState)
    val totalRows = listState.tiles.lastOrNull()?.row ?: 0
    val totalHeight by
        animateDpAsState(
            gridHeight(totalRows + 1, TileHeight, TileArrangementPadding, CurrentTilesGridPadding),
            label = "QSEditCurrentTilesGridHeight",
        )
    val gridState = rememberLazyGridState()
    var gridContentOffset by remember { mutableStateOf(Offset(0f, 0f)) }
    val coroutineScope = rememberCoroutineScope()

    val primaryColor = MaterialTheme.colorScheme.primary
    TileLazyGrid(
        state = gridState,
        columns = GridCells.Fixed(listState.columns),
        contentPadding = PaddingValues(CurrentTilesGridPadding),
        modifier =
            Modifier.fillMaxWidth()
                .height { totalHeight.roundToPx() }
                .thenIf(framed) {
                    Modifier.border(
                        width = 2.dp,
                        color = primaryColor,
                        shape = RoundedCornerShape(GridBackgroundCornerRadius),
                    )
                }
                .dragAndDropTileList(gridState, { gridContentOffset }, listState) { spec ->
                    onEditAction(EditAction.SetTiles(currentListState.tileSpecs()))
                    selectionState.select(spec)
                }
                .onGloballyPositioned { coordinates ->
                    gridContentOffset = coordinates.positionInRoot()
                }
                .thenIf(framed) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            primaryColor,
                            cornerRadius = CornerRadius(GridBackgroundCornerRadius.toPx()),
                            alpha = .15f,
                        )
                    }
                }
                .sysuiResTag(CURRENT_TILES_GRID_TEST_TAG),
    ) {
        EditTiles(
            listState = listState,
            selectionState = selectionState,
            gridState = gridState,
            coroutineScope = coroutineScope,
            onRemoveTile = { onEditAction(EditAction.RemoveTile(it)) },
        ) { resizingOperation ->
            when (resizingOperation) {
                is TemporaryResizeOperation -> {
                    currentListState.resizeTile(resizingOperation.spec, resizingOperation.toIcon)
                }
                is FinalResizeOperation -> {
                    with(resizingOperation) {
                        // Commit the new size of the tile IF the size changed. Do this check before
                        // a snapshot is taken to avoid saving an unnecessary snapshot
                        val isIcon = spec !in listState.largeTilesSpecs
                        if (isIcon != toIcon) {
                            onEditAction(EditAction.ResizeTile(spec, toIcon))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TileLazyGrid(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: LazyGridScope.() -> Unit,
) {
    LazyVerticalGrid(
        state = state,
        columns = columns,
        verticalArrangement = spacedBy(TileArrangementPadding),
        horizontalArrangement = spacedBy(TileArrangementPadding),
        contentPadding = contentPadding,
        userScrollEnabled = false,
        modifier = modifier,
        content = content,
    )
}

@Composable
private fun AnimatedAvailableTilesGrid(
    allTiles: List<EditTileViewModel>,
    listState: EditTileListState,
    selectionState: MutableSelectionState,
    showAvailableTiles: Boolean,
    canLayoutTile: Boolean,
    onEditAction: (EditAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Sets a minimum height to be used when available tiles are hidden
    Box(
        Modifier.fillMaxWidth().requiredHeightIn(AvailableTilesGridMinHeight).animateContentSize()
    ) {

        // Using the fully qualified name here as a workaround for AnimatedVisibility not being
        // available from a Box
        androidx.compose.animation.AnimatedVisibility(
            visible = showAvailableTiles,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            // Hide available tiles when dragging
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement =
                    spacedBy(dimensionResource(id = R.dimen.qs_label_container_margin)),
                modifier = modifier.fillMaxSize(),
            ) {
                AvailableTileGrid(
                    allTiles,
                    selectionState,
                    listState.columns,
                    canLayoutTile = canLayoutTile,
                    { onEditAction(EditAction.AddTile(it)) }, // Add to the end
                    listState,
                )

                TextButton(
                    onClick = { onEditAction(EditAction.ResetGrid) },
                    colors =
                        ButtonDefaults.textButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    modifier = Modifier.padding(vertical = 16.dp),
                ) {
                    Text(
                        text = stringResource(id = com.android.internal.R.string.reset),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun AvailableTileGrid(
    tiles: List<EditTileViewModel>,
    selectionState: MutableSelectionState,
    columns: Int,
    canLayoutTile: Boolean,
    onAddTile: (TileSpec) -> Unit,
    dragAndDropState: DragAndDropState,
) {
    // Group and sort to get the proper order tiles should be displayed in
    val groupedTileSpecs =
        remember(tiles.fastMap { it.category }, tiles.fastMap { it.label }) {
            groupAndSort(tiles).mapValues { tiles -> tiles.value.map { it.tileSpec } }
        }
    // Map of TileSpec to EditTileViewModel to use with the grouped tilespecs
    val viewModelsMap = remember(tiles) { tiles.associateBy { it.tileSpec } }

    // Available tiles
    Column(
        verticalArrangement = spacedBy(2.dp),
        horizontalAlignment = Alignment.Start,
        modifier =
            Modifier.fillMaxWidth().wrapContentHeight().sysuiResTag(AVAILABLE_TILES_GRID_TEST_TAG),
    ) {
        groupedTileSpecs.entries.forEachIndexed { index, (category, tileSpecs) ->
            key(category) {
                val shape =
                    when (index) {
                        0 ->
                            RoundedCornerShape(
                                topStart = GridBackgroundCornerRadius,
                                topEnd = GridBackgroundCornerRadius,
                            )
                        groupedTileSpecs.size - 1 ->
                            RoundedCornerShape(
                                bottomStart = GridBackgroundCornerRadius,
                                bottomEnd = GridBackgroundCornerRadius,
                            )
                        else -> RectangleShape
                    }
                Column(
                    verticalArrangement = spacedBy(16.dp),
                    modifier =
                        Modifier.background(
                                brush = SolidColor(MaterialTheme.colorScheme.surface),
                                shape = shape,
                                alpha = AVAILABLE_TILES_GRID_ALPHA,
                            )
                            .padding(16.dp),
                ) {
                    CategoryHeader(
                        category,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    )
                    tileSpecs.chunked(columns).forEach { row ->
                        Row(
                            horizontalArrangement = spacedBy(TileArrangementPadding),
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        ) {
                            for (tileSpec in row) {
                                val viewModel = viewModelsMap[tileSpec] ?: continue
                                key(tileSpec) {
                                    AvailableTileGridCell(
                                        cell = viewModel,
                                        dragAndDropState = dragAndDropState,
                                        selectionState = selectionState,
                                        canLayoutTile = canLayoutTile,
                                        onAddTile = onAddTile,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                }
                            }

                            // Spacers for incomplete rows
                            repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

private fun gridHeight(rows: Int, tileHeight: Dp, tilePadding: Dp, gridPadding: Dp): Dp {
    return ((tileHeight + tilePadding) * rows) + gridPadding * 2
}

private fun GridCell.key(index: Int): Any {
    return if (this is TileGridCell) key else index
}

/**
 * Adds a list of [GridCell] to the lazy grid
 *
 * @param listState the [EditTileListState] for this grid
 * @param selectionState the [MutableSelectionState] for this grid
 * @param gridState the [LazyGridState] for this grid
 * @param coroutineScope the [CoroutineScope] to be used for the tiles
 * @param onRemoveTile the callback when a tile is removed from this grid
 * @param onResize the callback when a tile has a new [ResizeOperation]
 */
fun LazyGridScope.EditTiles(
    listState: EditTileListState,
    selectionState: MutableSelectionState,
    gridState: LazyGridState,
    coroutineScope: CoroutineScope,
    onRemoveTile: (TileSpec) -> Unit,
    onResize: (operation: ResizeOperation) -> Unit,
) {
    itemsIndexed(
        items = listState.tiles,
        key = { index, item -> item.key(index) },
        span = { _, item -> item.span },
        contentType = { _, _ -> TileType },
    ) { index, cell ->
        when (cell) {
            is TileGridCell ->
                if (listState.isMoving(cell.tile.tileSpec)) {
                    // If the tile is being moved, replace it with a visible spacer
                    SpacerGridCell(
                        Modifier.background(
                            color =
                                MaterialTheme.colorScheme.secondary.copy(
                                    alpha = EditModeTileDefaults.PLACEHOLDER_ALPHA
                                ),
                            shape = RoundedCornerShape(InactiveTileCornerRadius),
                        )
                    )
                } else {
                    TileGridCell(
                        cell = cell,
                        index = index,
                        dragAndDropState = listState,
                        selectionState = selectionState,
                        gridState = gridState,
                        onResize = onResize,
                        onRemoveTile = onRemoveTile,
                        coroutineScope = coroutineScope,
                        largeTilesSpan = listState.largeTilesSpan,
                    )
                }
            is SpacerGridCell ->
                SpacerGridCell(
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(onTap = { selectionState.onTap(index) })
                    }
                )
        }
    }
}

@Composable
private fun rememberTileState(
    tile: EditTileViewModel,
    selectionState: MutableSelectionState,
): State<TileState> {
    val tileState = remember { mutableStateOf(TileState.New) }

    LaunchedEffect(selectionState.selection, selectionState.placementEnabled) {
        tileState.value =
            // SomethingOS: every removable tile shows its remove badge, as in NothingOS
            selectionState.tileStateFor(tile.tileSpec, tileState.value, canShowRemovalBadge = true)
    }

    return tileState
}

@Composable
private fun LazyGridItemScope.TileGridCell(
    cell: TileGridCell,
    index: Int,
    dragAndDropState: DragAndDropState,
    selectionState: MutableSelectionState,
    gridState: LazyGridState,
    onResize: (operation: ResizeOperation) -> Unit,
    onRemoveTile: (TileSpec) -> Unit,
    coroutineScope: CoroutineScope,
    largeTilesSpan: Int,
    modifier: Modifier = Modifier,
) {
    val stateDescription = stringResource(id = R.string.accessibility_qs_edit_position, index + 1)
    val tileState by rememberTileState(cell.tile, selectionState)
    val resizingState = rememberResizingState(cell.tile.tileSpec, cell.isIcon)

    if (tileState == TileState.Selected) {
        // If the tile is selected, listen to new target values from the draggable anchor to toggle
        // the tile's size
        LaunchedEffect(resizingState) {
            snapshotFlow { resizingState.temporaryResizeOperation }
                .onEach { onResize(it) }
                .launchIn(this)
            snapshotFlow { resizingState.finalResizeOperation }
                .onEach { onResize(it) }
                .launchIn(this)
        }
    }

    val tilePadding = with(LocalDensity.current) { TileArrangementPadding.roundToPx() }
    var anchorsData: QSDragAnchorsData? by remember { mutableStateOf(null) }

    val scope = rememberCoroutineScope()
    LaunchedEffect(resizingState.isDragActive, anchorsData, scope) {
        anchorsData?.let {
            // Avoid changing anchors during drag gestures as this will snap the drag handle to the
            // closest anchor
            if (!resizingState.isDragActive) {
                resizingState.updateAnchors(it, largeTilesSpan, tilePadding)

                // Launching the animation in a separate scope to avoid cancelling ongoing
                // animations
                scope.launch { resizingState.updateCurrentValue(it.isIcon) }
            }
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo }
            .map { layoutInfo ->
                layoutInfo.visibleItemsInfo
                    .find { it.key == cell.key }
                    ?.let { QSDragAnchorsData(it.span == 1, it.size.width) }
            }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { anchorsData = it }
    }

    val colors = EditModeTileDefaults.editTileColors()
    val toggleSizeLabel = stringResource(R.string.accessibility_qs_edit_toggle_tile_size_action)
    val togglePlacementModeLabel =
        stringResource(R.string.accessibility_qs_edit_toggle_placement_mode)
    val decorationClickLabel =
        when (tileState) {
            TileState.Removable ->
                stringResource(id = R.string.accessibility_qs_edit_remove_tile_action)
            TileState.Selected -> toggleSizeLabel
            TileState.New,
            TileState.None,
            TileState.Placeable,
            TileState.GreyedOut -> null
        }

    // TODO(b/412357793) Remove this workaround when animateItem is fixed for RTL grids
    // Don't apply the placementSpec to the selected tile as it interferes with
    // the resizing animation. The selection can't change positions without selecting a
    // different tile, so this isn't needed regardless.
    val placementSpec = TilePlacementSpec.takeIf { resizingState.isIdle }
    val removeTile = {
        selectionState.unSelect()
        onRemoveTile(cell.tile.tileSpec)
    }
    InteractiveTileContainer(
        tileState = tileState,
        resizingState = resizingState,
        modifier =
            modifier
                .height(TileHeight)
                .fillMaxWidth()
                .animateItem(placementSpec = placementSpec)
                .tileTestTag(cell.isIcon),
        onClick = {
            if (tileState == TileState.Removable) {
                removeTile()
            } else if (tileState == TileState.Selected) {
                coroutineScope.launch { resizingState.toggleCurrentValue() }
            }
        },
        contentDescription = decorationClickLabel,
    ) {
        // Rapidly composing elements with the draggable modifier can cause visual jank. This
        // usually happens when resizing a tile multiple times. We can fix this by applying the
        // draggable modifier after the first frame
        var isSelectable by remember { mutableStateOf(false) }
        LaunchedEffect(dragAndDropState.dragInProgress) {
            isSelectable = !dragAndDropState.dragInProgress
        }
        val selectableModifier = Modifier.selectableTile(cell.tile.tileSpec, selectionState)
        val draggableModifier =
            Modifier.dragAndDropTileSource(
                SizedTileImpl(cell.tile, cell.width),
                dragAndDropState,
                DragType.Move,
            ) {
                selectionState.select(cell.tile.tileSpec)
            }

        val toggleSelectionLabel = stringResource(R.string.accessibility_qs_edit_toggle_selection)
        val placeTileLabel = stringResource(R.string.accessibility_qs_edit_place_tile_action)
        val containerAlpha by animateFloatAsState(if (tileState == TileState.GreyedOut) .4f else 1f)
        Box(
            Modifier.fillMaxSize()
                .clearAndSetSemantics {
                    this.stateDescription = stateDescription
                    contentDescription = cell.tile.label.text

                    if (isSelectable) {
                        val actions =
                            mutableListOf(
                                CustomAccessibilityAction(togglePlacementModeLabel) {
                                    selectionState.togglePlacementMode(cell.tile.tileSpec)
                                    true
                                }
                            )

                        if (selectionState.placementEnabled) {
                            actions.add(
                                CustomAccessibilityAction(placeTileLabel) {
                                    selectionState.placeTileAt(cell.tile.tileSpec)
                                    true
                                }
                            )
                        } else {
                            // Don't allow for resizing during placement mode
                            actions.add(
                                CustomAccessibilityAction(toggleSizeLabel) {
                                    onResize(FinalResizeOperation(cell.tile.tileSpec, !cell.isIcon))
                                    true
                                }
                            )
                            actions.add(
                                CustomAccessibilityAction(toggleSelectionLabel) {
                                    selectionState.toggleSelection(cell.tile.tileSpec)
                                    true
                                }
                            )
                        }

                        customActions = actions
                    }
                }
                .borderOnFocus(
                    MaterialTheme.colorScheme.secondary,
                    CornerSize(InactiveTileCornerRadius),
                )
                .thenIf(isSelectable) { draggableModifier }
                .tileBackground(
                    cornerRadius = InactiveTileCornerRadius,
                    alpha = { containerAlpha },
                    color = { colors.background },
                )
                .keyboardShortcuts(cell.tile.tileSpec, selectionState) {
                    onResize(FinalResizeOperation(cell.tile.tileSpec, !cell.isIcon))
                }
                .thenIf(isSelectable) { selectableModifier }
        ) {
            EditTile(tile = cell.tile, state = resizingState, progress = resizingState::progress)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CategoryHeader(category: TileCategory, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = spacedBy(8.dp),
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(category.iconId),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = category.label.load() ?: "",
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun AvailableTileGridCell(
    cell: EditTileViewModel,
    dragAndDropState: DragAndDropState,
    selectionState: MutableSelectionState,
    canLayoutTile: Boolean,
    onAddTile: (TileSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stateDescription: String? =
        if (cell.isCurrent) stringResource(R.string.accessibility_qs_edit_tile_already_added)
        else null

    val alpha by animateFloatAsState(if (cell.isCurrent) .38f else 1f)
    val colors = EditModeTileDefaults.editTileColors()
    val onClick: () -> Unit = {
        onAddTile(cell.tileSpec)
        if (canLayoutTile) {
            selectionState.select(cell.tileSpec)
        }
    }
    val clickLabel =
        stringResource(id = R.string.accessibility_qs_edit_named_tile_add_action, cell.label.text)

    // Displays the tile as an icon tile with the label underneath
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = spacedBy(CommonTileDefaults.StartPadding, Alignment.Top),
        modifier =
            modifier
                .graphicsLayer { this.alpha = alpha }
                .semantics(mergeDescendants = true) {
                    if (stateDescription != null) {
                        this.stateDescription = stateDescription
                    } else {
                        // This is needed due to b/418803616. When a clickable element that
                        // doesn't have semantics is slightly out of bounds of a scrollable
                        // container, it will be found by talkback. Because the text is off screen,
                        // it will say "Unlabelled". Instead, give it a role (that is also
                        // meaningful when on screen), and it will be skipped when not visible.
                        this.role = Role.Button
                    }
                }
                .sysuiResTag(AVAILABLE_TILE_TEST_TAG),
    ) {
        Box(Modifier.fillMaxWidth().height(TileHeight)) {
            val draggableModifier =
                if (cell.isCurrent || !canLayoutTile) {
                    Modifier
                } else {
                    Modifier.dragAndDropTileSource(
                        SizedTileImpl(cell, 1), // Available tiles are fixed at a width of 1
                        dragAndDropState,
                        DragType.Add,
                    ) {
                        selectionState.select(cell.tileSpec)
                    }
                }
            Box(
                Modifier.then(draggableModifier)
                    .fillMaxSize()
                    .borderOnFocus(
                        MaterialTheme.colorScheme.secondary,
                        CornerSize(InactiveTileCornerRadius),
                    )
                    .tileBackground(cornerRadius = InactiveTileCornerRadius) { colors.background }
                    .clickable(
                        enabled = !cell.isCurrent,
                        onClick = onClick,
                        onClickLabel = clickLabel,
                    )
            ) {
                // Icon
                SmallTileContent(
                    iconProvider = { cell.icon },
                    color = colors.icon,
                    animateToEnd = true,
                    modifier = Modifier.align(Alignment.Center).clearAndSetSemantics {},
                )
            }

            StaticTileBadge(
                icon = Icons.Default.Add,
                contentDescription = clickLabel,
                enabled = !cell.isCurrent,
                onClick = onClick,
            )
        }
        Box(Modifier.fillMaxSize()) {
            val inlinedLabel = cell.inlinedLabel
            val icon = cell.appIcon
            if (inlinedLabel != null && icon != null && icon is Icon.Loaded) {
                AppIconText(icon, inlinedLabel, colors.label)
            } else {
                Text(
                    cell.label.text,
                    maxLines = 2,
                    color = colors.label,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto),
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}

@Composable
private fun BoxScope.AppIconText(
    icon: Icon.Loaded,
    label: AnnotatedString,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val iconSize: TextUnit = dimensionResource(R.dimen.qs_edit_mode_app_icon).value.sp
    val inlineContent =
        remember(icon) {
            mapOf(
                Pair(
                    APP_ICON_INLINE_CONTENT_ID,
                    InlineTextContent(
                        Placeholder(
                            width = iconSize,
                            height = iconSize,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                        )
                    ) {
                        Image(
                            rememberDrawablePainter(icon.drawable),
                            contentDescription = null,
                            Modifier.fillMaxSize(),
                        )
                    },
                )
            )
        }
    Text(
        label,
        maxLines = 2,
        color = color,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto),
        inlineContent = inlineContent,
        modifier = modifier.align(Alignment.TopCenter),
    )
}

@Composable
private fun SpacerGridCell(modifier: Modifier = Modifier) {
    // By default, spacers are invisible and exist purely to catch drag movements
    Box(modifier.height(TileHeight).fillMaxWidth())
}

@Composable
fun EditTile(
    tile: EditTileViewModel,
    state: ResizingState,
    progress: () -> Float,
    colors: TileColors = EditModeTileDefaults.editTileColors(),
) {
    val defaultStartPadding = CommonTileDefaults.StartPadding
    val iconSizeDiff = CommonTileDefaults.SmallTileIconSize - CommonTileDefaults.LargeTileIconSize
    val toggleTargetSize = ToggleTargetSize
    Row(
        horizontalArrangement = spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.layout { measurable, constraints ->
                    val (min, max) = state.bounds
                    val currentProgress = progress()
                    // Always display the tile using the large size and trust the parent composable
                    // to clip the content as needed. This stop the labels from being truncated.
                    val width =
                        max?.roundToInt()?.takeIf { it > constraints.maxWidth }
                            ?: constraints.maxWidth
                    val placeable =
                        measurable.measure(constraints.copy(minWidth = width, maxWidth = width))

                    val startPadding =
                        if (currentProgress == 0f) {
                            // Find the center of the max width when the tile is icon only
                            iconHorizontalCenter(
                                padding = defaultStartPadding,
                                containerSize = constraints.maxWidth,
                                toggleTargetSize = toggleTargetSize,
                            )
                        } else {
                            // Find the center of the minimum width to hold the same position as the
                            // tile is resized.
                            val basePadding =
                                min?.let {
                                    iconHorizontalCenter(
                                        padding = defaultStartPadding,
                                        containerSize = it.roundToInt(),
                                        toggleTargetSize = toggleTargetSize,
                                    )
                                } ?: 0f
                            // Large tiles, represented with a progress of 1f, have a 0.dp padding
                            basePadding * (1f - currentProgress)
                        }

                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeRelative(startPadding.roundToInt(), 0)
                    }
                }
                .largeTilePadding(),
    ) {
        // Icon
        Box(
            Modifier.size(ToggleTargetSize).thenIf(tile.isDualTarget) {
                Modifier.drawBehind { drawCircle(colors.iconBackground, alpha = progress()) }
            }
        ) {
            SmallTileContent(
                iconProvider = { tile.icon },
                color = colors.icon,
                animateToEnd = true,
                size = { CommonTileDefaults.SmallTileIconSize - iconSizeDiff * progress() },
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Labels, positioned after the icon
        LargeTileLabels(
            label = tile.label.text,
            secondaryLabel = tile.appName?.text,
            colors = colors,
            modifier = Modifier.weight(1f).graphicsLayer { this.alpha = progress() },
        )
    }
}

private fun MeasureScope.iconHorizontalCenter(
    padding: Dp,
    containerSize: Int,
    toggleTargetSize: Dp,
): Float {
    return (containerSize - toggleTargetSize.roundToPx()) / 2f - padding.toPx()
}

private fun Modifier.tileBackground(
    cornerRadius: Dp,
    alpha: () -> Float = { 1f },
    color: () -> Color,
): Modifier {
    // Clip tile contents from overflowing past the tile
    return clip(RoundedCornerShape(cornerRadius)).drawBehind { drawRect(color(), alpha = alpha()) }
}

private fun Modifier.keyboardShortcuts(
    tileSpec: TileSpec,
    selectionState: MutableSelectionState,
    onResize: () -> Unit,
): Modifier {
    return focusable().onKeyEvent {
        if (it.type != KeyEventType.KeyUp) {
            false
        } else {
            when (it.key) {
                Key.Enter -> {
                    selectionState.onTap(tileSpec)
                    true
                }
                Key.M -> { // Move
                    selectionState.enterPlacementMode(tileSpec)
                    true
                }
                Key.R -> { // Resize
                    onResize()
                    true
                }
                else -> false
            }
        }
    }
}

private object EditModeTileDefaults {
    const val PLACEHOLDER_ALPHA = .3f
    const val AUTO_SCROLL_DISTANCE = 100
    const val AUTO_SCROLL_SPEED = 2 // 2ms per pixel
    const val AVAILABLE_TILES_GRID_ALPHA = .32f
    const val AUTO_SELECT_DEBOUNCE_MILLIS = 100L
    val CurrentTilesGridPadding = 10.dp
    val AvailableTilesGridMinHeight = 200.dp
    val GridBackgroundCornerRadius = 28.dp
    val TilePlacementSpec =
        spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioLowBouncy,
            visibilityThreshold = IntOffset.VisibilityThreshold,
        )

    @Composable
    fun editTileColors(): TileColors =
        // SomethingOS: the same solid tiles as outside edit mode
        TileColors(
            background = colorResource(R.color.somethingos_qs_tile),
            iconBackground = colorResource(R.color.somethingos_qs_tile_icon_circle),
            label = colorResource(R.color.somethingos_qs_tile_label),
            secondaryLabel = colorResource(R.color.somethingos_qs_tile_secondary_label),
            icon = colorResource(R.color.somethingos_qs_tile_icon),
        )
}

private const val EDIT_MODE_ROOT_TEST_TAG = "EditModeRoot"
private const val CURRENT_TILES_GRID_TEST_TAG = "CurrentTilesGrid"
private const val AVAILABLE_TILES_GRID_TEST_TAG = "AvailableTilesGrid"
private const val AVAILABLE_TILE_TEST_TAG = "AvailableTileTestTag"

// SomethingOS: NothingOS-style edit mode. The current tiles are shown without a frame, each with
// a remove badge, under a top bar with add, reset and Save; the tiles to add are in a sheet that
// slides up from the bottom when add is tapped. Android's drag and drop, selection, resizing and
// snapshots are reused unchanged.
@Composable
fun SomethingEditTileGrid(
    listState: EditTileListState,
    allTiles: List<EditTileViewModel>,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    onStopEditing: () -> Unit = {},
    onEditAction: (EditAction) -> Unit = {},
) {
    val selectionState = rememberSelectionState()
    AutoSelectTiles(listState, selectionState)

    LaunchedEffect(selectionState.placementEvent) {
        selectionState.placementEvent?.let { event ->
            listState
                .targetIndexForPlacement(event)
                .takeIf { it != INVALID_INDEX }
                ?.let { onEditAction(EditAction.InsertTile(event.movingSpec, it)) }
        }
    }

    var showAddSheet by remember { mutableStateOf(false) }
    // The sheet gets out of the way while a tile from it is dragged into the grid.
    val draggingFromSheet = listState.dragInProgress && listState.dragType == DragType.Add

    Box(modifier.fillMaxSize().sysuiResTag(EDIT_MODE_ROOT_TEST_TAG)) {
        Column(Modifier.fillMaxSize()) {
            SomethingEditTopBar(
                addSheetShown = showAddSheet,
                onAdd = { showAddSheet = !showAddSheet },
                onReset = { onEditAction(EditAction.ResetGrid) },
                onSave = onStopEditing,
            )
            CompositionLocalProvider(
                LocalOverscrollFactory provides rememberOffsetOverscrollEffectFactory()
            ) {
                val noPadding = PaddingValues(0.dp)
                AutoScrollGrid(listState, scrollState, noPadding)
                NavBarInsetScrollZone {
                    EditModeScrollableColumn(
                        listState = listState,
                        selectionState = selectionState,
                        innerPadding = noPadding,
                        scrollState = scrollState,
                        onEditAction = onEditAction,
                    ) {
                        CurrentTilesGrid(
                            listState = listState,
                            selectionState = selectionState,
                            onEditAction = onEditAction,
                            framed = false,
                        )
                    }
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = showAddSheet && !draggingFromSheet,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            SomethingAddTilesSheet(onDismiss = { showAddSheet = false }) {
                AvailableTileGrid(
                    allTiles,
                    selectionState,
                    listState.columns,
                    canLayoutTile = true,
                    { onEditAction(EditAction.AddTile(it)) }, // Add to the end
                    listState,
                )
            }
        }
    }
}

/** Round add and reset buttons on the start side, a Save pill on the end side. */
@Composable
private fun SomethingEditTopBar(
    addSheetShown: Boolean,
    onAdd: () -> Unit,
    onReset: () -> Unit,
    onSave: () -> Unit,
) {
    val buttonColor = colorResource(R.color.somethingos_qs_tile)
    val iconColor = colorResource(R.color.somethingos_qs_tile_label)
    val saveColor = colorResource(R.color.somethingos_qs_tile_active)
    val saveTextColor = colorResource(R.color.somethingos_qs_tile_active_icon)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
    ) {
        IconButton(
            onClick = onAdd,
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = if (addSheetShown) saveColor else buttonColor,
                    contentColor = if (addSheetShown) saveTextColor else iconColor,
                ),
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.somethingos_qs_edit_add),
            )
        }
        IconButton(
            onClick = onReset,
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = buttonColor,
                    contentColor = iconColor,
                ),
        ) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = stringResource(R.string.somethingos_qs_edit_reset),
            )
        }
        Spacer(Modifier.weight(1f))
        TextButton(
            onClick = onSave,
            colors =
                ButtonDefaults.textButtonColors(
                    containerColor = saveColor,
                    contentColor = saveTextColor,
                ),
        ) {
            Text(
                text = stringResource(R.string.somethingos_qs_edit_save),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/**
 * The tiles to add, in a black sheet over the whole panel, as in NothingOS. It follows the finger
 * down when its top (handle and hint) is dragged, or when the list is pulled down while already at
 * its start; let go after a short pull or a flick down and it closes ([onDismiss]), otherwise it
 * springs back.
 */
@Composable
private fun SomethingAddTilesSheet(
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    // Edit mode sits inside the panel's side padding; the sheet reaches past it to the panel's
    // edges, so the edges of the tiles behind (and their badges) don't show at the sides.
    val sidePadding = dimensionResource(R.dimen.overlay_qs_layout_horizontal_padding)
    val density = LocalDensity.current
    val flingVelocity = with(density) { SHEET_DISMISS_VELOCITY.toPx() }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    BoxWithConstraints(
        modifier.fillMaxWidth().layout { measurable, constraints ->
            val extra = sidePadding.roundToPx()
            val width = constraints.maxWidth + 2 * extra
            val placeable =
                measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
        }
    ) {
        val maxHeightPx = with(density) { maxHeight.toPx() }
        // How far the sheet has been pulled down, in pixels
        var pull by remember { mutableStateOf(0f) }
        var dragging by remember { mutableStateOf(false) }
        val animatedPull by animateFloatAsState(pull, label = "QSEditAddSheetPull")

        fun settle(velocityY: Float) {
            dragging = false
            if (pull > maxHeightPx * SHEET_DISMISS_FRACTION || velocityY > flingVelocity) {
                // Closing slides the sheet out from where it is
                currentOnDismiss()
            } else {
                pull = 0f
            }
        }

        val listConnection =
            remember(maxHeightPx, flingVelocity) {
                object : NestedScrollConnection {
                    // Pushing back up while the sheet is pulled down moves the sheet first
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source != NestedScrollSource.UserInput || available.y >= 0f) {
                            return Offset.Zero
                        }
                        if (pull <= 0f) return Offset.Zero
                        val used = maxOf(available.y, -pull)
                        pull += used
                        dragging = true
                        return Offset(0f, used)
                    }

                    // Pulling down when the list is at its start pulls the sheet down
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (source != NestedScrollSource.UserInput || available.y <= 0f) {
                            return Offset.Zero
                        }
                        pull += available.y
                        dragging = true
                        return Offset(0f, available.y)
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (!dragging) return Velocity.Zero
                        settle(available.y)
                        return available
                    }
                }
            }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = (if (dragging) pull else animatedPull).coerceAtLeast(0f)
                    }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(colorResource(R.color.somethingos_shade_background))
                    .sysuiResTag(AVAILABLE_TILES_GRID_TEST_TAG),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier.fillMaxWidth().pointerInput(maxHeightPx, flingVelocity) {
                        // The pull itself is the position: the sheet moves under the finger, so
                        // the finger's position on it says nothing about the speed.
                        val velocity = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                velocity.resetTracking()
                                dragging = true
                            },
                            onDragEnd = { settle(velocity.calculateVelocity().y) },
                            onDragCancel = { settle(0f) },
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                pull = (pull + amount).coerceAtLeast(0f)
                                velocity.addPosition(change.uptimeMillis, Offset(0f, pull))
                            },
                        )
                    },
            ) {
                Box(
                    Modifier.padding(top = 10.dp)
                        .size(width = 32.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colorResource(R.color.somethingos_qs_tile_icon_circle))
                )
                Text(
                    text = stringResource(R.string.somethingos_qs_edit_add_hint),
                    color = colorResource(R.color.somethingos_qs_tile_label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier.fillMaxWidth()
                        .weight(1f)
                        .nestedScroll(listConnection)
                        .padding(horizontal = 16.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                content()
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.systemBars))
            }
        }
    }
}

/** A pull of the tile picker further than this part of its height closes it. */
private const val SHEET_DISMISS_FRACTION = 0.2f

/** A flick down of the tile picker faster than this closes it. */
private val SHEET_DISMISS_VELOCITY = 800.dp

/**
 * NothingOS's tile picker: one flat grid of round icons with the name underneath (and the app's
 * icon as a badge for tiles from apps), removed sliders first, then the tiles that can be added
 * (in Android's order, without its category headings). Tapping one adds it at the end; holding
 * one starts dragging it into the grid ([dragHandler]).
 */
@Composable
private fun SomethingTilePicker(
    availableTiles: List<EditTileViewModel>,
    hiddenSliders: List<Int>,
    columns: Int,
    onAddTile: (TileSpec) -> Unit,
    onAddSlider: (Int) -> Unit,
    dragHandler: SomethingPickerDragHandler,
) {
    val sortedTiles =
        remember(availableTiles) { groupAndSort(availableTiles).values.flatten() }
    val items: List<@Composable () -> Unit> =
        hiddenSliders.map { slider ->
            @Composable {
                SomethingPickerItem(
                    label =
                        stringResource(
                            if (slider == SomethingQsPiece.MEDIA_VOLUME) {
                                R.string.somethingos_qs_media_volume
                            } else {
                                R.string.somethingos_qs_brightness
                            }
                        ),
                    onClick = { onAddSlider(slider) },
                    dragRef = SomethingPieceRef.Slider(slider),
                    dragHandler = dragHandler,
                ) { tint ->
                    Icon(
                        painter =
                            painterResource(
                                if (slider == SomethingQsPiece.MEDIA_VOLUME) {
                                    R.drawable.somethingos_ic_qs_volume
                                } else {
                                    R.drawable.somethingos_ic_qs_brightness
                                }
                            ),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        } +
            sortedTiles.map { tile ->
                @Composable {
                    SomethingPickerItem(
                        label = tile.label.text,
                        onClick = { onAddTile(tile.tileSpec) },
                        dragRef = SomethingPieceRef.Tile(tile.tileSpec),
                        dragHandler = dragHandler,
                        appIcon = tile.appIcon as? Icon.Loaded,
                    ) { tint ->
                        SmallTileContent(iconProvider = { tile.icon }, color = tint)
                    }
                }
            }
    Column(verticalArrangement = spacedBy(20.dp), modifier = Modifier.fillMaxWidth()) {
        items.chunked(columns).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.forEach { item -> Box(Modifier.weight(1f)) { item() } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Receives a drag that starts on a picker item; positions are in root coordinates. */
private interface SomethingPickerDragHandler {
    fun onStart(ref: SomethingPieceRef, icon: @Composable (tint: Color) -> Unit, position: Offset)

    fun onMove(position: Offset)

    fun onEnd(dropped: Boolean)
}

@Composable
private fun SomethingPickerItem(
    label: String,
    onClick: () -> Unit,
    dragRef: SomethingPieceRef,
    dragHandler: SomethingPickerDragHandler,
    appIcon: Icon.Loaded? = null,
    icon: @Composable (tint: Color) -> Unit,
) {
    val iconTint = colorResource(R.color.somethingos_qs_tile_label)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val currentIcon by rememberUpdatedState(icon)
    // Letting go after a long press without moving would otherwise also add the tile as a tap.
    // The tap is handled before the end of the drag, so the flag is cleared there.
    var longPressed by remember { mutableStateOf(false) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier.fillMaxWidth()
                .onGloballyPositioned { coordinates = it }
                .pointerInput(dragRef, dragHandler) {
                    fun toRoot(local: Offset) =
                        coordinates?.takeIf { it.isAttached }?.localToRoot(local) ?: local
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            longPressed = true
                            dragHandler.onStart(dragRef, currentIcon, toRoot(it))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            dragHandler.onMove(toRoot(change.position))
                        },
                        onDragEnd = {
                            longPressed = false
                            dragHandler.onEnd(dropped = true)
                        },
                        onDragCancel = {
                            longPressed = false
                            dragHandler.onEnd(dropped = false)
                        },
                    )
                }
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClickLabel = label) { if (!longPressed) onClick() }
                .padding(vertical = 4.dp),
    ) {
        Box {
            Box(
                Modifier.size(56.dp)
                    .clip(CircleShape)
                    .background(colorResource(R.color.somethingos_qs_tile)),
                contentAlignment = Alignment.Center,
            ) {
                icon(iconTint)
            }
            if (appIcon != null) {
                // The app the tile comes from, as a small badge on the circle (NothingOS)
                Image(
                    painter = rememberDrawablePainter(appIcon.drawable),
                    contentDescription = null,
                    modifier =
                        Modifier.align(Alignment.BottomEnd)
                            .offset(x = 2.dp, y = 2.dp)
                            .size(18.dp)
                            .clip(CircleShape),
                )
            }
        }
        Text(
            text = label,
            color = colorResource(R.color.somethingos_qs_tile_secondary_label),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
        )
    }
}

// SomethingOS: NothingOS's edit mode on the free-form grid (see SomethingQsLayout). Pieces are
// drawn as they look in Quick Settings at the same spacing; each has a remove badge (top start)
// and tiles a resize badge (bottom end) cycling small -> wide -> card. Long press and drag moves
// a piece, the others make room; the order is saved when the piece is let go (tile order through
// Android, slider positions in SomethingQsLayoutRepository). Removed sliders can be added back
// from the add sheet. Holding a tile or slider in the sheet and dragging it into the grid puts it
// where it's dropped. While anything is dragged, faint lines show the grid's cells.

/** How close to the top or bottom edge a dragged piece starts the edit grid scrolling. */
private val EDGE_SCROLL_ZONE = 72.dp

/** The most the edit grid scrolls per frame while a piece is held at an edge. */
private val EDGE_SCROLL_MAX_STEP = 14.dp

/** Cell sizes of the free-form grid in pixels, for finding the cell under a finger. */
private data class SomethingGridMetrics(
    val cellWidth: Int,
    val columnGap: Int,
    val rowHeight: Int,
    val rowGap: Int,
)

private sealed interface SomethingPieceRef {
    data class Tile(val spec: TileSpec) : SomethingPieceRef

    data class Slider(val slider: Int) : SomethingPieceRef
}

/** Tiles that can't be 2x2 cards (NothingOS: the ringer tile is 1x1 or 2x1 only). */
private val SOMETHINGOS_NON_CARD_TILES = setOf("ringer", "sound_mode")

@Composable
fun SomethingFreeFormEditGrid(
    listState: EditTileListState,
    allTiles: List<EditTileViewModel>,
    largeTiles: Set<TileSpec>,
    columns: Int,
    layout: SomethingQsLayoutModel,
    modifier: Modifier = Modifier,
    onStopEditing: () -> Unit = {},
    onEditAction: (EditAction) -> Unit = {},
    onSetCard: (TileSpec, Boolean) -> Unit = { _, _ -> },
    onSetSliderIndex: (slider: Int, index: Int) -> Unit = { _, _ -> },
    onSetSliderPositions:
        (volumeIndex: Int, brightnessIndex: Int, brightnessFirst: Boolean) -> Unit =
        { _, _, _ ->
        },
) {
    val liveTiles = LocalSomethingLiveTiles.current
    val sliders = LocalSomethingQsSliders.current
    val currentTiles = allTiles.filter { it.isCurrent }
    val currentSpecs = currentTiles.map { it.tileSpec }
    val editTilesBySpec = allTiles.associateBy { it.tileSpec }

    // The gesture callbacks below outlive the composition they were made in, and the Compose
    // compiler can keep reusing the first reference to a local function, whose values would then
    // be the first ones (no tiles yet: dropping from the picker replaced every tile with the one
    // dropped, and Android forgot the removed tiles' sizes). So everything they use that changes
    // is read through these.
    val latestCurrentSpecs by rememberUpdatedState(currentSpecs)
    val latestLargeTiles by rememberUpdatedState(largeTiles)
    val latestLayout by rememberUpdatedState(layout)
    val latestOnEditAction by rememberUpdatedState(onEditAction)
    val latestOnSetCard by rememberUpdatedState(onSetCard)
    val latestOnSetSliderPositions by rememberUpdatedState(onSetSliderPositions)

    fun sizeOfTile(spec: TileSpec): SomethingTileSize =
        when {
            spec !in latestLargeTiles -> SomethingTileSize.Small
            spec.spec in latestLayout.cards -> SomethingTileSize.Card
            else -> SomethingTileSize.Wide
        }

    fun sizeOf(ref: SomethingPieceRef): SomethingTileSize =
        when (ref) {
            is SomethingPieceRef.Tile -> sizeOfTile(ref.spec)
            is SomethingPieceRef.Slider -> SomethingTileSize.Tall
        }

    val baseOrder: List<SomethingPieceRef> =
        remember(currentSpecs, largeTiles, layout, columns) {
            val defaultIndex =
                somethingDefaultSliderIndex(currentSpecs.map { sizeOfTile(it) }, columns)
            somethingPieces(
                    tileCount = currentSpecs.size,
                    volumeIndex = layout.volumeIndex.orDefaultSliderIndex(defaultIndex),
                    brightnessIndex = layout.brightnessIndex.orDefaultSliderIndex(defaultIndex),
                    brightnessFirst = layout.brightnessFirst,
                )
                .map {
                    when (it) {
                        is SomethingQsPiece.Tile -> SomethingPieceRef.Tile(currentSpecs[it.index])
                        is SomethingQsPiece.Slider -> SomethingPieceRef.Slider(it.slider)
                    }
                }
        }
    val latestBaseOrder by rememberUpdatedState(baseOrder)

    var dragOrder by remember { mutableStateOf<List<SomethingPieceRef>?>(null) }
    var dragged by remember { mutableStateOf<SomethingPieceRef?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragOrigin by remember { mutableStateOf(IntOffset.Zero) }
    var showAddSheet by remember { mutableStateOf(false) }
    // A tile or slider held in the picker and dragged over the grid, its icon and the finger's
    // position (root coordinates). The picker fades away while it's dragged.
    var pickerDragged by remember { mutableStateOf<SomethingPieceRef?>(null) }
    var pickerDragIcon by remember { mutableStateOf<(@Composable (Color) -> Unit)?>(null) }
    var pickerPointer by remember { mutableStateOf(Offset.Zero) }
    var sheetFaded by remember { mutableStateOf(false) }
    var gridCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var rootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var gridMetrics by remember { mutableStateOf<SomethingGridMetrics?>(null) }
    // The scrolling part of edit mode, and where the finger is on a piece being dragged, so the
    // grid can scroll by itself while a piece is held near its top or bottom edge
    val gridScroll = rememberScrollState()
    var viewportCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dragTouch by remember { mutableStateOf(Offset.Zero) }
    val order = dragOrder ?: baseOrder
    val sizes = order.map { sizeOf(it) }
    val placements = somethingPlace(sizes, columns)

    val columnSpacing = dimensionResource(R.dimen.qs_tile_margin_horizontal)
    val rowSpacing = dimensionResource(R.dimen.qs_tile_margin_vertical)
    val hiddenSliders =
        listOf(SomethingQsPiece.MEDIA_VOLUME, SomethingQsPiece.BRIGHTNESS).filter { slider ->
            order.none { it == SomethingPieceRef.Slider(slider) }
        }

    fun commit(newOrder: List<SomethingPieceRef>) {
        val baseOrder = latestBaseOrder
        val currentSpecs = latestCurrentSpecs
        if (newOrder == baseOrder) return
        val newSpecs = newOrder.filterIsInstance<SomethingPieceRef.Tile>().map { it.spec }
        // Moving and adding never removes a tile. An order missing some would remove them, and
        // Android forgets the size of a removed tile, so don't apply it.
        if (!newSpecs.containsAll(currentSpecs)) return
        if (newSpecs != currentSpecs) latestOnEditAction(EditAction.SetTiles(newSpecs))
        // Each slider's index is the number of tiles before it; a removed slider stays removed.
        fun indexOf(slider: Int): Int {
            val at = newOrder.indexOf(SomethingPieceRef.Slider(slider))
            return if (at < 0) SomethingQsPiece.SLIDER_HIDDEN
            else newOrder.take(at).count { it is SomethingPieceRef.Tile }
        }
        val volumeAt = newOrder.indexOf(SomethingPieceRef.Slider(SomethingQsPiece.MEDIA_VOLUME))
        val brightnessAt = newOrder.indexOf(SomethingPieceRef.Slider(SomethingQsPiece.BRIGHTNESS))
        latestOnSetSliderPositions(
            indexOf(SomethingQsPiece.MEDIA_VOLUME),
            indexOf(SomethingQsPiece.BRIGHTNESS),
            brightnessAt in 0 until volumeAt,
        )
    }

    fun cycleSize(spec: TileSpec) {
        val current = sizeOfTile(spec)
        when (current.next(canBeCard = spec.spec !in SOMETHINGOS_NON_CARD_TILES)) {
            SomethingTileSize.Wide ->
                latestOnEditAction(EditAction.ResizeTile(spec, toIcon = false))
            SomethingTileSize.Card -> latestOnSetCard(spec, true)
            else -> {
                if (current == SomethingTileSize.Card) latestOnSetCard(spec, false)
                latestOnEditAction(EditAction.ResizeTile(spec, toIcon = true))
            }
        }
    }

    fun pickerStart(ref: SomethingPieceRef, icon: @Composable (Color) -> Unit, position: Offset) {
        pickerDragged = ref
        pickerDragIcon = icon
        pickerPointer = position
        sheetFaded = true
        dragOrder = null
    }

    // Puts the dragged piece where the finger is: before the piece under it, or before the first
    // piece placed after that cell (always worked out from the order without it, so it's stable).
    fun pickerMove(position: Offset) {
        pickerPointer = position
        val ref = pickerDragged ?: return
        val grid = gridCoordinates?.takeIf { it.isAttached } ?: return
        val m = gridMetrics ?: return
        val local = position - grid.positionInRoot()
        if (local.x < 0f || local.x > grid.size.width || local.y < -m.rowGap) {
            dragOrder = null
            return
        }
        val column = (local.x / (m.cellWidth + m.columnGap)).toInt().coerceIn(0, columns - 1)
        val row = (local.y / (m.rowHeight + m.rowGap)).toInt().coerceAtLeast(0)
        val base = latestBaseOrder.filter { it != ref }
        val at =
            somethingPlace(base.map { sizeOf(it) }, columns)
                .indexOfFirst { p ->
                    val covers =
                        column in p.column until p.column + p.width &&
                            row in p.row until p.row + p.height
                    covers || p.row > row || (p.row == row && p.column >= column)
                }
                .let { if (it < 0) base.size else it }
        val newOrder = base.toMutableList().apply { add(at, ref) }
        if (newOrder != dragOrder) dragOrder = newOrder
    }

    fun pickerEnd(dropped: Boolean) {
        val ref = pickerDragged
        val newOrder = dragOrder
        val placed = dropped && ref != null && newOrder != null && ref in newOrder
        if (placed) {
            commit(newOrder!!)
            showAddSheet = false
        } else {
            // Not dropped on the grid: the picker comes back
            sheetFaded = false
        }
        pickerDragged = null
        pickerDragIcon = null
        dragOrder = null
    }

    val onPickerStart by rememberUpdatedState(::pickerStart)
    val onPickerMove by rememberUpdatedState(::pickerMove)
    val onPickerEnd by rememberUpdatedState(::pickerEnd)
    val pickerDragHandler = remember {
        object : SomethingPickerDragHandler {
            override fun onStart(
                ref: SomethingPieceRef,
                icon: @Composable (tint: Color) -> Unit,
                position: Offset,
            ) = onPickerStart(ref, icon, position)

            override fun onMove(position: Offset) = onPickerMove(position)

            override fun onEnd(dropped: Boolean) = onPickerEnd(dropped)
        }
    }
    val anyDrag = dragged != null || pickerDragged != null
    val gridLineColor = colorResource(R.color.somethingos_qs_edit_grid_line)

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoordinates = it }
            .sysuiResTag(EDIT_MODE_ROOT_TEST_TAG)
    ) {
        Column(Modifier.fillMaxSize()) {
            SomethingEditTopBar(
                addSheetShown = showAddSheet,
                onAdd = {
                    sheetFaded = false
                    showAddSheet = !showAddSheet
                },
                onReset = { onEditAction(EditAction.ResetGrid) },
                onSave = onStopEditing,
            )
            Column(
                Modifier.fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned { viewportCoordinates = it }
                    .verticalScroll(gridScroll, enabled = !anyDrag)
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    val density = LocalDensity.current
                    val columnGap = with(density) { columnSpacing.roundToPx() }
                    val rowGap = with(density) { rowSpacing.roundToPx() }
                    val cellWidth = ((constraints.maxWidth - columnGap * (columns - 1)) / columns)
                    // Square cells, as in the live grid (SomethingQsGrid)
                    val rowHeight = cellWidth
                    val metrics = SomethingGridMetrics(cellWidth, columnGap, rowHeight, rowGap)
                    SideEffect { gridMetrics = metrics }
                    val gridCornerRadius = with(density) { 24.dp.toPx() }
                    val gridLineWidth = with(density) { 1.dp.toPx() }
                    fun pieceOrigin(p: SomethingPlacement) =
                        IntOffset(p.column * (cellWidth + columnGap), p.row * (rowHeight + rowGap))
                    fun pieceSizeOf(p: SomethingPlacement) =
                        IntSize(
                            cellWidth * p.width + columnGap * (p.width - 1),
                            rowHeight * p.height + rowGap * (p.height - 1),
                        )
                    val rows = placements.rowCount()
                    val gridHeight = (rowHeight * rows + rowGap * (rows - 1)).coerceAtLeast(0)

                    // Latest values for the gesture callbacks, which outlive recompositions.
                    val currentOrder by rememberUpdatedState(order)
                    val currentPlacements by rememberUpdatedState(placements)
                    fun startDrag(ref: SomethingPieceRef) {
                        val index = currentOrder.indexOf(ref)
                        if (index < 0) return
                        dragOrder = currentOrder
                        dragged = ref
                        dragOffset = Offset.Zero
                        dragOrigin = pieceOrigin(currentPlacements[index])
                    }
                    fun moveDrag(amount: Offset) {
                        dragOffset += amount
                        val ref = dragged ?: return
                        val current = dragOrder ?: return
                        val index = current.indexOf(ref)
                        if (index < 0) return
                        val size = pieceSizeOf(currentPlacements[index])
                        val centre =
                            Offset(
                                dragOrigin.x + dragOffset.x + size.width / 2f,
                                dragOrigin.y + dragOffset.y + size.height / 2f,
                            )
                        val target =
                            current.indices.firstOrNull { other ->
                                if (other == index) return@firstOrNull false
                                val o = pieceOrigin(currentPlacements[other])
                                val s = pieceSizeOf(currentPlacements[other])
                                Rect(
                                        o.x.toFloat(),
                                        o.y.toFloat(),
                                        (o.x + s.width).toFloat(),
                                        (o.y + s.height).toFloat(),
                                    )
                                    .contains(centre)
                            }
                        if (target != null) {
                            dragOrder = current.toMutableList().apply { add(target, removeAt(index)) }
                        }
                    }
                    fun endDrag() {
                        dragOrder?.let { commit(it) }
                        dragOrder = null
                        dragged = null
                        dragOffset = Offset.Zero
                    }
                    val onStart by rememberUpdatedState(::startDrag)
                    val onMove by rememberUpdatedState(::moveDrag)
                    val onEnd by rememberUpdatedState(::endDrag)

                    // While a piece is held within EDGE_SCROLL_ZONE of the top or bottom of the
                    // visible part, scroll that way, faster the closer it is to the edge. The
                    // piece stays under the finger, and where it would go is worked out again.
                    val edgeZone = with(density) { EDGE_SCROLL_ZONE.toPx() }
                    val maxStep = with(density) { EDGE_SCROLL_MAX_STEP.toPx() }
                    LaunchedEffect(anyDrag) {
                        if (!anyDrag) return@LaunchedEffect
                        while (true) {
                            withFrameNanos {}
                            val viewport = viewportCoordinates?.takeIf { it.isAttached } ?: continue
                            val finger =
                                when {
                                    pickerDragged != null -> pickerPointer
                                    dragged != null -> {
                                        val grid =
                                            gridCoordinates?.takeIf { it.isAttached } ?: continue
                                        grid.localToRoot(
                                            Offset(dragOrigin.x.toFloat(), dragOrigin.y.toFloat()) +
                                                dragTouch +
                                                dragOffset
                                        )
                                    }
                                    else -> break
                                }
                            val y = finger.y - viewport.positionInRoot().y
                            val height = viewport.size.height
                            val step =
                                when {
                                    y < edgeZone ->
                                        -maxStep * ((edgeZone - y) / edgeZone).coerceIn(0f, 1f)
                                    y > height - edgeZone ->
                                        maxStep *
                                            ((y - (height - edgeZone)) / edgeZone).coerceIn(0f, 1f)
                                    else -> 0f
                                }
                            if (step == 0f) continue
                            val scrolled = gridScroll.scrollBy(step)
                            if (scrolled == 0f) continue
                            if (dragged != null) {
                                // The grid moved under the finger; keep the piece with it
                                onMove(Offset(0f, scrolled))
                            } else {
                                onPickerMove(pickerPointer)
                            }
                        }
                    }

                    Box(
                        Modifier.fillMaxWidth()
                            .height(with(density) { gridHeight.toDp() })
                            .onGloballyPositioned { gridCoordinates = it }
                            .thenIf(anyDrag) {
                                // NothingOS shows the cells while something is dragged: lines
                                // halfway through the gaps and a rounded frame around the grid
                                Modifier.drawBehind {
                                    val halfColumnGap = columnGap / 2f
                                    val halfRowGap = rowGap / 2f
                                    val top = -halfRowGap
                                    val bottom = gridHeight + halfRowGap
                                    for (c in 1 until columns) {
                                        val x = c * (cellWidth + columnGap) - halfColumnGap
                                        drawLine(
                                            gridLineColor,
                                            Offset(x, top),
                                            Offset(x, bottom),
                                            gridLineWidth,
                                        )
                                    }
                                    for (r in 1 until rows) {
                                        val y = r * (rowHeight + rowGap) - halfRowGap
                                        drawLine(
                                            gridLineColor,
                                            Offset(-halfColumnGap, y),
                                            Offset(size.width + halfColumnGap, y),
                                            gridLineWidth,
                                        )
                                    }
                                    drawRoundRect(
                                        color = gridLineColor,
                                        topLeft = Offset(-halfColumnGap, top),
                                        size = Size(size.width + columnGap, bottom - top),
                                        cornerRadius = CornerRadius(gridCornerRadius),
                                        style = Stroke(gridLineWidth),
                                    )
                                }
                            }
                    ) {
                        order.forEachIndexed { index, ref ->
                            key(ref) {
                                val placement = placements[index]
                                val isDragged = ref == dragged
                                val animatedOrigin by
                                    animateIntOffsetAsState(
                                        pieceOrigin(placement),
                                        label = "QSEditPiecePosition",
                                    )
                                val pieceSize = pieceSizeOf(placement)
                                Box(
                                    Modifier.offset {
                                            if (isDragged) {
                                                dragOrigin +
                                                    IntOffset(
                                                        dragOffset.x.roundToInt(),
                                                        dragOffset.y.roundToInt(),
                                                    )
                                            } else {
                                                animatedOrigin
                                            }
                                        }
                                        .size(
                                            with(density) { pieceSize.width.toDp() },
                                            with(density) { pieceSize.height.toDp() },
                                        )
                                        .zIndex(if (isDragged) 1f else 0f)
                                ) {
                                    if (ref == pickerDragged) {
                                        // Where the piece from the picker will go
                                        Box(
                                            Modifier.fillMaxSize()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    colorResource(R.color.somethingos_qs_tile)
                                                )
                                        )
                                    } else {
                                        SomethingEditPieceContent(
                                            ref = ref,
                                            size = sizes[index],
                                            liveTiles = liveTiles,
                                            editTiles = editTilesBySpec,
                                            sliders = sliders,
                                        )
                                        // Covers the piece, so sliders don't react while editing
                                        Box(
                                            Modifier.matchParentSize().pointerInput(ref) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = { touch ->
                                                        dragTouch = touch
                                                        onStart(ref)
                                                    },
                                                    onDrag = { change, amount ->
                                                        change.consume()
                                                        onMove(amount)
                                                    },
                                                    onDragEnd = { onEnd() },
                                                    onDragCancel = { onEnd() },
                                                )
                                            }
                                        )
                                        if (!isDragged) {
                                            val removable =
                                                when (ref) {
                                                    is SomethingPieceRef.Tile ->
                                                        editTilesBySpec[ref.spec]?.isRemovable == true
                                                    is SomethingPieceRef.Slider -> true
                                                }
                                            if (removable) {
                                                SomethingEditBadge(
                                                    iconRes = R.drawable.somethingos_ic_qs_edit_remove,
                                                    contentDescription =
                                                        stringResource(
                                                            R.string.somethingos_qs_edit_remove
                                                        ),
                                                    modifier =
                                                        Modifier.align(Alignment.TopStart)
                                                            .offset(x = (-6).dp, y = (-6).dp),
                                                ) {
                                                    when (ref) {
                                                        is SomethingPieceRef.Tile ->
                                                            onEditAction(EditAction.RemoveTile(ref.spec))
                                                        is SomethingPieceRef.Slider ->
                                                            onSetSliderIndex(
                                                                ref.slider,
                                                                SomethingQsPiece.SLIDER_HIDDEN,
                                                            )
                                                    }
                                                }
                                            }
                                            if (ref is SomethingPieceRef.Tile) {
                                                SomethingEditBadge(
                                                    iconRes = R.drawable.somethingos_ic_qs_edit_resize,
                                                    contentDescription =
                                                        stringResource(
                                                            R.string.somethingos_qs_edit_resize
                                                        ),
                                                    modifier =
                                                        Modifier.align(Alignment.BottomEnd)
                                                            .offset(x = 6.dp, y = 6.dp),
                                                ) {
                                                    cycleSize(ref.spec)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.systemBars))
            }
        }

        val sheetAlpha by
            animateFloatAsState(if (sheetFaded) 0f else 1f, label = "QSEditPickerAlpha")
        androidx.compose.animation.AnimatedVisibility(
            visible = showAddSheet,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            // Faded rather than removed while one of its items is dragged, so the drag goes on
            SomethingAddTilesSheet(
                modifier = Modifier.graphicsLayer { alpha = sheetAlpha },
                onDismiss = { showAddSheet = false },
            ) {
                SomethingTilePicker(
                    availableTiles = allTiles.filter { !it.isCurrent },
                    hiddenSliders = hiddenSliders,
                    columns = columns,
                    onAddTile = { onEditAction(EditAction.AddTile(it)) }, // Add to the end
                    onAddSlider = { onSetSliderIndex(it, currentSpecs.size) },
                    dragHandler = pickerDragHandler,
                )
            }
        }

        // The icon of the piece dragged from the picker follows the finger
        val dragIcon = pickerDragIcon
        if (pickerDragged != null && dragIcon != null) {
            val iconBox = 56.dp
            Box(
                Modifier.offset {
                        val origin = rootCoordinates?.takeIf { it.isAttached }?.positionInRoot()
                        val half = iconBox.toPx() / 2f
                        val p = pickerPointer - (origin ?: Offset.Zero)
                        IntOffset((p.x - half).roundToInt(), (p.y - half).roundToInt())
                    }
                    .size(iconBox)
                    .zIndex(2f),
                contentAlignment = Alignment.Center,
            ) {
                dragIcon(colorResource(R.color.somethingos_qs_tile_label))
            }
        }
    }
}

@Composable
private fun SomethingEditPieceContent(
    ref: SomethingPieceRef,
    size: SomethingTileSize,
    liveTiles: Map<TileSpec, TileViewModel>?,
    editTiles: Map<TileSpec, EditTileViewModel>,
    sliders: SomethingQsSliderContent?,
) {
    when (ref) {
        is SomethingPieceRef.Tile -> {
            val live = liveTiles?.get(ref.spec)
            if (live != null) {
                SomethingStaticTile(live, size, Modifier.fillMaxSize())
            } else {
                // No live tile (yet): a plain tile with the name
                Box(
                    Modifier.fillMaxSize()
                        .clip(RoundedCornerShape(InactiveTileCornerRadius))
                        .background(colorResource(R.color.somethingos_qs_tile)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = editTiles[ref.spec]?.label?.text ?: ref.spec.spec,
                        color = colorResource(R.color.somethingos_qs_tile_label),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
        }
        is SomethingPieceRef.Slider ->
            if (ref.slider == SomethingQsPiece.MEDIA_VOLUME) {
                sliders?.mediaVolume?.invoke(Modifier.fillMaxSize())
            } else {
                sliders?.brightness?.invoke(Modifier.fillMaxSize())
            }
    }
}

/** A small round badge on a piece in edit mode (remove or resize). */
@Composable
private fun SomethingEditBadge(
    iconRes: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(colorResource(R.color.somethingos_qs_tile_icon_circle))
                .clickable(onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = colorResource(R.color.somethingos_qs_tile_label),
            modifier = Modifier.size(14.dp),
        )
    }
}
