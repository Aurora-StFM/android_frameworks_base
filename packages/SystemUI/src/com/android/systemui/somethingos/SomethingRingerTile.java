/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos;

import static com.android.internal.logging.MetricsLogger.VIEW_UNKNOWN;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.provider.Settings;
import android.service.quicksettings.Tile;

import androidx.annotation.Nullable;

import com.android.internal.logging.MetricsLogger;
import com.android.systemui.animation.Expandable;
import com.android.systemui.dagger.qualifiers.Background;
import com.android.systemui.dagger.qualifiers.Main;
import com.android.systemui.plugins.ActivityStarter;
import com.android.systemui.plugins.FalsingManager;
import com.android.systemui.plugins.qs.QSTile.State;
import com.android.systemui.plugins.statusbar.StatusBarStateController;
import com.android.systemui.qs.QSHost;
import com.android.systemui.qs.QsEventLogger;
import com.android.systemui.qs.logging.QSLogger;
import com.android.systemui.qs.tileimpl.QSTileImpl;
import com.android.systemui.res.R;

import javax.inject.Inject;

/**
 * NothingOS's ringer tile: ring, vibrate or silent. As a small tile a tap goes ring, silent,
 * vibrate, ring; it is on (white) when ringing. The wide tile is drawn as a three-position
 * selector by {@code SomethingRingerSelector} instead of the usual label. Holding either opens
 * Sound and vibration settings.
 */
public class SomethingRingerTile extends QSTileImpl<State> {

    public static final String TILE_SPEC = "ringer";

    /** Sent by AudioManager when the ringer mode changes, including through Do Not Disturb. */
    private static final String INTERNAL_RINGER_MODE_CHANGED_ACTION =
            "android.media.INTERNAL_RINGER_MODE_CHANGED_ACTION";

    private static final Intent SOUND_SETTINGS = new Intent(Settings.ACTION_SOUND_SETTINGS);

    private final AudioManager mAudioManager;
    private final boolean mHasVibrator;
    private boolean mListening;

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshState();
        }
    };

    @Inject
    public SomethingRingerTile(
            QSHost host,
            QsEventLogger uiEventLogger,
            @Background Looper backgroundLooper,
            @Main Handler mainHandler,
            FalsingManager falsingManager,
            MetricsLogger metricsLogger,
            StatusBarStateController statusBarStateController,
            ActivityStarter activityStarter,
            QSLogger qsLogger
    ) {
        super(host, uiEventLogger, backgroundLooper, mainHandler, falsingManager, metricsLogger,
                statusBarStateController, activityStarter, qsLogger);
        mAudioManager = mContext.getSystemService(AudioManager.class);
        Vibrator vibrator = mContext.getSystemService(Vibrator.class);
        mHasVibrator = vibrator != null && vibrator.hasVibrator();
    }

    @Override
    public State newTileState() {
        return new State();
    }

    @Override
    protected void handleClick(@Nullable Expandable expandable) {
        mAudioManager.setRingerModeInternal(nextMode(mAudioManager.getRingerModeInternal()));
        refreshState();
    }

    /** NothingOS order for taps on the small tile: ring, silent, vibrate, ring. */
    private int nextMode(int mode) {
        switch (mode) {
            case AudioManager.RINGER_MODE_NORMAL:
                return AudioManager.RINGER_MODE_SILENT;
            case AudioManager.RINGER_MODE_SILENT:
                return mHasVibrator
                        ? AudioManager.RINGER_MODE_VIBRATE
                        : AudioManager.RINGER_MODE_NORMAL;
            default:
                return AudioManager.RINGER_MODE_NORMAL;
        }
    }

    @Override
    public Intent getLongClickIntent() {
        return SOUND_SETTINGS;
    }

    @Override
    protected void handleUpdateState(State state, Object arg) {
        final int mode = mAudioManager.getRingerModeInternal();
        state.label = mContext.getString(R.string.somethingos_qs_ringer_label);
        switch (mode) {
            case AudioManager.RINGER_MODE_SILENT:
                state.icon = ResourceIcon.get(R.drawable.somethingos_ic_ringer_silent);
                state.secondaryLabel = mContext.getString(R.string.somethingos_qs_ringer_silent);
                state.state = Tile.STATE_INACTIVE;
                break;
            case AudioManager.RINGER_MODE_VIBRATE:
                state.icon = ResourceIcon.get(R.drawable.somethingos_ic_ringer_vibrate);
                state.secondaryLabel = mContext.getString(R.string.somethingos_qs_ringer_vibrate);
                state.state = Tile.STATE_INACTIVE;
                break;
            default:
                state.icon = ResourceIcon.get(R.drawable.somethingos_ic_ringer_normal);
                state.secondaryLabel = mContext.getString(R.string.somethingos_qs_ringer_ring);
                state.state = Tile.STATE_ACTIVE;
                break;
        }
        state.contentDescription = state.label;
        state.stateDescription = state.secondaryLabel;
    }

    @Override
    public CharSequence getTileLabel() {
        return mContext.getString(R.string.somethingos_qs_ringer_label);
    }

    @Override
    public int getMetricsCategory() {
        return VIEW_UNKNOWN;
    }

    @Override
    public void handleSetListening(boolean listening) {
        super.handleSetListening(listening);
        if (mListening == listening) return;
        mListening = listening;
        if (listening) {
            IntentFilter filter = new IntentFilter(INTERNAL_RINGER_MODE_CHANGED_ACTION);
            mContext.registerReceiver(mReceiver, filter, null, mHandler,
                    Context.RECEIVER_EXPORTED);
            refreshState();
        } else {
            mContext.unregisterReceiver(mReceiver);
        }
    }
}
