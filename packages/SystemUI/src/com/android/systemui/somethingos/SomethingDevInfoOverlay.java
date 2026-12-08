/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemProperties;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Development aid: a small, see-through line of build information on top of everything (apps,
 * shade, lock screen), so screenshots and recordings show exactly which build they came from.
 * Hidden while the screen is off or on the always-on display (both are "dreaming"), so it
 * never burns in. Switched by Settings > Special features > Experimental features
 * ({@link #SETTING}, on unless turned off). Not touchable: taps go to whatever is underneath.
 */
public final class SomethingDevInfoOverlay {

    /** Settings.Secure key: 1 (or unset) shows the overlay, 0 hides it. */
    public static final String SETTING = "somethingos_dev_info_overlay";

    private final Context mContext;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final WindowManager mWindowManager;
    private TextView mView;
    private boolean mScreenOn = true;
    private boolean mDreaming = false;

    private SomethingDevInfoOverlay(Context context) {
        mContext = context;
        mWindowManager = context.getSystemService(WindowManager.class);
    }

    /** Starts the overlay. Call once, from SystemUI's start-up. */
    public static void start(Context context) {
        new SomethingDevInfoOverlay(context).init();
    }

    private void init() {
        mContext.getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(SETTING), false,
                new ContentObserver(mHandler) {
                    @Override
                    public void onChange(boolean selfChange) {
                        update();
                    }
                });

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        // The always-on display runs as a dream, so these cover it
        filter.addAction(Intent.ACTION_DREAMING_STARTED);
        filter.addAction(Intent.ACTION_DREAMING_STOPPED);
        mContext.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                switch (intent.getAction()) {
                    case Intent.ACTION_SCREEN_ON -> mScreenOn = true;
                    case Intent.ACTION_SCREEN_OFF -> mScreenOn = false;
                    case Intent.ACTION_DREAMING_STARTED -> mDreaming = true;
                    case Intent.ACTION_DREAMING_STOPPED -> mDreaming = false;
                }
                update();
            }
        }, filter, null, mHandler, Context.RECEIVER_NOT_EXPORTED);

        update();
    }

    private boolean isEnabled() {
        return Settings.Secure.getInt(mContext.getContentResolver(), SETTING, 1) != 0;
    }

    private void update() {
        boolean show = isEnabled() && mScreenOn && !mDreaming;
        if (show && mView == null) {
            mView = createView();
            mWindowManager.addView(mView, layoutParams());
        } else if (!show && mView != null) {
            mWindowManager.removeView(mView);
            mView = null;
        }
    }

    private TextView createView() {
        TextView view = new TextView(mContext);
        view.setText(infoText());
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextColor(Color.WHITE);
        view.setAlpha(0.7f);
        // Readable on light and dark backgrounds
        view.setShadowLayer(3f, 0f, 0f, Color.BLACK);
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        return view;
    }

    private WindowManager.LayoutParams layoutParams() {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                // Above the lock screen and the shade
                WindowManager.LayoutParams.TYPE_SECURE_SYSTEM_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.setTitle("SomethingDevInfoOverlay");
        // Just above the navigation bar / gesture handle, centred
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.y = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 28,
                mContext.getResources().getDisplayMetrics());
        lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        lp.privateFlags |= WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS;
        return lp;
    }

    /**
     * Two lines, e.g.
     * "SomethingOS 0.1-20261208-UNOFFICIAL · Spacewar userdebug · LineageOS 24.0 · Android 17"
     * "BP4A.251205.006 · vendor 46aff0e · fwb 2b0d8d5f · settings 01a2839 · picker 4c55adc".
     * The commits are recorded at build time (vendor/somethingos/config/version.mk).
     */
    private static String infoText() {
        String first = join(" · ",
                "SomethingOS " + prop("ro.somethingos.version"),
                Build.DEVICE + " " + Build.TYPE,
                labelled("LineageOS", prop("ro.lineage.build.version")),
                "Android " + Build.VERSION.RELEASE_OR_CODENAME);
        String second = join(" · ",
                Build.ID,
                labelled("vendor", prop("ro.somethingos.commit.vendor")),
                labelled("fwb", prop("ro.somethingos.commit.frameworks_base")),
                labelled("settings", prop("ro.somethingos.commit.settings")),
                labelled("picker", prop("ro.somethingos.commit.themepicker")));
        return first + "\n" + second;
    }

    private static String prop(String key) {
        return SystemProperties.get(key, "");
    }

    private static String labelled(String label, String value) {
        return TextUtils.isEmpty(value) ? "" : label + " " + value;
    }

    private static String join(String separator, String... parts) {
        List<String> nonEmpty = new ArrayList<>();
        for (String part : parts) {
            if (!TextUtils.isEmpty(part) && !part.endsWith(" ")) nonEmpty.add(part);
        }
        return String.join(separator, nonEmpty);
    }
}
