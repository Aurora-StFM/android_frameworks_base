/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.content.res.ColorStateList
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.plugins.qs.QSTile

/** Space between widgets on the lock screen grid. */
private val CellGap = 12.dp
/** The grid never grows past this many rows (Expand widget area comes later). */
private const val MAX_ROWS = 6

/**
 * The SomethingOS lock screen widget grid: [SomethingLockscreenWidgets.COLUMNS] square cells
 * across [modifier]'s width, at least [SomethingLockscreenWidgets.ROWS] rows. Draws nothing (and
 * takes no space) when no widgets are placed.
 */
@Composable
fun SomethingLockscreenWidgetGrid(
    widgets: SomethingLockscreenWidgets,
    modifier: Modifier = Modifier,
) {
    val items by widgets.widgets.collectAsState()
    // Load the layout again whenever the grid appears (picks up changes made with adb).
    LaunchedEffect(Unit) { widgets.refresh() }
    if (items.isEmpty()) return
    val rows =
        maxOf(SomethingLockscreenWidgets.ROWS, items.maxOf { it.y + it.height })
            .coerceAtMost(MAX_ROWS)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .aspectRatio(SomethingLockscreenWidgets.COLUMNS.toFloat() / rows)
    ) {
        val cell = maxWidth / SomethingLockscreenWidgets.COLUMNS
        for (item in items) {
            if (item.y + item.height > rows) continue
            key(item.key, item.appWidgetId) {
                Box(
                    Modifier.offset(x = cell * item.x, y = cell * item.y)
                        .size(width = cell * item.width, height = cell * item.height)
                        .padding(CellGap / 2)
                ) {
                    when (item.kind) {
                        SomethingLockscreenWidget.KIND_APP -> AppWidgetCell(widgets, item)
                        SomethingLockscreenWidget.KIND_TILE -> TileWidgetCell(widgets, item)
                    }
                }
            }
        }
    }
}

/** An app widget from SomethingWidgets, told its size so it can lay itself out. */
@Composable
private fun AppWidgetCell(widgets: SomethingLockscreenWidgets, item: SomethingLockscreenWidget) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthDp = maxWidth.value
        val heightDp = maxHeight.value
        AndroidView(
            factory = { context -> widgets.createAppWidgetView(context, item) ?: View(context) },
            update = { view -> widgets.setAppWidgetSize(view, widthDp, heightDp) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * A Quick Settings widget: a real Quick Settings tile, so tapping it works without unlocking.
 * 1 x 1 is a circle with the icon, 2 x 1 a pill with the icon and label, 2 x 2 a big circle with
 * the icon and label (NothingOS's three sizes).
 */
@Composable
private fun TileWidgetCell(widgets: SomethingLockscreenWidgets, item: SomethingLockscreenWidget) {
    val tile = remember(item.target) { widgets.tile(item.target) } ?: return
    var state by remember(tile) { mutableStateOf(tile.state.copy()) }
    DisposableEffect(tile) {
        val mainHandler = Handler(Looper.getMainLooper())
        val owner = Any()
        val callback =
            object : QSTile.Callback {
                override fun onStateChanged(newState: QSTile.State) {
                    val copy = newState.copy()
                    mainHandler.post { state = copy }
                }
            }
        tile.addCallback(callback)
        tile.setListening(owner, true)
        tile.refreshState()
        onDispose {
            tile.setListening(owner, false)
            tile.removeCallback(callback)
        }
    }

    val active = state.state == Tile.STATE_ACTIVE
    val background = if (active) Color.White else Color.White.copy(alpha = 0.18f)
    val content = if (active) Color.Black else Color.White
    val shape = if (item.width == item.height) CircleShape else RoundedCornerShape(percent = 50)
    val label = state.label?.toString().orEmpty()
    val iconSize = if (item.width == 2 && item.height == 2) 36.dp else 24.dp

    Box(
        Modifier.fillMaxSize().clip(shape).background(background).clickable { tile.click(null) },
        contentAlignment = Alignment.Center,
    ) {
        when {
            item.width == 2 && item.height == 2 ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    TileIcon(state, content, iconSize)
                    Spacer(Modifier.height(8.dp))
                    TileLabel(label, content)
                }
            item.width == 2 ->
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TileIcon(state, content, iconSize)
                    Spacer(Modifier.width(10.dp))
                    TileLabel(label, content)
                }
            else -> TileIcon(state, content, iconSize)
        }
    }
}

@Composable
private fun TileIcon(state: QSTile.State, tint: Color, size: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val drawable = (state.icon ?: state.iconSupplier?.get())?.getDrawable(context)
    AndroidView(
        factory = { ImageView(it) },
        update = { view ->
            view.setImageDrawable(drawable)
            view.imageTintList = ColorStateList.valueOf(tint.toArgb())
        },
        modifier = Modifier.size(size),
    )
}

@Composable
private fun TileLabel(label: String, color: Color) {
    Text(
        text = label,
        color = color,
        fontSize = 14.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
