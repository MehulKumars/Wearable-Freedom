package io.github.mehulkumars.wearablefreedom.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallLineTest {
    private val earphones = "earphones"
    private val watch = "watch"
    private val car = "car"
    private val both = setOf(earphones, watch)

    /** Mother's phone: the earphones come first, and the watch steps in when they are away. */
    private val line = CallLine(listOf(earphones, watch), mapOf(earphones to CallRule.IN_LINE, watch to CallRule.IN_LINE))
    private val quietWatch = line.with(watch, CallRule.NEVER)

    private fun on(address: String) = CallSound.OnDevice(address)

    @Test
    fun theFirstConnectedDeviceInLineGetsCalls() {
        assertEquals(earphones, line.taker(both))
        assertEquals(watch, line.taker(setOf(watch)))
        assertNull(line.taker(emptySet()))
        assertNull(quietWatch.taker(setOf(watch)))
    }

    @Test
    fun aCallOnTheWrongDeviceMoves() {
        assertEquals(on(earphones), betterPlace(line, on(watch), both))
        assertEquals(on(earphones), betterPlace(line, CallSound.OnPhone, both))
        assertEquals(on(earphones), betterPlace(line, CallSound.Unsettled, both))
        assertEquals(CallSound.OnPhone, betterPlace(quietWatch, on(watch), setOf(watch)))
        assertEquals(CallSound.OnPhone, betterPlace(quietWatch, CallSound.Unsettled, setOf(watch)))
    }

    @Test
    fun aCallThatIsFineStays() {
        assertNull(betterPlace(line, on(earphones), both))
        assertNull(betterPlace(line, on(watch), setOf(watch)))
        assertNull(betterPlace(line, CallSound.Elsewhere, both))
        assertNull(betterPlace(quietWatch, CallSound.Unsettled, setOf(watch, car)))
        assertNull(betterPlace(CallLine(), on(watch), both))
        assertNull(betterPlace(line, CallSound.OnPhone, emptySet()))
    }

    @Test
    fun aDeviceLeftToAndroidKeepsWhatAndroidGivesIt() {
        assertNull(betterPlace(line, on(car), both + car))
    }

    @Test
    fun theLineAppliesWhenTheCallStartsAndThenThePersonDecides() {
        val follower = CallFollower()
        follower.moment(0)
        assertEquals(on(earphones), follower.next(0, on(watch), both, line))
        assertNull(follower.next(500, on(earphones), both, line))
        // Much later somebody picks the watch in the phone app.
        assertNull(follower.next(60_000, on(watch), both, line))
    }

    @Test
    fun answeringIsANewMoment() {
        val follower = CallFollower()
        follower.moment(0)
        assertNull(follower.next(0, on(earphones), both, line))
        follower.moment(20_000)
        assertEquals(on(earphones), follower.next(20_300, on(watch), both, line))
    }

    @Test
    fun aDeviceThatComesBackIsANewMoment() {
        val follower = CallFollower()
        follower.moment(0)
        assertNull(follower.next(0, on(watch), setOf(watch), line))
        assertEquals(on(earphones), follower.next(90_000, on(watch), both, line))
    }

    @Test
    fun aStubbornDeviceIsNotFoughtForever() {
        val follower = CallFollower()
        follower.moment(0)
        val moves = (0..20).count { follower.next(it * 100L, on(watch), both, line) != null }
        assertEquals(CallFollower.MOVES_PER_MOMENT, moves)
    }

    @Test
    fun switchesFollowTheLine() {
        fun plan(line: CallLine, connected: Set<String>, turnedOff: Set<String> = emptySet(), inCall: Boolean = false) =
            planSwitches(line, listOf(earphones, watch), connected, turnedOff, inCall)

        assertEquals(mapOf(earphones to true, watch to false), plan(line, both).wanted)
        // The earphones stay ready for when they come back.
        assertEquals(mapOf(earphones to true, watch to true), plan(line, setOf(watch)).wanted)
        assertEquals(mapOf(earphones to true, watch to false), plan(quietWatch, setOf(watch)).wanted)
        assertEquals(emptyMap<String, Boolean>(), plan(CallLine(), both).wanted)
        assertEquals(mapOf(watch to true), plan(CallLine(), both, turnedOff = setOf(watch)).wanted)
        // Turning a switch on would pull the call away from whoever is talking.
        val during = plan(line, both, inCall = true)
        assertEquals(mapOf(watch to false), during.wanted)
        assertEquals(setOf(earphones), during.postponed)
    }

    @Test
    fun onlyWrongSwitchesMove() {
        val plan = SwitchPlan(mapOf(earphones to true, watch to false), emptySet())
        assertEquals(mapOf(watch to false), plan.changesFrom(emptyMap()))
        assertEquals(mapOf(earphones to true), plan.changesFrom(mapOf(earphones to false, watch to false)))
    }

    @Test
    fun movingSomebodyToTheFrontKeepsTheRest() {
        val three = line.including(listOf(car))
        assertEquals(listOf(earphones, watch, car), three.order)
        assertEquals(CallRule.LEAVE_ALONE, three.ruleFor(car))
        assertEquals(listOf(car, earphones, watch), three.first(car).order)
        assertEquals(car, three.first(car).taker(both + car))
    }
}
