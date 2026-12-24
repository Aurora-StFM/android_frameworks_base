/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import com.android.systemui.bouncer.data.repository.BouncerRepository
import com.android.systemui.bouncer.shared.model.BouncerInputSide
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.settings.UserTracker
import dagger.Lazy
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.android.compose.animation.scene.ObservableTransitionState
import com.android.systemui.scene.domain.interactor.SceneInteractor
import com.android.systemui.scene.shared.model.Overlays
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The SomethingOS lock screen's layout options. Each is a per-user setting, set from Settings >
 * Lock screen (the Settings fork) or the lock screen editor ([SomethingLockscreenEditorActivity]).
 *
 * - [inverted]: the landscape tablet lock screen mirrored, with the clock and widgets on the right
 *   and notifications and the PIN pad on the left. By default (SomethingOS's design) the clock and
 *   widgets are on the left and notifications and the PIN pad on the right. The PIN pad's side is
 *   Android's [Settings.Global.ONE_HANDED_KEYGUARD_SIDE], kept in step here; the bouncer ignores
 *   double-taps that would move it.
 * - [expanded]: NothingOS's "Expand widget area": the small clock line instead of the big clock,
 *   and [SomethingLockscreenWidgets.ROWS_EXPANDED] rows of widgets. This is Android's own
 *   [Settings.Secure.LOCKSCREEN_USE_DOUBLE_LINE_CLOCK] set to 0 (small clock only), so the rest of
 *   SystemUI agrees on the clock size.
 * - [expandedLandscape]: tablets only, the same in landscape only, so landscape can show more
 *   widgets while portrait keeps the big clock.
 * - [smallClockCentred]: the small clock line centred over the widgets instead of on the left.
 */
@SysUISingleton
class SomethingLockscreenLayout
@Inject
constructor(
    @Application private val context: Context,
    private val userTracker: UserTracker,
    private val bouncerRepository: Lazy<BouncerRepository>,
    private val sceneInteractor: Lazy<SceneInteractor>,
    @Application private val applicationScope: CoroutineScope,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * How far the PIN screen (the bouncer overlay) is open, 0 to 1, following its transition
     * (including a swipe). On tablets the clock and widgets stay behind it, blurred in landscape,
     * sliding up in portrait (LockscreenUpperRegionElementProvider), as on NothingOS.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val bouncerProgress: StateFlow<Float> by lazy {
        @Suppress("DEPRECATION")
        sceneInteractor
            .get()
            .transitionStateFlow
            .flatMapLatest { state ->
                when {
                    state is ObservableTransitionState.Idle ->
                        flowOf(if (Overlays.Bouncer in state.currentOverlays) 1f else 0f)
                    state is ObservableTransitionState.Transition &&
                        state.isTransitioning(to = Overlays.Bouncer) -> state.progress
                    state is ObservableTransitionState.Transition &&
                        state.isTransitioning(from = Overlays.Bouncer) ->
                        state.progress.map { 1f - it }
                    else -> flowOf(0f)
                }
            }
            .map { it.coerceIn(0f, 1f) }
            .stateIn(applicationScope, SharingStarted.Eagerly, 0f)
    }
    private val mutableInverted = MutableStateFlow(false)
    val inverted: StateFlow<Boolean> = mutableInverted.asStateFlow()
    private val mutableExpanded = MutableStateFlow(false)
    val expanded: StateFlow<Boolean> = mutableExpanded.asStateFlow()
    private val mutableExpandedLandscape = MutableStateFlow(false)
    val expandedLandscape: StateFlow<Boolean> = mutableExpandedLandscape.asStateFlow()
    private val mutableSmallClockCentred = MutableStateFlow(false)
    val smallClockCentred: StateFlow<Boolean> = mutableSmallClockCentred.asStateFlow()
    /**
     * The clock colour picked in the editor's Clock face sheet (null: default), for the small
     * clock line, which SystemUI draws itself rather than the clock face.
     */
    private val mutableClockColour = MutableStateFlow<Int?>(null)
    val clockColour: StateFlow<Int?> = mutableClockColour.asStateFlow()

    init {
        val observer =
            object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    refresh()
                }
            }
        for (name in
            listOf(
                SETTING_INVERTED,
                SETTING_EXPANDED_LANDSCAPE,
                SETTING_SMALL_CLOCK_CENTRED,
                Settings.Secure.LOCKSCREEN_USE_DOUBLE_LINE_CLOCK,
                Settings.Secure.LOCK_SCREEN_CUSTOM_CLOCK_FACE,
            )) {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(name),
                false,
                observer,
                UserHandle.USER_ALL,
            )
        }
        userTracker.addCallback(
            object : UserTracker.Callback {
                override fun onUserChanged(newUser: Int, userContext: Context) {
                    refresh()
                }
            },
            context.mainExecutor,
        )
        refreshValues()
        mainHandler.post { refresh() }
    }

    /** Reads the settings again; the lock screen calls this when it appears. */
    fun refresh() {
        refreshValues()
        applyBouncerSide()
    }

    private fun refreshValues() {
        mutableInverted.value = readInt(SETTING_INVERTED, 0) != 0
        // Same default as KeyguardClockRepository
        val clockDefault =
            context.resources.getInteger(
                com.android.internal.R.integer.config_doublelineClockDefault
            )
        mutableExpanded.value =
            readInt(Settings.Secure.LOCKSCREEN_USE_DOUBLE_LINE_CLOCK, clockDefault) == 0
        mutableExpandedLandscape.value = readInt(SETTING_EXPANDED_LANDSCAPE, 0) != 0
        mutableSmallClockCentred.value = readInt(SETTING_SMALL_CLOCK_CENTRED, 0) != 0
        mutableClockColour.value = readClockColour()
    }

    /** The seed colour in Android's clock setting (JSON, written by the clock registry). */
    private fun readClockColour(): Int? =
        try {
            Settings.Secure.getStringForUser(
                    context.contentResolver,
                    Settings.Secure.LOCK_SCREEN_CUSTOM_CLOCK_FACE,
                    userTracker.userId,
                )
                ?.let { org.json.JSONObject(it) }
                ?.takeIf { !it.isNull("seedColor") }
                ?.getInt("seedColor")
        } catch (e: Exception) {
            null
        }

    /** Whether the widget area is expanded in the current orientation. */
    fun isExpanded(landscapeTablet: Boolean): Boolean =
        mutableExpanded.value || (landscapeTablet && mutableExpandedLandscape.value)

    /** Saves the editor's choices (on Done). */
    fun save(expanded: Boolean, expandedLandscape: Boolean, smallClockCentred: Boolean) {
        val resolver = context.contentResolver
        val user = userTracker.userId
        Settings.Secure.putIntForUser(
            resolver,
            Settings.Secure.LOCKSCREEN_USE_DOUBLE_LINE_CLOCK,
            if (expanded) 0 else 1,
            user,
        )
        Settings.Secure.putIntForUser(
            resolver,
            SETTING_EXPANDED_LANDSCAPE,
            if (expandedLandscape) 1 else 0,
            user,
        )
        Settings.Secure.putIntForUser(
            resolver,
            SETTING_SMALL_CLOCK_CENTRED,
            if (smallClockCentred) 1 else 0,
            user,
        )
        refreshValues()
    }

    private fun readInt(name: String, default: Int): Int =
        try {
            Settings.Secure.getIntForUser(context.contentResolver, name, default, userTracker.userId)
        } catch (e: RuntimeException) {
            default
        }

    private fun applyBouncerSide() {
        val side = if (mutableInverted.value) BouncerInputSide.LEFT else BouncerInputSide.RIGHT
        try {
            val repository = bouncerRepository.get()
            if (repository.getPreferredInputSideSetting() != side) {
                repository.setPreferredBouncerInputSide(side)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't set the PIN pad side", e)
        }
    }

    companion object {
        private const val TAG = "SomethingLockscreenLayout"
        /** Must match LockscreenInvertedPreferenceController.SETTING in the Settings fork. */
        const val SETTING_INVERTED = "somethingos_lockscreen_inverted"
        const val SETTING_EXPANDED_LANDSCAPE = "somethingos_lockscreen_expand_landscape"
        const val SETTING_SMALL_CLOCK_CENTRED = "somethingos_lockscreen_small_clock_centred"
    }
}
