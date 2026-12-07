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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.brightness.domain.model.GammaBrightness
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.brightness.ui.viewmodel.Drag
import com.android.systemui.res.R
import com.android.systemui.util.policy.PolicyRestriction
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The tall sliders NothingOS has in Quick Settings, beside the first small tiles: media volume
 * and brightness. QSFragmentCompose provides them through [LocalSomethingQsSliders]; the tile
 * grid (InfiniteGridLayout) places them in a block with the first four small tiles. Where
 * nothing is provided (Quick Quick Settings, edit mode), the grid is unchanged.
 */
val LocalSomethingQsSliders = compositionLocalOf<SomethingQsSliderContent?> { null }

/** The two sliders, each drawn to fill the modifier it's given. */
class SomethingQsSliderContent(
    val mediaVolume: @Composable (Modifier) -> Unit,
    val brightness: @Composable (Modifier) -> Unit,
)

/** Bottom inset of the icon (centre) from the bottom of the slider. */
private val ICON_BOTTOM = 36.dp
private val ICON_SIZE = 24.dp

/** Centre of the icon from the left end of a horizontal slider. */
private val HORIZONTAL_ICON_START = 30.dp

/** The sliders for Quick Settings, with [extraModifier] added to each (gesture exclusion). */
fun somethingQsSliderContent(
    brightnessViewModel: BrightnessSliderViewModel,
    extraModifier: Modifier,
) =
    SomethingQsSliderContent(
        mediaVolume = { modifier -> MediaVolumeSlider(modifier.then(extraModifier)) },
        brightness = { modifier ->
            BrightnessSlider(brightnessViewModel, modifier.then(extraModifier))
        },
    )

@Composable
fun MediaVolumeSlider(modifier: Modifier) {
    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val stream = AudioManager.STREAM_MUSIC
    val min = remember(audioManager) { audioManager.getStreamMinVolume(stream) }
    val max = remember(audioManager) { audioManager.getStreamMaxVolume(stream) }
    var volume by remember { mutableIntStateOf(audioManager.getStreamVolume(stream)) }
    var muted by remember { mutableStateOf(audioManager.isStreamMute(stream)) }

    // Follow changes from the volume keys and other apps.
    DisposableEffect(audioManager) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    volume = audioManager.getStreamVolume(stream)
                    muted = audioManager.isStreamMute(stream)
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(VOLUME_CHANGED_ACTION)
                addAction(STREAM_MUTE_CHANGED_ACTION)
            }
        context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    val range = (max - min).coerceAtLeast(1)
    TallSlider(
        fraction = if (muted) 0f else (volume - min).toFloat() / range,
        steps = range,
        icon =
            if (muted || volume <= min) R.drawable.somethingos_ic_qs_volume_off
            else R.drawable.somethingos_ic_qs_volume,
        contentDescription = stringResource(R.string.somethingos_qs_media_volume),
        onChange = { fraction, _ ->
            val target = min + (fraction * range).roundToInt()
            if (target != volume || muted) {
                volume = target
                muted = false
                audioManager.setStreamVolume(stream, target, 0)
            }
        },
        // NothingOS: tapping the note mutes media, tapping again restores the level.
        onIconTap = {
            audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_TOGGLE_MUTE, 0)
            muted = audioManager.isStreamMute(stream)
            volume = audioManager.getStreamVolume(stream)
        },
        modifier = modifier,
    )
}

@Composable
fun BrightnessSlider(
    viewModel: BrightnessSliderViewModel,
    modifier: Modifier,
    // The bar under the tiles in Combined panels (NothingOS): filling from the left
    horizontal: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val restriction by
        viewModel.policyRestriction.collectAsStateWithLifecycle(
            initialValue = PolicyRestriction.NoRestriction
        )
    val min = viewModel.minBrightness.value
    val max = viewModel.maxBrightness.value
    val current = viewModel.currentBrightness.value
    val range = (max - min).coerceAtLeast(1)
    // While dragging, show the finger's position rather than waiting for the system.
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction =
        dragFraction
            ?: if (current == BrightnessSliderViewModel.initialValue.value) 0f
            else (current - min).toFloat() / range

    TallSlider(
        fraction = fraction,
        steps = 0,
        icon = R.drawable.somethingos_ic_qs_brightness,
        // NothingOS: an "A" beside the sun while auto brightness is on; tapping the sun
        // switches it.
        iconBadge = if (viewModel.autoMode) "A" else null,
        onIconTap = { viewModel.onIconClick() },
        contentDescription = stringResource(R.string.accessibility_brightness),
        onChange = { newFraction, finished ->
            val r = restriction
            if (r is PolicyRestriction.Restricted) {
                viewModel.showPolicyRestrictionDialog(r)
                return@TallSlider
            }
            val brightness = GammaBrightness(min + (newFraction * range).roundToInt())
            dragFraction = if (finished) null else newFraction
            // No brightness mirror: Android's hides the whole shade (our slider included) and
            // blocks touches in Quick Settings, which cuts the drag short.
            scope.launch {
                viewModel.onDrag(
                    if (finished) Drag.Stopped(brightness) else Drag.Dragging(brightness)
                )
            }
        },
        modifier = modifier,
        horizontal = horizontal,
    )
}

/**
 * A tall, fully rounded slider: dark track, white fill rising from the bottom (flat top,
 * clipped by the rounded shape) and the icon near the bottom, dark when the fill covers it.
 * Drag up and down or tap to set it. With [horizontal] it lies on its side: the fill grows from
 * the left, the icon sits near the left end, and it's dragged sideways.
 *
 * @param steps number of steps to snap to (0 for continuous)
 * @param onChange new fraction (0..1), and whether the gesture finished
 */
@Composable
private fun TallSlider(
    fraction: Float,
    steps: Int,
    icon: Int,
    contentDescription: String,
    onChange: (Float, Boolean) -> Unit,
    modifier: Modifier,
    iconBadge: String? = null,
    onIconTap: (() -> Unit)? = null,
    horizontal: Boolean = false,
) {
    val track = colorResource(R.color.somethingos_qs_tile)
    val fill = colorResource(R.color.somethingos_qs_tile_active)
    val iconOnFill = colorResource(R.color.somethingos_qs_tile_active_icon)
    val iconOnTrack = colorResource(R.color.somethingos_qs_tile_icon)
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnIconTap by rememberUpdatedState(onIconTap)
    val iconTapZone = with(LocalDensity.current) { (ICON_BOTTOM * 2).toPx() }
    // Length along the slider (height, or width when horizontal)
    var height by remember { mutableFloatStateOf(1f) }

    // Position along the slider: from the bottom, or from the left when horizontal
    fun along(offset: Offset): Float = if (horizontal) height - offset.x else offset.y

    fun fractionAt(y: Float): Float {
        val raw = (1f - y / height).coerceIn(0f, 1f)
        return if (steps > 0) (raw * steps).roundToInt().toFloat() / steps else raw
    }

    val shown = fraction.coerceIn(0f, 1f)
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(percent = 50))
                .onSizeChanged {
                    height = (if (horizontal) it.width else it.height).toFloat()
                }
                .semantics {
                    this.contentDescription = contentDescription
                    progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f, steps)
                    setProgress { target ->
                        currentOnChange(target.coerceIn(0f, 1f), true)
                        true
                    }
                }
                .pointerInput(horizontal) {
                    detectTapGestures { offset ->
                        val iconTap = currentOnIconTap
                        if (iconTap != null && along(offset) >= height - iconTapZone) {
                            iconTap()
                        } else {
                            currentOnChange(fractionAt(along(offset)), true)
                        }
                    }
                }
                .pointerInput(horizontal) {
                    var last = 0f
                    val onStart = { offset: Offset ->
                        last = fractionAt(along(offset))
                        currentOnChange(last, false)
                    }
                    val onMove = { change: androidx.compose.ui.input.pointer.PointerInputChange ->
                        change.consume()
                        last = fractionAt(along(change.position))
                        currentOnChange(last, false)
                    }
                    if (horizontal) {
                        detectHorizontalDragGestures(
                            onDragStart = onStart,
                            onDragEnd = { currentOnChange(last, true) },
                            onDragCancel = { currentOnChange(last, true) },
                            onHorizontalDrag = { change, _ -> onMove(change) },
                        )
                    } else {
                        detectVerticalDragGestures(
                            onDragStart = onStart,
                            onDragEnd = { currentOnChange(last, true) },
                            onDragCancel = { currentOnChange(last, true) },
                            onVerticalDrag = { change, _ -> onMove(change) },
                        )
                    }
                }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(track)
            if (horizontal) {
                drawRect(fill, size = Size(size.width * shown, size.height))
            } else {
                val fillTop = size.height * (1f - shown)
                drawRect(
                    fill,
                    topLeft = Offset(0f, fillTop),
                    size = Size(size.width, size.height - fillTop),
                )
            }
        }
        // The icon turns dark once the fill reaches its middle.
        val iconCentre =
            with(LocalDensity.current) {
                (if (horizontal) HORIZONTAL_ICON_START else ICON_BOTTOM).toPx()
            }
        val iconCovered = height > 1f && shown * height >= iconCentre
        val iconTint = if (iconCovered) iconOnFill else iconOnTrack
        Box(
            modifier =
                Modifier.align(if (horizontal) Alignment.CenterStart else Alignment.BottomCenter)
                    .padding(
                        start = if (horizontal) HORIZONTAL_ICON_START - ICON_SIZE / 2 else 0.dp,
                        bottom = if (horizontal) 0.dp else ICON_BOTTOM - ICON_SIZE / 2,
                    )
                    .size(ICON_SIZE)
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.fillMaxSize(),
            )
            if (iconBadge != null) {
                // Overlapping the icon's lower right, with the icon cut away behind it.
                Text(
                    text = iconBadge,
                    color = iconTint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 11.sp,
                    modifier =
                        Modifier.align(Alignment.BottomEnd)
                            .offset(x = 3.dp, y = 2.dp)
                            .background(
                                if (iconCovered) fill else track,
                                RoundedCornerShape(percent = 50),
                            )
                            .padding(horizontal = 1.5.dp),
                )
            }
        }
    }
}

/** AudioManager.VOLUME_CHANGED_ACTION and STREAM_MUTE_CHANGED_ACTION (hidden constants). */
private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
private const val STREAM_MUTE_CHANGED_ACTION = "android.media.STREAM_MUTE_CHANGED_ACTION"
