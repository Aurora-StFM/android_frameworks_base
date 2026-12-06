/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.service.quicksettings.Tile.STATE_ACTIVE
import android.service.quicksettings.Tile.STATE_INACTIVE
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.colorResource
import com.android.systemui.qs.panels.ui.compose.infinitegrid.TileColors
import com.android.systemui.res.R

/**
 * Quick Settings tile colours, NothingOS style: solid tiles (no translucency), white when on
 * and dark grey when off (dark theme). Wide tiles keep their dark background and show the
 * state in a round icon background instead, whether or not the icon is a separate toggle.
 */
object SomethingTileColors {

    @Composable
    @ReadOnlyComposable
    fun forState(visualState: Int, iconOnly: Boolean): TileColors {
        val tile = colorResource(R.color.somethingos_qs_tile)
        val active = colorResource(R.color.somethingos_qs_tile_active)
        val activeIcon = colorResource(R.color.somethingos_qs_tile_active_icon)
        val label = colorResource(R.color.somethingos_qs_tile_label)
        val secondaryLabel = colorResource(R.color.somethingos_qs_tile_secondary_label)
        val icon = colorResource(R.color.somethingos_qs_tile_icon)
        return when (visualState) {
            STATE_ACTIVE ->
                TileColors(
                    background = if (iconOnly) active else tile,
                    iconBackground = active,
                    label = label,
                    secondaryLabel = secondaryLabel,
                    icon = activeIcon,
                )
            STATE_INACTIVE ->
                TileColors(
                    background = tile,
                    iconBackground =
                        if (iconOnly) tile
                        else colorResource(R.color.somethingos_qs_tile_icon_circle),
                    label = label,
                    secondaryLabel = secondaryLabel,
                    icon = icon,
                )
            else -> {
                val unavailable = colorResource(R.color.somethingos_qs_tile_unavailable)
                val unavailableIcon = colorResource(R.color.somethingos_qs_tile_unavailable_icon)
                TileColors(
                    background = unavailable,
                    iconBackground = unavailable,
                    label = unavailableIcon,
                    secondaryLabel = unavailableIcon,
                    icon = unavailableIcon,
                )
            }
        }
    }
}
