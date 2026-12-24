package io.github.mehulkumars.wearablefreedom.rules

import io.github.mehulkumars.wearablefreedom.devices.DeviceKind

/**
 * How the owner likes to see a device.
 *
 * @property name the owner's own name for it, or empty
 * @property seenAs the name it had when it was last in the list, for when it is not paired any more
 * @property colour which of the app's device colours it has
 */
data class Look(
    val name: String = "",
    val seenAs: String = "",
    val colour: Int = 0,
    val kind: DeviceKind = DeviceKind.EARPHONES,
)

enum class Shade { SYSTEM, LIGHT, DARK }

/** Everything the owner has decided. This is what a backup file holds. */
data class Setup(
    val line: CallLine = CallLine(),
    val looks: Map<String, Look> = emptyMap(),
    val rules: List<Rule> = emptyList(),
    val shade: Shade = Shade.SYSTEM,
    val phoneColours: Boolean = false,
    val keepHistory: Boolean = true,
    /** There is no watch to link, so the calls switch has to do the work. */
    val noWatch: Boolean = false,
)

/** The number of device colours the app has. */
const val COLOURS = 8

/** Gives new devices a place at the end of the line, a colour nobody else has, and a kind. */
fun Setup.including(found: List<Triple<String, String, DeviceKind>>): Setup {
    val looks = looks.toMutableMap()
    for ((address, name, kind) in found) {
        val known = looks[address]
        looks[address] = known?.copy(seenAs = name) ?: Look(seenAs = name, colour = freeColour(kind, looks.values), kind = kind)
    }
    return copy(line = line.including(found.map { it.first }), looks = looks)
}

private fun freeColour(kind: DeviceKind, taken: Collection<Look>): Int {
    val used = taken.map { it.colour }
    val favourite = kind.ordinal
    return (listOf(favourite) + (DeviceKind.entries.size until COLOURS) + (0 until COLOURS)).firstOrNull { it !in used } ?: favourite
}

/** A sensible line for somebody who has just linked a watch and not chosen anything yet. */
fun Setup.withFirstLine(): Setup {
    if (!line.isEmpty) return this
    val order = line.order.sortedBy {
        when (looks[it]?.kind) {
            DeviceKind.CAR -> 0
            DeviceKind.EARPHONES -> 1
            DeviceKind.WATCH -> 2
            else -> 3
        }
    }
    // Nobody wants a call on the kitchen speaker by surprise.
    val rules = order.associateWith { if (looks[it]?.kind == DeviceKind.SPEAKER) CallRule.LEAVE_ALONE else CallRule.IN_LINE }
    return copy(line = CallLine(order, rules))
}
