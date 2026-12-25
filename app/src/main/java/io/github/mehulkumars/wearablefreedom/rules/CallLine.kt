package io.github.mehulkumars.wearablefreedom.rules

/** What the owner wants to happen with calls on one Bluetooth device. */
enum class CallRule {
    /** The device stands in line for calls. The first connected device in the line gets them. */
    IN_LINE,

    /** The device stays connected, but calls never go to it. */
    NEVER,

    /** Android decides, as it does without this app. */
    LEAVE_ALONE,
}

/**
 * Who gets calls.
 *
 * @property order all known devices from first to last
 * @property rules what each device does with calls; a missing one is left alone
 */
data class CallLine(
    val order: List<String> = emptyList(),
    val rules: Map<String, CallRule> = emptyMap(),
) {
    fun ruleFor(address: String) = rules[address] ?: CallRule.LEAVE_ALONE

    /** The connected device that should get calls. Null leaves them on the phone, or to Android. */
    fun taker(connected: Set<String>): String? =
        order.firstOrNull { it in connected && ruleFor(it) == CallRule.IN_LINE }

    val isEmpty get() = rules.values.all { it == CallRule.LEAVE_ALONE }

    fun with(address: String, rule: CallRule) =
        CallLine(if (address in order) order else order + address, rules + (address to rule))

    fun first(address: String) = CallLine(listOf(address) + (order - address), rules + (address to CallRule.IN_LINE))

    /** Adds devices the line does not know yet, at the end and left alone. */
    fun including(addresses: Collection<String>): CallLine {
        val new = addresses.filterNot(order::contains)
        return if (new.isEmpty()) this else copy(order = order + new)
    }
}

/** Where the sound of a call is. */
sealed interface CallSound {
    data class OnDevice(val address: String) : CallSound

    /** The phone's own earpiece, or wired earphones when they are plugged in. On a tablet, its speaker. */
    data object OnPhone : CallSound

    /** On its way to a Bluetooth device, and Android has not said which one. */
    data object Unsettled : CallSound

    /** Loudspeaker, another phone or a car dock. Somebody chose that, so it is never changed. */
    data object Elsewhere : CallSound
}

/** Where the line wants the sound, or null when it is fine where it is. */
fun betterPlace(line: CallLine, sound: CallSound, available: Set<String>): CallSound? {
    val taker = line.taker(available)?.let(CallSound::OnDevice)
    return when (sound) {
        CallSound.Elsewhere -> null
        CallSound.OnPhone -> taker
        // When only devices that never take calls are here, there is no need to wait and see.
        CallSound.Unsettled -> taker ?: CallSound.OnPhone.takeIf {
            available.isNotEmpty() && available.all { line.ruleFor(it) == CallRule.NEVER }
        }
        is CallSound.OnDevice -> when (line.ruleFor(sound.address)) {
            CallRule.LEAVE_ALONE -> null
            CallRule.IN_LINE -> taker.takeIf { it != sound }
            CallRule.NEVER -> taker ?: CallSound.OnPhone
        }
    }
}

/**
 * What to do with the sound of a call right now.
 *
 * @property move where to send the sound, or null to leave it
 * @property lookAgainIn milliseconds until it is worth looking again, or null when only a change matters
 */
data class CallStep(val move: CallSound? = null, val lookAgainIn: Long? = null)

/**
 * Follows one call and decides when to move its sound.
 *
 * Android and the watch change the sound at a few moments: when the call starts, when somebody
 * answers and when a device comes or goes. Right after such a moment the line applies. At any other
 * time a change comes from the person on the phone, and their choice stands.
 *
 * At those moments Android passes the sound back and forth by itself. Asking for a move in the
 * middle of that can leave the call on no device at all, so this waits until the sound stays put,
 * asks once, and gives Android time. Android 16 also gets there without any app: it says that a
 * device has the call while nothing reaches it. In both cases it ignores a request for that device,
 * because it believes it is done or still at work, and a short stop at the phone frees it.
 */
class CallFollower {
    private var lineAppliesUntil = Long.MIN_VALUE
    var quiet = QUIET_MS
    private var requests = 0
    private var asksForDevices = 0
    private var givenUp = false
    private var devices = emptySet<String>()
    private var lastSound: CallSound? = null
    private var changedAt = 0L

    /** The move Android is working on. */
    private var asked: CallSound? = null
    private var askedAt = 0L

    /** The app moved the sound and has not seen it play in the right place yet. */
    private var unfinished = false

    /** The call started or was answered. */
    fun moment(now: Long) {
        lineAppliesUntil = now + SETTLING_MS
        requests = 0
        asksForDevices = 0
        givenUp = false
        asked = null
        unfinished = false
        changedAt = now
    }

    /**
     * Called whenever the sound or the devices change, and again when the last step asked for it.
     *
     * @param heard whether the device that has the sound really plays it, or null when that is unknown
     */
    fun next(now: Long, sound: CallSound, available: Set<String>, line: CallLine, heard: Boolean? = null): CallStep {
        if (available != devices) {
            // The first list belongs to the start of the call, which counts as a moment already.
            if (devices.isNotEmpty() || lineAppliesUntil != Long.MIN_VALUE) moment(now)
            devices = available
        }
        if (sound != lastSound) {
            lastSound = sound
            changedAt = now
        }
        if (sound == asked) asked = null
        if (givenUp || requests >= REQUESTS_PER_MOMENT || now > lineAppliesUntil && !unfinished) return CallStep()

        val place = betterPlace(line, sound, available)
        // Android may believe that a device has the sound while nothing reaches it.
        val silent = heard == false && sound is CallSound.OnDevice && line.ruleFor(sound.address) != CallRule.LEAVE_ALONE
        if (place == null && !silent) {
            asked = null
            unfinished = false
            return CallStep(lookAgainIn = SILENCE_MS.takeIf { sound is CallSound.OnDevice })
        }
        if (asked != null) waitUntil(askedAt + PATIENCE_MS, now)?.let { return it }
        val goal = place ?: sound
        if (goal !is CallSound.OnDevice) return waitUntil(changedAt + quiet, now) ?: ask(goal, now)
        // A device that did not get the sound, or got it and stays silent, needs a stop at the phone first.
        val stop = goal == asked || place == null && asked != CallSound.OnPhone
        if (stop) {
            if (place == null) waitUntil(maxOf(changedAt, askedAt) + SILENCE_MS, now)?.let { return it }
            // Enough. If another device plays the call, it stays there. If nobody hears it, the phone gets it.
            givenUp = asksForDevices >= ASKS_PER_MOMENT
            if (givenUp && sound is CallSound.OnDevice && !silent) return CallStep()
            return ask(CallSound.OnPhone, now)
        }
        if (asksForDevices >= ASKS_PER_MOMENT) return CallStep()
        return waitUntil(changedAt + quiet, now) ?: ask(goal, now)
    }

    private fun waitUntil(time: Long, now: Long) = CallStep(lookAgainIn = time - now).takeIf { now < time }

    private fun ask(place: CallSound, now: Long): CallStep {
        requests++
        if (place is CallSound.OnDevice) asksForDevices++
        asked = place
        askedAt = now
        unfinished = true
        return CallStep(place, if (place is CallSound.OnDevice) SILENCE_MS else PATIENCE_MS)
    }

    companion object {
        /** A watch that answers takes the sound a moment later, so keep looking for a while. */
        const val SETTLING_MS = 4_000L

        /** How long the sound has to stay put before the app touches it. */
        const val QUIET_MS = 400L

        /** How long nobody may hear a call that a device is said to play. */
        const val SILENCE_MS = 2_000L

        /** How long a real headset may take to take over a call. */
        const val PATIENCE_MS = 2_500L

        /** After asking this often for a device, the call stays where it can be heard. */
        const val ASKS_PER_MOMENT = 2

        /** Stop, ask, stop, ask, stop. */
        const val REQUESTS_PER_MOMENT = 5
    }
}

/**
 * @property wanted the calls switch position for every device this app is responsible for
 * @property postponed devices whose switch should go on, but not in the middle of a call
 */
data class SwitchPlan(
    val wanted: Map<String, Boolean>,
    val postponed: Set<String>,
)

/**
 * For phones without a linked watch: works out where each calls switch belongs right now.
 *
 * Android sends calls to the headset that connected last. Turning a switch on makes that device
 * connect as a headset, so doing it during a call would pull the call away from whoever is
 * talking. Those changes wait until the call is over. Turning a switch off never waits.
 *
 * @param turnedOff devices whose switch this app has left off
 */
fun planSwitches(line: CallLine, paired: List<String>, connected: Set<String>, turnedOff: Set<String>, inCall: Boolean): SwitchPlan {
    val wanted = linkedMapOf<String, Boolean>()
    val postponed = linkedSetOf<String>()
    val taker = line.taker(connected)
    for (address in paired) {
        val on = when (line.ruleFor(address)) {
            CallRule.LEAVE_ALONE -> if (address in turnedOff) true else continue
            CallRule.NEVER -> false
            // A device that is away and stands before the taker keeps its switch, so that it gets
            // the next call as soon as it is back.
            CallRule.IN_LINE -> taker == null || line.order.indexOf(address) <= line.order.indexOf(taker)
        }
        if (on && inCall) postponed += address else wanted[address] = on
    }
    return SwitchPlan(wanted, postponed)
}

/** Keeps only the switches that are not already where they should be. Unknown counts as on. */
fun SwitchPlan.changesFrom(current: Map<String, Boolean>): Map<String, Boolean> =
    wanted.filter { (address, on) -> (current[address] ?: true) != on }
