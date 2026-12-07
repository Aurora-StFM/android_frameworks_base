/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Vibrator
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.android.systemui.res.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The wide ringer tile (NothingOS): a pill with a position for each ringer mode, left to right
 * silent, vibrate, ring. The current mode is a white circle with its icon, the others are dots.
 * Tapping a position, or dragging the circle and letting go, switches to that mode; the circle
 * slides there. Holding calls [onLongClick] (Sound and vibration settings).
 *
 * The tile container behind this draws the pill; the selector takes all touches on it, so the
 * tile's own tap (which cycles the modes on the small tile) doesn't also happen. With
 * [interactive] false (edit mode) it only shows the current mode.
 */
@Composable
fun SomethingRingerSelector(
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val hasVibrator =
        remember(context) { context.getSystemService(Vibrator::class.java)?.hasVibrator() == true }
    val modes =
        remember(hasVibrator) {
            if (hasVibrator) {
                listOf(
                    AudioManager.RINGER_MODE_SILENT,
                    AudioManager.RINGER_MODE_VIBRATE,
                    AudioManager.RINGER_MODE_NORMAL,
                )
            } else {
                listOf(AudioManager.RINGER_MODE_SILENT, AudioManager.RINGER_MODE_NORMAL)
            }
        }
    var mode by remember { mutableIntStateOf(audioManager.getRingerModeInternal()) }

    // Follow changes from the volume panel, the small tile and Do Not Disturb.
    DisposableEffect(audioManager) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    mode = audioManager.getRingerModeInternal()
                }
            }
        context.registerReceiver(
            receiver,
            IntentFilter(INTERNAL_RINGER_MODE_CHANGED_ACTION),
            Context.RECEIVER_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    fun select(newMode: Int) {
        if (newMode != mode) {
            mode = newMode
            audioManager.setRingerModeInternal(newMode)
            SomethingTileFeedback.showRinger(context, newMode)
        }
    }

    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentIndex = modes.indexOf(mode).coerceAtLeast(0)
    val circleColor = colorResource(R.color.somethingos_qs_tile_active)
    val circleIconColor = colorResource(R.color.somethingos_qs_tile_active_icon)
    val dotColor = colorResource(R.color.somethingos_qs_tile_icon)
    val label = stringResource(R.string.somethingos_qs_ringer_label)
    val state = stringResource(modeLabel(mode))

    BoxWithConstraints(
        modifier.semantics {
            contentDescription = label
            stateDescription = state
        }
    ) {
        val density = LocalDensity.current
        val width = with(density) { maxWidth.toPx() }
        val height = with(density) { maxHeight.toPx() }
        val inset = with(density) { CIRCLE_INSET.toPx() }
        val diameter = (height - 2 * inset).coerceAtLeast(0f)
        val firstCentre = inset + diameter / 2
        val lastCentre = width - inset - diameter / 2
        fun centreOf(index: Int): Float =
            if (modes.size < 2) width / 2
            else firstCentre + (lastCentre - firstCentre) * index / (modes.size - 1)
        fun indexNearest(x: Float): Int =
            modes.indices.minByOrNull { abs(centreOf(it) - x) } ?: currentIndex

        // While dragged, the circle follows the finger; otherwise it slides to the mode
        var dragX by remember { mutableStateOf<Float?>(null) }
        val animatedX by
            animateFloatAsState(
                centreOf(currentIndex),
                animationSpec = tween(SLIDE_MS, easing = FastOutSlowInEasing),
                label = "SomethingRingerCircle",
            )
        val circleX = dragX?.coerceIn(firstCentre, lastCentre) ?: animatedX

        val gestures =
            if (!interactive) Modifier
            else
                Modifier.pointerInput(modes, width) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val start = down.position
                        var lifted = false
                        var moved = false
                        // Tap, drag, or held long enough for a long press
                        val decided =
                            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val change =
                                        awaitPointerEvent().changes.firstOrNull {
                                            it.id == down.id
                                        } ?: break
                                    change.consume()
                                    if (!change.pressed) {
                                        lifted = true
                                        break
                                    }
                                    if (abs(change.position.x - start.x) > viewConfiguration.touchSlop) {
                                        moved = true
                                        break
                                    }
                                }
                                true
                            }
                        when {
                            decided == null -> {
                                currentOnLongClick?.invoke()
                                // Swallow the rest of the gesture
                                do {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { it.consume() }
                                } while (event.changes.any { it.pressed })
                            }
                            lifted -> select(modes[indexNearest(start.x)])
                            moved -> {
                                dragX = start.x
                                while (true) {
                                    val change =
                                        awaitPointerEvent().changes.firstOrNull {
                                            it.id == down.id
                                        } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                    dragX = change.position.x
                                }
                                val x = dragX ?: start.x
                                dragX = null
                                select(modes[indexNearest(x)])
                            }
                        }
                    }
                }

        Box(Modifier.fillMaxSize().then(gestures)) {
            // Dots for the other modes
            Canvas(Modifier.fillMaxSize()) {
                val dotRadius = DOT_SIZE.toPx() / 2
                modes.indices.forEach { index ->
                    if (index != currentIndex || dragX != null) {
                        drawCircle(dotColor, dotRadius, Offset(centreOf(index), size.height / 2))
                    }
                }
            }
            val diameterDp = with(density) { diameter.toDp() }
            Box(
                Modifier.offset {
                        IntOffset((circleX - diameter / 2).roundToInt(), inset.roundToInt())
                    }
                    .size(diameterDp)
                    .clip(CircleShape)
                    .background(circleColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(modeIcon(modes[indexNearest(circleX)])),
                    contentDescription = null,
                    tint = circleIconColor,
                    modifier = Modifier.size(ICON_SIZE),
                )
            }
        }
    }
}

private fun modeIcon(mode: Int): Int =
    when (mode) {
        AudioManager.RINGER_MODE_SILENT -> R.drawable.somethingos_ic_ringer_silent
        AudioManager.RINGER_MODE_VIBRATE -> R.drawable.somethingos_ic_ringer_vibrate
        else -> R.drawable.somethingos_ic_ringer_normal
    }

private fun modeLabel(mode: Int): Int =
    when (mode) {
        AudioManager.RINGER_MODE_SILENT -> R.string.somethingos_qs_ringer_silent
        AudioManager.RINGER_MODE_VIBRATE -> R.string.somethingos_qs_ringer_vibrate
        else -> R.string.somethingos_qs_ringer_ring
    }

private const val INTERNAL_RINGER_MODE_CHANGED_ACTION =
    "android.media.INTERNAL_RINGER_MODE_CHANGED_ACTION"

/** Gap between the circle and the edge of the pill. */
private val CIRCLE_INSET = 6.dp
private val DOT_SIZE = 4.dp
private val ICON_SIZE = 22.dp
private const val SLIDE_MS = 250
