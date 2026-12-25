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

    /** Plays the phone: does what the app asks, or gets stuck, and remembers every request. */
    private inner class Phone(var sound: CallSound, val delay: Long = 200, val stuck: (CallSound) -> Boolean = { false }) {
        val follower = CallFollower().apply { moment(0) }
        val requests = mutableListOf<Pair<Long, CallSound>>()
        var available = both
        var heard: Boolean? = null
        var line = this@CallLineTest.line
        var now = 0L
        private var lookAt: Long? = 0
        private var arrival: Pair<Long, CallSound>? = null
        private var pending: CallSound? = null

        fun change(to: CallSound) {
            sound = to
            look()
        }

        fun until(time: Long) {
            while (now < time) {
                now += 10
                arrival?.takeIf { it.first <= now }?.let {
                    arrival = null
                    pending = null
                    change(it.second)
                }
                if (lookAt?.let { it <= now } == true) look()
            }
        }

        private fun look() {
            val step = follower.next(now, sound, available, line, heard)
            lookAt = step.lookAgainIn?.let { now + it }
            val move = step.move ?: return
            requests += now to move
            // Android ignores a request for the place it is already moving to.
            if (move == pending) return
            pending = move
            arrival = if (stuck(move)) null else now + delay to move
        }
    }

    @Test
    fun theLineAppliesWhenTheCallStartsAndThenThePersonDecides() {
        val phone = Phone(on(watch))
        phone.until(5_000)
        assertEquals(on(earphones), phone.sound)
        assertEquals(1, phone.requests.size)
        // Much later somebody picks the watch in the phone app.
        phone.until(60_000)
        phone.change(on(watch))
        phone.until(80_000)
        assertEquals(on(watch), phone.sound)
        assertEquals(1, phone.requests.size)
    }

    @Test
    fun answeringIsANewMoment() {
        val phone = Phone(on(earphones))
        phone.until(20_000)
        phone.follower.moment(20_000)
        phone.change(on(watch))
        phone.until(25_000)
        assertEquals(on(earphones), phone.sound)
        assertEquals(1, phone.requests.size)
    }

    @Test
    fun aDeviceThatComesBackIsANewMoment() {
        val phone = Phone(on(watch))
        phone.available = setOf(watch)
        phone.until(90_000)
        assertEquals(emptyList<Any>(), phone.requests)
        phone.available = both
        phone.change(on(watch))
        phone.until(95_000)
        assertEquals(on(earphones), phone.sound)
    }

    @Test
    fun nothingIsAskedWhileAndroidPassesTheSoundAround() {
        val phone = Phone(on(watch))
        repeat(20) {
            phone.until(phone.now + 100)
            phone.change(if (it % 2 == 0) on(earphones) else on(watch))
        }
        assertEquals(emptyList<Any>(), phone.requests)
        phone.until(5_000)
        assertEquals(on(earphones), phone.sound)
        assertEquals(1, phone.requests.size)
    }

    @Test
    fun aSlowHeadsetIsNotAskedTwice() {
        val phone = Phone(on(watch), delay = 2_300)
        phone.until(10_000)
        assertEquals(on(earphones), phone.sound)
        assertEquals(1, phone.requests.size)
    }

    @Test
    fun aStuckMoveIsFreedByAStopAtThePhone() {
        var tries = 0
        val phone = Phone(on(watch), stuck = { it == on(earphones) && tries++ == 0 })
        phone.until(10_000)
        assertEquals(on(earphones), phone.sound)
        assertEquals(listOf(on(earphones), CallSound.OnPhone, on(earphones)), phone.requests.map { it.second })
    }

    @Test
    fun aSilentDeviceIsAskedAgain() {
        val phone = Phone(on(earphones))
        phone.heard = false
        phone.until(2_600)
        assertEquals(listOf(CallSound.OnPhone), phone.requests.map { it.second })
        phone.heard = true
        phone.until(60_000)
        assertEquals(on(earphones), phone.sound)
        assertEquals(listOf(CallSound.OnPhone, on(earphones)), phone.requests.map { it.second })
    }

    @Test
    fun aSilentDeviceIsAskedAgainEvenWhenTheStopAtThePhoneGetsStuck() {
        val phone = Phone(on(earphones), stuck = { it == CallSound.OnPhone })
        phone.heard = false
        phone.until(5_000)
        phone.heard = true
        phone.until(60_000)
        assertEquals(on(earphones), phone.sound)
        assertEquals(listOf(CallSound.OnPhone, on(earphones)), phone.requests.map { it.second })
    }

    @Test
    fun aDeviceThatPlaysTheCallIsLeftAlone() {
        val phone = Phone(on(earphones))
        phone.heard = true
        phone.until(60_000)
        assertEquals(emptyList<Any>(), phone.requests)
    }

    @Test
    fun aDeviceThatStaysSilentEndsOnThePhone() {
        val phone = Phone(on(earphones))
        phone.heard = false
        phone.until(120_000)
        assertEquals(CallSound.OnPhone, phone.sound)
        assertEquals(CallFollower.REQUESTS_PER_MOMENT, phone.requests.size)
    }

    @Test
    fun aCallThatNobodyHearsEndsOnThePhoneWhenTheEarphonesCannotBeReached() {
        val phone = Phone(on(watch), stuck = { it == on(earphones) })
        phone.heard = false
        phone.until(120_000)
        assertEquals(CallSound.OnPhone, phone.sound)
        assertEquals(CallSound.OnPhone, phone.requests.last().second)
    }

    @Test
    fun aWatchThatNeverTakesCallsHandsThemToThePhoneOnce() {
        val phone = Phone(on(watch))
        phone.available = setOf(watch)
        phone.line = quietWatch
        phone.until(60_000)
        assertEquals(CallSound.OnPhone, phone.sound)
        assertEquals(1, phone.requests.size)
    }

    @Test
    fun aStubbornDeviceIsNotFoughtForever() {
        val phone = Phone(on(watch), stuck = { true })
        phone.heard = true
        phone.until(120_000)
        // It plays on the watch, so it stays there.
        assertEquals(listOf(on(earphones), CallSound.OnPhone, on(earphones)), phone.requests.map { it.second })
    }

    @Test
    fun loudspeakerIsAChoice() {
        val phone = Phone(on(watch))
        phone.until(100)
        phone.change(CallSound.Elsewhere)
        phone.until(20_000)
        assertEquals(emptyList<Any>(), phone.requests)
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
