/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.content.ComponentName
import android.content.res.Configuration
import android.text.format.DateFormat
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.plugins.keyguard.ui.clocks.ClockController
import com.android.systemui.plugins.keyguard.ui.clocks.ClockSettings
import com.android.systemui.plugins.keyguard.ui.clocks.ThemeConfig
import com.android.systemui.plugins.keyguard.ui.clocks.TimeFormatKind
import com.android.systemui.res.R
import com.android.systemui.shared.clocks.ClockRegistry
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Which sheet (or pop-up) the editor shows. */
internal enum class EditorSheet {
    NONE,
    WIDGETS,
    WIDGET_SIZES,
    TILE_CHOICE,
    CLOCK,
    SHORTCUTS,
    WALLPAPER,
    EFFECTS,
}

/** Something that can be added from the Widgets sheet: one of our widgets, or a QS widget. */
internal sealed class EditorWidgetEntry {
    abstract val label: String
    abstract val description: String
    abstract val sizes: List<SomethingWidgetSize>

    data class App(val provider: SomethingWidgetProvider) : EditorWidgetEntry() {
        override val label = provider.label
        override val description = provider.description
        override val sizes = provider.sizes
    }

    data class Tile(override val label: String, override val description: String) :
        EditorWidgetEntry() {
        override val sizes = SomethingLockscreenWidgets.TILE_SIZES
    }
}

/**
 * A widget being dragged: a new one from the sizes sheet ([entry]) or one on the grid being
 * moved ([moving]). [centre] is the finger's position in root coordinates.
 */
@Stable
internal class EditorDrag {
    var entry by mutableStateOf<EditorWidgetEntry?>(null)
    var moving by mutableStateOf<SomethingEditorItem?>(null)
    var size by mutableStateOf(SomethingWidgetSize(1, 1))
    var centre by mutableStateOf(Offset.Zero)
    val active: Boolean
        get() = entry != null || moving != null

    fun clear() {
        entry = null
        moving = null
    }
}

/** NothingOS's editor colours: dark sheets, white text, white pill buttons. */
internal object EditorColours {
    val Sheet = Color(0xFF1B1B1B)
    val Card = Color(0xFF2B2B2B)
    val Text = Color.White
    val SecondaryText = Color(0xB3FFFFFF)
    val Frame = Color(0x66FFFFFF)
    val GridLine = Color(0x22FFFFFF)
    val Remove = Color(0xFFD71921)
    val Scrim = Color(0x00000000)
}

/** The whole editor screen. */
@Composable
fun SomethingLockscreenEditor(
    model: SomethingLockscreenEditorModel,
    clockRegistry: ClockRegistry,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    onPickPhoto: () -> Unit,
    onNoSpace: () -> Unit,
    onConfigure: (appWidgetId: Int) -> Unit,
) {
    val configuration = LocalConfiguration.current
    val isTablet = configuration.smallestScreenWidthDp >= 600
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val landscapeTablet = isTablet && !isPortrait
    val rows = model.rows(landscapeTablet)
    val largeClock = !(model.expanded || (landscapeTablet && model.expandedLandscape))
    val density = LocalDensity.current

    var sheet by remember { mutableStateOf(EditorSheet.NONE) }
    var sizesFor by remember { mutableStateOf<EditorWidgetEntry?>(null) }
    var shortcutSlot by remember { mutableStateOf<String?>(null) }
    var tileItemId by remember { mutableStateOf<Long?>(null) }
    val drag = remember { EditorDrag() }
    var gridBounds by remember { mutableStateOf(Rect.Zero) }
    // Read again each time the Widgets sheet opens (the list can be empty just after boot)
    var providers by remember { mutableStateOf(model.widgets.providers()) }
    LaunchedEffect(sheet) {
        if (sheet == EditorSheet.WIDGETS) providers = model.widgets.providers()
    }

    /** Adds [entry] at [cell] (or the first free spot); a QS widget then asks for its tile. */
    fun add(entry: EditorWidgetEntry, size: SomethingWidgetSize, cell: Pair<Int, Int>?) {
        val item =
            when (entry) {
                is EditorWidgetEntry.App ->
                    model.add(
                        SomethingLockscreenWidget.KIND_APP,
                        entry.provider.provider.flattenToString(),
                        size,
                        rows,
                        cell,
                    )
                is EditorWidgetEntry.Tile ->
                    model.add(SomethingLockscreenWidget.KIND_TILE, "", size, rows, cell)
            }
        when {
            item == null -> onNoSpace()
            entry is EditorWidgetEntry.Tile -> {
                tileItemId = item.id
                sheet = EditorSheet.TILE_CHOICE
            }
            else -> {
                sheet = EditorSheet.NONE
                // A widget with a set-up screen (the weather widget: what it shows) opens it
                if (entry is EditorWidgetEntry.App && entry.provider.configure != null) {
                    onConfigure(item.widget.appWidgetId)
                }
            }
        }
    }

    /** The cell a dragged widget's top left lands on, from the finger position. */
    fun dropCell(): Pair<Int, Int>? {
        if (gridBounds.isEmpty) return null
        // Sizes in pixels, in the grid's proportions (gridSpan / GAP_OF_SIDE)
        val side = gridBounds.width / gridSpan(SomethingLockscreenWidgets.COLUMNS)
        val pitch = side * (1 + GAP_OF_SIDE)
        val left = drag.centre.x - side * gridSpan(drag.size.width) / 2
        val top = drag.centre.y - side * gridSpan(drag.size.height) / 2
        val inside =
            drag.centre.x in gridBounds.left..gridBounds.right &&
                drag.centre.y in gridBounds.top..gridBounds.bottom
        if (!inside) return null
        val x = ((left - gridBounds.left) / pitch).roundToInt()
        val y = ((top - gridBounds.top) / pitch).roundToInt()
        return x.coerceIn(0, SomethingLockscreenWidgets.COLUMNS - drag.size.width) to
            y.coerceIn(0, rows - drag.size.height)
    }

    fun endDrag() {
        val cell = dropCell()
        val moving = drag.moving
        val entry = drag.entry
        val size = drag.size
        drag.clear()
        when {
            moving != null -> if (cell != null) model.move(moving, cell.first, cell.second, rows)
            entry != null && cell != null -> add(entry, size, cell)
            // Let go outside the grid: back to the sizes sheet
            entry != null -> Unit
        }
    }

    // Removing an unchosen Quick settings widget if its tile sheet closes without a choice
    fun closeSheet() {
        if (sheet == EditorSheet.TILE_CHOICE) {
            tileItemId?.let { id ->
                if (model.items.find { it.id == id }?.widget?.target.isNullOrEmpty()) {
                    model.remove(id)
                }
            }
        }
        sheet = EditorSheet.NONE
    }

    val contentAlpha by
        animateFloatAsState(
            when {
                drag.active || sheet == EditorSheet.NONE -> 1f
                sheet == EditorSheet.WIDGETS ||
                    sheet == EditorSheet.WIDGET_SIZES ||
                    sheet == EditorSheet.EFFECTS -> 0.6f
                else -> 0.35f
            },
            label = "contentAlpha",
        )

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The lock screen wallpaper, as the lock screen shows it
        model.wallpaper?.let { bitmap ->
            val image = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // The clock and widget grid, where the lock screen has them
        BoxWithConstraints(Modifier.fillMaxSize().alpha(contentAlpha)) {
            val columnWidth: Dp
            val columnX: Dp
            if (landscapeTablet) {
                val half = maxWidth / 2
                columnWidth = minOf(ColumnWidth, half - 48.dp)
                val inHalf = (half - columnWidth) / 2
                columnX = if (model.inverted) half + inHalf else inHalf
            } else if (isTablet) {
                columnWidth = minOf(ColumnWidth, maxWidth - 32.dp)
                columnX = (maxWidth - columnWidth) / 2
            } else {
                columnWidth = maxWidth - 32.dp
                columnX = 16.dp
            }
            val top = maxOf(maxHeight * TOP_SPACE, TopBarSpace)
            Column(Modifier.offset(x = columnX, y = top).width(columnWidth)) {
                ClockFrame(
                    model,
                    clockRegistry,
                    largeClock,
                    onClick = { sheet = EditorSheet.CLOCK },
                )
                Spacer(Modifier.height(if (largeClock) 24.dp else 12.dp))
                GridFrame(
                    model = model,
                    rows = rows,
                    drag = drag,
                    providers = providers,
                    dropCell = if (drag.active) dropCell() else null,
                    onBounds = { gridBounds = it },
                    onOpenWidgets = { sheet = EditorSheet.WIDGETS },
                    onTileClick = { item ->
                        tileItemId = item.id
                        sheet = EditorSheet.TILE_CHOICE
                    },
                    onAppWidgetClick = { item -> onConfigure(item.widget.appWidgetId) },
                    onDragEnd = ::endDrag,
                )
            }
        }

        // Cancel / Done
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)
                .alpha(contentAlpha),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PillButton(stringResource(R.string.somethingos_ls_editor_cancel), onCancel)
            PillButton(stringResource(R.string.somethingos_ls_editor_done), onDone)
        }

        // Bottom corners: wallpaper and effects above the two shortcuts
        BottomControls(
            model,
            modifier = Modifier.alpha(contentAlpha),
            onWallpaper = { sheet = EditorSheet.WALLPAPER },
            onEffects = { sheet = EditorSheet.EFFECTS },
            onShortcut = { slot ->
                shortcutSlot = slot
                sheet = EditorSheet.SHORTCUTS
            },
        )

        // Tapping outside a sheet closes it
        if (sheet != EditorSheet.NONE && !drag.active) {
            Box(
                Modifier.fillMaxSize().background(EditorColours.Scrim).pointerInput(sheet) {
                    detectTapGestures { closeSheet() }
                }
            )
        }

        if (sheet == EditorSheet.EFFECTS) {
            EffectsPopup(
                Modifier.align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 140.dp)
            )
        }

        // Sheets: a card at the bottom (tablets: bottom right in landscape, away from the
        // clock and widgets; bottom centre in portrait), full width on phones
        val sheetAlignment =
            when {
                landscapeTablet && model.inverted -> Alignment.BottomStart
                landscapeTablet -> Alignment.BottomEnd
                else -> Alignment.BottomCenter
            }
        val sheetModifier =
            Modifier.align(sheetAlignment)
                .then(
                    if (isTablet) Modifier.padding(horizontal = 24.dp).width(SheetWidth)
                    else Modifier.fillMaxWidth()
                )
                .heightIn(max = configuration.screenHeightDp.dp * if (isPortrait) 0.62f else 0.85f)
                // Hidden (but still there, so the drag carries on) while dragging a widget
                .graphicsLayer { alpha = if (drag.active) 0f else 1f }
        val visibleSheet = sheet.takeIf { it != EditorSheet.NONE && it != EditorSheet.EFFECTS }
        // Keeps the last sheet's content while it slides away
        var shownSheet by remember { mutableStateOf(EditorSheet.NONE) }
        if (visibleSheet != null) shownSheet = visibleSheet
        AnimatedVisibility(
            visible = visibleSheet != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = sheetModifier,
        ) {
            EditorSheetCard {
                when (shownSheet) {
                    EditorSheet.WIDGETS ->
                        WidgetsSheet(
                            model,
                            isTablet = isTablet,
                            providers = providers,
                            onEntry = { entry ->
                                sizesFor = entry
                                sheet = EditorSheet.WIDGET_SIZES
                            },
                        )
                    EditorSheet.WIDGET_SIZES ->
                        sizesFor?.let { entry ->
                            WidgetSizesSheet(
                                model = model,
                                entry = entry,
                                cellSize =
                                    with(density) {
                                        (gridBounds.width /
                                                gridSpan(SomethingLockscreenWidgets.COLUMNS))
                                            .toDp()
                                    },
                                drag = drag,
                                onBack = { sheet = EditorSheet.WIDGETS },
                                onAdd = { size -> add(entry, size, null) },
                                onDragEnd = ::endDrag,
                            )
                        }
                    EditorSheet.TILE_CHOICE ->
                        TileChoiceSheet(model) { spec ->
                            tileItemId?.let { model.setTile(it, spec) }
                            sheet = EditorSheet.NONE
                        }
                    EditorSheet.CLOCK -> ClockSheet(model, clockRegistry, largeClock)
                    EditorSheet.SHORTCUTS ->
                        shortcutSlot?.let { slot -> ShortcutsSheet(model, slot) }
                    EditorSheet.WALLPAPER ->
                        WallpaperSheet(
                            model,
                            onClose = { sheet = EditorSheet.NONE },
                            onPickPhoto = onPickPhoto,
                        )
                    else -> Unit
                }
            }
        }

        // The widget being dragged, under the finger
        if (drag.active) {
            val side = gridBounds.width / gridSpan(SomethingLockscreenWidgets.COLUMNS)
            if (side > 0f) {
                val widthPx = side * gridSpan(drag.size.width)
                val heightPx = side * gridSpan(drag.size.height)
                Box(
                    Modifier.offset {
                            IntOffset(
                                (drag.centre.x - widthPx / 2).roundToInt(),
                                (drag.centre.y - heightPx / 2).roundToInt(),
                            )
                        }
                        .size(with(density) { widthPx.toDp() }, with(density) { heightPx.toDp() })
                        .graphicsLayer {
                            scaleX = 1.05f
                            scaleY = 1.05f
                            alpha = 0.9f
                        }
                ) {
                    val moving = drag.moving
                    val entry = drag.entry
                    // An app widget being moved is shown by its preview: a second live view of
                    // the same widget would take its updates away from the one on the grid.
                    val movingProvider =
                        moving?.widget?.takeIf { it.kind == SomethingLockscreenWidget.KIND_APP }?.let {
                            widget ->
                            val component = ComponentName.unflattenFromString(widget.target)
                            providers.find { it.provider == component }
                        }
                    when {
                        movingProvider != null -> AppWidgetPreview(movingProvider)
                        moving != null ->
                            SomethingWidgetCell(model.widgets, moving.widget, clickable = false)
                        entry != null -> EntryPreview(model, entry, drag.size)
                    }
                }
            }
        }
    }
}

/** The clock in its frame: the big clock, or the small clock line with the date. */
@Composable
private fun ClockFrame(
    model: SomethingLockscreenEditorModel,
    clockRegistry: ClockRegistry,
    largeClock: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth()
            .clip(FrameShape)
            .border(1.dp, EditorColours.Frame, FrameShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (largeClock) {
            LargeClockPreview(
                clockRegistry,
                model.clockId,
                model.seedColor,
                Modifier.fillMaxWidth().wrapContentHeight(),
            )
        } else {
            SmallClockLine(
                colour = model.seedColor?.let { Color(it) } ?: Color.White,
                centred = model.smallClockCentred,
            )
        }
    }
}

/** The time, updated every minute. */
@Composable
private fun rememberNow(): Date {
    val now by
        produceState(Date()) {
            while (true) {
                val millis = System.currentTimeMillis()
                delay(60_000 - millis % 60_000)
                value = Date()
            }
        }
    return now
}

/**
 * NothingOS's small clock line: "12:28  Thu 24 Dec", in the UI font. Used by the editor and by
 * the lock screen with Expand widget area on (LockscreenUpperRegionElementProvider).
 */
@Composable
fun SmallClockLine(colour: Color, centred: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now = rememberNow()
    val time = DateFormat.getTimeFormat(context).format(now)
    val date =
        DateFormat.format(
                DateFormat.getBestDateTimePattern(
                    context.resources.configuration.locales[0],
                    "EEEdMMM",
                ),
                now,
            )
            .toString()
    Box(
        modifier.fillMaxWidth(),
        contentAlignment = if (centred) Alignment.Center else Alignment.CenterStart,
    ) {
        Text("$time   $date", color = colour, fontSize = 20.sp)
    }
}

/**
 * The big clock, drawn by the clock face itself (a preview clock from [ClockRegistry], as
 * Wallpaper & style does), in the colour picked. Falls back to plain text if the face can't be
 * created.
 */
@Composable
private fun LargeClockPreview(
    clockRegistry: ClockRegistry,
    clockId: String,
    seedColor: Int?,
    modifier: Modifier,
) {
    val context = LocalContext.current
    var controller by remember { mutableStateOf<ClockController?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(clockId, seedColor) {
        controller =
            try {
                clockRegistry
                    .createPreviewClockAsync(context, ClockSettings(clockId, seedColor))
                    .await()
                    .also { clock ->
                        clock.initialize(isDarkTheme = true, dozeFraction = 0f, foldFraction = 0f)
                        // 24-hour time, time zone and locale, as the lock screen tells its clock
                        clock.events.onTimeFormatChanged(TimeFormatKind.getFromContext(context))
                        clock.events.onTimeZoneChanged(android.icu.util.TimeZone.getDefault())
                        clock.events.onLocaleChanged(java.util.Locale.getDefault())
                        val theme = ThemeConfig(isDarkTheme = true, seedColor = seedColor)
                        clock.largeClock.events.onThemeChanged(theme)
                        clock.largeClock.events.onTimeTick()
                    }
            } catch (e: Exception) {
                failed = true
                null
            }
        while (true) {
            val millis = System.currentTimeMillis()
            delay(60_000 - millis % 60_000)
            controller?.largeClock?.events?.onTimeTick()
        }
    }
    val clock = controller
    if (clock == null) {
        if (failed) {
            val now = rememberNow()
            Text(
                DateFormat.getTimeFormat(context).format(now),
                color = seedColor?.let { Color(it) } ?: Color.White,
                fontSize = 96.sp,
                modifier = modifier,
            )
        } else {
            Spacer(modifier.height(160.dp))
        }
        return
    }
    key(clock) {
        AndroidView(
            factory = { viewContext ->
                val view = clock.largeClock.view
                (view.parent as? ViewGroup)?.removeView(view)
                FrameLayout(viewContext).apply {
                    addView(
                        view,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ),
                    )
                }
            },
            modifier = modifier,
        )
    }
}

/**
 * The widget grid in its frame, with faint cell lines, a red − on each widget, long-press to
 * move one, and a tap on the empty area to open the Widgets sheet.
 */
@Composable
private fun GridFrame(
    model: SomethingLockscreenEditorModel,
    rows: Int,
    drag: EditorDrag,
    providers: List<SomethingWidgetProvider>,
    dropCell: Pair<Int, Int>?,
    onBounds: (Rect) -> Unit,
    onOpenWidgets: () -> Unit,
    onTileClick: (SomethingEditorItem) -> Unit,
    onAppWidgetClick: (SomethingEditorItem) -> Unit,
    onDragEnd: () -> Unit,
) {
    val removeLabel = stringResource(R.string.somethingos_ls_editor_remove_widget)
    // The frame sits a little outside the grid (NothingOS); the grid itself is where the lock
    // screen draws it, at the lock screen's proportions.
    Box(
        Modifier.fillMaxWidth()
            .border(1.dp, EditorColours.Frame, FrameShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onOpenWidgets,
            )
            .padding(FrameInset)
    ) {
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .aspectRatio(gridAspect(rows))
            .onGloballyPositioned { onBounds(it.boundsInRoot()) }
    ) {
        val side = gridSide(maxWidth)
        val pitch = gridPitch(side)
        // Faint cell lines down the middle of the gaps, as on NothingOS
        Canvas(Modifier.fillMaxSize()) {
            val pitchPx = pitch.toPx()
            val half = (pitch - side).toPx() / 2
            for (i in 1 until SomethingLockscreenWidgets.COLUMNS) {
                val x = pitchPx * i - half
                drawLine(EditorColours.GridLine, Offset(x, 0f), Offset(x, size.height))
            }
            for (j in 1 until rows) {
                val y = pitchPx * j - half
                drawLine(EditorColours.GridLine, Offset(0f, y), Offset(size.width, y))
            }
        }
        // Where a dragged widget would land
        if (dropCell != null) {
            val fits =
                model.fits(
                    dropCell.first,
                    dropCell.second,
                    drag.size.width,
                    drag.size.height,
                    rows,
                    ignore = drag.moving?.id,
                )
            Box(
                Modifier.offset(x = pitch * dropCell.first, y = pitch * dropCell.second)
                    .size(side * gridSpan(drag.size.width), side * gridSpan(drag.size.height))
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (fits) Color(0x40FFFFFF) else Color(0x40D71921))
            )
        }
        for (item in model.items) {
            val widget = item.widget
            if (widget.y + widget.height > rows) continue
            val beingMoved = drag.moving?.id == item.id
            key(item.id, widget.appWidgetId) {
                var origin by remember { mutableStateOf(Offset.Zero) }
                Box(
                    Modifier.offset(x = pitch * widget.x, y = pitch * widget.y)
                        .size(
                            width = side * gridSpan(widget.width),
                            height = side * gridSpan(widget.height),
                        )
                        .alpha(if (beingMoved) 0.25f else 1f)
                        .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
                ) {
                    Box(Modifier.fillMaxSize()) {
                        SomethingWidgetCell(model.widgets, widget, clickable = false)
                    }
                    // Catches touches, so widgets don't open apps or toggle while editing;
                    // long-press and drag moves the widget, a tap on a Quick settings widget
                    // changes its tile.
                    Box(
                        Modifier.fillMaxSize()
                            .pointerInput(item) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { offset ->
                                        drag.size = SomethingWidgetSize(widget.width, widget.height)
                                        drag.centre = origin + offset
                                        drag.moving = item
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        drag.centre += amount
                                    },
                                    onDragEnd = onDragEnd,
                                    onDragCancel = { drag.clear() },
                                )
                            }
                            .pointerInput(item) {
                                detectTapGestures {
                                    if (widget.kind == SomethingLockscreenWidget.KIND_TILE) {
                                        onTileClick(item)
                                    } else {
                                        // Its set-up screen, if it has one
                                        onAppWidgetClick(item)
                                    }
                                }
                            }
                    )
                    // The red − (NothingOS)
                    Box(
                        Modifier.align(Alignment.TopStart)
                            .offset((-6).dp, (-6).dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(EditorColours.Remove)
                            .clickable { model.remove(item.id) }
                            .semantics { contentDescription = removeLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.size(12.dp)) {
                            drawLine(
                                Color.White,
                                Offset(0f, size.height / 2),
                                Offset(size.width, size.height / 2),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
            }
        }
        // An empty grid says what to do
        if (model.items.none { it.widget.y + it.widget.height <= rows }) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PlusGlyph(Modifier.size(28.dp), EditorColours.SecondaryText)
            }
        }
    }
    }
}

/** A white pill button (Cancel, Done). */
@Composable
private fun PillButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape)
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(label, color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/** Wallpaper thumbnail and effects button, each above a shortcut button. */
@Composable
private fun BottomControls(
    model: SomethingLockscreenEditorModel,
    modifier: Modifier,
    onWallpaper: () -> Unit,
    onEffects: () -> Unit,
    onShortcut: (String) -> Unit,
) {
    Box(modifier.fillMaxSize().navigationBarsPadding().padding(24.dp)) {
        Column(
            Modifier.align(Alignment.BottomStart),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.size(width = 40.dp, height = 48.dp)
                    .clip(shape)
                    .background(Color.DarkGray)
                    .border(1.dp, Color.White, shape)
                    .clickable(onClick = onWallpaper)
            ) {
                model.wallpaper?.let { bitmap ->
                    val image = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        image,
                        contentDescription =
                            stringResource(R.string.somethingos_ls_editor_wallpaper_gallery),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(48.dp))
            ShortcutButton(model, SomethingLockscreenEditorModel.SLOTS[0], onShortcut)
        }
        Column(
            Modifier.align(Alignment.BottomEnd),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val effects = stringResource(R.string.somethingos_ls_editor_effects)
            Box(
                Modifier.size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEffects)
                    .semantics { contentDescription = effects },
                contentAlignment = Alignment.Center,
            ) {
                LayersGlyph(Modifier.size(26.dp), Color.White)
            }
            Spacer(Modifier.height(48.dp))
            ShortcutButton(model, SomethingLockscreenEditorModel.SLOTS[1], onShortcut)
        }
    }
}

/** A lock screen shortcut as the lock screen shows it: its icon in a dark circle. */
@Composable
private fun ShortcutButton(
    model: SomethingLockscreenEditorModel,
    slot: String,
    onShortcut: (String) -> Unit,
) {
    val id = model.shortcuts[slot]
    val choice = model.shortcutChoices.find { it.id == id }
    Box(
        Modifier.size(56.dp)
            .clip(CircleShape)
            .background(Color(0x59000000))
            .border(1.dp, Color(0x33FFFFFF), CircleShape)
            .clickable { onShortcut(slot) },
        contentAlignment = Alignment.Center,
    ) {
        if (choice != null) {
            ResourceIcon(choice.iconResourceId, Color.White, Modifier.size(24.dp))
        } else {
            PlusGlyph(Modifier.size(20.dp), EditorColours.SecondaryText)
        }
    }
}

/** A SystemUI drawable, tinted. */
@Composable
internal fun ResourceIcon(resId: Int, tint: Color, modifier: Modifier) {
    AndroidView(
        factory = { android.widget.ImageView(it) },
        update = { view ->
            try {
                view.setImageResource(resId)
            } catch (e: RuntimeException) {
                view.setImageDrawable(null)
            }
            view.imageTintList = android.content.res.ColorStateList.valueOf(tint.toArgb())
        },
        modifier = modifier,
    )
}

/** Wallpaper effects: Depth needs NothingOS's subject cut-out, which we don't have yet. */
@Composable
private fun EffectsPopup(modifier: Modifier) {
    Column(
        modifier.width(240.dp).clip(RoundedCornerShape(20.dp)).background(EditorColours.Sheet)
    ) {
        EffectRow(stringResource(R.string.somethingos_ls_editor_depth), enabled = false, selected = false)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
        EffectRow(stringResource(R.string.somethingos_ls_editor_no_effect), enabled = true, selected = true)
    }
}

@Composable
private fun EffectRow(label: String, enabled: Boolean, selected: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp).alpha(
            if (enabled) 1f else 0.4f
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
        RadioDot(selected)
    }
}

/** NothingOS-style radio: a ring, filled white with a dark centre when chosen. */
@Composable
internal fun RadioDot(selected: Boolean) {
    Canvas(Modifier.size(22.dp)) {
        val r = size.minDimension / 2
        if (selected) {
            drawCircle(Color.White, r)
            drawCircle(Color.Black, r * 0.42f)
        } else {
            drawCircle(Color(0x99FFFFFF), r - 1.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        }
    }
}

// ---- Simple glyphs, drawn so the editor needs no icon resources -----------------------------

@Composable
internal fun PlusGlyph(modifier: Modifier, colour: Color) {
    Canvas(modifier) {
        val w = 2.dp.toPx()
        drawLine(colour, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), w, StrokeCap.Round)
        drawLine(colour, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), w, StrokeCap.Round)
    }
}

@Composable
internal fun CloseGlyph(modifier: Modifier, colour: Color) {
    Canvas(modifier) {
        val w = 2.dp.toPx()
        drawLine(colour, Offset(0f, 0f), Offset(size.width, size.height), w, StrokeCap.Round)
        drawLine(colour, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
    }
}

@Composable
internal fun BackGlyph(modifier: Modifier, colour: Color) {
    Canvas(modifier) {
        val w = 2.dp.toPx()
        drawLine(colour, Offset(size.width * 0.65f, 0f), Offset(size.width * 0.2f, size.height / 2), w, StrokeCap.Round)
        drawLine(colour, Offset(size.width * 0.2f, size.height / 2), Offset(size.width * 0.65f, size.height), w, StrokeCap.Round)
    }
}

/** Two stacked layers (the wallpaper effects button). */
@Composable
private fun LayersGlyph(modifier: Modifier, colour: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun diamond(top: Float, fill: Boolean) {
            val path =
                androidx.compose.ui.graphics.Path().apply {
                    moveTo(w / 2, top)
                    lineTo(w, top + h * 0.25f)
                    lineTo(w / 2, top + h * 0.5f)
                    lineTo(0f, top + h * 0.25f)
                    close()
                }
            if (fill) drawPath(path, colour)
            else drawPath(path, colour, style = androidx.compose.ui.graphics.drawscope.Stroke(1.8.dp.toPx()))
        }
        diamond(h * 0.4f, fill = false)
        diamond(h * 0.1f, fill = true)
    }
}

/** The card the sheets sit in. */
@Composable
private fun EditorSheetCard(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(EditorColours.Sheet)
            // Taps inside the sheet don't reach the scrim behind it
            .pointerInput(Unit) { detectTapGestures {} }
            .navigationBarsPadding()
            .padding(top = 20.dp, bottom = 12.dp)
    ) {
        content()
    }
}

/** Space above the column (as on the lock screen: a share of the height). */
private const val TOP_SPACE = 0.08f
/** At least this much, to leave room for Cancel and Done. */
private val TopBarSpace = 88.dp
/** The lock screen column's width on tablets (the notification panel's). */
private val ColumnWidth = 440.dp
private val SheetWidth = 440.dp
internal val FrameShape = RoundedCornerShape(20.dp)
/** Space between the widget area's frame and the widgets. */
private val FrameInset = 10.dp
