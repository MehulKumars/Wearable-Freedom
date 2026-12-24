package io.github.mehulkumars.wearablefreedom.rules

import java.time.LocalDateTime

/** What is true right now, as far as rules can ask about it. */
data class World(
    val connected: Set<String> = emptySet(),
    val minute: Int = 0,
    val day: Int = 1,
    val musicPlaying: Boolean = false,
    val charging: Boolean = false,
)

/** Something that just happened. */
sealed interface Event {
    data class Connected(val device: String) : Event
    data class Left(val device: String) : Event

    /** @property before the level Android gave last, or null when this is the first one */
    data class Battery(val device: String, val before: Int?, val now: Int) : Event
    data object CallRings : Event
    data object CallAnswered : Event
    data object CallEnds : Event
    data class Clock(val minute: Int, val day: Int) : Event
}

fun Trigger.matches(event: Event): Boolean = when (this) {
    is Trigger.Connects -> event is Event.Connected && device.covers(event.device)
    is Trigger.Leaves -> event is Event.Left && device.covers(event.device)
    is Trigger.BatteryLow -> event is Event.Battery && device.covers(event.device) &&
        event.now <= percent && (event.before == null || event.before > percent)

    Trigger.CallRings -> event == Event.CallRings
    Trigger.CallAnswered -> event == Event.CallAnswered
    Trigger.CallEnds -> event == Event.CallEnds
    is Trigger.AtTime -> event is Event.Clock && event.minute == minute && event.day in days
}

fun Condition.holds(world: World): Boolean = when (this) {
    is Condition.DeviceIs -> (if (device == ANY_DEVICE) world.connected.isNotEmpty() else device in world.connected) == connected
    is Condition.Between -> if (from <= to) world.minute in from until to else world.minute >= from || world.minute < to
    is Condition.OnDays -> world.day in days
    is Condition.MusicIs -> world.musicPlaying == playing
    is Condition.PhoneIs -> world.charging == charging
}

private fun String.covers(device: String) = this == ANY_DEVICE || this == device

/** The rules that start because of [event], in the order in which they run. */
fun rulesFor(event: Event, rules: List<Rule>, world: World): List<Rule> =
    rules.filter { rule -> rule.on && rule.trigger.matches(event) && rule.conditions.all { it.holds(world) } }

/** Whether the calls part of a rule is in force right now, however and whenever that came about. */
fun Rule.inForce(world: World): Boolean {
    val lasting = when (val trigger = trigger) {
        is Trigger.Connects -> if (trigger.device == ANY_DEVICE) world.connected.isNotEmpty() else trigger.device in world.connected
        is Trigger.Leaves -> if (trigger.device == ANY_DEVICE) world.connected.isEmpty() else trigger.device !in world.connected
        else -> false
    }
    return on && lasting && conditions.all { it.holds(world) }
}

/**
 * The owner's line with every rule about calls that is in force applied to it.
 *
 * It is worked out again from what is true each time somebody needs it, and never stored. So a
 * missed signal cannot leave a rule stuck on or off.
 */
fun CallLine.under(rules: List<Rule>, world: World): CallLine =
    rules.filter { it.inForce(world) }.flatMap { it.actions }.fold(this) { line, action ->
        when {
            action !is Action.Calls -> line
            action.turn == CallTurn.FIRST -> line.first(action.device)
            else -> line.with(action.device, CallRule.NEVER)
        }
    }

/** The rule that currently decides about calls on [address], if it is not the owner's own line. */
fun ruleBehind(address: String, rules: List<Rule>, world: World): Rule? =
    rules.lastOrNull { rule -> rule.inForce(world) && rule.actions.any { it is Action.Calls && it.device == address } }

/** The later rule that sets the same thing as [rule] at the same moment, and so has the last word. */
fun overruledBy(rule: Rule, rules: List<Rule>): Rule? {
    if (!rule.on) return null
    val later = rules.dropWhile { it.id != rule.id }.drop(1)
    return later.firstOrNull { other ->
        other.on && other.trigger.meets(rule.trigger) && rule.actions.any { mine ->
            val subject = mine.subject ?: return@any false
            other.actions.any { it.subject == subject && it != mine }
        }
    }
}

private fun Trigger.meets(other: Trigger): Boolean {
    if (this == other) return true
    if (this::class != other::class) return false
    if (this is Trigger.AtTime && other is Trigger.AtTime) return minute == other.minute && days.any(other.days::contains)
    return device != null && (device == ANY_DEVICE || other.device == ANY_DEVICE || device == other.device)
}

/** What an action sets. Actions without one never get in each other's way. */
private val Action.subject: String?
    get() = when (this) {
        is Action.SetVolume -> "volume of $sound"
        is Action.Music -> "music"
        is Action.Ringer -> "ringer"
        is Action.Calls -> if (turn == CallTurn.FIRST) "first in line" else "calls on $device"
        is Action.Connect -> "connection of $device"
        is Action.OpenApp, is Action.Remind -> null
    }

/**
 * The next moment after [now] at which the time alone changes something: a rule has to start, or a
 * rule about calls begins or stops to hold.
 */
fun nextClock(rules: List<Rule>, now: LocalDateTime): LocalDateTime? {
    val on = rules.filter { it.on }
    val starts = on.mapNotNull { it.trigger as? Trigger.AtTime }.map { it.minute to it.days }
    val edges = on.filter { rule -> rule.actions.any { it is Action.Calls } }.flatMap { it.conditions }.flatMap { condition ->
        when (condition) {
            is Condition.Between -> listOf(condition.from to EVERY_DAY, condition.to to EVERY_DAY)
            is Condition.OnDays -> listOf(0 to EVERY_DAY)
            else -> emptyList()
        }
    }
    return (starts + edges).flatMap { (minute, days) ->
        (0L..7L).map { now.toLocalDate().plusDays(it).atStartOfDay().plusMinutes(minute.toLong()) }
            .filter { it > now && it.dayOfWeek.value in days }
    }.minOrNull()
}
