package io.github.mehulkumars.wearablefreedom.rules

import io.github.mehulkumars.wearablefreedom.devices.DeviceKind

/** Ready-made rules, so that nobody has to begin with an empty page. */
enum class Starter { RESUME, NIGHT, CAR, WATCH_NIGHT, BATTERY, VIBRATE, LOUD_CALLS, TOGETHER }

/** The starters that make sense with these devices. [charge] is the text of the battery reminder. */
fun starters(setup: Setup, charge: String, id: () -> String): List<Pair<Starter, Rule>> {
    fun first(kind: DeviceKind) = setup.line.order.firstOrNull { setup.looks[it]?.kind == kind }
    val earphones = first(DeviceKind.EARPHONES)
    val watch = first(DeviceKind.WATCH)
    val car = first(DeviceKind.CAR)
    return buildList {
        fun add(starter: Starter, trigger: Trigger, conditions: List<Condition>, vararg actions: Action) =
            add(starter to Rule(id(), trigger, conditions, actions.toList()))

        add(
            Starter.RESUME, Trigger.Connects(earphones ?: ANY_DEVICE), emptyList(),
            Action.SetVolume(Sound.MUSIC, 50), Action.Music(play = true),
        )
        add(
            Starter.NIGHT, Trigger.Connects(earphones ?: ANY_DEVICE), listOf(Condition.Between(21 * 60, 7 * 60)),
            Action.SetVolume(Sound.MUSIC, 30),
        )
        if (car != null) add(Starter.CAR, Trigger.Connects(car), emptyList(), Action.Calls(car, CallTurn.FIRST))
        if (watch != null) {
            add(
                Starter.WATCH_NIGHT, Trigger.Connects(watch), listOf(Condition.Between(22 * 60, 7 * 60)),
                Action.Calls(watch, CallTurn.NEVER),
            )
            add(Starter.VIBRATE, Trigger.Connects(watch), emptyList(), Action.Ringer(vibrate = true))
        }
        add(Starter.BATTERY, Trigger.BatteryLow(ANY_DEVICE, 15), emptyList(), Action.Remind(charge))
        add(Starter.LOUD_CALLS, Trigger.CallAnswered, emptyList(), Action.SetVolume(Sound.CALL, 80))
        if (watch != null && earphones != null) {
            add(Starter.TOGETHER, Trigger.Connects(watch), emptyList(), Action.Connect(earphones, connect = true))
        }
    }
}
