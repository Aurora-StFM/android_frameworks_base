/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.systemui.keyguard.domain.interactor.KeyguardQuickAffordanceInteractor
import com.android.systemui.keyguard.shared.model.KeyguardQuickAffordancePickerRepresentation
import com.android.systemui.shared.clocks.ClockRegistry
import com.android.systemui.shared.keyguard.shared.model.KeyguardQuickAffordanceSlots

/** A widget in the editor's draft, with an id that stays the same while it's moved. */
data class SomethingEditorItem(val id: Long, val widget: SomethingLockscreenWidget)

/**
 * The lock screen editor's draft: everything the editor changes, kept here until **Done**
 * ([apply]) or thrown away on **Cancel** ([cancel]), as on NothingOS.
 *
 * The values are Compose state, so the editor redraws as they change.
 */
class SomethingLockscreenEditorModel(
    val widgets: SomethingLockscreenWidgets,
    private val layout: SomethingLockscreenLayout,
    private val clockRegistry: ClockRegistry,
    private val affordances: KeyguardQuickAffordanceInteractor,
    private val wallpaperManager: WallpaperManager?,
) {
    private var nextId = 1L

    var items by mutableStateOf(widgets.savedWidgets().map { SomethingEditorItem(nextId++, it) })
        private set
    /** Lock screen > Inverted layout: the landscape column is on the right. */
    val inverted = layout.inverted.value
    var expanded by mutableStateOf(layout.expanded.value)
    var expandedLandscape by mutableStateOf(layout.expandedLandscape.value)
    var smallClockCentred by mutableStateOf(layout.smallClockCentred.value)
    var clockId by mutableStateOf(clockRegistry.currentClockId)
    var seedColor by mutableStateOf(clockRegistry.seedColor)

    /** Lock screen shortcuts: slot id to affordance id (null for none). */
    var shortcuts by mutableStateOf<Map<String, String?>>(emptyMap())
        private set
    private var savedShortcuts: Map<String, String?> = emptyMap()
    var shortcutChoices by mutableStateOf<List<KeyguardQuickAffordancePickerRepresentation>>(
        emptyList()
    )
        private set

    /** The wallpaper shown behind the editor; [newWallpaper] is set when the user picks one. */
    var wallpaper by mutableStateOf<Bitmap?>(null)
        private set
    private var newWallpaper: Bitmap? = null
    /** The wallpaper the lock screen had when the editor opened (the sheet's "Current"). */
    var currentWallpaper: Bitmap? = null
        private set

    /** App widgets bound by this editor session; released if they don't end up saved. */
    private val boundHere = mutableSetOf<Int>()

    /** Shows the lock screen's wallpaper once loaded (null for a live wallpaper). */
    fun showLoadedWallpaper(bitmap: Bitmap?) {
        currentWallpaper = bitmap
        if (newWallpaper == null) wallpaper = bitmap
    }

    /** Loads the lock screen shortcuts and the ones that can be chosen. */
    suspend fun loadShortcuts() {
        try {
            shortcutChoices = affordances.getAffordancePickerRepresentations()
            val selections = affordances.getSelections()
            savedShortcuts =
                SLOTS.associateWith { slot -> selections[slot]?.firstOrNull()?.id }
            shortcuts = savedShortcuts
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't load the lock screen shortcuts", e)
        }
    }

    // ---- Widgets ----------------------------------------------------------------------------

    fun rows(landscapeTablet: Boolean): Int =
        SomethingLockscreenWidgets.rows(expanded || (landscapeTablet && expandedLandscape))

    /** Whether a [width] x [height] widget fits with its top left at [x], [y]. */
    fun fits(x: Int, y: Int, width: Int, height: Int, rows: Int, ignore: Long? = null): Boolean {
        if (x < 0 || y < 0 || x + width > SomethingLockscreenWidgets.COLUMNS || y + height > rows) {
            return false
        }
        return items.none { item ->
            val w = item.widget
            item.id != ignore &&
                x < w.x + w.width &&
                w.x < x + width &&
                y < w.y + w.height &&
                w.y < y + height
        }
    }

    /** The first free spot for a [width] x [height] widget, row by row, or null. */
    fun firstFree(width: Int, height: Int, rows: Int, ignore: Long? = null): Pair<Int, Int>? {
        for (y in 0 until rows) {
            for (x in 0 until SomethingLockscreenWidgets.COLUMNS) {
                if (fits(x, y, width, height, rows, ignore)) return x to y
            }
        }
        return null
    }

    /**
     * Adds a widget at [at] if it fits there, else at the first free spot. Returns the new item,
     * or null if there's no room (the editor shows "Not enough space").
     */
    fun add(
        kind: String,
        target: String,
        size: SomethingWidgetSize,
        rows: Int,
        at: Pair<Int, Int>?,
    ): SomethingEditorItem? {
        val spot =
            at?.takeIf { fits(it.first, it.second, size.width, size.height, rows) }
                ?: firstFree(size.width, size.height, rows)
                ?: return null
        var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        if (kind == SomethingLockscreenWidget.KIND_APP) {
            val provider = ComponentName.unflattenFromString(target) ?: return null
            appWidgetId = widgets.bindNew(provider)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) boundHere.add(appWidgetId)
        }
        val item =
            SomethingEditorItem(
                nextId++,
                SomethingLockscreenWidget(
                    kind,
                    target,
                    spot.first,
                    spot.second,
                    size.width,
                    size.height,
                    appWidgetId,
                ),
            )
        items = items + item
        return item
    }

    /** Moves [item] to [x], [y] if it fits there; returns whether it moved. */
    fun move(item: SomethingEditorItem, x: Int, y: Int, rows: Int): Boolean {
        val w = item.widget
        if (!fits(x, y, w.width, w.height, rows, ignore = item.id)) return false
        items = items.map { if (it.id == item.id) it.copy(widget = w.copy(x = x, y = y)) else it }
        return true
    }

    /** Sets the tile a Quick settings widget shows. */
    fun setTile(itemId: Long, spec: String) {
        items =
            items.map {
                if (it.id == itemId) it.copy(widget = it.widget.copy(target = spec)) else it
            }
    }

    fun remove(itemId: Long) {
        val item = items.find { it.id == itemId } ?: return
        items = items.filter { it.id != itemId }
        val appWidgetId = item.widget.appWidgetId
        if (appWidgetId in boundHere) {
            boundHere.remove(appWidgetId)
            widgets.release(appWidgetId)
        }
    }

    // ---- Shortcuts --------------------------------------------------------------------------

    /**
     * Puts [affordanceId] (null for none) in [slot]. If the other slot has it, the other slot
     * is cleared, so one shortcut is never on both sides.
     */
    fun setShortcut(slot: String, affordanceId: String?) {
        shortcuts =
            shortcuts.mapValues { (s, id) ->
                when {
                    s == slot -> affordanceId
                    affordanceId != null && id == affordanceId -> null
                    else -> id
                }
            } + (slot to affordanceId)
    }

    // ---- Wallpaper --------------------------------------------------------------------------

    /**
     * Shows [bitmap] as the wallpaper, to be set on Done. (Not called setWallpaper: that's the
     * JVM name of [wallpaper]'s setter.)
     */
    fun pickWallpaper(bitmap: Bitmap) {
        newWallpaper = bitmap
        wallpaper = bitmap
    }

    fun resetWallpaper() {
        newWallpaper = null
        wallpaper = currentWallpaper
    }

    // ---- Done / Cancel ----------------------------------------------------------------------

    /** Done: saves everything. Runs on a background thread. */
    suspend fun apply() {
        val saved = items.map { it.widget }.filter { it.target.isNotEmpty() }
        widgets.save(saved)
        // Ids bound here and saved are now the grid's; the others go.
        val savedIds = saved.map { it.appWidgetId }.toSet()
        boundHere.filter { it !in savedIds }.forEach { widgets.release(it) }
        boundHere.clear()

        layout.save(expanded, expandedLandscape, smallClockCentred)

        if (clockId != clockRegistry.currentClockId || seedColor != clockRegistry.seedColor) {
            clockRegistry.mutateSetting { it.copy(clockId = clockId, seedColor = seedColor) }
        }

        for (slot in SLOTS) {
            val id = shortcuts[slot]
            if (id == savedShortcuts[slot]) continue
            try {
                if (id == null) affordances.unselect(slot, null) else affordances.select(slot, id)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Couldn't set the $slot shortcut", e)
            }
        }

        newWallpaper?.let { bitmap ->
            try {
                wallpaperManager?.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't set the lock screen wallpaper", e)
            }
        }
    }

    /** Cancel: lets go of anything bound for the draft. */
    fun cancel() {
        boundHere.forEach { widgets.release(it) }
        boundHere.clear()
    }

    companion object {
        private const val TAG = "SomethingLsEditor"
        val SLOTS =
            listOf(
                KeyguardQuickAffordanceSlots.SLOT_ID_BOTTOM_START,
                KeyguardQuickAffordanceSlots.SLOT_ID_BOTTOM_END,
            )
    }
}
