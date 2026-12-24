package com.android.systemui.scene.ui.composable.transitions

import android.content.res.Resources
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp
import com.android.compose.animation.Easings
import com.android.compose.animation.scene.TransitionBuilder
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys
import com.android.systemui.scene.ui.viewmodel.ToBouncerTransitionViewModel

fun TransitionBuilder.lockscreenToBouncerTransition(
    durationScale: Double = 1.0,
    toBouncerTransitionViewModel: ToBouncerTransitionViewModel,
) {
    // SomethingOS: on tablets the lock screen stays behind the PIN screen, as on NothingOS: no
    // fade of the whole lock screen or of the clock and widgets (they blur or slide up themselves,
    // LockscreenUpperRegionElementProvider.somethingBehindPin); the notifications fade instead
    val keep = Resources.getSystem().configuration.smallestScreenWidthDp >= 600
    if (keep) {
        spec = tween(durationMillis = (500 * durationScale).toInt())
        fractionRange(end = 0.05f) { fade(LockscreenElementKeys.StatusBar) }
    } else {
        lockscreenFadeOutTransition(durationScale = durationScale)
    }
    toBouncerTransition(viewModel = toBouncerTransitionViewModel)

    fractionRange(end = 0.3f, easing = Easings.PredictiveBack) {
        if (!keep) fade(LockscreenElementKeys.Region.Upper)
        fade(LockscreenElementKeys.LockIcon)
        fade(LockscreenElementKeys.AmbientIndicationArea)
        fade(LockscreenElementKeys.Region.Lower)
        fade(LockscreenElementKeys.SettingsMenu)
        if (!keep) translate(LockscreenElementKeys.Region.Upper, y = (-48).dp)
        if (keep) fade(LockscreenElementKeys.Notifications.Stack)
        translate(LockscreenElementKeys.Notifications.Stack, y = (-72).dp)
    }
}
