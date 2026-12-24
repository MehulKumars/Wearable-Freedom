package io.github.mehulkumars.wearablefreedom.rules

import io.github.mehulkumars.wearablefreedom.rules.CallSound.Elsewhere
import io.github.mehulkumars.wearablefreedom.rules.CallSound.OnDevice
import io.github.mehulkumars.wearablefreedom.rules.CallSound.OnPhone
import org.junit.Assert.assertEquals
import org.junit.Test

class CallRoutingTest {
    private val watch = "AA:AA:AA:AA:AA:AA"
    private val earphones = "BB:BB:BB:BB:BB:BB"
    private val car = "CC:CC:CC:CC:CC:CC"
    private val both = setOf(watch, earphones)

    private fun rules(watchRule: CallRule) = mapOf(watch to watchRule, earphones to CallRule.ALWAYS)

    @Test
    fun `sound moves from the watch to the earphones`() {
        for (rule in listOf(CallRule.WHEN_FREE, CallRule.NEVER)) {
            assertEquals("$rule", OnDevice(earphones), betterPlace(rules(rule), OnDevice(watch), both))
        }
    }

    @Test
    fun `without earphones the watch keeps the call or hands it to the phone`() {
        assertEquals(null, betterPlace(rules(CallRule.WHEN_FREE), OnDevice(watch), setOf(watch)))
        assertEquals(OnPhone, betterPlace(rules(CallRule.NEVER), OnDevice(watch), setOf(watch)))
    }

    @Test
    fun `a call on the phone moves to connected earphones`() {
        assertEquals(OnDevice(earphones), betterPlace(rules(CallRule.NEVER), OnPhone, both))
        assertEquals(null, betterPlace(rules(CallRule.NEVER), OnPhone, setOf(watch)))
    }

    @Test
    fun `loudspeaker and devices without a rule are left alone`() {
        assertEquals(null, betterPlace(rules(CallRule.NEVER), Elsewhere, both))
        assertEquals(null, betterPlace(rules(CallRule.NEVER), OnDevice(car), both + car))
    }

    @Test
    fun `answering on the watch still ends up in the earphones`() {
        val call = CallFollower(rules(CallRule.WHEN_FREE))
        call.moment(now = 0)
        assertEquals(OnDevice(earphones), call.next(10, OnDevice(watch), both))
        assertEquals(null, call.next(200, OnDevice(earphones), both))
        // Answered after a long ring, and the watch grabs the sound a second later.
        call.moment(now = 20_000)
        assertEquals(null, call.next(20_010, OnDevice(earphones), both))
        assertEquals(OnDevice(earphones), call.next(21_000, OnDevice(watch), both))
    }

    @Test
    fun `a person can still pick the watch during the call`() {
        val call = CallFollower(rules(CallRule.NEVER))
        call.moment(now = 0)
        assertEquals(null, call.next(100, OnDevice(earphones), both))
        assertEquals(null, call.next(60_000, OnDevice(watch), both))
    }

    @Test
    fun `earphones that connect during a call get it`() {
        val call = CallFollower(rules(CallRule.WHEN_FREE))
        call.moment(now = 0)
        assertEquals(null, call.next(100, OnDevice(watch), setOf(watch)))
        assertEquals(OnDevice(earphones), call.next(60_000, OnDevice(watch), both))
    }

    @Test
    fun `earphones that leave during a call do not hand it to a watch that never takes calls`() {
        val call = CallFollower(rules(CallRule.NEVER))
        call.moment(now = 0)
        assertEquals(null, call.next(100, OnDevice(earphones), both))
        assertEquals(OnPhone, call.next(60_000, OnDevice(watch), setOf(watch)))
    }

    @Test
    fun `it gives up when Android keeps putting the sound back`() {
        val call = CallFollower(rules(CallRule.NEVER))
        call.moment(now = 0)
        val moves = (1..50).count { call.next(it * 10L, OnDevice(watch), both) != null }
        assertEquals(CallFollower.MOVES_PER_MOMENT, moves)
    }

    @Test
    fun `nothing moves without a call moment`() {
        assertEquals(null, CallFollower(rules(CallRule.NEVER)).next(0, OnDevice(watch), both))
    }
}
