/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos;

import android.content.Context;
import android.provider.Settings;
import android.util.Log;

/**
 * Gives SomethingOS defaults to settings that have no default resource, by writing them once
 * when SystemUI starts if they've never been set. After that they behave like any other
 * setting: Settings shows and changes the stored value. A few settings SomethingOS fixes
 * ({@link #putGlobalInt}) are written on every start instead.
 */
public final class SomethingDefaults {
    private static final String TAG = "SomethingDefaults";

    private SomethingDefaults() {}

    public static void apply(Context context) {
        // Lock screen notifications as a full list, not "compact" (seen notifications shrunk to
        // icons), as in the SomethingOS lock screen design. Android treats an unset value as
        // compact (SeenNotificationsInteractor and Settings both default to 1).
        putSecureIntIfUnset(context, Settings.Secure.LOCK_SCREEN_NOTIFICATION_MINIMALISM, 0);

        // The PIN pad always on the right on tablets in landscape (the SomethingOS lock screen
        // design: clock and widgets on the left). Android defaults to the left when this is
        // unset and lets double-tapping move it; the bouncer fork ignores double-taps, and this
        // also undoes a side saved before that.
        putGlobalInt(context, Settings.Global.ONE_HANDED_KEYGUARD_SIDE,
                Settings.Global.ONE_HANDED_KEYGUARD_SIDE_RIGHT);
    }

    private static void putGlobalInt(Context context, String name, int value) {
        try {
            if (Settings.Global.getInt(context.getContentResolver(), name, -1) != value) {
                Settings.Global.putInt(context.getContentResolver(), name, value);
                Log.i(TAG, "Set " + name + " to " + value);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't set " + name, e);
        }
    }

    private static void putSecureIntIfUnset(Context context, String name, int value) {
        try {
            if (Settings.Secure.getString(context.getContentResolver(), name) == null) {
                Settings.Secure.putInt(context.getContentResolver(), name, value);
                Log.i(TAG, "Set " + name + " to " + value);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't set " + name, e);
        }
    }
}
