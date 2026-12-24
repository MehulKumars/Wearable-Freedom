package io.github.mehulkumars.wearablefreedom.rules

import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SetupFileTest {
    private val earphones = "AA:AA:AA:AA:AA:AA"
    private val watch = "BB:BB:BB:BB:BB:BB"

    private val everything = Setup(
        line = CallLine(listOf(earphones, watch), mapOf(earphones to CallRule.IN_LINE, watch to CallRule.NEVER)),
        looks = mapOf(
            earphones to Look("Mum’s earphones", "OnePlus Bullets", 3, DeviceKind.EARPHONES),
            watch to Look("", "Redmi Watch 5 Active", 1, DeviceKind.WATCH),
        ),
        rules = listOf(
            Trigger.Connects(ANY_DEVICE), Trigger.Leaves(watch), Trigger.BatteryLow(watch, 15), Trigger.CallRings,
            Trigger.CallAnswered, Trigger.CallEnds, Trigger.AtTime(1350, setOf(1, 7)),
        ).mapIndexed { i, trigger ->
            Rule(
                id = "rule$i",
                trigger = trigger,
                conditions = listOf(
                    Condition.DeviceIs(watch, connected = false), Condition.Between(1260, 420), Condition.OnDays(setOf(6)),
                    Condition.MusicIs(playing = true), Condition.PhoneIs(charging = false),
                ),
                actions = listOf(
                    Action.SetVolume(Sound.CALL, 70), Action.Music(play = false), Action.OpenApp("com.spotify.music", "Spotify"),
                    Action.Ringer(vibrate = true), Action.Remind("Charge it"), Action.Calls(watch, CallTurn.FIRST),
                    Action.Connect(earphones, connect = true),
                ),
                name = "“$i” \"quoted\"\n",
                on = i % 2 == 0,
            )
        },
        shade = Shade.DARK,
        phoneColours = true,
        keepHistory = false,
        noWatch = true,
    )

    @Test
    fun everythingComesBackAsItWas() {
        val read = SetupFile.read(SetupFile.write(everything))
        assertEquals(everything, read.setup)
        assertEquals(0, read.skipped)
        assertEquals(Setup(), SetupFile.read(SetupFile.write(Setup())).setup)
    }

    @Test
    fun otherFilesAreRefused() {
        val good = SetupFile.write(everything)
        for (bad in listOf("", "hello", "[]", "{}", good.replace("wearable-freedom", "other"), good.dropLast(20), "x".repeat(SetupFile.MAX_LENGTH + 1))) {
            assertThrows(UnreadableFile::class.java) { SetupFile.read(bad) }
        }
        assertThrows(UnreadableFile::class.java) { SetupFile.read(good.replace("\"$earphones\"", "\"../../etc\"")) }
    }

    @Test
    fun aRuleThatMakesNoSenseIsLeftOut() {
        val one = everything.copy(rules = everything.rules.take(2))
        val text = SetupFile.write(one)
        fun kept(from: String, to: String) = SetupFile.read(text.replaceFirst(from, to)).let { it.setup.rules.size to it.skipped }
        assertEquals(1 to 1, kept("\"percent\": 70", "\"percent\": 900"))
        assertEquals(1 to 1, kept("\"kind\": \"leaves\"", "\"kind\": \"explodes\""))
        assertEquals(1 to 1, kept("com.spotify.music", "/system/bin/sh"))
        // Two rules with the same name inside the file would confuse the list.
        assertEquals(1 to 0, kept("rule1", "rule0"))
    }

    @Test
    fun newDevicesGetTheirOwnColourAndAPlaceAtTheEnd() {
        val setup = Setup().including(
            listOf(
                Triple(earphones, "Bullets", DeviceKind.EARPHONES),
                Triple(watch, "Watch", DeviceKind.WATCH),
                Triple("CC:CC:CC:CC:CC:CC", "Other earphones", DeviceKind.EARPHONES),
            ),
        )
        assertEquals(3, setup.looks.values.map { it.colour }.toSet().size)
        assertEquals(listOf(earphones, watch, "CC:CC:CC:CC:CC:CC"), setup.line.order)
        assertEquals(setup, setup.including(listOf(Triple(watch, "Watch", DeviceKind.WATCH))))
    }

    @Test
    fun theFirstLinePutsEarphonesBeforeTheWatch() {
        val setup = Setup().including(listOf(Triple(watch, "Watch", DeviceKind.WATCH), Triple(earphones, "Bullets", DeviceKind.EARPHONES)))
        assertEquals(earphones, setup.withFirstLine().line.taker(setOf(earphones, watch)))
        val chosen = setup.copy(line = setup.line.with(watch, CallRule.NEVER))
        assertEquals(chosen, chosen.withFirstLine())
    }
}
