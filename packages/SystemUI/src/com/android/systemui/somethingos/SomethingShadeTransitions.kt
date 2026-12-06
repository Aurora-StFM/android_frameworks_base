/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import androidx.compose.animation.core.tween
import com.android.compose.animation.scene.Edge
import com.android.compose.animation.scene.ElementKey
import com.android.compose.animation.scene.TransitionBuilder
import com.android.compose.animation.scene.TransitionKey

/** Transition keys for SomethingOS's own shade transitions. */
object SomethingTransitionKeys {
    /** A sideways swipe between the Separate notifications and Quick Settings panels. */
    val SideSwipe = TransitionKey("SomethingSideSwipe")
}

/**
 * NothingOS's sideways switch between the Separate panels: the new panel slides in from one
 * side while the current one slides out the other, following the finger. The shared scrim
 * (solid background) stays put.
 */
fun TransitionBuilder.somethingSideSwipeTransition(
    enteringPanel: ElementKey,
    enteringFrom: Edge,
    leavingPanel: ElementKey,
    leavingTo: Edge,
) {
    spec = tween(durationMillis = 300)
    translate(enteringPanel, enteringFrom)
    translate(leavingPanel, leavingTo)
}
