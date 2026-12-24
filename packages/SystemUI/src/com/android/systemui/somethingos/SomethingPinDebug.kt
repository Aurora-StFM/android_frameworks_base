/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.os.SystemClock
import android.os.SystemProperties
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * TEMPORARY: logging for the tablet PIN screen work (docs/design/lockscreen.md, "PIN entry").
 * Shows whether the lock screen's clock and widget area stay composed, laid out and drawn while
 * the PIN screen (the bouncer overlay) is open, which decides how to keep them visible behind the
 * blur. Read with `adb logcat -s SomethingPinDebug`. Remove once that work is done.
 */
private const val TAG = "SomethingPinDebug"

/**
 * Experiment switch: `adb shell setprop persist.somethingos.debug.pin_keep_lockscreen true`, then
 * restart SystemUI. The lockscreen-to-PIN transition then doesn't fade or move the lock screen,
 * which shows whether that fade is what hides the clock and widgets behind the PIN screen.
 */
fun somethingPinKeepLockscreen(): Boolean =
    SystemProperties.getBoolean("persist.somethingos.debug.pin_keep_lockscreen", false)

private val lastAlphaLog = longArrayOf(0L)
private var lastAlphas = floatArrayOf(-1f, -1f)

/** Logs the lock screen's own alpha (view model and content animation) when it changes. */
fun somethingPinLogAlpha(viewModelAlpha: Float, contentAlpha: Float) {
    val now = SystemClock.uptimeMillis()
    val changed = viewModelAlpha != lastAlphas[0] || contentAlpha != lastAlphas[1]
    if (changed && now - lastAlphaLog[0] > 250) {
        lastAlphaLog[0] = now
        lastAlphas = floatArrayOf(viewModelAlpha, contentAlpha)
        Log.i(TAG, "lock screen alpha: view model $viewModelAlpha, content $contentAlpha")
    }
}

@Composable
fun Modifier.somethingPinDebug(name: String): Modifier {
    DisposableEffect(name) {
        Log.i(TAG, "$name: composed")
        onDispose { Log.i(TAG, "$name: removed") }
    }
    // At most one line a second for drawing and moving, so an animation doesn't flood the log
    val last = remember { longArrayOf(0L, 0L) }
    return this.onGloballyPositioned { coordinates ->
            val now = SystemClock.uptimeMillis()
            if (now - last[0] > 1000) {
                last[0] = now
                Log.i(TAG, "$name: laid out at ${coordinates.boundsInWindow()} attached=${coordinates.isAttached}")
            }
        }
        .drawWithContent {
            val now = SystemClock.uptimeMillis()
            if (now - last[1] > 1000) {
                last[1] = now
                Log.i(TAG, "$name: drawn, size $size")
            }
            drawContent()
        }
}
