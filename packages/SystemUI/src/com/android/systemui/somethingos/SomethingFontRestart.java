/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Process;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Objects;

/**
 * Restarts SystemUI when the system font changes, so the status bar, Quick Settings and lock
 * screen switch to it straight away, as in NothingOS.
 *
 * <p>The SomethingOS font picker (vendor/somethingos/apps/FontPicker) redefines the system's
 * font families and switches the font overlay through the theme setting. Running processes
 * keep the fonts they loaded at start-up, and no other app may restart SystemUI (it's
 * persistent), so SystemUI ends its own process when the font overlay in that setting
 * changes; Android restarts it at once.
 */
public final class SomethingFontRestart {

    private static final String TAG = "SomethingFontRestart";

    private static final String THEME_SETTING =
            Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES;
    private static final String FONT_CATEGORY = "android.theme.customization.font";

    /** Gives the new font overlay time to apply before restarting. */
    private static final long RESTART_DELAY_MS = 1000;

    private SomethingFontRestart() {}

    /** Starts watching for font changes; call once when SystemUI starts. */
    public static void start(Context context, Handler handler) {
        final String[] font = {currentFont(context)};
        context.getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(THEME_SETTING), false,
                new ContentObserver(handler) {
                    @Override
                    public void onChange(boolean selfChange) {
                        String now = currentFont(context);
                        if (Objects.equals(now, font[0])) return;
                        Log.i(TAG, "System font changed (" + font[0] + " -> " + now
                                + "), restarting SystemUI");
                        font[0] = now;
                        handler.postDelayed(
                                () -> Process.killProcess(Process.myPid()), RESTART_DELAY_MS);
                    }
                });
    }

    /** The font overlay in the theme setting, or null for the default (Geist). */
    private static String currentFont(Context context) {
        String json = Settings.Secure.getString(context.getContentResolver(), THEME_SETTING);
        if (TextUtils.isEmpty(json)) return null;
        try {
            String font = new JSONObject(json).optString(FONT_CATEGORY, null);
            return TextUtils.isEmpty(font) ? null : font;
        } catch (JSONException e) {
            Log.w(TAG, "Couldn't parse " + THEME_SETTING, e);
            return null;
        }
    }
}
