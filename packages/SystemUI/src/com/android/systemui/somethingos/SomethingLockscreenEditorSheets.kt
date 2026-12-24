/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.app.WallpaperColors
import android.graphics.Bitmap
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import com.android.systemui.res.R
import com.android.systemui.shared.clocks.ClockRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "SomethingLsEditor"

/** A sheet's title, centred, with optional back (left) and close (right) buttons. */
@Composable
private fun SheetTitle(title: String, onBack: (() -> Unit)? = null, onClose: (() -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        if (onBack != null) {
            Box(
                Modifier.align(Alignment.CenterStart).size(36.dp).clip(CircleShape).clickable(
                    onClick = onBack
                ),
                contentAlignment = Alignment.Center,
            ) {
                BackGlyph(Modifier.size(width = 10.dp, height = 16.dp), Color.White)
            }
        }
        Text(
            title,
            color = EditorColours.Text,
            fontSize = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center),
        )
        if (onClose != null) {
            val close = stringResource(R.string.somethingos_ls_editor_close)
            Box(
                Modifier.align(Alignment.CenterEnd)
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .semantics { contentDescription = close },
                contentAlignment = Alignment.Center,
            ) {
                CloseGlyph(Modifier.size(14.dp), Color.White)
            }
        }
    }
}

/** A setting row with a switch, in a rounded box (the Expand toggles). */
@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(EditorColours.Card)
            .clickable { onChange(!checked) }
            .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = EditorColours.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = Color.White,
                    checkedBorderColor = Color.White,
                    uncheckedThumbColor = Color(0xFF8A8A8A),
                    uncheckedTrackColor = Color(0xFF3A3A3A),
                    uncheckedBorderColor = Color(0xFF3A3A3A),
                ),
        )
    }
}

// ---- Widgets ---------------------------------------------------------------------------------

/**
 * NothingOS's Widgets sheet: the Expand toggles, then every widget that can be added, two per
 * row (preview and name).
 */
@Composable
internal fun WidgetsSheet(
    model: SomethingLockscreenEditorModel,
    isTablet: Boolean,
    providers: List<SomethingWidgetProvider>,
    onEntry: (EditorWidgetEntry) -> Unit,
) {
    val tileEntry =
        EditorWidgetEntry.Tile(
            stringResource(R.string.somethingos_ls_editor_qs_widget),
            stringResource(R.string.somethingos_ls_editor_qs_widget_description),
        )
    val entries = remember(providers) { providers.map { EditorWidgetEntry.App(it) } } + tileEntry
    Column {
        SheetTitle(stringResource(R.string.somethingos_ls_editor_widgets))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Column(Modifier.padding(bottom = 4.dp)) {
                    SwitchRow(
                        stringResource(R.string.somethingos_ls_editor_expand),
                        model.expanded,
                    ) {
                        model.expanded = it
                    }
                    if (isTablet) {
                        SwitchRow(
                            stringResource(R.string.somethingos_ls_editor_expand_landscape),
                            model.expandedLandscape,
                        ) {
                            model.expandedLandscape = it
                        }
                    }
                }
            }
            items(entries) { entry ->
                Column(
                    Modifier.clip(RoundedCornerShape(20.dp))
                        .background(EditorColours.Card)
                        .clickable { onEntry(entry) }
                        .padding(12.dp)
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        val size = entry.sizes.maxByOrNull { it.width * it.height } ?: entry.sizes[0]
                        Box(Modifier.fillMaxSize(0.9f).aspectRatio(size.width.toFloat() / size.height)) {
                            EntryPreview(model, entry, size)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        entry.label,
                        color = EditorColours.Text,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * One widget's sizes, one page each (swipe, page dots), as on NothingOS: the size, a line about
 * it and the preview at its real proportions. Drag the preview into the widget area, or tap it
 * to add it at the first free spot.
 */
@Composable
internal fun WidgetSizesSheet(
    model: SomethingLockscreenEditorModel,
    entry: EditorWidgetEntry,
    cellSize: Dp,
    drag: EditorDrag,
    onBack: () -> Unit,
    onAdd: (SomethingWidgetSize) -> Unit,
    onDragEnd: () -> Unit,
) {
    val pager = rememberPagerState(pageCount = { entry.sizes.size })
    // A 1 x 1 widget's side: the grid's, so the preview is the real size (smaller if huge)
    val previewCell = if (cellSize > 0.dp) minOf(cellSize, 88.dp) else 72.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SheetTitle(entry.label, onBack = onBack)
        HorizontalPager(pager, modifier = Modifier.fillMaxWidth()) { page ->
            val size = entry.sizes[page]
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.somethingos_ls_editor_size, size.width, size.height),
                    color = EditorColours.Text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    sizeDescription(entry, size),
                    color = EditorColours.SecondaryText,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                var origin by remember { mutableStateOf(Offset.Zero) }
                Box(
                    Modifier.height(previewCell * gridSpan(2))
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(
                                previewCell * gridSpan(size.width),
                                previewCell * gridSpan(size.height),
                            )
                            .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
                            .pointerInput(entry, size) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        drag.size = size
                                        drag.centre = origin + offset
                                        drag.entry = entry
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        drag.centre += amount
                                    },
                                    onDragEnd = onDragEnd,
                                    onDragCancel = { drag.clear() },
                                )
                            }
                            .clickable { onAdd(size) }
                    ) {
                        EntryPreview(model, entry, size)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.somethingos_ls_editor_drag_hint),
                    color = EditorColours.SecondaryText,
                    fontSize = 12.sp,
                )
            }
        }
        if (entry.sizes.size > 1) {
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(entry.sizes.size) { page ->
                    Box(
                        Modifier.size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (page == pager.currentPage) Color.White else Color(0x55FFFFFF)
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun sizeDescription(entry: EditorWidgetEntry, size: SomethingWidgetSize): String =
    when (entry) {
        is EditorWidgetEntry.App -> entry.description
        is EditorWidgetEntry.Tile ->
            stringResource(
                when {
                    size.width == 2 && size.height == 2 -> R.string.somethingos_ls_editor_qs_size_big
                    size.width == 2 -> R.string.somethingos_ls_editor_qs_size_pill
                    else -> R.string.somethingos_ls_editor_qs_size_icon
                }
            )
    }

/**
 * What a widget will look like: an app widget's own preview layout (live: clocks tick), or, for
 * the Quick settings widget, the Do Not Disturb tile at that size.
 */
@Composable
internal fun EntryPreview(
    model: SomethingLockscreenEditorModel,
    entry: EditorWidgetEntry,
    size: SomethingWidgetSize,
) {
    when (entry) {
        is EditorWidgetEntry.App -> AppWidgetPreview(entry.provider)
        is EditorWidgetEntry.Tile ->
            SomethingWidgetCell(
                model.widgets,
                SomethingLockscreenWidget(
                    SomethingLockscreenWidget.KIND_TILE,
                    PREVIEW_TILE,
                    0,
                    0,
                    size.width,
                    size.height,
                ),
                clickable = false,
            )
    }
}

/** The tile the Quick settings widget's preview shows (every device has Do Not Disturb). */
private const val PREVIEW_TILE = "dnd"

@Composable
internal fun AppWidgetPreview(provider: SomethingWidgetProvider) {
    AndroidView(
        factory = { context ->
            FrameLayout(context).apply {
                try {
                    val views = RemoteViews(provider.provider.packageName, provider.previewLayout)
                    addView(
                        views.apply(context, this),
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Couldn't show the preview of ${provider.provider}", e)
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

// ---- Quick settings widget: which tile ---------------------------------------------------------

/** NothingOS's "Quick settings widget" list: every Quick Settings tile, system and apps'. */
@Composable
internal fun TileChoiceSheet(model: SomethingLockscreenEditorModel, onChoose: (String) -> Unit) {
    val choices by
        produceState<List<SomethingTileChoice>?>(null) { value = model.widgets.tileChoices() }
    Column {
        SheetTitle(stringResource(R.string.somethingos_ls_editor_qs_widget))
        val list = choices
        if (list == null) {
            Spacer(Modifier.height(120.dp))
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp)) {
            items(list, key = { it.spec }) { choice ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onChoose(choice.spec) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TileChoiceIcon(model, choice.spec)
                    Spacer(Modifier.width(16.dp))
                    Text(choice.label, color = EditorColours.Text, fontSize = 16.sp)
                }
            }
        }
    }
}

/** A tile's icon, from a tile of its own made just for this row. */
@Composable
private fun TileChoiceIcon(model: SomethingLockscreenEditorModel, spec: String) {
    val tile = remember(spec) { model.widgets.createTile(spec) }
    DisposableEffect(tile) { onDispose { tile?.destroy() } }
    Box(Modifier.size(24.dp)) {
        if (tile != null) {
            val state = rememberTileState(tile, listen = false)
            TileIcon(state, Color.White, 24.dp)
        }
    }
}

// ---- Clock face -------------------------------------------------------------------------------

/**
 * The Clock face sheet. Big clock: the clock faces to choose from. Small clock line (Expand
 * widget area): on the left or centred. Then the colours: default, white, and colours from the
 * wallpaper, as on NothingOS.
 */
@Composable
internal fun ClockSheet(
    model: SomethingLockscreenEditorModel,
    clockRegistry: ClockRegistry,
    largeClock: Boolean,
) {
    Column {
        SheetTitle(stringResource(R.string.somethingos_ls_editor_clock_face))
        if (largeClock) {
            val faces = remember { clockRegistry.getClocks().map { it.clockId } }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(faces) { id ->
                    val config = remember(id) { clockRegistry.getClockPickerConfig(id) }
                    val selected = id == model.clockId
                    Box(
                        Modifier.size(width = 120.dp, height = 96.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(EditorColours.Card)
                            .border(
                                2.dp,
                                if (selected) Color.White else Color.Transparent,
                                RoundedCornerShape(16.dp),
                            )
                            .clickable { model.clockId = id }
                            .semantics { contentDescription = config?.name ?: id }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val thumbnail = config?.thumbnail
                        if (thumbnail != null) {
                            AndroidView(
                                factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
                                update = { it.setImageDrawable(thumbnail) },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(config?.name ?: id, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (centred in listOf(false, true)) {
                    val selected = model.smallClockCentred == centred
                    val label =
                        stringResource(
                            if (centred) R.string.somethingos_ls_editor_clock_centre
                            else R.string.somethingos_ls_editor_clock_start
                        )
                    Box(
                        Modifier.weight(1f)
                            .height(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(EditorColours.Card)
                            .border(
                                2.dp,
                                if (selected) Color(0xFFDDDDDD) else Color.Transparent,
                                RoundedCornerShape(16.dp),
                            )
                            .clickable { model.smallClockCentred = centred }
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        PlacementGlyph(centred, Modifier.size(width = 26.dp, height = 20.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        ColourDots(model)
        Spacer(Modifier.height(8.dp))
    }
}

/** A short bar over a block: the small clock line over the widgets, left or centred. */
@Composable
private fun PlacementGlyph(centred: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val barWidth = size.width * 0.5f
        val barX = if (centred) (size.width - barWidth) / 2 else 0f
        drawRoundRect(
            Color.White,
            topLeft = Offset(barX, 0f),
            size = androidx.compose.ui.geometry.Size(barWidth, size.height * 0.12f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
        )
        drawRoundRect(
            Color.White,
            topLeft = Offset(0f, size.height * 0.3f),
            size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.7f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f),
        )
    }
}

/** The clock colours: default (no colour), white, then colours from the wallpaper. */
@Composable
private fun ColourDots(model: SomethingLockscreenEditorModel) {
    val wallpaper = model.wallpaper
    val colours by
        produceState(listOf(android.graphics.Color.WHITE), wallpaper) {
            value =
                listOf(android.graphics.Color.WHITE) +
                    withContext(Dispatchers.Default) { wallpaperColours(wallpaper) }
        }
    val defaultLabel = stringResource(R.string.somethingos_ls_editor_colour_default)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ColourDot(
                fill = Color(0xFF2B2B2B),
                selected = model.seedColor == null,
                slash = true,
                modifier = Modifier.semantics { contentDescription = defaultLabel },
            ) {
                model.seedColor = null
            }
        }
        items(colours) { colour ->
            ColourDot(fill = Color(colour), selected = model.seedColor == colour) {
                model.seedColor = colour
            }
        }
    }
}

@Composable
private fun ColourDot(
    fill: Color,
    selected: Boolean,
    slash: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier.size(48.dp)
            .clip(CircleShape)
            .border(2.dp, if (selected) Color(0xFFDDDDDD) else Color.Transparent, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(onClick = onClick)
    ) {
        if (slash) {
            Canvas(Modifier.fillMaxSize()) {
                drawLine(
                    Color(0x99FFFFFF),
                    Offset(size.width * 0.25f, size.height * 0.75f),
                    Offset(size.width * 0.75f, size.height * 0.25f),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
        }
    }
}

/**
 * Soft colours from the wallpaper, like NothingOS's: each of its main colours as light pastels
 * and one deep shade.
 */
private fun wallpaperColours(bitmap: Bitmap?): List<Int> {
    if (bitmap == null) return emptyList()
    val main =
        try {
            val colors = WallpaperColors.fromBitmap(bitmap)
            listOfNotNull(colors.primaryColor, colors.secondaryColor, colors.tertiaryColor)
                .map { it.toArgb() }
        } catch (e: RuntimeException) {
            emptyList()
        }
    val result = LinkedHashSet<Int>()
    val hsl = FloatArray(3)
    for (colour in main) {
        ColorUtils.colorToHSL(colour, hsl)
        val (h, s) = hsl[0] to hsl[1]
        result.add(ColorUtils.HSLToColor(floatArrayOf(h, (s * 0.7f).coerceAtMost(0.6f), 0.9f)))
        result.add(ColorUtils.HSLToColor(floatArrayOf(h, (s * 0.8f).coerceAtMost(0.7f), 0.82f)))
        result.add(ColorUtils.HSLToColor(floatArrayOf(h, (s * 0.6f).coerceAtMost(0.5f), 0.7f)))
        result.add(ColorUtils.HSLToColor(floatArrayOf(h, (s * 0.5f).coerceAtMost(0.4f), 0.3f)))
    }
    return result.take(10)
}

// ---- Shortcuts --------------------------------------------------------------------------------

/**
 * NothingOS's Shortcuts sheet for one corner: every lock screen shortcut Android offers, with
 * "Already in use" on the one in the other corner (choosing it moves it here).
 */
@Composable
internal fun ShortcutsSheet(model: SomethingLockscreenEditorModel, slot: String) {
    val otherSlot = SomethingLockscreenEditorModel.SLOTS.first { it != slot }
    Column {
        SheetTitle(stringResource(R.string.somethingos_ls_editor_shortcuts))
        LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp)) {
            items(model.shortcutChoices, key = { it.id }) { choice ->
                val selected = model.shortcuts[slot] == choice.id
                val inUse = model.shortcuts[otherSlot] == choice.id
                ShortcutRow(
                    label = choice.name,
                    subtitle =
                        when {
                            !choice.isEnabled -> choice.explanation
                            inUse -> stringResource(R.string.somethingos_ls_editor_already_in_use)
                            else -> null
                        },
                    icon = choice.iconResourceId,
                    selected = selected,
                    enabled = choice.isEnabled,
                ) {
                    model.setShortcut(slot, choice.id)
                }
            }
            item {
                ShortcutRow(
                    label = stringResource(R.string.somethingos_ls_editor_shortcut_none),
                    subtitle = null,
                    icon = 0,
                    selected = model.shortcuts[slot] == null,
                    enabled = true,
                ) {
                    model.setShortcut(slot, null)
                }
            }
        }
    }
}

@Composable
private fun ShortcutRow(
    label: String,
    subtitle: String?,
    icon: Int,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp)) {
            if (icon != 0) ResourceIcon(icon, Color.White, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = EditorColours.Text, fontSize = 16.sp)
            if (!subtitle.isNullOrEmpty()) {
                Text(subtitle, color = EditorColours.SecondaryText, fontSize = 12.sp)
            }
        }
        RadioDot(selected)
    }
}

// ---- Wallpaper --------------------------------------------------------------------------------

/**
 * The Wallpaper gallery: the current wallpaper, My photos (the photo picker), and plain colours.
 * The choice shows behind the editor at once and is set as the lock screen wallpaper on Done.
 */
@Composable
internal fun WallpaperSheet(
    model: SomethingLockscreenEditorModel,
    onClose: () -> Unit,
    onPickPhoto: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(4) }) {
            SheetTitle(
                stringResource(R.string.somethingos_ls_editor_wallpaper_gallery),
                onClose = onClose,
            )
        }
        item(span = { GridItemSpan(2) }) {
            GalleryCard(stringResource(R.string.somethingos_ls_editor_wallpaper_current), {
                model.resetWallpaper()
            }) {
                model.currentWallpaper?.let { bitmap ->
                    val image = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 44.dp, height = 60.dp).clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
        }
        item(span = { GridItemSpan(2) }) {
            GalleryCard(stringResource(R.string.somethingos_ls_editor_wallpaper_photos), onPickPhoto) {
                PhotoGlyph(Modifier.size(32.dp))
            }
        }
        item(span = { GridItemSpan(4) }) {
            Text(
                stringResource(R.string.somethingos_ls_editor_wallpaper_colours),
                color = EditorColours.Text,
                fontSize = 16.sp,
                modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
            )
        }
        items(PlainColours) { colour ->
            Box(
                Modifier.aspectRatio(0.6f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(colour))
                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                    .clickable {
                        model.pickWallpaper(
                            solidBitmap(
                                colour,
                                configuration.screenWidthDp,
                                configuration.screenHeightDp,
                            )
                        )
                    }
            )
        }
    }
}

@Composable
private fun GalleryCard(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(EditorColours.Card)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = EditorColours.Text, fontSize = 13.sp)
    }
}

/** A picture frame with a hill (My photos). */
@Composable
private fun PhotoGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())
        drawRoundRect(
            Color.White,
            size = size,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()),
            style = stroke,
        )
        val hill =
            androidx.compose.ui.graphics.Path().apply {
                moveTo(size.width * 0.15f, size.height * 0.8f)
                lineTo(size.width * 0.42f, size.height * 0.45f)
                lineTo(size.width * 0.6f, size.height * 0.65f)
                lineTo(size.width * 0.72f, size.height * 0.52f)
                lineTo(size.width * 0.85f, size.height * 0.8f)
                close()
            }
        drawPath(hill, Color.White)
        drawCircle(Color.White, size.width * 0.07f, Offset(size.width * 0.7f, size.height * 0.3f))
    }
}

/** Plain wallpaper colours: black, greys and a few muted colours, in NothingOS's spirit. */
private val PlainColours =
    listOf(
        0xFF000000.toInt(),
        0xFF3C3C3C.toInt(),
        0xFF9A9A9A.toInt(),
        0xFFE6E6E6.toInt(),
        0xFF2F3B2F.toInt(),
        0xFF1F2A3A.toInt(),
        0xFF4A2026.toInt(),
        0xFFD8CDB8.toInt(),
    )

/** A plain colour wallpaper (small: the system scales it up). */
private fun solidBitmap(colour: Int, widthDp: Int, heightDp: Int): Bitmap {
    val width = (widthDp / 4).coerceAtLeast(8)
    val height = (heightDp / 4).coerceAtLeast(8)
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }
}
