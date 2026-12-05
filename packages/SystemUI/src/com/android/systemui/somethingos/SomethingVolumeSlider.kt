/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.haptics.slider.SliderHapticFeedbackFilter
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogOverscrollViewModel
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderViewModel
import com.android.systemui.volume.haptics.ui.VolumeHapticsConfigsProvider
import com.android.systemui.volume.ui.compose.slider.AccessibilityParams
import com.android.systemui.volume.ui.compose.slider.Haptics
import com.android.systemui.volume.ui.compose.slider.Slider
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/** Gap between dot centres in the track. */
private val DOT_PITCH = 9.5.dp
private val DOT_SIZE = 3.dp
/** Width of the solid bar showing the level; a single dot of this size at the lowest step. */
private val BAR_WIDTH = 11.dp
private val ICON_GAP = 14.dp
private val ICON_SIZE = 20.dp

/**
 * The volume dialog's main slider in the NothingOS style: a column of small dots, a solid
 * rounded bar rising from the bottom for the level (nothing at zero), and the stream's icon
 * under it. There's no thumb; dragging anywhere on the track sets the level.
 *
 * Replaces the vertical slider in VolumeDialogSliderViewBinder. Behaviour (haptics, touch
 * events, accessibility, value updates) is the same as Android's; only the drawing differs.
 */
@Composable
fun SomethingVolumeSlider(
    viewModel: VolumeDialogSliderViewModel,
    overscrollViewModel: VolumeDialogOverscrollViewModel,
    hapticsViewModelFactory: SliderHapticsViewModel.Factory,
    modifier: Modifier = Modifier,
) {
    val collectedState by viewModel.state.collectAsStateWithLifecycle(null)
    val state = collectedState ?: return
    val interactionSource = remember { MutableInteractionSource() }

    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect {
            when (it) {
                is DragInteraction.Start -> viewModel.onSliderDragStarted()
                is DragInteraction.Cancel -> viewModel.onSliderDragFinished()
                is DragInteraction.Stop -> viewModel.onSliderDragFinished()
            }
        }
    }

    val enabled = !state.isDisabled
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Slider(
            value = state.value,
            valueRange = state.valueRange,
            onValueChanged = { value ->
                overscrollViewModel.setSlider(
                    value = value,
                    min = state.valueRange.start,
                    max = state.valueRange.endInclusive,
                )
                viewModel.setStreamVolume(value, true)
            },
            onValueChangeFinished = { viewModel.onSliderChangeFinished(it) },
            isEnabled = enabled,
            isReverseDirection = true,
            isVertical = true,
            interactionSource = interactionSource,
            haptics =
                Haptics.Enabled(
                    hapticsViewModelFactory = hapticsViewModelFactory,
                    hapticConfigs =
                        VolumeHapticsConfigsProvider.continuousConfigs(
                            SliderHapticFeedbackFilter()
                        ),
                    orientation = Orientation.Vertical,
                ),
            stepDistance = 1f,
            track = { sliderState -> DotTrack(sliderState, enabled) },
            // No thumb: the top of the bar is the level.
            thumb = { _, _ -> Spacer(Modifier.size(width = BAR_WIDTH, height = 0.dp)) },
            accessibilityParams = AccessibilityParams(contentDescription = state.label),
            modifier =
                Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                    coroutineScope {
                        val currentContext = currentCoroutineContext()
                        awaitPointerEventScope {
                            while (currentContext.isActive) {
                                viewModel.onTouchEvent(awaitPointerEvent())
                            }
                        }
                    }
                },
        )
        Spacer(Modifier.height(ICON_GAP))
        Icon(
            icon = state.icon,
            tint = colorResource(R.color.somethingos_volume_icon),
            modifier = Modifier.size(ICON_SIZE),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DotTrack(sliderState: SliderState, enabled: Boolean) {
    val dotColor = colorResource(R.color.somethingos_volume_dot)
    val barColor = colorResource(R.color.somethingos_volume_bar)
    val alpha = if (enabled) 1f else 0.4f
    Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
        val barWidth = BAR_WIDTH.toPx()
        val centreX = size.width / 2
        val bottom = size.height
        // The range is in volume steps (e.g. 0..15). Step 1 is a single dot; the bar grows
        // from step 2 and reaches the top at the highest step.
        val steps = sliderState.valueRange.endInclusive - sliderState.valueRange.start
        val level = sliderState.value - sliderState.valueRange.start
        val growth = if (steps > 1f) ((level - 1f) / (steps - 1f)).coerceIn(0f, 1f) else 1f

        // Dots from the bottom (where the bar starts) to the top.
        val pitch = DOT_PITCH.toPx()
        val dotRadius = DOT_SIZE.toPx() / 2
        var y = bottom - barWidth / 2
        while (y >= dotRadius) {
            drawCircle(dotColor, dotRadius, Offset(centreX, y), alpha = alpha)
            y -= pitch
        }

        // The level: a dot at the lowest step, growing into a bar.
        if (level > 0f) {
            val barTop = bottom - barWidth - growth * (size.height - barWidth)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(centreX - barWidth / 2, barTop),
                size = Size(barWidth, bottom - barTop),
                cornerRadius = CornerRadius(barWidth / 2),
                alpha = alpha,
            )
        }
    }
}
