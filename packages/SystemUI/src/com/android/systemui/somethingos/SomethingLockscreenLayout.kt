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

/**
 * The SomethingOS lock screen's layout options (Settings > Lock screen, the Settings fork).
 *
 * [inverted]: the landscape tablet lock screen mirrored, with the clock and widgets on the right
 * and notifications and the PIN pad on the left. By default (SomethingOS's design) the clock and
 * widgets are on the left and notifications and the PIN pad on the right. The PIN pad's side is
 * Android's [Settings.Global.ONE_HANDED_KEYGUARD_SIDE], kept in step here; the bouncer ignores
 * double-taps that would move it.
 */
@SysUISingleton
class SomethingLockscreenLayout
@Inject
constructor(
    @Application private val context: Context,
    private val userTracker: UserTracker,
    private val bouncerRepository: Lazy<BouncerRepository>,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mutableInverted = MutableStateFlow(readInverted())
    val inverted: StateFlow<Boolean> = mutableInverted.asStateFlow()

    init {
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(SETTING_INVERTED),
            false,
            object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    refresh()
                }
            },
            UserHandle.USER_ALL,
        )
        userTracker.addCallback(
            object : UserTracker.Callback {
                override fun onUserChanged(newUser: Int, userContext: Context) {
                    refresh()
                }
            },
            context.mainExecutor,
        )
        mainHandler.post { refresh() }
    }

    /** Reads the setting again; the lock screen calls this when it appears. */
    fun refresh() {
        mutableInverted.value = readInverted()
        applyBouncerSide()
    }

    private fun readInverted(): Boolean =
        try {
            Settings.Secure.getIntForUser(
                context.contentResolver,
                SETTING_INVERTED,
                0,
                userTracker.userId,
            ) != 0
        } catch (e: RuntimeException) {
            false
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
    }
}
