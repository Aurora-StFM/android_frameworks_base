/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.Log
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.android.settingslib.bluetooth.BluetoothUtils
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.BluetoothController
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

// NothingOS's Bluetooth card: the Bluetooth tile at 2x2 pages up and down through the connected
// devices (picture, name, battery), Bluetooth's status, then saved devices. Tapping any page
// opens the Bluetooth panel (the tile's own tap); holding a device page opens that device's
// details, holding the status page opens Connected devices (the tile's own long press).
//
// NothingOS only gives saved pages to Nothing's own accessories. SomethingOS shows saved devices
// that carry their own picture in their Bluetooth metadata (Fast Pair headphones, watches...).

/** One device on the card. */
data class SomethingBtDevice(
    val address: String,
    val name: String,
    /** 0-100, or -1 when unknown */
    val battery: Int,
    val connected: Boolean,
    /** The device's own picture, if it has one */
    val picture: Drawable?,
    /** An icon for the kind of device, used without a picture */
    val typeIcon: Drawable?,
)

data class SomethingBtCardModel(
    val connected: List<SomethingBtDevice> = emptyList(),
    val saved: List<SomethingBtDevice> = emptyList(),
)

/** Keeps the card's devices up to date while something shows the card. */
@SysUISingleton
class SomethingBluetoothCardRepository
@Inject
constructor(
    @Application private val context: Context,
    private val bluetoothController: BluetoothController,
    private val localBluetoothManager: LocalBluetoothManager?,
    private val activityStarter: ActivityStarter,
    @Background private val backgroundDispatcher: CoroutineDispatcher,
    @Application private val scope: CoroutineScope,
) {
    val model: StateFlow<SomethingBtCardModel> =
        callbackFlow {
                val callback =
                    object : BluetoothController.Callback {
                        override fun onBluetoothStateChange(enabled: Boolean) {
                            trySend(Unit)
                        }

                        override fun onBluetoothDevicesChanged() {
                            trySend(Unit)
                        }
                    }
                bluetoothController.addCallback(callback)
                trySend(Unit)
                awaitClose { bluetoothController.removeCallback(callback) }
            }
            .conflate()
            .mapLatest { withContext(backgroundDispatcher) { load() } }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), SomethingBtCardModel())

    private fun load(): SomethingBtCardModel {
        if (!bluetoothController.isBluetoothEnabled) return SomethingBtCardModel()
        val connected = bluetoothController.connectedDevices.map { it.toCardDevice() }
        val connectedAddresses = connected.map { it.address }.toSet()
        val saved =
            localBluetoothManager
                ?.cachedDeviceManager
                ?.cachedDevicesCopy
                .orEmpty()
                .filter {
                    it.bondState == BluetoothDevice.BOND_BONDED &&
                        !it.isConnected &&
                        it.address !in connectedAddresses
                }
                .map { it.toCardDevice() }
                .filter { it.picture != null }
        return SomethingBtCardModel(connected, saved)
    }

    private fun CachedBluetoothDevice.toCardDevice(): SomethingBtDevice =
        SomethingBtDevice(
            address = address,
            name = name,
            battery = minBatteryLevelWithMemberDevices,
            connected = isConnected,
            picture = loadPicture(device),
            typeIcon =
                try {
                    BluetoothUtils.getBtClassDrawableWithDescription(context, this).first
                } catch (e: RuntimeException) {
                    null
                },
        )

    private fun loadPicture(device: BluetoothDevice): Drawable? {
        val uri =
            try {
                BluetoothUtils.getUriMetaData(device, BluetoothDevice.METADATA_MAIN_ICON)
            } catch (e: RuntimeException) {
                null
            } ?: return null
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)?.let { BitmapDrawable(context.resources, it) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't load a Bluetooth device's picture", e)
            null
        }
    }

    /** Opens Settings at the device's details. */
    fun openDeviceDetails(address: String) {
        val intent =
            Intent(ACTION_BLUETOOTH_DEVICE_DETAILS).apply {
                putExtra(
                    EXTRA_SHOW_FRAGMENT_ARGUMENTS,
                    Bundle().apply { putString("device_address", address) },
                )
            }
        activityStarter.postStartActivityDismissingKeyguard(intent, 0)
    }

    private companion object {
        const val TAG = "SomethingBluetoothCard"
        const val ACTION_BLUETOOTH_DEVICE_DETAILS =
            "com.android.settings.BLUETOOTH_DEVICE_DETAIL_SETTINGS"
        const val EXTRA_SHOW_FRAGMENT_ARGUMENTS = ":settings:show_fragment_args"
    }
}

/** The card's data, provided around the Quick Settings grid. */
val LocalSomethingBluetoothCard = staticCompositionLocalOf<SomethingBluetoothCardRepository?> {
    null
}

/** The Bluetooth tile's spec. */
const val SOMETHINGOS_BLUETOOTH_SPEC = "bt"

/**
 * The 2x2 Bluetooth card's pages. [statusPage] draws the status page (the usual card content).
 * [onDevicePage] reports the device shown, or null on the status page, so the tile's long press
 * can open that device's details. With [interactive] false (edit mode) it stays on the first page.
 */
@Composable
fun SomethingBluetoothCard(
    repository: SomethingBluetoothCardRepository,
    statusPage: @Composable () -> Unit,
    onDevicePage: (SomethingBtDevice?) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    val model by repository.model.collectAsState()
    // Pages: connected devices, the status, saved devices
    val pages: List<SomethingBtDevice?> = model.connected + listOf(null) + model.saved
    val pagerState = rememberPagerState { pages.size }
    val currentOnDevicePage by rememberUpdatedState(onDevicePage)
    LaunchedEffect(pagerState, pages) {
        snapshotFlowPage(pagerState) { page -> currentOnDevicePage(pages.getOrNull(page)) }
    }

    Box(modifier.fillMaxSize()) {
        VerticalPager(
            state = pagerState,
            userScrollEnabled = interactive && pages.size > 1,
            key = { pages.getOrNull(it)?.address ?: "status" },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val device = pages.getOrNull(page)
            if (device == null) {
                statusPage()
            } else {
                SomethingBtDevicePage(device)
            }
        }
        if (pages.size > 1) {
            SomethingPageIndicator(
                count = pages.size,
                current = pagerState.currentPage,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
            )
        }
    }
}

private suspend fun snapshotFlowPage(state: PagerState, onPage: (Int) -> Unit) {
    snapshotFlow { state.currentPage }.collect { onPage(it) }
}

/** A device page: its picture top left, then its name and battery level or "Saved". */
@Composable
private fun SomethingBtDevicePage(device: SomethingBtDevice) {
    val labelColor = colorResource(R.color.somethingos_qs_tile_label)
    val secondaryColor = colorResource(R.color.somethingos_qs_tile_secondary_label)
    Column(Modifier.fillMaxSize().padding(start = 16.dp, top = 12.dp, end = 28.dp, bottom = 16.dp)) {
        val drawable = device.picture ?: device.typeIcon
        if (drawable != null) {
            val bitmap =
                remember(drawable) {
                    (if (drawable is BitmapDrawable) drawable.bitmap
                        else drawable.toBitmap(ICON_BITMAP_PX, ICON_BITMAP_PX))
                        .asImageBitmap()
                }
            Image(
                painter = BitmapPainter(bitmap),
                contentDescription = null,
                modifier =
                    Modifier.size(PICTURE_SIZE)
                        .then(
                            if (device.picture == null) {
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(colorResource(R.color.somethingos_qs_tile_icon_circle))
                                    .padding(14.dp)
                            } else {
                                Modifier
                            }
                        ),
                colorFilter =
                    if (device.picture == null) {
                        ColorFilter.tint(labelColor)
                    } else {
                        null
                    },
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = device.name,
            color = labelColor,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().basicMarquee(),
        )
        Text(
            text =
                when {
                    !device.connected -> stringResource(R.string.somethingos_qs_bt_saved)
                    device.battery >= 0 ->
                        stringResource(R.string.somethingos_qs_bt_battery, device.battery)
                    else -> stringResource(R.string.somethingos_qs_bt_connected)
                },
            color = secondaryColor,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** NothingOS's vertical page dots: the current page is a short pill. */
@Composable
private fun SomethingPageIndicator(count: Int, current: Int, modifier: Modifier = Modifier) {
    val active = colorResource(R.color.somethingos_qs_tile_label)
    val inactive = colorResource(R.color.somethingos_qs_tile_secondary_label)
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        repeat(count) { index ->
            val selected = index == current
            val length by animateDpAsState(if (selected) 12.dp else 4.dp, label = "BtCardDot")
            Box(
                Modifier.width(4.dp)
                    .height(length)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (selected) active else inactive)
            )
        }
    }
}

private val PICTURE_SIZE = 52.dp
private const val ICON_BITMAP_PX = 96
