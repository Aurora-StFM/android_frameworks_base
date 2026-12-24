/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.keyguard.ui.composable.elements

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.window.core.layout.WindowSizeClass
import com.android.compose.animation.Easings
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementContentScope
import com.android.compose.animation.scene.PropertyTransformationBuilder
import com.android.compose.animation.scene.TransitionBuilder
import com.android.compose.windowsizeclass.LocalWindowSizeClass
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.keyguard.shared.model.ClockSize
import com.android.systemui.keyguard.ui.viewmodel.LockscreenUpperRegionViewModel
import com.android.systemui.keyguard.ui.viewmodel.LockscreenUpperRegionViewModel.Decision
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.log.LogBuffer
import com.android.systemui.log.core.Logger
import com.android.systemui.log.dagger.KeyguardBlueprintLog
import com.android.systemui.plugins.keyguard.ui.composable.elements.BaseLockscreenElement.ElementSource
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElement
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys.Clock
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys.MediaCarousel
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys.Notifications
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys.Region
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys.Smartspace
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementProvider
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenMovableParentKeys.UpperRegion.NarrowLayout as NarrowScenes
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenMovableParentKeys.UpperRegion.WideLayout as WideScenes
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenScope
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenScope.Companion.LockscreenElement
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenScope.Companion.NestedScenes
import com.android.systemui.res.R
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.shade.shared.model.ShadeMode
import com.android.systemui.somethingos.SomethingLockscreenLayout
import com.android.systemui.somethingos.SomethingLockscreenWidgetGrid
import com.android.systemui.somethingos.SomethingLockscreenWidgets
import com.android.systemui.somethingos.SmallClockLine
import com.google.errorprone.annotations.CompileTimeConstant
import javax.inject.Inject
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

@SysUISingleton
/** Provides a combined element for all lockscreen ui above the lock icon. */
class LockscreenUpperRegionElementProvider
@Inject
constructor(
    @ShadeDisplayAware private val context: Context,
    @KeyguardBlueprintLog private val blueprintLog: LogBuffer,
    private val viewModelFactory: LockscreenUpperRegionViewModel.Factory,
    // SomethingOS: the lock screen widget grid
    private val somethingLockscreenWidgets: SomethingLockscreenWidgets,
    // SomethingOS: Lock screen > Inverted layout
    private val somethingLockscreenLayout: SomethingLockscreenLayout,
) : LockscreenElementProvider {
    private val logger = Logger(blueprintLog, "LockscreenUpperRegionElementProvider")
    override val elements: List<LockscreenElement> by lazy { listOf(UpperRegionElement()) }

    private inner class UpperRegionElement : LockscreenElement {
        override val key = Region.Upper
        override val context = this@LockscreenUpperRegionElementProvider.context
        override val source = ElementSource.STANDARD

        @Composable
        override fun LockscreenScope<ElementContentScope>.LockscreenElement() {
            val viewModel = rememberViewModel("LockscreenUpperRegion") { viewModelFactory.create() }
            // SomethingOS: pick up layout setting changes whenever the lock screen appears
            LaunchedEffect(Unit) { somethingLockscreenLayout.refresh() }
            val layoutType = logDecision("LayoutType") { getLayoutDecision(viewModel.shadeMode) }
            val layout =
                remember(viewModel, layoutType) {
                    when (layoutType) {
                        LayoutType.WIDE -> WideLayout(viewModel)
                        LayoutType.NARROW -> NarrowLayout(viewModel)
                    }
                }

            with(layout) { Layout() }
        }
    }

    abstract inner class RegionLayout(val viewModel: LockscreenUpperRegionViewModel) {
        @Composable abstract fun LockscreenScope<ContentScope>.Layout(modifier: Modifier = Modifier)

        @Composable
        protected fun LockscreenScope<ContentScope>.Notifications(
            aodAlignment: Alignment,
            modifier: Modifier = Modifier,
        ) {
            Box(modifier = Modifier.fillMaxSize().then(modifier)) {
                AODNotifications(Modifier.align(aodAlignment))
                // Make the Notification section overlap with the AOD icons, to avoid jumps while
                // animating them in.
                AnimatedVisibility(viewModel.isNotificationStackActive) {
                    LockscreenElement(
                        Notifications.Stack,
                        modifier = Modifier.burnInAware(isClock = false),
                    )
                }
            }
        }

        @Composable
        protected fun LockscreenScope<ContentScope>.MediaCarousel(modifier: Modifier = Modifier) {
            val bottomPadding =
                dimensionResource(R.dimen.notification_section_divider_height_lockscreen)
            val notificationWidth =
                // SomethingOS: notifications have their own width
                dimensionResource(R.dimen.somethingos_notification_panel_width) -
                    (dimensionResource(R.dimen.overlay_qs_layout_horizontal_padding) * 2)
            val widthModifier =
                if (viewModel.shadeMode == ShadeMode.Dual) {
                    Modifier.width(notificationWidth)
                } else {
                    Modifier.fillMaxWidth()
                }

            LockscreenElement(
                MediaCarousel,
                modifier =
                    Modifier.then(widthModifier).padding(bottom = bottomPadding).then(modifier),
            )
        }

        @Composable
        protected fun LockscreenScope<ContentScope>.AODNotifications(
            modifier: Modifier = Modifier
        ) {
            Column(modifier) {
                LockscreenElement(Notifications.AOD.Promoted, Modifier.padding(bottom = 4.dp))
                LockscreenElement(Notifications.AOD.IconShelf)
            }
        }

        protected fun TransitionBuilder.configureClockCenteringTransition() {
            val duration =
                if (viewModel.shouldSkipTransition) 1 else CLOCK_CENTERING_DURATION_MILLIS
            spec = tween(duration, easing = Easings.Emphasized)
        }

        protected fun TransitionBuilder.configureClockSwitchTransition(
            enter: PropertyTransformationBuilder.() -> Unit,
            exit: PropertyTransformationBuilder.() -> Unit,
        ) {
            val duration = if (viewModel.shouldSkipTransition) 1 else 300
            spec = tween(duration, easing = Easings.Emphasized)

            // Since Smartspace cards are guaranteed to be shared between the small and large clock
            // regions, it's convenient to anchor the movement of the small clock elements to it.
            anchoredTranslate(Clock.Small, anchor = Smartspace.Cards)
            anchoredTranslate(Smartspace.DWA.SmallClock.Row, anchor = Smartspace.Cards)
            anchoredTranslate(Smartspace.DWA.SmallClock.Column, anchor = Smartspace.Cards)

            if (!viewModel.shouldSkipTransition) {
                timestampRange(endMillis = 133) { exit() }
                timestampRange(startMillis = 133, endMillis = 300) { enter() }
            }
        }

        protected fun PropertyTransformationBuilder.fadeLargeClock() {
            fade(Clock.Large)
            fade(Smartspace.DWA.LargeClock.Above)
            fade(Smartspace.DWA.LargeClock.Below)
        }

        protected fun PropertyTransformationBuilder.fadeSmallClock() {
            fade(Clock.Small)
            fade(Smartspace.DWA.SmallClock.Row)
            fade(Smartspace.DWA.SmallClock.Column)
        }
    }

    /** The Narrow Layouts are intended for phones */
    inner class NarrowLayout(viewModel: LockscreenUpperRegionViewModel) : RegionLayout(viewModel) {
        @Composable
        override fun LockscreenScope<ContentScope>.Layout(modifier: Modifier) {
            val clockSize =
                logDecision("NarrowLayout: ClockSize") {
                    viewModel.evaluateClockSize {
                        when {
                            viewModel.isNotificationStackActive ->
                                Decision(ClockSize.SMALL, "isNotificationStackActive")
                            viewModel.isMediaVisible -> Decision(ClockSize.SMALL, "isMediaVisible")
                            else -> Decision(ClockSize.LARGE, "Default Case")
                        }
                    }
                }

            val narrowPadding =
                dimensionResource(R.dimen.notification_side_paddings_single) +
                    dimensionResource(R.dimen.notification_panel_margin_horizontal)

            NestedScenes(
                sceneKey =
                    when (clockSize) {
                        ClockSize.LARGE -> NarrowScenes.LargeClock
                        ClockSize.SMALL -> NarrowScenes.SmallClock
                    },
                transitions = {
                    from(from = NarrowScenes.SmallClock, to = NarrowScenes.LargeClock) {
                        configureClockSwitchTransition(
                            enter = { fadeLargeClock() },
                            exit = { fadeSmallClock() },
                        )
                    }
                    from(from = NarrowScenes.LargeClock, to = NarrowScenes.SmallClock) {
                        configureClockSwitchTransition(
                            enter = { fadeSmallClock() },
                            exit = { fadeLargeClock() },
                        )
                    }
                },
                modifier = Modifier.padding(horizontal = narrowPadding).then(modifier),
                debugName = "NarrowLayout - Clocks",
            ) {
                scene(NarrowScenes.LargeClock) { LockscreenElement(Region.Clock.Large) }
                scene(NarrowScenes.SmallClock) {
                    Column {
                        LockscreenElement(Region.Clock.Small)
                        MediaCarousel(Modifier.align(Alignment.Start))
                        Notifications(aodAlignment = Alignment.TopStart)
                    }
                }
            }
        }
    }

    /** The wide layouts are intended for tablets / foldables */
    inner class WideLayout(viewModel: LockscreenUpperRegionViewModel) : RegionLayout(viewModel) {
        @Composable
        override fun LockscreenScope<ContentScope>.Layout(modifier: Modifier) {
            // SomethingOS: tablet layouts (dual shade, not desktop). Portrait is one centred
            // column; landscape always has two columns, the clock on the left and notifications
            // on the right, so the clock doesn't move when notifications arrive.
            val isSomethingTablet =
                viewModel.shadeMode == ShadeMode.Dual && !viewModel.useDesktopStatusBar
            val isPortrait =
                LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
            // SomethingOS: Lock screen > Inverted layout (landscape: clock on the right)
            val isSomethingInverted by somethingLockscreenLayout.inverted.collectAsState()
            // SomethingOS: "Expand widget area in landscape" (lock screen editor): landscape
            // tablets get the small clock and more widget rows, portrait keeps the big clock.
            // ("Expand widget area" itself is Android's small-clock setting, so
            // evaluateClockSize already gives SMALL for it.)
            val isSomethingExpandedLandscape by
                somethingLockscreenLayout.expandedLandscape.collectAsState()
            val forceSmallInLandscape =
                isSomethingTablet && !isPortrait && isSomethingExpandedLandscape

            val clockSize =
                logDecision("WideLayout: ClockSize") {
                    viewModel.evaluateClockSize {
                        when {
                            forceSmallInLandscape ->
                                Decision(ClockSize.SMALL, "SomethingOS: expanded in landscape")
                            viewModel.shadeMode == ShadeMode.Dual ->
                                Decision(ClockSize.LARGE, "shadeMode == ShadeMode.Dual")
                            viewModel.isMediaVisible -> Decision(ClockSize.SMALL, "isMediaVisible")
                            else -> Decision(ClockSize.LARGE, "Default Case")
                        }
                    }
                }
            val isTwoColumn =
                logDecision("WideLayout: TwoColumn") {
                    when {
                        isSomethingTablet && !isPortrait ->
                            Decision(true, "SomethingOS: landscape tablet")
                        clockSize == ClockSize.SMALL -> Decision(true, "clockSize == SMALL")
                        !viewModel.isDozing &&
                            (viewModel.isNotificationStackActive || viewModel.isMediaVisible) -> {
                            Decision(
                                true,
                                "!isDozing && (isNotificationStackActive || isMediaVisible)",
                            )
                        }
                        viewModel.isDozing && viewModel.isHeadsUpNotificationActive ->
                            Decision(true, "isDozing && isHeadsUpNotificationActive")
                        viewModel.isDozing && viewModel.isPromotedNotificationActive ->
                            Decision(true, "isDozing && isPromotedNotificationActive")
                        else -> Decision(false, "Default Case")
                    }
                }

            var widePadding = dimensionResource(R.dimen.upper_region_wide_horizontal_padding)
            if (viewModel.shadeMode == ShadeMode.Dual) {
                widePadding =
                    max(
                        widePadding,
                        WindowInsets.safeContent
                            .asPaddingValues()
                            .calculateStartPadding(LocalLayoutDirection.current),
                    )
            }

            NestedScenes(
                sceneKey =
                    when {
                        !isTwoColumn -> WideScenes.CenteredClock
                        clockSize == ClockSize.LARGE -> WideScenes.TwoColumn.LargeClock
                        else -> WideScenes.TwoColumn.SmallClock
                    },
                transitions = {
                    from(from = WideScenes.CenteredClock, to = WideScenes.TwoColumn.LargeClock) {
                        configureClockCenteringTransition()
                    }
                    from(from = WideScenes.TwoColumn.LargeClock, to = WideScenes.CenteredClock) {
                        configureClockCenteringTransition()
                    }
                    from(from = WideScenes.CenteredClock, to = WideScenes.TwoColumn.SmallClock) {
                        configureClockSwitchTransition(
                            enter = { fadeSmallClock() },
                            exit = { fadeLargeClock() },
                        )
                    }
                    from(from = WideScenes.TwoColumn.SmallClock, to = WideScenes.CenteredClock) {
                        configureClockSwitchTransition(
                            enter = { fadeLargeClock() },
                            exit = { fadeSmallClock() },
                        )
                    }
                    from(
                        from = WideScenes.TwoColumn.LargeClock,
                        to = WideScenes.TwoColumn.SmallClock,
                    ) {
                        configureClockSwitchTransition(
                            enter = { fadeSmallClock() },
                            exit = { fadeLargeClock() },
                        )
                    }
                    from(
                        from = WideScenes.TwoColumn.SmallClock,
                        to = WideScenes.TwoColumn.LargeClock,
                    ) {
                        configureClockSwitchTransition(
                            enter = { fadeLargeClock() },
                            exit = { fadeSmallClock() },
                        )
                    }
                },
                modifier = Modifier.padding(horizontal = widePadding).then(modifier),
                debugName = "WideLayout - Clocks",
            ) {
                scene(WideScenes.CenteredClock) {
                    if (isSomethingTablet && isPortrait) {
                        // SomethingOS: portrait tablets use one column in every state
                        SomethingClockAbove_NotifsBelow(largeClock = true)
                    } else {
                        // Media is unsupported with centered large clock
                        LargeClockCenter_NotifsAlign(
                            notifAlignment =
                                when (viewModel.shadeMode) {
                                    ShadeMode.Dual -> {
                                        if (viewModel.useDesktopStatusBar) Alignment.TopEnd
                                        else Alignment.TopStart
                                    }
                                    ShadeMode.Split -> Alignment.TopEnd
                                    else -> {
                                        logger.wtf("WideLayout state is invalid")
                                        Alignment.TopCenter
                                    }
                                }
                        )
                    }
                }
                scene(WideScenes.TwoColumn.LargeClock) {
                    when (viewModel.shadeMode) {
                        ShadeMode.Dual -> {
                            // SomethingOS: portrait tablets get one column; landscape tablets
                            // put the clock on the left, as desktop mode does (Android puts it
                            // on the right with notifications on the left).
                            if (viewModel.useDesktopStatusBar) LargeClockStart_NotifsEnd_MediaEnd()
                            else if (isPortrait) SomethingClockAbove_NotifsBelow(largeClock = true)
                            else if (isSomethingInverted)
                                SomethingLargeClockEnd_Widgets_NotifsStart(somethingTabletTopSpace())
                            else SomethingLargeClockStart_Widgets_NotifsEnd(somethingTabletTopSpace())
                        }
                        // Media is unsupported with large clock in split shade mode
                        ShadeMode.Split -> LargeClockStart_NotifsEnd()
                        else -> logger.wtf("WideLayout state is invalid")
                    }
                }
                scene(WideScenes.TwoColumn.SmallClock) {
                    when (viewModel.shadeMode) {
                        ShadeMode.Dual -> {
                            // SomethingOS: as for the large clock above
                            if (viewModel.useDesktopStatusBar) SmallClockStart_NotifsEnd_MediaEnd()
                            else if (isPortrait) SomethingClockAbove_NotifsBelow(largeClock = false)
                            else if (isSomethingInverted)
                                SomethingLargeClockEnd_Widgets_NotifsStart(
                                    somethingTabletTopSpace(),
                                    largeClock = false,
                                )
                            else
                                SomethingLargeClockStart_Widgets_NotifsEnd(
                                    somethingTabletTopSpace(),
                                    largeClock = false,
                                )
                        }
                        ShadeMode.Split -> SmallClockStart_NotifsEnd_MediaStart()
                        else -> logger.wtf("WideLayout state is invalid")
                    }
                }
            }
        }

        /**
         * SomethingOS: the clock in the tablet column. The large clock fills the column (capped
         * at [maxHeight] for faces that fill their region). With Expand widget area, NothingOS
         * shows a plain "time  date" line instead of the clock face, so SystemUI draws that line
         * itself ([SmallClockLine], as the editor does), on the left or centred over the widgets
         * (lock screen editor > Clock face), in the clock colour if one was picked.
         */
        @Composable
        private fun LockscreenScope<ContentScope>.SomethingClock(
            largeClock: Boolean,
            modifier: Modifier,
            maxHeight: Dp,
        ) {
            if (largeClock) {
                // SomethingOS: behind the PIN screen on tablets
                LockscreenElement(
                    Region.Clock.Large,
                    modifier.heightIn(max = maxHeight).somethingBehindPin(),
                )
            } else {
                val centred by somethingLockscreenLayout.smallClockCentred.collectAsState()
                val colour by somethingLockscreenLayout.clockColour.collectAsState()
                SmallClockLine(
                    colour = colour?.let { Color(it) } ?: Color.White,
                    centred = centred,
                    modifier = modifier.padding(top = 8.dp).somethingBehindPin(),
                )
            }
        }

        /**
         * SomethingOS: the widget grid, 2 rows, or 4 with Expand widget area (the small clock).
         * Drawn as outlines in AOD.
         */
        @Composable
        private fun SomethingWidgets(expanded: Boolean, modifier: Modifier) {
            SomethingLockscreenWidgetGrid(
                somethingLockscreenWidgets,
                rows = SomethingLockscreenWidgets.rows(expanded),
                dozing = viewModel.isDozing,
                // SomethingOS: behind the PIN screen on tablets
                modifier = modifier.somethingBehindPin(),
            )
        }

        /**
         * SomethingOS: the clock and widgets while the PIN screen opens, on tablets, as on
         * NothingOS: in landscape they stay in place and blur (the pad is on the other half); in
         * portrait they slide up out of view and fade. The window blur only reaches the
         * wallpaper, so they need a blur of their own. Phones keep Android's fade.
         */
        @Composable
        private fun Modifier.somethingBehindPin(): Modifier {
            val configuration = LocalConfiguration.current
            if (configuration.smallestScreenWidthDp < 600) return this
            val progress by somethingLockscreenLayout.bouncerProgress.collectAsState()
            return if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                if (progress <= 0f) this
                else this.blur(SomethingPinBlur * progress, BlurredEdgeTreatment.Unbounded)
            } else {
                var bottom by remember { mutableFloatStateOf(0f) }
                this.onGloballyPositioned { bottom = it.boundsInWindow().bottom }
                    .graphicsLayer {
                        translationY = -bottom * progress
                        alpha = 1f - progress
                    }
            }
        }

        /** SomethingOS: less space under the small clock line than under the big clock. */
        private fun SomethingWidgetsGap(largeClock: Boolean): Dp =
            if (largeClock) SomethingClockToNotificationsGap else SomethingSmallClockToWidgetsGap

        /** SomethingOS: space above the tablet lock screen content, as in the tablet sketch. */
        @Composable
        private fun somethingTabletTopSpace(): Modifier =
            Modifier.padding(
                top = (LocalConfiguration.current.screenHeightDp * SOMETHING_TABLET_TOP_SPACE).dp
            )

        /**
         * SomethingOS: one centred column for tablets in portrait. The clock region is as wide
         * as the notifications and takes its own height (SomethingOS clock faces wrap their content; other faces fill their region,
         * so it's capped at half the screen), with media and notifications below it at the
         * notification panel's width. The large clock stays large when notifications arrive.
         */
        @Composable
        private fun LockscreenScope<ContentScope>.SomethingClockAbove_NotifsBelow(
            largeClock: Boolean,
            modifier: Modifier = Modifier,
        ) {
            val notificationWidth = dimensionResource(R.dimen.somethingos_notification_panel_width)
            val screenHeight = LocalConfiguration.current.screenHeightDp
            val maxClockHeight = (screenHeight * 0.5f).dp
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .padding(top = (screenHeight * SOMETHING_TABLET_TOP_SPACE).dp)
                        .then(modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // As wide as the notifications, so the clock, widgets and notifications form one
                // column (the tablet sketch)
                SomethingClock(largeClock, Modifier.width(notificationWidth), maxClockHeight)
                // The widget grid, as wide as the column (nothing when no widgets are placed)
                SomethingWidgets(
                    expanded = !largeClock,
                    Modifier.padding(top = SomethingWidgetsGap(largeClock))
                        .width(notificationWidth),
                )
                Column(
                    Modifier.padding(top = SomethingClockToNotificationsGap)
                        .width(notificationWidth)
                        .weight(1f)
                ) {
                    MediaCarousel(Modifier.align(Alignment.CenterHorizontally))
                    Notifications(aodAlignment = Alignment.TopCenter)
                }
            }
        }

        @Composable
        private fun LockscreenScope<ContentScope>.LargeClockCenter_NotifsAlign(
            notifAlignment: Alignment,
            modifier: Modifier = Modifier,
        ) {
            // We overlap the notification stack with large clock region so that large clock is
            // horizontally centered as expected. Since this layout should only be used when all
            // the notifications are on the shelf, these elements won't overlap visually in
            // practice outside of momentarily during certain transitions.
            Box(
                modifier = Modifier.fillMaxSize().then(modifier),
                contentAlignment = Alignment.Center,
            ) {
                LockscreenElement(Region.Clock.Large)
                AODNotifications(Modifier.align(notifAlignment))
            }
        }

        @Composable
        private fun LockscreenScope<ContentScope>.LargeClockEnd_NotifsStart_MediaStart(
            modifier: Modifier = Modifier
        ) {
            TwoColumn(modifier) {
                StartColumn {
                    MediaCarousel(Modifier.align(Alignment.Start))
                    Notifications(aodAlignment = Alignment.TopStart)
                }
                EndColumn(useLargeClockPadding = true) { LockscreenElement(Region.Clock.Large) }
            }
        }

        @Composable
        private fun LockscreenScope<ContentScope>.SmallClockStart_NotifsStart_MediaStart(
            modifier: Modifier = Modifier
        ) {
            TwoColumn(modifier) {
                StartColumn {
                    LockscreenElement(Region.Clock.Small)
                    MediaCarousel(Modifier.align(Alignment.Start))
                    Notifications(aodAlignment = Alignment.TopStart)
                }
            }
        }

        @Composable
        private fun LockscreenScope<ContentScope>.LargeClockStart_NotifsEnd(
            modifier: Modifier = Modifier
        ) {
            TwoColumn(modifier) {
                StartColumn(useLargeClockPadding = true) { LockscreenElement(Region.Clock.Large) }
                EndColumn { Notifications(aodAlignment = Alignment.TopEnd) }
            }
        }

        @Composable
        private fun LockscreenScope<ContentScope>.LargeClockStart_NotifsEnd_MediaEnd(
            modifier: Modifier = Modifier
        ) {
            TwoColumn(modifier) {
                StartColumn(useLargeClockPadding = true) { LockscreenElement(Region.Clock.Large) }
                EndColumn {
                    MediaCarousel(Modifier.align(Alignment.End))
                    Notifications(aodAlignment = Alignment.TopEnd)
                }
            }
        }

        /**
         * SomethingOS: landscape tablets. Like [LargeClockStart_NotifsEnd_MediaEnd], with the
         * lock screen widget grid under the clock in the left column (as wide as the portrait
         * column, centred under the clock). Clock faces that fill their region (not ours) are
         * capped at half the screen height to leave room for the grid.
         */
        @Composable
        private fun LockscreenScope<ContentScope>.SomethingLargeClockStart_Widgets_NotifsEnd(
            modifier: Modifier = Modifier,
            largeClock: Boolean = true,
        ) {
            val gridWidth = SomethingWidgetGridLandscapeWidth
            val maxClockHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
            TwoColumn(modifier) {
                StartColumn(useLargeClockPadding = true) {
                    // As wide as the widget grid, so they line up
                    SomethingClock(
                        largeClock,
                        Modifier.align(Alignment.CenterHorizontally).width(gridWidth),
                        maxClockHeight,
                    )
                    SomethingWidgets(
                        expanded = !largeClock,
                        Modifier.align(Alignment.CenterHorizontally)
                            .padding(top = SomethingWidgetsGap(largeClock))
                            .width(gridWidth),
                    )
                }
                EndColumn {
                    MediaCarousel(Modifier.align(Alignment.End))
                    Notifications(aodAlignment = Alignment.TopEnd)
                }
            }
        }

        /**
         * SomethingOS: [SomethingLargeClockStart_Widgets_NotifsEnd] mirrored, for Lock screen >
         * Inverted layout: notifications on the left, the clock and widgets on the right.
         */
        @Composable
        private fun LockscreenScope<ContentScope>.SomethingLargeClockEnd_Widgets_NotifsStart(
            modifier: Modifier = Modifier,
            largeClock: Boolean = true,
        ) {
            val gridWidth = SomethingWidgetGridLandscapeWidth
            val maxClockHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
            TwoColumn(modifier) {
                StartColumn {
                    MediaCarousel(Modifier.align(Alignment.Start))
                    Notifications(aodAlignment = Alignment.TopStart)
                }
                EndColumn(useLargeClockPadding = true) {
                    // As wide as the widget grid, so they line up
                    SomethingClock(
                        largeClock,
                        Modifier.align(Alignment.CenterHorizontally).width(gridWidth),
                        maxClockHeight,
                    )
                    SomethingWidgets(
                        expanded = !largeClock,
                        Modifier.align(Alignment.CenterHorizontally)
                            .padding(top = SomethingWidgetsGap(largeClock))
                            .width(gridWidth),
                    )
                }
            }
        }

        @Composable
        private fun LockscreenScope<ContentScope>.SmallClockStart_NotifsEnd_MediaStart(
            modifier: Modifier = Modifier
        ) {
            TwoColumn(modifier) {
                StartColumn {
                    LockscreenElement(Region.Clock.Small)
                    MediaCarousel(Modifier.align(Alignment.Start))
                }
                EndColumn { Notifications(aodAlignment = Alignment.TopEnd) }
            }
        }

        @Composable
        private fun LockscreenScope<ContentScope>.SmallClockStart_NotifsEnd_MediaEnd(
            modifier: Modifier = Modifier
        ) {
            TwoColumn(modifier) {
                StartColumn { LockscreenElement(Region.Clock.Small) }
                EndColumn {
                    MediaCarousel(Modifier.align(Alignment.End))
                    Notifications(aodAlignment = Alignment.TopEnd)
                }
            }
        }

        @Immutable
        inner class TwoColumnScope(private val rowScope: RowScope, private val columnPadding: Dp) {
            @Composable
            fun StartColumn(
                useLargeClockPadding: Boolean = false,
                modifier: Modifier = Modifier,
                content: @Composable ColumnScope.() -> Unit = {},
            ) {
                var paddingModifier =
                    if (useLargeClockPadding) Modifier.padding(end = columnPadding)
                    else Modifier.padding(horizontal = columnPadding)
                Column(
                    paddingModifier
                        .fillMaxWidth(0.5f)
                        .fillMaxHeight()
                        .graphicsLayer { translationX = viewModel.unfoldTranslations.start }
                        .then(modifier)
                ) {
                    content()
                }
            }

            @Composable
            fun EndColumn(
                useLargeClockPadding: Boolean = false,
                modifier: Modifier = Modifier,
                content: @Composable ColumnScope.() -> Unit = {},
            ) {
                var paddingModifier =
                    if (useLargeClockPadding) Modifier.padding(start = columnPadding)
                    else Modifier.padding(horizontal = columnPadding)
                Column(
                    paddingModifier
                        .fillMaxWidth(1f)
                        .fillMaxHeight()
                        .graphicsLayer { translationX = viewModel.unfoldTranslations.end }
                        .then(modifier)
                ) {
                    content()
                }
            }
        }

        @Composable
        private fun TwoColumn(
            modifier: Modifier = Modifier,
            content: @Composable TwoColumnScope.() -> Unit = {},
        ) {
            Row(modifier) {
                val padding = dimensionResource(R.dimen.upper_region_wide_column_horizontal_padding)
                with(TwoColumnScope(this@Row, padding)) { content() }
            }
        }
    }

    @Composable
    fun <T> logDecision(
        @CompileTimeConstant prefix: String,
        func: @Composable () -> Decision<T>,
    ): T {
        val decision = func()
        logger.i({ "$prefix: decision=$str1; reason=$str2" }) {
            str1 = "${decision.choice}"
            str2 = decision.reason
        }
        return decision.choice
    }

    companion object {
        const val CLOCK_CENTERING_DURATION_MILLIS = 1000

        /**
         * SomethingOS: space above the tablet lock screen clock, as a fraction of the screen
         * height, and the gap between the clock and the notifications (the tablet sketch in
         * docs/design/lockscreen.md of the vendor repo).
         */
        const val SOMETHING_TABLET_TOP_SPACE = 0.08f
        val SomethingClockToNotificationsGap = 32.dp
        /** SomethingOS: gap between the small clock line and the widgets (Expand widget area). */
        val SomethingSmallClockToWidgetsGap = 16.dp
        /** SomethingOS: blur of the clock and widgets behind the tablet PIN screen. */
        val SomethingPinBlur = 24.dp
        /** SomethingOS: the widget grid's width in the landscape left column. */
        val SomethingWidgetGridLandscapeWidth = 440.dp

        enum class LayoutType {
            WIDE,
            NARROW,
        }

        @Composable
        fun getLayoutDecision(shadeMode: ShadeMode): Decision<LayoutType> {
            return when (shadeMode) {
                ShadeMode.Single -> Decision(LayoutType.NARROW, "Single Shade")
                ShadeMode.Split -> Decision(LayoutType.WIDE, "Split Shade")
                ShadeMode.Dual -> {
                    with(LocalWindowSizeClass.current) {
                        val isWindowLarge =
                            isAtLeastBreakpoint(
                                WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
                                WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND,
                            )

                        if (isWindowLarge) {
                            Decision(LayoutType.WIDE, "Dual Shade && SizeClass >= Medium")
                        } else {
                            Decision(LayoutType.NARROW, "Dual Shade && SizeClass < Medium")
                        }
                    }
                }
            }
        }

        @Composable
        fun getLayoutType(shadeMode: ShadeMode): LayoutType {
            return getLayoutDecision(shadeMode).choice
        }
    }
}
