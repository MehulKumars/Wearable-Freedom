package io.github.mehulkumars.wearablefreedom.rules

/** Stands for whichever device it is, in the parts of a rule that name one. */
const val ANY_DEVICE = "*"

/** When something happens, and only if some things are true, then do something. */
data class Rule(
    val id: String,
    val trigger: Trigger,
    val conditions: List<Condition> = emptyList(),
    val actions: List<Action> = emptyList(),
    val name: String = "",
    val on: Boolean = true,
)

sealed interface Trigger {
    data class Connects(val device: String) : Trigger
    data class Leaves(val device: String) : Trigger
    data class BatteryLow(val device: String, val percent: Int) : Trigger
    data object CallRings : Trigger
    data object CallAnswered : Trigger
    data object CallEnds : Trigger

    /** @property days 1 for Monday to 7 for Sunday */
    data class AtTime(val minute: Int, val days: Set<Int> = EVERY_DAY) : Trigger
}

sealed interface Condition {
    data class DeviceIs(val device: String, val connected: Boolean) : Condition

    /** Minutes since midnight. A window may cross midnight. */
    data class Between(val from: Int, val to: Int) : Condition
    data class OnDays(val days: Set<Int>) : Condition
    data class MusicIs(val playing: Boolean) : Condition
    data class PhoneIs(val charging: Boolean) : Condition
}

enum class Sound { MUSIC, CALL, RING }

enum class CallTurn { FIRST, NEVER }

sealed interface Action {
    data class SetVolume(val sound: Sound, val percent: Int) : Action
    data class Music(val play: Boolean) : Action
    data class OpenApp(val app: String, val label: String) : Action
    data class Ringer(val vibrate: Boolean) : Action
    data class Remind(val text: String) : Action

    /**
     * Holds for as long as the rule's device stays connected, or away, and then ends by itself.
     * Every other action happens once.
     */
    data class Calls(val device: String, val turn: CallTurn) : Action

    /** Needs Shizuku, because Android does not let an app connect a headset. */
    data class Connect(val device: String, val connect: Boolean) : Action
}

val EVERY_DAY = (1..7).toSet()

/** Every device the rule names, so that a screen can show the rule with each of them. */
val Rule.devices: Set<String>
    get() = buildSet {
        trigger.device?.let(::add)
        conditions.forEach { if (it is Condition.DeviceIs) add(it.device) }
        actions.forEach { it.device?.let(::add) }
        remove(ANY_DEVICE)
    }

val Trigger.device: String?
    get() = when (this) {
        is Trigger.Connects -> device
        is Trigger.Leaves -> device
        is Trigger.BatteryLow -> device
        else -> null
    }

val Action.device: String?
    get() = when (this) {
        is Action.Calls -> device
        is Action.Connect -> device
        else -> null
    }

/** Only a rule about a device that comes or goes lasts long enough to hold on to calls. */
val Trigger.lasts get() = this is Trigger.Connects || this is Trigger.Leaves
