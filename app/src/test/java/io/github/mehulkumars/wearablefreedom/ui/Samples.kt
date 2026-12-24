package io.github.mehulkumars.wearablefreedom.ui

import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import io.github.mehulkumars.wearablefreedom.rules.ANY_DEVICE
import io.github.mehulkumars.wearablefreedom.rules.Action
import io.github.mehulkumars.wearablefreedom.rules.CallLine
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.CallTurn
import io.github.mehulkumars.wearablefreedom.rules.Condition
import io.github.mehulkumars.wearablefreedom.rules.Look
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Setup
import io.github.mehulkumars.wearablefreedom.rules.Sound
import io.github.mehulkumars.wearablefreedom.rules.Trigger
import io.github.mehulkumars.wearablefreedom.store.Entry
import io.github.mehulkumars.wearablefreedom.store.Mark

/** A made-up phone with earphones, a watch and a car. */
object Samples {
    const val EARPHONES = "AA:AA:AA:AA:AA:AA"
    const val WATCH = "BB:BB:BB:BB:BB:BB"
    const val CAR = "CC:CC:CC:CC:CC:CC"

    val night = Rule(
        "night", Trigger.Connects(EARPHONES), listOf(Condition.Between(21 * 60, 7 * 60)),
        listOf(Action.SetVolume(Sound.MUSIC, 35), Action.Music(play = true)),
    )
    val car = Rule("car", Trigger.Connects(CAR), emptyList(), listOf(Action.Calls(CAR, CallTurn.FIRST)), name = "Car first")
    private val battery = Rule("battery", Trigger.BatteryLow(ANY_DEVICE, 15), emptyList(), listOf(Action.Remind("Time to charge")), on = false)

    private val looks = mapOf(
        EARPHONES to Look(seenAs = "OnePlus Bullets", colour = 0, kind = DeviceKind.EARPHONES),
        WATCH to Look(seenAs = "Redmi Watch 5 Active", colour = 1, kind = DeviceKind.WATCH),
        CAR to Look(seenAs = "Car", colour = 2, kind = DeviceKind.CAR),
    )
    private val line = CallLine(
        listOf(EARPHONES, WATCH, CAR),
        mapOf(EARPHONES to CallRule.IN_LINE, WATCH to CallRule.IN_LINE, CAR to CallRule.IN_LINE),
    )
    val setup = Setup(line, looks, listOf(night, car, battery))

    // Noon on 24 December 2026, so that the pictures do not change from day to day.
    private const val NOON = 1_798_095_600_000L
    private val history = listOf(
        Entry(NOON, Mark.RULE, "Quieter at night", "Set music volume to 35% and play music\nDone in 0.7 seconds", EARPHONES),
        Entry(NOON - 5_000, Mark.CONNECTED, "OnePlus Bullets connected", device = EARPHONES),
        Entry(NOON - 1_800_000, Mark.CALL, "Moved a call to OnePlus Bullets", device = EARPHONES),
        Entry(NOON - 7_200_000, Mark.LEFT, "Car disconnected", device = CAR),
        Entry(NOON - 7_300_000, Mark.PROBLEM, "Car first", "The phone is in Do Not Disturb, and only you can end that."),
    )

    val state = UiState(
        loaded = true,
        way = Way.LINKED,
        devices = listOf(
            DeviceView(EARPHONES, "OnePlus Bullets", looks.getValue(EARPHONES), connected = true, battery = 82, rule = CallRule.IN_LINE, linked = true),
            DeviceView(WATCH, "Redmi Watch 5 Active", looks.getValue(WATCH), connected = true, battery = 64, rule = CallRule.IN_LINE),
            DeviceView(CAR, "Car", looks.getValue(CAR), connected = false, rule = CallRule.IN_LINE),
        ),
        taker = EARPHONES,
        setup = setup,
        history = history,
    )

    /** The watch keeps its connection, and calls do not get through to it. */
    val quietWatch = state.copy(devices = state.devices.map { if (it.address == WATCH) it.copy(rule = CallRule.NEVER) else it })
}
