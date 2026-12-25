/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.content.res.ColorStateList
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.plugins.qs.QSTile

/**
 * The grid's proportions, measured on NothingOS (Phone (4a) Pro): the gap between widgets is a
 * quarter of a 1 x 1 widget's side, and there's no margin round the outside, so the outer
 * widgets line up with the clock and notifications. Sizes are in "sides" (a 1 x 1 widget).
 */
internal const val GAP_OF_SIDE = 0.25f

/** How many sides [cells] cells take: the widgets plus the gaps between them. */
internal fun gridSpan(cells: Int): Float = cells + (cells - 1) * GAP_OF_SIDE

/** Width over height of a grid with [rows] rows. */
internal fun gridAspect(rows: Int): Float =
    gridSpan(SomethingLockscreenWidgets.COLUMNS) / gridSpan(rows)

/** A 1 x 1 widget's side in a grid [width] wide. */
internal fun gridSide(width: Dp): Dp = width / gridSpan(SomethingLockscreenWidgets.COLUMNS)

/** From one cell's start to the next one's. */
internal fun gridPitch(side: Dp): Dp = side * (1 + GAP_OF_SIDE)
/** Outline width in AOD (NothingOS draws widgets as white outlines on black). */
private val AodOutline = 1.5.dp

/**
 * The SomethingOS lock screen widget grid: [SomethingLockscreenWidgets.COLUMNS] square cells
 * across [modifier]'s width and [rows] rows ([SomethingLockscreenWidgets.rows]: 2, or 4 with
 * Expand widget area). Widgets below the last row stay saved but aren't shown. Draws nothing (and
 * takes no space) when no widgets are placed.
 *
 * In AOD ([dozing]) widgets are drawn as white outlines on black, as on NothingOS: Quick Settings
 * widgets are a dashed outline (solid when on), app widgets are turned into white on black and
 * outlined in their shape.
 */
@Composable
fun SomethingLockscreenWidgetGrid(
    widgets: SomethingLockscreenWidgets,
    rows: Int,
    dozing: Boolean,
    modifier: Modifier = Modifier,
) {
    val items by widgets.widgets.collectAsState()
    // App widget views are made again once the user has unlocked since boot
    val unlocked by widgets.unlocked.collectAsState()
    // Load the layout again whenever the grid appears (picks up changes made with adb).
    LaunchedEffect(Unit) { widgets.refresh() }
    if (items.none { it.y + it.height <= rows }) return
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(gridAspect(rows))) {
        val side = gridSide(maxWidth)
        val pitch = gridPitch(side)
        for (item in items) {
            if (item.y + item.height > rows) continue
            key(item.key, item.appWidgetId, unlocked) {
                Box(
                    Modifier.offset(x = pitch * item.x, y = pitch * item.y)
                        .size(width = side * gridSpan(item.width), height = side * gridSpan(item.height))
                ) {
                    SomethingWidgetCell(widgets, item, dozing)
                }
            }
        }
    }
}

/** One widget, filling its cell (also used by the editor). */
@Composable
internal fun SomethingWidgetCell(
    widgets: SomethingLockscreenWidgets,
    item: SomethingLockscreenWidget,
    dozing: Boolean = false,
    clickable: Boolean = true,
) {
    when (item.kind) {
        SomethingLockscreenWidget.KIND_APP -> AppWidgetCell(widgets, item, dozing)
        SomethingLockscreenWidget.KIND_TILE -> TileWidgetCell(widgets, item, dozing, clickable)
    }
}

/**
 * Turns a widget white on black for AOD: its colours become grey, then a steep curve makes the
 * background (dark in the dark theme, light in the light theme) black and the text and hands
 * white.
 */
private fun aodPaint(darkTheme: Boolean): Paint {
    // Dark theme: grey level 0.2 and below goes black (the widget background, neutral 900, is
    // about 0.1), anything brighter quickly goes white, so coloured text such as the date
    // widget's red day still shows. Light theme: the same, mirrored.
    val k = 5f
    val r = 0.299f * k
    val g = 0.587f * k
    val b = 0.114f * k
    val sign = if (darkTheme) 1f else -1f
    val offset = if (darkTheme) -0.2f * k * 255f else 0.8f * k * 255f
    val row = floatArrayOf(sign * r, sign * g, sign * b, 0f, offset)
    val matrix =
        ColorMatrix(row + row + row + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    return Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
}

/** An app widget from SomethingWidgets, told its size so it can lay itself out. */
@Composable
private fun AppWidgetCell(
    widgets: SomethingLockscreenWidgets,
    item: SomethingLockscreenWidget,
    dozing: Boolean,
) {
    val darkTheme = isSystemInDarkTheme()
    val paint = remember(darkTheme) { aodPaint(darkTheme) }
    // Tall and wide widgets (1 x 2, 2 x 1) are pills; square ones follow their meta-data
    val shape: Shape =
        when {
            item.width != item.height -> RoundedCornerShape(percent = 50)
            remember(item.target) { widgets.shape(item.target) } == SomethingWidgetShape.CIRCLE ->
                CircleShape
            else ->
                RoundedCornerShape(
                    dimensionResource(android.R.dimen.system_app_widget_background_radius)
                )
        }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthDp = maxWidth.value
        val heightDp = maxHeight.value
        AndroidView(
            // The frame blurs the wallpaper behind the widget's shape in Translucent
            factory = { context ->
                SomethingWidgetFrame(context).apply {
                    addView(widgets.createAppWidgetView(context, item) ?: View(context))
                }
            },
            update = { frame ->
                val view = frame.getChildAt(0)
                widgets.setAppWidgetSize(view, widthDp, heightDp)
                widgets.setAod(view, dozing)
                view.setLayerType(
                    if (dozing) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE,
                    if (dozing) paint else null,
                )
                frame.dozing = dozing
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (dozing) {
            Box(Modifier.fillMaxSize().border(AodOutline, Color.White, shape))
        }
    }
}

/** Follows a Quick Settings tile's state while shown. */
@Composable
internal fun rememberTileState(tile: QSTile, listen: Boolean = true): QSTile.State {
    var state by remember(tile) { mutableStateOf(tile.state.copy()) }
    DisposableEffect(tile, listen) {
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
        if (listen) tile.setListening(owner, true)
        tile.refreshState()
        onDispose {
            if (listen) tile.setListening(owner, false)
            tile.removeCallback(callback)
        }
    }
    return state
}

/**
 * A Quick Settings widget: a real Quick Settings tile, so tapping it works without unlocking.
 * 1 x 1 is a circle with the icon, 2 x 1 a pill with the icon and label, 2 x 2 a big circle with
 * the icon and label (NothingOS's three sizes). A tile not chosen yet (the editor, just after
 * adding one) is drawn empty.
 */
@Composable
private fun TileWidgetCell(
    widgets: SomethingLockscreenWidgets,
    item: SomethingLockscreenWidget,
    dozing: Boolean,
    clickable: Boolean,
) {
    val tile = remember(item.target) { item.target.takeIf { it.isNotEmpty() }?.let(widgets::tile) }
    val state = tile?.let { rememberTileState(it) }

    // The same colours as the SomethingWidgets app widgets (widget_background / widget_text:
    // neutral 900 and 50, which SomethingPalette turns into NothingOS's greys); on, the colours
    // swap, like an active Quick Settings tile.
    // SomethingOS styles (Theme & Style), as SomethingWidgets' WidgetStyle: Translucent is a
    // see-through wash over a blur of the wallpaper when off and the picked colour when on;
    // Dynamic uses the wallpaper palette's neutral2 surface and accent1 when on.
    val dark = isSystemInDarkTheme()
    val style = rememberSomethingStyle()
    val surface =
        colorResource(
            when {
                style.dynamic && dark -> android.R.color.system_neutral2_900
                style.dynamic -> android.R.color.system_neutral2_50
                dark -> android.R.color.system_neutral1_900
                else -> android.R.color.system_neutral1_50
            }
        )
    val onSurface =
        colorResource(
            if (dark) android.R.color.system_neutral1_50 else android.R.color.system_neutral1_900
        )
    val dynamicAccent =
        colorResource(
            if (dark) android.R.color.system_accent1_300 else android.R.color.system_accent1_600
        )
    val accent: Color? =
        when {
            style.translucent -> Color(style.accent)
            style.dynamic -> dynamicAccent
            else -> null
        }
    val active = state?.state == Tile.STATE_ACTIVE
    val unavailable = state == null || state.state == Tile.STATE_UNAVAILABLE
    val frosted = style.translucent && !dozing && !active
    val background =
        when {
            dozing -> Color.Black
            active -> accent ?: onSurface
            style.translucent ->
                Color(
                    if (dark) SomethingStyleState.TRANSLUCENT_DARK
                    else SomethingStyleState.TRANSLUCENT_LIGHT
                )
            else -> surface
        }
    // On the accent, black or white, whichever reads better
    val onActive =
        accent?.let { if (it.luminance() > 0.5f) Color.Black else Color.White } ?: surface
    val baseContent = if (dozing) Color.White else if (active) onActive else onSurface
    val content = if (unavailable && !dozing) baseContent.copy(alpha = 0.4f) else baseContent
    val round = item.width == item.height
    val shape = if (round) CircleShape else RoundedCornerShape(percent = 50)
    val label = state?.label?.toString().orEmpty()
    val big = item.width == 2 && item.height == 2

    // Translucent: the wallpaper blurred behind the see-through shape
    Box(Modifier.fillMaxSize()) {
        if (frosted) {
            AndroidView(factory = { SomethingFrostView(it) }, modifier = Modifier.fillMaxSize())
        }
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .clip(shape)
                .background(background)
                .then(
                    if (clickable && tile != null) Modifier.clickable { tile.click(null) }
                    else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            // Icon and label scale with the widget (the shorter side), as on NothingOS
            val side = minOf(maxWidth, maxHeight)
            if (dozing) AodTileOutline(round, dashed = !active)
            if (state == null) return@BoxWithConstraints
            val iconSize = side * if (big) ICON_OF_BIG_CIRCLE else ICON_OF_SIDE
            val labelSize = (side.value * if (big) LABEL_OF_BIG_CIRCLE else LABEL_OF_SIDE).sp
            when {
                big ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = side * 0.12f),
                    ) {
                        TileIcon(state, content, iconSize)
                        Spacer(Modifier.height(side * 0.05f))
                        TileLabel(label, content, labelSize)
                    }
                item.width == 2 ->
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = side * 0.3f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TileIcon(state, content, iconSize)
                        Spacer(Modifier.width(side * 0.15f))
                        TileLabel(label, content, labelSize)
                    }
                else -> TileIcon(state, content, iconSize)
            }
        }
    }
}

/** NothingOS's AOD look for Quick Settings widgets: a white outline, dashed when off. */
@Composable
private fun AodTileOutline(round: Boolean, dashed: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val width = AodOutline.toPx()
        val inset = width / 2
        val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())) else null
        val stroke = Stroke(width = width, pathEffect = effect)
        val w = size.width - width
        val h = size.height - width
        if (round) {
            drawCircle(Color.White, radius = minOf(w, h) / 2, style = stroke)
        } else {
            drawRoundRect(
                Color.White,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(w, h),
                cornerRadius = CornerRadius(h / 2, h / 2),
                style = stroke,
            )
        }
    }
}

/** A 1 x 1 or 2 x 1 Quick Settings widget's icon, as a share of its height (NothingOS: 0.3). */
private const val ICON_OF_SIDE = 0.3f
/** The 2 x 2 big circle's icon, as a share of its diameter. */
private const val ICON_OF_BIG_CIRCLE = 0.2f
/** Label sizes (sp per dp of the shorter side). */
private const val LABEL_OF_SIDE = 0.16f
private const val LABEL_OF_BIG_CIRCLE = 0.08f

@Composable
internal fun TileIcon(state: QSTile.State, tint: Color, size: Dp) {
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
private fun TileLabel(label: String, color: Color, size: TextUnit) {
    Text(
        text = label,
        color = color,
        fontSize = size,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
