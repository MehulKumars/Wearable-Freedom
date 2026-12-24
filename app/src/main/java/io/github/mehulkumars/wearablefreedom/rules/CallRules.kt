package io.github.mehulkumars.wearablefreedom.rules

/** What the owner wants to happen with calls on one Bluetooth device. */
enum class CallRule {
    /** Android decides, as it does without this app. */
    LEAVE_ALONE,

    /** The device may always take calls. Other devices make way for it. */
    ALWAYS,

    /** The device stays connected, but calls never go to it. */
    NEVER,

    /** The device takes calls only while no [ALWAYS] device is connected. */
    WHEN_FREE,
}

/** @property turnedOff whether this app has left the calls switch off */
data class DeviceState(
    val address: String,
    val rule: CallRule,
    val connected: Boolean,
    val turnedOff: Boolean = false,
)

/**
 * @property wanted the calls switch position for every device this app is responsible for
 * @property postponed devices whose switch should go on, but not in the middle of a call
 */
data class CallPlan(
    val wanted: Map<String, Boolean>,
    val postponed: Set<String>,
)

/**
 * Works out where each calls switch belongs right now.
 *
 * Android sends calls to the headset that connected last. Turning a switch on makes that device
 * connect as a headset, so doing it during a call would pull the call away from whoever is
 * talking. Those changes wait until the call is over. Turning a switch off never waits.
 */
fun planCalls(devices: List<DeviceState>, inCall: Boolean): CallPlan {
    val wanted = linkedMapOf<String, Boolean>()
    val postponed = linkedSetOf<String>()
    for (device in devices) {
        val on = when (device.rule) {
            CallRule.LEAVE_ALONE -> if (device.turnedOff) true else continue
            CallRule.ALWAYS -> true
            CallRule.NEVER -> false
            CallRule.WHEN_FREE -> devices.none {
                it.address != device.address && it.rule == CallRule.ALWAYS && it.connected
            }
        }
        if (on && inCall) postponed += device.address else wanted[device.address] = on
    }
    return CallPlan(wanted, postponed)
}

/** Keeps only the switches that are not already where they should be. Unknown counts as on. */
fun CallPlan.changesFrom(current: Map<String, Boolean>): Map<String, Boolean> =
    wanted.filter { (address, on) -> (current[address] ?: true) != on }
