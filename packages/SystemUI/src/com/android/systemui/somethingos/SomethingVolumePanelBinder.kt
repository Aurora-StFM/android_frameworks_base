/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.animation.ValueAnimator
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.transition.ChangeBounds
import android.transition.TransitionManager
import android.view.animation.PathInterpolator
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.app.tracing.coroutines.launchInTraced
import com.android.app.tracing.coroutines.launchTraced
import com.android.settingslib.volume.shared.model.RingerMode
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.dialog.domain.interactor.VolumeDialogVisibilityInteractor
import com.android.systemui.volume.dialog.ringer.domain.VolumeDialogRingerInteractor
import com.android.systemui.volume.dialog.ringer.ui.binder.VolumeDialogRingerViewBinder
import com.android.systemui.volume.dialog.ringer.ui.viewmodel.RingerButtonViewModel
import com.android.systemui.volume.dialog.ringer.ui.viewmodel.RingerViewModelState
import com.android.systemui.volume.dialog.ringer.ui.viewmodel.VolumeDialogRingerDrawerViewModel
import com.android.systemui.volume.dialog.shared.model.VolumeDialogVisibilityModel
import com.android.systemui.volume.dialog.sliders.dagger.VolumeDialogSliderComponent
import com.android.systemui.volume.dialog.sliders.domain.interactor.VolumeDialogSlidersInteractor
import com.android.systemui.volume.dialog.sliders.domain.model.VolumeDialogSliderType
import com.android.systemui.volume.dialog.ui.binder.ViewBinder
import com.android.systemui.volume.dialog.ui.viewmodel.VolumeDialogViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/** Size of a ringer mode button; the selected one gets a filled circle when expanded. */
private val RINGER_BUTTON_WIDTH = 56.dp
private val RINGER_SELECTED_SIZE = 40.dp
private val RINGER_ICON_SIZE = 24.dp
/** How long the selection circle takes to slide to another mode. */
private const val RINGER_SLIDE_MS = 200

/** Expanding, as in NothingOS: quick at first, settling gently (an ease-out). */
private const val EXPAND_DURATION_MS = 250L
private val EXPAND_INTERPOLATOR = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

/**
 * The volume dialog's ringer button and expanded view, in the NothingOS style.
 *
 * Collapsed: a round button above the slider pill showing the ringer mode; tapping it moves
 * to the next mode (ring, vibrate, silent). Expanded (from the chevron, see
 * VolumeDialogSettingsButtonViewBinder): the ringer becomes a pill of all modes, and the
 * other volumes (alarm, ring, call, media; whichever isn't the main slider) appear beside the
 * main slider, with the dialog background stretched over them.
 *
 * Replaces Android's ringer drawer (VolumeDialogRingerViewBinder), which is still used for
 * the horizontal dialog layout, where our views don't exist.
 */
@VolumeDialogScope
class SomethingVolumePanelBinder
@Inject
constructor(
    private val androidRingerViewBinder: VolumeDialogRingerViewBinder,
    private val ringerViewModel: VolumeDialogRingerDrawerViewModel,
    private val ringerInteractor: VolumeDialogRingerInteractor,
    private val slidersInteractor: VolumeDialogSlidersInteractor,
    private val sliderComponentFactory: VolumeDialogSliderComponent.Factory,
    private val visibilityInteractor: VolumeDialogVisibilityInteractor,
    private val dialogViewModel: VolumeDialogViewModel,
    private val expansion: SomethingVolumeExpansion,
) : ViewBinder {

    override fun CoroutineScope.bind(view: View) {
        val ringerView: ComposeView? = view.findViewById(R.id.somethingos_volume_ringer)
        if (ringerView == null) {
            with(androidRingerViewBinder) { bind(view) }
            return
        }
        val columns: ViewGroup = view.requireViewById(R.id.somethingos_volume_columns)
        val background: View = view.requireViewById(R.id.volume_dialog_background)
        val mainSlider: View = view.requireViewById(R.id.volume_dialog_main_slider_container)

        launchTraced("SVPB#addTouchableBounds") {
            dialogViewModel.addTouchableBounds(ringerView, columns)
        }

        bindRinger(ringerView)
        bindColumns(columns, background, mainSlider)

        // Start collapsed next time.
        visibilityInteractor.dialogVisibility
            .onEach { if (it !is VolumeDialogVisibilityModel.Visible) expansion.collapse() }
            .launchInTraced("SVPB#collapseOnHide", this)
    }

    private fun CoroutineScope.bindRinger(ringerView: ComposeView) {
        ringerViewModel.ringerViewModel
            .onEach { state ->
                ringerView.visibility =
                    if (state is RingerViewModelState.Available) View.VISIBLE else View.GONE
            }
            .launchInTraced("SVPB#ringerVisibility", this)

        ringerView.setContent {
            val state by ringerViewModel.ringerViewModel.collectAsStateWithLifecycle()
            val expanded by expansion.expanded.collectAsStateWithLifecycle()
            val available = state as? RingerViewModelState.Available
            if (available != null) {
            SomethingRinger(
                // Silent, vibrate, ring: NothingOS's order from left to right.
                buttons = available.uiModel.availableButtons.sortedBy { it.ringerMode.value },
                current = available.uiModel.selectedButton.ringerMode,
                expanded = expanded,
                onModeSelected = { mode ->
                    ringerView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    ringerInteractor.setRingerMode(mode)
                    visibilityInteractor.resetDismissTimeout()
                },
            )
            }
        }
    }

    private fun CoroutineScope.bindColumns(
        columns: ViewGroup,
        background: View,
        mainSlider: View,
    ) {
        val fullRadius =
            columns.resources.getDimension(R.dimen.volume_dialog_background_corner_radius)
        val cardRadius =
            columns.resources.getDimension(R.dimen.somethingos_volume_card_corner_radius)
        background.background = background.background.mutate()
        val root = background.parent as ViewGroup
        var wasExpanded = false

        combine(
                expansion.expanded,
                slidersInteractor.sliders.map { it.slider.audioStream }.distinctUntilChanged(),
            ) { expanded, mainStream ->
                expanded to mainStream
            }
            .onEach { (expanded, mainStream) ->
                val animate = expanded && !wasExpanded && root.isAttachedToWindow
                wasExpanded = expanded
                if (animate) {
                    // Animates the background, ringer and bottom button to their new bounds.
                    TransitionManager.beginDelayedTransition(
                        root,
                        ChangeBounds()
                            .setDuration(EXPAND_DURATION_MS)
                            .setInterpolator(EXPAND_INTERPOLATOR),
                    )
                }
                columns.removeAllViews()
                if (expanded) {
                    val inflater = LayoutInflater.from(columns.context)
                    EXPANDED_STREAMS.filter { it != mainStream }
                        .take(EXPANDED_STREAMS.size - 1)
                        .forEach { stream ->
                            val column =
                                inflater.inflate(R.layout.volume_dialog_slider, columns, false)
                            columns.addView(column)
                            sliderComponentFactory
                                .create(VolumeDialogSliderType.Stream(stream))
                                .sliderViewBinder()
                                .bind(column)
                        }
                }
                columns.visibility = if (expanded) View.VISIBLE else View.GONE
                // Stretch the background over the extra columns.
                background.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    startToStart = if (expanded) columns.id else mainSlider.id
                }
                val drawable = background.background as? GradientDrawable
                if (animate) {
                    // Uncover the extra sliders as the card's edge passes over them, and round
                    // the corners from pill to card, in step with the bounds.
                    columns.clipBounds = Rect()
                    ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = EXPAND_DURATION_MS
                        interpolator = EXPAND_INTERPOLATOR
                        addUpdateListener {
                            val fraction = it.animatedValue as Float
                            val width = columns.width
                            val shown = (width * fraction).toInt()
                            columns.clipBounds =
                                if (columns.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
                                    // Panel on the left: the card grows to the right.
                                    Rect(0, 0, shown, columns.height)
                                } else {
                                    Rect(width - shown, 0, width, columns.height)
                                }
                            drawable?.cornerRadius =
                                fullRadius + (cardRadius - fullRadius) * fraction
                        }
                        doOnEndCompat { columns.clipBounds = null }
                        start()
                    }
                } else {
                    columns.clipBounds = null
                    drawable?.cornerRadius = if (expanded) cardRadius else fullRadius
                }
            }
            .launchInTraced("SVPB#columns", this)
    }

    private companion object {
        /** The expanded view's volumes, left to right; the main slider is nearest the edge. */
        val EXPANDED_STREAMS =
            listOf(
                AudioManager.STREAM_ALARM,
                AudioManager.STREAM_RING,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.STREAM_MUSIC,
            )
    }
}

private fun ValueAnimator.doOnEndCompat(action: () -> Unit) {
    addListener(
        object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) = action()
        }
    )
}

@Composable
private fun SomethingRinger(
    buttons: List<RingerButtonViewModel>,
    current: RingerMode,
    expanded: Boolean,
    onModeSelected: (RingerMode) -> Unit,
) {
    if (buttons.isEmpty()) return
    val panel = colorResource(R.color.somethingos_volume_panel)
    val onPanel = colorResource(R.color.somethingos_volume_on_panel)
    val selectedBackground = colorResource(R.color.somethingos_volume_bar)

    Box(
        modifier =
            Modifier.fillMaxSize().clip(RoundedCornerShape(percent = 50)).background(panel),
        contentAlignment = Alignment.Center,
    ) {
        if (!expanded) {
            // One button: the current mode; tapping goes ring -> vibrate -> silent -> ring.
            val index = buttons.indexOfFirst { it.ringerMode.value == current.value }
            val currentButton = buttons.getOrNull(index) ?: buttons.last()
            val next = buttons[(index - 1 + buttons.size) % buttons.size]
            Box(
                modifier =
                    Modifier.fillMaxSize().clickable { onModeSelected(next.ringerMode) },
                contentAlignment = Alignment.Center,
            ) {
                RingerIcon(currentButton, onPanel)
            }
        } else {
            // All modes, with one circle that slides to the selected mode (ease in and out).
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val selectedIndex =
                    buttons.indexOfFirst { it.ringerMode.value == current.value }.coerceAtLeast(0)
                val spacing =
                    if (buttons.size > 1) (maxWidth - RINGER_BUTTON_WIDTH) / (buttons.size - 1)
                    else 0.dp
                val circleOffset by
                    animateDpAsState(
                        targetValue =
                            spacing * selectedIndex +
                                (RINGER_BUTTON_WIDTH - RINGER_SELECTED_SIZE) / 2,
                        animationSpec = tween(RINGER_SLIDE_MS, easing = FastOutSlowInEasing),
                        label = "ringerSelection",
                    )
                Box(
                    modifier =
                        Modifier.align(Alignment.CenterStart)
                            .offset(x = circleOffset)
                            .size(RINGER_SELECTED_SIZE)
                            .clip(CircleShape)
                            .background(selectedBackground)
                )
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    buttons.forEach { button ->
                        val selected = button.ringerMode.value == current.value
                        val tint by
                            animateColorAsState(
                                targetValue = if (selected) panel else onPanel,
                                animationSpec =
                                    tween(RINGER_SLIDE_MS, easing = FastOutSlowInEasing),
                                label = "ringerIconTint",
                            )
                        Box(
                            modifier =
                                Modifier.width(RINGER_BUTTON_WIDTH).fillMaxHeight().clickable {
                                    onModeSelected(button.ringerMode)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            RingerIcon(button, tint)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RingerIcon(button: RingerButtonViewModel, tint: Color) {
    Icon(
        painter =
            painterResource(
                when (button.ringerMode.value) {
                    AudioManager.RINGER_MODE_SILENT -> R.drawable.somethingos_ic_ringer_silent
                    AudioManager.RINGER_MODE_VIBRATE -> R.drawable.somethingos_ic_ringer_vibrate
                    else -> R.drawable.somethingos_ic_ringer_normal
                }
            ),
        contentDescription = stringResource(button.contentDescriptionResId),
        tint = tint,
        modifier = Modifier.size(RINGER_ICON_SIZE),
    )
}
