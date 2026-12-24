/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.app.PendingIntent
import android.bluetooth.BluetoothClass
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.util.Log
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.statusbar.policy.BatteryController
import com.android.systemui.statusbar.policy.BluetoothController
import javax.inject.Inject

/**
 * Sends battery levels to SomethingWidgets (vendor repo, apps/SomethingWidgets) for its Battery
 * widget: this device's level and charging state, and every connected Bluetooth device that
 * reports a level (watch, earbuds, …), with its kind.
 *
 * SystemUI already follows all of these for the status bar, and is always running; a widget app
 * can't watch the battery in the background (Android doesn't wake apps for battery broadcasts),
 * and reading Bluetooth battery levels would need system APIs and a Bluetooth permission. So
 * SystemUI sends an explicit broadcast whenever something changes. The receiver only accepts it
 * from apps holding BATTERY_STATS (SystemUI does).
 */
@SysUISingleton
class SomethingWidgetData
@Inject
constructor(
    @Application private val context: Context,
    private val batteryController: BatteryController,
    private val bluetoothController: BluetoothController,
) : CoreStartable {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var level = -1
    private var charging = false
    private var lastSent: String? = null

    override fun start() {
        batteryController.addCallback(
            object : BatteryController.BatteryStateChangeCallback {
                override fun onBatteryLevelChanged(level: Int, pluggedIn: Boolean, charging: Boolean) {
                    this@SomethingWidgetData.level = level
                    this@SomethingWidgetData.charging = charging || pluggedIn
                    sendSoon()
                }
            }
        )
        bluetoothController.addCallback(
            object : BluetoothController.Callback {
                override fun onBluetoothStateChange(enabled: Boolean) = sendSoon()

                override fun onBluetoothDevicesChanged() = sendSoon()
            }
        )
    }

    /** Several changes often come at once (connect, then the battery level): send once. */
    private fun sendSoon() {
        mainHandler.removeCallbacks(sendRunnable)
        mainHandler.postDelayed(sendRunnable, SEND_DELAY_MS)
    }

    private val sendRunnable = Runnable { send() }

    private fun send() {
        if (level < 0) return
        val devices = ArrayList<Bundle>()
        val connected: List<CachedBluetoothDevice> =
            try {
                bluetoothController.connectedDevices
            } catch (e: RuntimeException) {
                emptyList()
            }
        for (device in connected) {
            val battery = device.batteryLevel
            if (battery < 0) continue // reports no level
            devices.add(
                Bundle().apply {
                    putString(EXTRA_NAME, device.name)
                    putString(EXTRA_ADDRESS, device.address)
                    putInt(EXTRA_LEVEL, battery)
                    putString(EXTRA_KIND, kindOf(device.btClass))
                    putParcelable(EXTRA_DETAILS, detailsIntent(device.address))
                }
            )
            if (devices.size == MAX_DEVICES) break
        }
        // Only send when something the widget shows changed
        val summary =
            "$level/$charging/" +
                devices.joinToString { "${it.getString(EXTRA_KIND)}:${it.getInt(EXTRA_LEVEL)}" }
        if (summary == lastSent) return
        lastSent = summary
        val intent =
            Intent(ACTION_BATTERY)
                .setPackage(WIDGETS_PACKAGE)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(EXTRA_LEVEL, level)
                .putExtra(EXTRA_CHARGING, charging)
                .putParcelableArrayListExtra(EXTRA_DEVICES, devices)
        try {
            context.sendBroadcastAsUser(intent, UserHandle.CURRENT)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't send the battery levels to the widgets", e)
        }
    }

    /**
     * Opens the device's page in Settings (Connected devices > the device). The widget app
     * can't open it itself: the page needs BLUETOOTH_CONNECT, which SystemUI has, and a
     * PendingIntent runs as the app that made it.
     */
    private fun detailsIntent(address: String): PendingIntent {
        val args = Bundle().apply { putString("device_address", address) }
        val intent =
            Intent(DEVICE_DETAILS_ACTION)
                .putExtra(":settings:show_fragment_args", args)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivityAsUser(
            context,
            address.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            null,
            UserHandle.CURRENT,
        )
    }

    private fun kindOf(btClass: BluetoothClass?): String =
        when (btClass?.majorDeviceClass) {
            BluetoothClass.Device.Major.WEARABLE -> "watch"
            BluetoothClass.Device.Major.AUDIO_VIDEO -> "headphones"
            BluetoothClass.Device.Major.PHONE -> "phone"
            BluetoothClass.Device.Major.COMPUTER -> "computer"
            BluetoothClass.Device.Major.PERIPHERAL -> "peripheral"
            else -> "other"
        }

    companion object {
        private const val TAG = "SomethingWidgetData"
        private const val SEND_DELAY_MS = 500L
        /** This device and three more fill the 2 x 2 widget. */
        private const val MAX_DEVICES = 3
        // Must match BatteryData in SomethingWidgets
        const val WIDGETS_PACKAGE = "org.somethingos.widgets"
        const val ACTION_BATTERY = "org.somethingos.widgets.action.BATTERY"
        const val EXTRA_LEVEL = "level"
        const val EXTRA_CHARGING = "charging"
        const val EXTRA_DEVICES = "devices"
        const val EXTRA_NAME = "name"
        const val EXTRA_KIND = "kind"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_DETAILS = "details"
        /** Settings' Bluetooth device page (as BluetoothKeyMissingReceiver in Settings opens it). */
        private const val DEVICE_DETAILS_ACTION =
            "com.android.settings.BLUETOOTH_DEVICE_DETAIL_SETTINGS"
    }
}
