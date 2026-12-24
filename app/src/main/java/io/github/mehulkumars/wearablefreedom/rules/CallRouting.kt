package io.github.mehulkumars.wearablefreedom.rules

/** Where the sound of a call is. */
sealed interface CallSound {
    data class OnDevice(val address: String) : CallSound

    /** The phone's own earpiece, or wired earphones when they are plugged in. */
    data object OnPhone : CallSound

    /** Loudspeaker, another phone or a car dock. Somebody chose that, so it is never changed. */
    data object Elsewhere : CallSound
}

/** Where the rules want the sound, or null when it is fine where it is. */
fun betterPlace(rules: Map<String, CallRule>, sound: CallSound, available: Set<String>): CallSound? {
    fun first(rule: CallRule) = available.firstOrNull { rules[it] == rule }?.let(CallSound::OnDevice)
    val taker = first(CallRule.ALWAYS)
    return when (sound) {
        CallSound.Elsewhere -> null
        CallSound.OnPhone -> taker
        is CallSound.OnDevice -> when (rules[sound.address] ?: CallRule.LEAVE_ALONE) {
            CallRule.ALWAYS, CallRule.LEAVE_ALONE -> null
            CallRule.WHEN_FREE -> taker
            CallRule.NEVER -> taker ?: first(CallRule.WHEN_FREE) ?: CallSound.OnPhone
        }
    }
}

/**
 * Follows one call and decides when to move its sound.
 *
 * Android and the watch change the sound at a few moments: when the call starts, when somebody
 * answers and when a device comes or goes. Right after such a moment the rules apply. At any other
 * time a change comes from the person on the phone, and their choice stands.
 */
class CallFollower(private val rules: Map<String, CallRule>) {
    private var rulesApplyUntil = Long.MIN_VALUE
    private var movesLeft = 0
    private var devices = emptySet<String>()

    /** The call started or was answered. */
    fun moment(now: Long) {
        rulesApplyUntil = now + SETTLING_MS
        movesLeft = MOVES_PER_MOMENT
    }

    /** Called whenever the sound or the devices change, and again a little after every move. */
    fun next(now: Long, sound: CallSound, available: Set<String>): CallSound? {
        if (available != devices) {
            // The first list belongs to the start of the call, which counts as a moment already.
            if (devices.isNotEmpty() || rulesApplyUntil != Long.MIN_VALUE) moment(now)
            devices = available
        }
        if (now > rulesApplyUntil || movesLeft == 0) return null
        return betterPlace(rules, sound, available)?.also { movesLeft-- }
    }

    companion object {
        /** A watch that answers takes the sound a moment later, so keep looking for a while. */
        const val SETTLING_MS = 4_000L
        const val MOVES_PER_MOMENT = 5
    }
}
