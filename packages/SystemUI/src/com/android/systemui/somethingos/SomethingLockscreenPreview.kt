/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.content.Context
import android.content.res.Resources
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.compose.ComposeInitializer
import com.android.systemui.keyguard.shared.model.ClockSizeSetting
import com.android.systemui.plugins.keyguard.ui.clocks.ClockController
import com.android.systemui.res.R
import kotlinx.coroutines.flow.Flow

/**
 * The tablet lock screen in Wallpaper & style's preview (KeyguardPreviewRenderer), laid out like
 * the real one: in portrait (LockscreenUpperRegionElementProvider.SomethingClockAbove_NotifsBelow)
 * one centred column as wide as the notifications, with the clock face (or, with Expand widget
 * area, the small clock line) and the widget grid below it; in landscape the same in the left
 * half (right with Inverted layout). Android's preview has no widget grid
 * and places the clock for phones.
 *
 * The preview's shortcuts and fingerprint icon stay Android's views; this replaces only its clock
 * and smartspace.
 */
object SomethingLockscreenPreview {

    /** Tablets only, as on the real lock screen. */
    fun isTablet(context: Context): Boolean =
        context.resources.configuration.smallestScreenWidthDp >= 600

    /**
     * Adds the column to [rootView] (the preview's root, the top of its window). [previewClock]
     * and [clockSize] are the clock picked in Wallpaper & style; [updateClockAppearance] gives
     * the clock its colours for the wallpaper, as Android's preview does.
     */
    fun addTo(
        rootView: ViewGroup,
        widgets: SomethingLockscreenWidgets,
        layout: SomethingLockscreenLayout,
        previewClock: Flow<ClockController>,
        clockSize: Flow<ClockSizeSetting?>,
        showClock: Flow<Boolean>,
        updateClockAppearance: suspend (ClockController, Resources) -> Unit,
    ) {
        val composeView =
            ComposeView(rootView.context).apply {
                setContent {
                    PreviewColumn(
                        widgets,
                        layout,
                        previewClock,
                        clockSize,
                        showClock,
                        updateClockAppearance,
                    )
                }
            }
        // Compose needs the window and a lifecycle owner on the window's root, and the preview
        // window has none of its own. The renderer measures the root before it's in its window,
        // and a ComposeView measured then crashes ("Cannot locate windowRecomposer"), so the
        // column is added only once the root is attached, after the lifecycle owner is set.
        rootView.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    ComposeInitializer.onAttachedToWindow(v)
                    // Posted: adding a child while the root is still being attached would
                    // attach the child twice
                    rootView.post {
                        if (composeView.parent == null && rootView.isAttachedToWindow) {
                            rootView.addView(
                                composeView,
                                ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    }
                }

                override fun onViewDetachedFromWindow(v: View) {
                    rootView.removeView(composeView)
                    ComposeInitializer.onDetachedFromWindow(v)
                }
            }
        )
    }

    @Composable
    private fun PreviewColumn(
        widgets: SomethingLockscreenWidgets,
        layout: SomethingLockscreenLayout,
        previewClock: Flow<ClockController>,
        clockSize: Flow<ClockSizeSetting?>,
        showClock: Flow<Boolean>,
        updateClockAppearance: suspend (ClockController, Resources) -> Unit,
    ) {
        val clock by previewClock.collectAsState(initial = null)
        val size by clockSize.collectAsState(initial = null)
        val show by showClock.collectAsState(initial = true)
        val expanded by layout.expanded.collectAsState()
        val centred by layout.smallClockCentred.collectAsState()
        val clockColour by layout.clockColour.collectAsState()
        LaunchedEffect(Unit) { layout.refresh() }

        val inverted by layout.inverted.collectAsState()
        val expandedLandscape by layout.expandedLandscape.collectAsState()
        val portraitWidth = dimensionResource(R.dimen.somethingos_notification_panel_width)
        // The preview is drawn at the screen's size in its current orientation
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            // Kept here: the Column below can't read the outer scope's maxHeight
            val height = maxHeight
            // Landscape, as on the lock screen (LockscreenUpperRegionElementProvider.
            // SomethingLargeClockStart_Widgets_NotifsEnd): the clock and widgets in the left half
            // (the right half with Inverted layout), centred in it at the landscape grid width,
            // with "Expand widget area in landscape" instead of Expand widget area
            val isExpanded = if (landscape) expandedLandscape else expanded
            val columnWidth = if (landscape) LANDSCAPE_GRID_WIDTH else portraitWidth
            // Same as the lock screen: the large clock unless the widget area is expanded (or the
            // picker's clock size is Small)
            val largeClock = !isExpanded && size != ClockSizeSetting.SMALL
            val area =
                if (!landscape) Modifier.fillMaxSize()
                else
                    Modifier.fillMaxWidth(0.5f)
                        .fillMaxHeight()
                        .align(if (inverted) Alignment.TopEnd else Alignment.TopStart)
            Column(
                area.padding(top = height * TOP_SPACE),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (show) {
                    val current = clock
                    if (largeClock && current != null) {
                        LargeClock(
                            current,
                            updateClockAppearance,
                            Modifier.width(columnWidth).heightIn(max = height * 0.5f),
                        )
                    } else if (!largeClock) {
                        SmallClockLine(
                            colour = clockColour?.let { Color(it) } ?: Color.White,
                            centred = centred,
                            modifier = Modifier.width(columnWidth).padding(top = 8.dp),
                        )
                    }
                }
                SomethingLockscreenWidgetGrid(
                    widgets,
                    rows = SomethingLockscreenWidgets.rows(isExpanded),
                    dozing = false,
                    modifier =
                        Modifier.padding(top = if (largeClock) CLOCK_GAP else SMALL_CLOCK_GAP)
                            .width(columnWidth),
                )
            }
        }
    }

    /** The picked clock face's large clock view. */
    @Composable
    private fun LargeClock(
        clock: ClockController,
        updateClockAppearance: suspend (ClockController, Resources) -> Unit,
        modifier: Modifier,
    ) {
        key(clock) {
            Box(modifier) {
                AndroidView(
                    factory = { viewContext ->
                        val view = clock.largeClock.view
                        (view.parent as? ViewGroup)?.removeView(view)
                        view.visibility = View.VISIBLE
                        view.alpha = 1f
                        FrameLayout(viewContext).apply {
                            addView(
                                view,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                ),
                            )
                        }
                    },
                )
            }
            LaunchedEffect(clock) {
                updateClockAppearance(clock, clock.largeClock.view.resources)
                clock.largeClock.events.onTimeTick()
            }
        }
    }

    /** As the lock screen (LockscreenUpperRegionElementProvider.SOMETHING_TABLET_TOP_SPACE). */
    private const val TOP_SPACE = 0.08f
    private val CLOCK_GAP = 32.dp
    private val SMALL_CLOCK_GAP = 16.dp
    /** As the lock screen (LockscreenUpperRegionElementProvider.SomethingWidgetGridLandscapeWidth). */
    private val LANDSCAPE_GRID_WIDTH = 440.dp
}
