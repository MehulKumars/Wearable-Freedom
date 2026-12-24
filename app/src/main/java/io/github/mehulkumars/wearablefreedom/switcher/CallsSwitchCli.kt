package io.github.mehulkumars.wearablefreedom.switcher

import android.annotation.SuppressLint
import android.os.Looper
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * The same switch from a computer, for phones without Shizuku. `scripts/calls.sh` wraps it:
 *
 *     list | status <address> | on <address> | off <address>
 */
object CallsSwitchCli {
    @JvmStatic
    fun main(args: Array<String>) {
        @Suppress("DEPRECATION")
        Looper.prepareMainLooper()
        CallsSwitch.systemContext()
        thread {
            val code = try {
                run(args.toList())
            } catch (e: Throwable) {
                System.err.println("Failed: ${e.message ?: e.javaClass.simpleName}")
                if (!System.getenv("CALLS_DEBUG").isNullOrEmpty()) e.printStackTrace()
                1
            }
            System.out.flush()
            exitProcess(code)
        }
        Looper.loop()
    }

    @SuppressLint("MissingPermission")
    private fun run(args: List<String>): Int {
        val command = args.firstOrNull()
        val address = args.getOrNull(1)?.uppercase()
        if (command != "list" && (command !in setOf("status", "on", "off") || address == null)) {
            System.err.println("Use: list | status <address> | on <address> | off <address>")
            return 2
        }
        CallsSwitch.open().use { switch ->
            when (command) {
                "list" -> for (device in switch.pairedDevices()) {
                    println("${device.address}  calls ${word(switch.isOn(device.address))}  ${device.name}")
                }

                "status" -> println("calls ${word(switch.isOn(address!!))}")
                else -> {
                    val moved = switch.set(address!!, command == "on")
                    println("calls ${word(switch.isOn(address))}")
                    if (!moved) return 1
                }
            }
        }
        return 0
    }

    private fun word(on: Boolean) = if (on) "on" else "off"
}
