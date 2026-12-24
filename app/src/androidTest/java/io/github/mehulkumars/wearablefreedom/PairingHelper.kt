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
 *     pair <address> | connect <address> | disconnect <address>
 */
@SuppressLint("MissingPermission")
object PairingHelper {
    @JvmStatic
    fun main(args: Array<String>) {
        @Suppress("DEPRECATION")
        Looper.prepareMainLooper()
        CallsSwitch.systemContext()
        thread {
            val done = runCatching { open().use { it.run(args[0], args[1]) } }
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

    private fun CallsSwitch.run(command: String, address: String): Boolean {
        val device = adapter.getRemoteDevice(address)
        val type = BluetoothDevice::class.java
        return when (command) {
            "pair" -> {
                val pair = type.getMethod("createBond", Int::class.javaPrimitiveType)
                wait {
                    // Android refuses while it is still busy with the device before this one.
                    if (device.bondState == BluetoothDevice.BOND_NONE) pair.invoke(device, BluetoothDevice.TRANSPORT_BREDR)
                    runCatching { device.setPairingConfirmation(true) }
                    device.bondState == BluetoothDevice.BOND_BONDED
                }
            }

            "connect" -> {
                headset.javaClass.getMethod("connect", type).invoke(headset, device)
                wait { headset.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED }
            }

            "disconnect" -> {
                headset.javaClass.getMethod("disconnect", type).invoke(headset, device)
                wait { headset.getConnectionState(device) == BluetoothProfile.STATE_DISCONNECTED }
            }

            else -> error("unknown command $command")
        }
    }

    private fun wait(done: () -> Boolean): Boolean {
        repeat(60) {
            if (done()) return true
            Thread.sleep(500)
        }
        return false
    }
}
