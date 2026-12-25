/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import com.android.internal.graphics.drawable.BackgroundBlurDrawable

/**
 * Holds a lock screen app widget and, in the Translucent style (Wallpaper & style > Theme &
 * Style, docs/design/theme-and-style.md), blurs the wallpaper behind its see-through shape: the
 * widget (SomethingWidgets) draws its shape (`@android:id/background`) see-through, and this
 * blurs the same rounded shape behind it. The blur is done by the compositor (cross-window blur),
 * like the launcher's (Launcher3 fork, SomethingFrost). Not on the always-on display.
 */
class SomethingWidgetFrame(context: Context) : FrameLayout(context) {

    /** Set while the lock screen is on the always-on display: no blur. */
    var dozing = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private var translucent = readTranslucent()
    private var blur: BackgroundBlurDrawable? = null
    private val blurRadius = (BLUR_RADIUS_DP * resources.displayMetrics.density).toInt()

    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                translucent = readTranslucent()
                invalidate()
            }
        }

    private fun readTranslucent() =
        Settings.Secure.getString(context.contentResolver, STYLE_SETTING) == "translucent"

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(STYLE_SETTING),
            false,
            observer,
        )
        translucent = readTranslucent()
    }

    override fun onDetachedFromWindow() {
        context.contentResolver.unregisterContentObserver(observer)
        blur = null
        super.onDetachedFromWindow()
    }

    override fun dispatchDraw(canvas: Canvas) {
        drawFrost(canvas)
        super.dispatchDraw(canvas)
    }

    private fun drawFrost(canvas: Canvas) {
        val host = getChildAt(0) as? AppWidgetHostView
        val wanted =
            translucent &&
                !dozing &&
                host?.appWidgetInfo?.provider?.packageName == WIDGETS_PACKAGE &&
                context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled ==
                    true
        if (!wanted) {
            blur?.setVisible(false, false)
            return
        }
        val shape = host!!.findViewById<View>(android.R.id.background) ?: return
        if (shape.width == 0 || shape.height == 0 || shape.visibility != View.VISIBLE) return
        var x = 0f
        var y = 0f
        var view: View = shape
        while (view !== this) {
            x += view.left + view.translationX - view.scrollX
            y += view.top + view.translationY - view.scrollY
            view = view.parent as? View ?: return
        }
        val drawable =
            blur
                ?: viewRootImpl?.createBackgroundBlurDrawable()?.also {
                    it.setBlurRadius(blurRadius)
                    blur = it
                }
                ?: return
        drawable.setVisible(true, false)
        val left = x.toInt()
        val top = y.toInt()
        drawable.setBounds(left, top, left + shape.width, top + shape.height)
        drawable.setCornerRadius(radius(shape))
        drawable.draw(canvas)
    }

    /** The shape's corner radius: half the short side for circles and pills. */
    private fun radius(shape: View): Float {
        val half = minOf(shape.width, shape.height) / 2f
        val background = shape.background as? GradientDrawable ?: return half
        return if (background.shape == GradientDrawable.OVAL) half
        else minOf(background.cornerRadius, half)
    }

    companion object {
        private const val STYLE_SETTING = "somethingos_theme_style"
        private const val WIDGETS_PACKAGE = "org.somethingos.widgets"
        /** Light, as on NothingOS; the same as the launcher (SomethingStyle). */
        const val BLUR_RADIUS_DP = 10
    }
}
