package io.github.mehulkumars.wearablefreedom.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RuleEngineTest {
    private val earphones = "AA:AA:AA:AA:AA:AA"
    private val watch = "BB:BB:BB:BB:BB:BB"
    private val car = "CC:CC:CC:CC:CC:CC"

    private val quietNight = Rule(
        id = "night",
        trigger = Trigger.Connects(earphones),
        conditions = listOf(Condition.Between(21 * 60, 7 * 60)),
        actions = listOf(Action.SetVolume(Sound.MUSIC, 35), Action.Music(play = true)),
    )
    private val carFirst = Rule(
        id = "car",
        trigger = Trigger.Connects(car),
        actions = listOf(Action.Calls(car, CallTurn.FIRST), Action.Calls(watch, CallTurn.NEVER)),
    )

    private fun run(event: Event, world: World, vararg rules: Rule) = rulesFor(event, rules.toList(), world).map { it.id }

    @Test
    fun aRuleStartsWhenItsConditionsHold() {
        val connected = Event.Connected(earphones)
        assertEquals(listOf("night"), run(connected, World(minute = 22 * 60), quietNight))
        assertEquals(listOf("night"), run(connected, World(minute = 6 * 60 + 59), quietNight))
        assertEquals(emptyList<String>(), run(connected, World(minute = 7 * 60), quietNight))
        assertEquals(emptyList<String>(), run(Event.Connected(watch), World(minute = 22 * 60), quietNight))
        assertEquals(emptyList<String>(), run(connected, World(minute = 22 * 60), quietNight.copy(on = false)))
    }

    @Test
    fun anyDeviceMeansAnyDevice() {
        val any = quietNight.copy(trigger = Trigger.Connects(ANY_DEVICE), conditions = emptyList())
        assertEquals(listOf("night"), run(Event.Connected(watch), World(), any))
    }

    @Test
    fun conditionsAskAboutTheWorld() {
        val world = World(connected = setOf(watch), minute = 600, day = 6, musicPlaying = true)
        assertTrue(Condition.DeviceIs(watch, connected = true).holds(world))
        assertTrue(Condition.DeviceIs(earphones, connected = false).holds(world))
        assertFalse(Condition.DeviceIs(ANY_DEVICE, connected = false).holds(world))
        assertTrue(Condition.OnDays(setOf(6, 7)).holds(world))
        assertFalse(Condition.OnDays(setOf(1)).holds(world))
        assertTrue(Condition.MusicIs(playing = true).holds(world))
        assertFalse(Condition.PhoneIs(charging = true).holds(world))
    }

    @Test
    fun aLowBatteryIsReportedOnceOnItsWayDown() {
        val low = Trigger.BatteryLow(watch, 15)
        assertTrue(low.matches(Event.Battery(watch, before = 20, now = 15)))
        assertFalse(low.matches(Event.Battery(watch, before = 15, now = 10)))
        assertTrue(low.matches(Event.Battery(watch, before = null, now = 10)))
        assertFalse(low.matches(Event.Battery(watch, before = 10, now = 40)))
    }

    /** The heart of "a rule is always true": nothing is stored, so nothing can get stuck. */
    @Test
    fun callRulesHoldForExactlyAsLongAsTheDeviceIsThere() {
        val line = CallLine(listOf(earphones, watch, car), mapOf(earphones to CallRule.IN_LINE, watch to CallRule.IN_LINE))
        val driving = World(connected = setOf(earphones, watch, car))
        assertEquals(car, line.under(listOf(carFirst), driving).taker(driving.connected))
        assertEquals(CallRule.NEVER, line.under(listOf(carFirst), driving).ruleFor(watch))
        assertEquals(carFirst, ruleBehind(watch, listOf(carFirst), driving))

        val home = World(connected = setOf(earphones, watch))
        assertEquals(line, line.under(listOf(carFirst), home))
        assertNull(ruleBehind(watch, listOf(carFirst), home))
        assertEquals(line, line.under(listOf(carFirst.copy(on = false)), driving))
    }

    @Test
    fun aRuleCanHoldWhileADeviceIsAway() {
        val line = CallLine(listOf(watch), mapOf(watch to CallRule.IN_LINE))
        val rule = Rule("away", Trigger.Leaves(earphones), actions = listOf(Action.Calls(watch, CallTurn.NEVER)))
        assertNull(line.under(listOf(rule), World(setOf(watch))).taker(setOf(watch)))
        assertEquals(watch, line.under(listOf(rule), World(setOf(watch, earphones))).taker(setOf(watch, earphones)))
    }

    @Test
    fun theLaterRuleHasTheLastWord() {
        val loud = Rule("loud", Trigger.Connects(ANY_DEVICE), actions = listOf(Action.SetVolume(Sound.MUSIC, 80)))
        val pause = Rule("pause", Trigger.Leaves(earphones), actions = listOf(Action.Music(play = false)))
        assertEquals(loud, overruledBy(quietNight, listOf(quietNight, pause, loud)))
        assertNull(overruledBy(loud, listOf(quietNight, pause, loud)))
        assertNull(overruledBy(quietNight, listOf(quietNight, loud.copy(on = false))))
        assertNull(overruledBy(quietNight, listOf(quietNight, quietNight.copy(id = "same"))))
    }

    @Test
    fun theClockFindsTheNextMoment() {
        val thursday = LocalDateTime.of(2026, 12, 24, 12, 0)
        fun rule(minute: Int, vararg days: Int) = Rule("$minute", Trigger.AtTime(minute, days.toSet()), actions = listOf(Action.Music(false)))
        assertEquals(LocalDateTime.of(2026, 12, 24, 22, 30), nextClock(listOf(rule(22 * 60 + 30, 4)), thursday))
        assertEquals(LocalDateTime.of(2026, 12, 31, 8, 0), nextClock(listOf(rule(8 * 60, 4)), thursday))
        assertEquals(LocalDateTime.of(2026, 12, 25, 7, 0), nextClock(listOf(rule(8 * 60, 4), rule(7 * 60, 5)), thursday))
        assertNull(nextClock(listOf(quietNight), thursday))
        assertEquals(listOf("1350"), run(Event.Clock(1350, 4), World(), rule(1350, 4)))
        assertEquals(emptyList<String>(), run(Event.Clock(1350, 5), World(), rule(1350, 4)))
    }

    /** Without a linked watch the calls switch has to move at the very moment the night begins or ends. */
    @Test
    fun theClockAlsoWatchesTheEdgesOfARuleAboutCalls() {
        val noon = LocalDateTime.of(2026, 12, 24, 12, 0)
        val rule = quietNight.copy(actions = listOf(Action.Calls(watch, CallTurn.NEVER)))
        assertEquals(LocalDateTime.of(2026, 12, 24, 21, 0), nextClock(listOf(rule), noon))
        assertEquals(LocalDateTime.of(2026, 12, 25, 7, 0), nextClock(listOf(rule), noon.withHour(22)))
        assertNull(nextClock(listOf(rule.copy(on = false)), noon))
    }

    @Test
    fun aRuleKnowsItsDevices() {
        assertEquals(setOf(car, watch), carFirst.devices)
        assertEquals(emptySet<String>(), Rule("any", Trigger.Connects(ANY_DEVICE)).devices)
    }
}
