package io.github.mehulkumars.wearablefreedom.auto

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.devices.PairedDevices
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Android starts this when a linked device comes and stops it after the device leaves, even on
 * phones that keep other apps asleep. While it runs, the app also hears about the battery.
 */
@Suppress("OVERRIDE_DEPRECATION")
class PresenceService : CompanionDeviceService() {
    private val app get() = application as App

    private val batteries = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            @Suppress("DEPRECATION")
            val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
            val percent = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
            if (percent in 0..100) app.scope.launch { app.watcher.batteryIs(device.address, percent) }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate() {
        super.onCreate()
        val changes = IntentFilter(PairedDevices.BATTERY_CHANGED)
        // Android's Bluetooth process is not the system user, so it counts as another app here.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(batteries, changes, RECEIVER_EXPORTED)
        } else {
            registerReceiver(batteries, changes)
        }
    }

    override fun onDestroy() {
        unregisterReceiver(batteries)
        super.onDestroy()
    }

    // Which of these Android calls depends on its version. The watcher works out what is new.
    override fun onDeviceAppeared(address: String) = look(came = true)
    override fun onDeviceDisappeared(address: String) = look(came = false)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onDeviceAppeared(associationInfo: AssociationInfo) = look(came = true)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onDeviceDisappeared(associationInfo: AssociationInfo) = look(came = false)

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) = look(
        came = event.event == DevicePresenceEvent.EVENT_BT_CONNECTED || event.event == DevicePresenceEvent.EVENT_BLE_APPEARED,
    )

    private fun look(came: Boolean) {
        val since = SystemClock.elapsedRealtime()
        app.scope.launch {
            if (!came) delay(ConnectionReceiver.DROPOUT_MS)
            app.watcher.look(inTime = true, since)
        }
    }
}
