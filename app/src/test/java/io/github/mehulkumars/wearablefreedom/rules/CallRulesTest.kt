package io.github.mehulkumars.wearablefreedom.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallRulesTest {
    private val watch = "AA:AA:AA:AA:AA:AA"
    private val earphones = "BB:BB:BB:BB:BB:BB"
    private val car = "CC:CC:CC:CC:CC:CC"

    private fun plan(vararg devices: DeviceState, inCall: Boolean = false) =
        planCalls(devices.toList(), inCall)

    @Test
    fun `a device without a rule is never touched`() {
        val plan = plan(DeviceState(car, CallRule.LEAVE_ALONE, connected = true))
        assertTrue(plan.wanted.isEmpty())
        assertTrue(plan.postponed.isEmpty())
    }

    @Test
    fun `dropping a rule turns the switch back on`() {
        val plan = plan(DeviceState(watch, CallRule.LEAVE_ALONE, connected = true, turnedOff = true))
        assertEquals(mapOf(watch to true), plan.wanted)
    }

    @Test
    fun `fixed rules do not depend on what is connected`() {
        for (connected in listOf(true, false)) {
            val plan = plan(
                DeviceState(watch, CallRule.NEVER, connected),
                DeviceState(earphones, CallRule.ALWAYS, connected),
            )
            assertEquals(mapOf(watch to false, earphones to true), plan.wanted)
        }
    }

    @Test
    fun `the watch gives calls up while the earphones are connected`() {
        val plan = plan(
            DeviceState(watch, CallRule.WHEN_FREE, connected = true),
            DeviceState(earphones, CallRule.ALWAYS, connected = true),
        )
        assertEquals(false, plan.wanted[watch])
    }

    @Test
    fun `the watch gets calls back when the earphones leave`() {
        val plan = plan(
            DeviceState(watch, CallRule.WHEN_FREE, connected = true),
            DeviceState(earphones, CallRule.ALWAYS, connected = false),
        )
        assertEquals(true, plan.wanted[watch])
    }

    @Test
    fun `only devices marked always make others give way`() {
        for (rule in listOf(CallRule.LEAVE_ALONE, CallRule.NEVER, CallRule.WHEN_FREE)) {
            val plan = plan(
                DeviceState(watch, CallRule.WHEN_FREE, connected = true),
                DeviceState(car, rule, connected = true),
            )
            assertEquals("next to $rule", true, plan.wanted[watch])
        }
    }

    @Test
    fun `turning a switch on waits for the call to end`() {
        val plan = plan(
            DeviceState(watch, CallRule.WHEN_FREE, connected = true),
            DeviceState(earphones, CallRule.ALWAYS, connected = false),
            inCall = true,
        )
        assertEquals(setOf(watch, earphones), plan.postponed)
        assertTrue(plan.wanted.isEmpty())
    }

    @Test
    fun `turning a switch off does not wait`() {
        val plan = plan(
            DeviceState(watch, CallRule.WHEN_FREE, connected = true),
            DeviceState(earphones, CallRule.ALWAYS, connected = true),
            inCall = true,
        )
        assertEquals(mapOf(watch to false), plan.wanted)
    }

    @Test
    fun `switches already in place are left alone`() {
        val plan = plan(
            DeviceState(watch, CallRule.NEVER, connected = true),
            DeviceState(earphones, CallRule.ALWAYS, connected = true),
        )
        assertEquals(mapOf(watch to false), plan.changesFrom(emptyMap()))
        assertTrue(plan.changesFrom(mapOf(watch to false, earphones to true)).isEmpty())
        assertEquals(
            mapOf(watch to false, earphones to true),
            plan.changesFrom(mapOf(watch to true, earphones to false)),
        )
    }
}
