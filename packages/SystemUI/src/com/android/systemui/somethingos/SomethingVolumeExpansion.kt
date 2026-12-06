/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.content.Intent
import android.provider.Settings
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.volume.Events
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.dialog.domain.interactor.VolumeDialogVisibilityInteractor
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the volume dialog is expanded (NothingOS style: every volume side by side), shared
 * by the bottom button, which expands it, and SomethingVolumePanelBinder, which lays it out.
 * One per dialog, so it starts collapsed each time.
 */
@VolumeDialogScope
class SomethingVolumeExpansion
@Inject
constructor(
    private val visibilityInteractor: VolumeDialogVisibilityInteractor,
    private val activityStarter: ActivityStarter,
) {

    private val mutableExpanded = MutableStateFlow(false)
    val expanded: StateFlow<Boolean> = mutableExpanded.asStateFlow()

    fun expand() {
        mutableExpanded.value = true
        // Give the user the full timeout to use the expanded view.
        visibilityInteractor.resetDismissTimeout()
    }

    fun collapse() {
        mutableExpanded.value = false
    }

    /** "See more": straight to Sound and vibration in Settings, as in NothingOS. */
    fun openSoundSettings() {
        visibilityInteractor.dismissDialog(Events.DISMISS_REASON_SETTINGS_CLICKED)
        activityStarter.startActivity(
            Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            /* dismissShade= */ true,
        )
    }
}
