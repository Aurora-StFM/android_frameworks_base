/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import androidx.compose.runtime.compositionLocalOf
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.pipeline.shared.TileSpec

/**
 * The live tiles, so edit mode can draw them as they look in Quick Settings (on, off,
 * unavailable), as NothingOS does. Provided by the Separate Quick Settings panel around edit
 * mode; null elsewhere.
 */
val LocalSomethingLiveTiles = compositionLocalOf<Map<TileSpec, TileViewModel>?> { null }
