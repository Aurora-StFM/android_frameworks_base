package com.android.systemui.scene.ui.composable.transitions

import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp
import com.android.compose.animation.Easings
import com.android.compose.animation.scene.TransitionBuilder
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys
import com.android.systemui.scene.ui.viewmodel.ToBouncerTransitionViewModel
import com.android.systemui.somethingos.somethingPinKeepLockscreen

fun TransitionBuilder.lockscreenToBouncerTransition(
    durationScale: Double = 1.0,
    toBouncerTransitionViewModel: ToBouncerTransitionViewModel,
) {
    // SomethingOS: (temporary experiment, SomethingPinDebug) keep the lock screen behind the PIN
    // screen: no fade of the whole lock screen or of the clock and widgets
    val keep = somethingPinKeepLockscreen()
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
        translate(LockscreenElementKeys.Notifications.Stack, y = (-72).dp)
    }
}
