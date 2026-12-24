package io.github.mehulkumars.wearablefreedom.devices

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import java.util.UUID

enum class DeviceKind { WATCH, EARPHONES, SPEAKER, CAR }

data class PairedDevice(
    val address: String,
    val name: String,
    val kind: DeviceKind,
    val connected: Boolean,
)

/** The paired devices that can take phone calls. */
@SuppressLint("MissingPermission")
class PairedDevices(private val context: Context) {
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun isAllowed() =
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun isBluetoothOn() = adapter?.isEnabled == true

    fun list(): List<PairedDevice> {
        if (!isAllowed() || !isBluetoothOn()) return emptyList()
        return adapter?.bondedDevices.orEmpty()
            .filter(::takesCalls)
            .map { device ->
                val name = device.alias ?: device.name ?: device.address
                PairedDevice(device.address, name, kindOf(device, name), isConnected(device))
            }
            .sortedWith(compareByDescending(PairedDevice::connected).thenBy { it.name.lowercase() })
    }

    /** A watch often pairs twice, once for data and once for calls. Only the second one matters. */
    private fun takesCalls(device: BluetoothDevice): Boolean {
        val services = device.uuids?.map { it.uuid }.orEmpty()
        if (services.isEmpty()) return device.type != BluetoothDevice.DEVICE_TYPE_LE
        return services.any { it == HANDS_FREE || it == HEADSET }
    }

    private fun kindOf(device: BluetoothDevice, name: String): DeviceKind {
        val type = device.bluetoothClass
        return when {
            type?.majorDeviceClass == BluetoothClass.Device.Major.WEARABLE -> DeviceKind.WATCH
            WATCH_NAME.containsMatchIn(name) -> DeviceKind.WATCH
            type?.deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> DeviceKind.CAR
            type?.deviceClass == BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER -> DeviceKind.SPEAKER
            type?.deviceClass == BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO -> DeviceKind.SPEAKER
            else -> DeviceKind.EARPHONES
        }
    }

    /** Android has no public call for this. If this one ever goes away, treat it as not connected. */
    @SuppressLint("DiscouragedPrivateApi")
    private fun isConnected(device: BluetoothDevice): Boolean = runCatching {
        BluetoothDevice::class.java.getMethod("isConnected").invoke(device) as Boolean
    }.getOrDefault(false)

    private companion object {
        val HANDS_FREE: UUID = UUID.fromString("0000111e-0000-1000-8000-00805f9b34fb")
        val HEADSET: UUID = UUID.fromString("00001108-0000-1000-8000-00805f9b34fb")
        val WATCH_NAME = Regex("""\b(watch|band)\b""", RegexOption.IGNORE_CASE)
    }
}
