package io.github.mehulkumars.wearablefreedom.switcher

import android.content.Context
import kotlin.system.exitProcess

/** Runs in a short-lived process that Shizuku starts as the shell user. */
class CallsSwitchService() : ICallsSwitch.Stub() {
    /** Shizuku prefers this constructor when it exists; the context names the wrong app for us. */
    @Suppress("unused", "UNUSED_PARAMETER")
    constructor(context: Context) : this()

    private val switch by lazy { CallsSwitch.open() }

    override fun read(addresses: Array<String>): BooleanArray =
        reported { BooleanArray(addresses.size) { switch.isOn(addresses[it]) } }

    override fun set(address: String, on: Boolean): Boolean = reported { switch.set(address, on) }

    override fun connect(address: String, connect: Boolean): Boolean = reported { switch.connect(address, connect) }

    override fun destroy(): Unit = exitProcess(0)

    /** Only a few exception types survive the trip to the app's process. */
    private inline fun <T> reported(block: () -> T): T = try {
        block()
    } catch (e: Exception) {
        throw IllegalStateException(e.message ?: e.javaClass.simpleName)
    }
}
