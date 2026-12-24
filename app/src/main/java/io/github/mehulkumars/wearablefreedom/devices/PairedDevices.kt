package io.github.mehulkumars.wearablefreedom.devices

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager

/**
 * @property takesCalls whether it has a microphone and speaker for calls, as earphones and watches do
 * @property battery percent, or null when the device does not say
 */
data class PairedDevice(
    val address: String,
    val name: String,
    val kind: DeviceKind,
    val connected: Boolean,
    val takesCalls: Boolean = true,
    val battery: Int? = null,
)

/** The paired devices that play sound. */
@SuppressLint("MissingPermission")
class PairedDevices(private val context: Context) {
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun isAllowed() =
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun isBluetoothOn() = adapter?.isEnabled == true

    fun list(): List<PairedDevice> {
        if (!isAllowed() || !isBluetoothOn()) return emptyList()
        return adapter?.bondedDevices.orEmpty().filter(::playsSound).map { device ->
            val services = servicesOf(device)
            val name = device.alias ?: device.name ?: device.address
            val connected = isConnected(device)
            PairedDevice(
                address = device.address,
                name = name,
                kind = kindOf(device, name),
                connected = connected,
                takesCalls = services.isEmpty() || services.any { it in CALLS },
                battery = if (connected) battery(device) else null,
            )
        }
    }

    fun connected(): Set<String> {
        if (!isAllowed() || !isBluetoothOn()) return emptySet()
        return adapter?.bondedDevices.orEmpty().filter { playsSound(it) && isConnected(it) }.map { it.address }.toSet()
    }

    /** A watch often pairs twice, once for data and once for calls. Only the second one plays sound. */
    private fun playsSound(device: BluetoothDevice): Boolean {
        val services = servicesOf(device)
        if (services.isEmpty()) return device.type != BluetoothDevice.DEVICE_TYPE_LE
        return services.any { it in CALLS || it in MUSIC }
    }

    private fun servicesOf(device: BluetoothDevice) = device.uuids?.map { it.uuid.toString().substring(4, 8) }.orEmpty()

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

    /** Not public either. Without it, the app simply shows no battery. */
    @SuppressLint("DiscouragedPrivateApi")
    private fun battery(device: BluetoothDevice): Int? = runCatching {
        BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as Int
    }.getOrNull()?.takeIf { it in 0..100 }

    companion object {
        /** Sent when a device reports its battery, to apps that are awake. */
        const val BATTERY_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"

        /** Hands-free and headset. */
        private val CALLS = setOf("111e", "1108")

        /** Music in the usual way, and over Bluetooth LE. */
        private val MUSIC = setOf("110b", "184e")
        private val WATCH_NAME = Regex("""\b(watch|band)\b""", RegexOption.IGNORE_CASE)
    }
}
