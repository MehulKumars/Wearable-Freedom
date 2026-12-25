package io.github.mehulkumars.wearablefreedom

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.os.Looper
import io.github.mehulkumars.wearablefreedom.switcher.CallsSwitch
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Runs as the shell user for scripts/emulator, which has no hands to pair devices with:
 *
 *     pair <address> | connect <address> [seconds] | disconnect <address>
 */
@SuppressLint("MissingPermission")
object PairingHelper {
    @JvmStatic
    fun main(args: Array<String>) {
        @Suppress("DEPRECATION")
        Looper.prepareMainLooper()
        CallsSwitch.systemContext()
        thread {
            val done = runCatching { open().use { it.run(args[0], args[1], args.getOrNull(2)?.toInt() ?: 90) } }
            println(done.fold({ if (it) "ok" else "timed out" }, { "failed: $it" }))
            System.out.flush()
            exitProcess(if (done.getOrDefault(false)) 0 else 1)
        }
        Looper.loop()
    }

    /** Bluetooth takes its time to start on an emulator. */
    private fun open(): CallsSwitch {
        repeat(30) {
            runCatching { return CallsSwitch.open() }
            Thread.sleep(1_000)
        }
        return CallsSwitch.open()
    }

    private fun CallsSwitch.run(command: String, address: String, seconds: Int): Boolean {
        val device = adapter.getRemoteDevice(address)
        val type = BluetoothDevice::class.java
        return when (command) {
            "pair" -> {
                val pair = type.getMethod("createBond", Int::class.javaPrimitiveType)
                wait(seconds = 90) {
                    // After pairing a device Android looks for its Bluetooth LE side for half a minute,
                    // and until then it refuses to pair the next one.
                    if (device.bondState == BluetoothDevice.BOND_NONE) pair.invoke(device, BluetoothDevice.TRANSPORT_BREDR)
                    runCatching { device.setPairingConfirmation(true) }
                    device.bondState == BluetoothDevice.BOND_BONDED
                } && knowsHeadset(device)
            }

            "connect" -> {
                // Android refuses until it knows what a freshly paired device can do.
                val connect = headset.javaClass.getMethod("connect", type)
                wait(seconds) {
                    val state = headset.getConnectionState(device)
                    if (state == BluetoothProfile.STATE_DISCONNECTED) {
                        if (device.uuids.isNullOrEmpty()) device.fetchUuidsWithSdp()
                        connect.invoke(headset, device)
                    }
                    state == BluetoothProfile.STATE_CONNECTED
                }
            }

            "disconnect" -> {
                headset.javaClass.getMethod("disconnect", type).invoke(headset, device)
                wait { headset.getConnectionState(device) == BluetoothProfile.STATE_DISCONNECTED }
            }

            else -> error("unknown command $command")
        }
    }

    /** Asks again and again what the device can do, because Android sometimes loses the first answer. */
    private fun knowsHeadset(device: BluetoothDevice): Boolean {
        var tries = 0
        return wait(seconds = 60) {
            if (tries++ % 10 == 0) device.fetchUuidsWithSdp()
            device.uuids.orEmpty().any { it.uuid.toString().startsWith("0000111e") }
        }
    }

    private fun wait(seconds: Int = 30, done: () -> Boolean): Boolean {
        repeat(seconds * 2) {
            if (done()) return true
            Thread.sleep(500)
        }
        return false
    }
}
