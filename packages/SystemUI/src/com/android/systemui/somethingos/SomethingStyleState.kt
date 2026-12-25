/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.app.WallpaperManager
import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.android.internal.graphics.drawable.BackgroundBlurDrawable

/**
 * The SomethingOS style picked in Wallpaper & style > Theme & Style
 * (docs/design/theme-and-style.md), for SystemUI's own lock screen widgets (Quick Settings
 * widgets). SomethingWidgets and the launcher read the same settings.
 */
data class SomethingStyleState(
    /** `classic` (also when unset), `translucent` or `dynamic`. */
    val style: String,
    /** Translucent's accent: the picked colour, or the wallpaper's main colour. */
    val accent: Int,
) {
    val translucent: Boolean
        get() = style == TRANSLUCENT

    val dynamic: Boolean
        get() = style == DYNAMIC

    companion object {
        const val STYLE_SETTING = "somethingos_theme_style"
        const val COLOUR_SETTING = "somethingos_translucent_colour"
        const val TRANSLUCENT = "translucent"
        const val DYNAMIC = "dynamic"

        /** Translucent: a black (white in light theme) wash of about 43%, as on NothingOS. */
        const val TRANSLUCENT_DARK = 0x6E000000
        const val TRANSLUCENT_LIGHT = 0x6EFFFFFF

        /** Red, if there's no picked colour and no wallpaper colour. */
        private const val DEFAULT_ACCENT = 0xFFE5322D.toInt()

        fun read(context: Context): SomethingStyleState {
            val resolver = context.contentResolver
            val style = Settings.Secure.getString(resolver, STYLE_SETTING) ?: "classic"
            val picked = Settings.Secure.getInt(resolver, COLOUR_SETTING, 0)
            val accent =
                if (picked != 0) picked or 0xFF000000.toInt()
                else
                    try {
                        WallpaperManager.getInstance(context)
                            .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                            ?.primaryColor
                            ?.toArgb() ?: DEFAULT_ACCENT
                    } catch (e: RuntimeException) {
                        DEFAULT_ACCENT
                    }
            return SomethingStyleState(style, accent)
        }
    }
}

/** The current [SomethingStyleState], updated when the settings change. */
@Composable
fun rememberSomethingStyle(): SomethingStyleState {
    val context = LocalContext.current
    var state by remember { mutableStateOf(SomethingStyleState.read(context)) }
    DisposableEffect(context) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    state = SomethingStyleState.read(context)
                }
            }
        val resolver = context.contentResolver
        for (name in listOf(SomethingStyleState.STYLE_SETTING, SomethingStyleState.COLOUR_SETTING)) {
            resolver.registerContentObserver(Settings.Secure.getUriFor(name), false, observer)
        }
        state = SomethingStyleState.read(context)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return state
}

/**
 * Blurs the wallpaper behind its whole area, with fully rounded ends (a circle or pill), using
 * the compositor's cross-window blur. Put it under a see-through Translucent shape of the same
 * size, as [SomethingWidgetFrame] does for app widgets.
 */
class SomethingFrostView(context: Context) : View(context) {
    private var blur: BackgroundBlurDrawable? = null
    private val blurRadius =
        (SomethingWidgetFrame.BLUR_RADIUS_DP * resources.displayMetrics.density).toInt()

    init {
        setWillNotDraw(false)
    }

    override fun onDetachedFromWindow() {
        blur = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        if (context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled != true) {
            return
        }
        val drawable =
            blur
                ?: viewRootImpl?.createBackgroundBlurDrawable()?.also {
                    it.setBlurRadius(blurRadius)
                    blur = it
                }
                ?: return
        drawable.setBounds(0, 0, width, height)
        drawable.setCornerRadius(minOf(width, height) / 2f)
        drawable.draw(canvas)
    }
}
