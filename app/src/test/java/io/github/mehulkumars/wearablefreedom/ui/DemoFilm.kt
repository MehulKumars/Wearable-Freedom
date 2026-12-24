package io.github.mehulkumars.wearablefreedom.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.inspector.WindowInspector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withTranslation
import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import io.github.mehulkumars.wearablefreedom.rules.Action
import io.github.mehulkumars.wearablefreedom.rules.CallLine
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.CallSound
import io.github.mehulkumars.wearablefreedom.rules.CallTurn
import io.github.mehulkumars.wearablefreedom.rules.Look
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Setup
import io.github.mehulkumars.wearablefreedom.rules.Shade
import io.github.mehulkumars.wearablefreedom.rules.Trigger
import io.github.mehulkumars.wearablefreedom.store.Entry
import io.github.mehulkumars.wearablefreedom.store.Mark
import org.junit.Rule as TestRule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos

private const val HEADSET = "AA:AA:AA:AA:AA:AA"
private const val WATCH = "BB:BB:BB:BB:BB:BB"
private const val CAR = "CC:CC:CC:CC:CC:CC"
private const val FRAME_MS = 32L

/** Films the real screens with made-up devices, one frame at a time, for the demo video. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h892dp-400dpi")
class DemoFilm {
    @get:TestRule
    val compose = createComposeRule()

    private var state by mutableStateOf(UiState())
    private val actions = Actions(
        setOrder = { order -> change { it.copy(setup = it.setup.copy(line = it.setup.line.copy(order = order))) } },
        setLook = { address, look -> change { it.copy(setup = it.setup.copy(looks = it.setup.looks + (address to look))) } },
        saveRule = { rule ->
            change { now ->
                val rules = now.setup.rules
                now.copy(setup = now.setup.copy(rules = if (rules.any { it.id == rule.id }) rules.map { if (it.id == rule.id) rule else it } else rules + rule))
            }
        },
        setShade = { shade -> change { it.copy(setup = it.setup.copy(shade = shade)) } },
    )

    /** What the view model does in the real app: everything on screen follows from the setup. */
    private fun change(connected: Set<String> = state.devices.filter { it.connected }.map { it.address }.toSet(), what: (UiState) -> UiState) {
        val new = what(state)
        val batteries = mapOf(HEADSET to 82, WATCH to 64, CAR to null)
        val devices = new.setup.line.order.map { address ->
            val look = new.setup.looks.getValue(address)
            DeviceView(
                address, look.seenAs, look, connected = address in connected,
                battery = batteries[address].takeIf { address in connected }, rule = new.setup.line.ruleFor(address), linked = true,
            )
        }
        state = new.copy(devices = devices, taker = new.setup.line.taker(connected))
    }

    private fun begin(order: List<String>, rules: List<Rule> = emptyList(), history: List<Entry> = emptyList(), connected: Set<String> = setOf(HEADSET, WATCH), tab: Tab = Tab.DEVICES, shade: Shade = Shade.LIGHT, headset: Int = 0) {
        val looks = mapOf(
            HEADSET to Look(seenAs = "Headset", colour = headset, kind = DeviceKind.EARPHONES),
            WATCH to Look(seenAs = "Watch", colour = 1, kind = DeviceKind.WATCH),
            CAR to Look(seenAs = "Car", colour = 2, kind = DeviceKind.CAR),
        )
        val line = CallLine(order, order.associateWith { CallRule.IN_LINE })
        change(connected) { UiState(loaded = true, way = Way.LINKED, setup = Setup(line, looks, rules, shade), history = history) }
        // The test phone thinks it is 1970, and History would not say "Today".
        SystemClock.setCurrentTimeMillis(Instant.now().toEpochMilli())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            AppTheme(state.setup.shade) {
                Column(Modifier.fillMaxSize()) {
                    // The strip where a phone shows the time. The video draws that itself.
                    Box(Modifier.fillMaxWidth().height(30.dp).background(MaterialTheme.colorScheme.background))
                    Box(Modifier.weight(1f)) { AppScreen(state, actions, tab) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
    }

    /** One clip: frames for ffmpeg, and a list of touches and moments for the edit. */
    private inner class Film(private val name: String) {
        private val folder = File("build/film").apply { mkdirs() }
        private var encoder: Process? = null
        private lateinit var bitmap: Bitmap
        private lateinit var bytes: ByteBuffer
        private var frames = 0
        private var clock = compose.mainClock.currentTime
        private var finger: Offset? = null
        private val notes = StringBuilder()

        fun mark(what: String) { notes.append("mark $frames $what\n") }

        private fun shoot() {
            clock += FRAME_MS
            val behind = clock - compose.mainClock.currentTime
            if (behind > 0) compose.mainClock.advanceTimeBy(behind)
            compose.waitForIdle()
            val windows = WindowInspector.getGlobalWindowViews()
            if (encoder == null) {
                bitmap = Bitmap.createBitmap(windows.first().width, windows.first().height, Bitmap.Config.ARGB_8888)
                bytes = ByteBuffer.allocate(bitmap.byteCount)
                encoder = ProcessBuilder(
                    "ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", "${bitmap.width}x${bitmap.height}", "-r", "30", "-i", "-",
                    "-c:v", "libx264", "-preset", "slow", "-crf", "13", "-pix_fmt", "yuv444p", "-g", "30", "$folder/$name.mp4",
                ).redirectErrorStream(true).redirectOutput(File(folder, "$name.log")).start()
            }
            val canvas = Canvas(bitmap)
            compose.runOnUiThread {
                for (window in windows) {
                    val place = IntArray(2).also(window::getLocationOnScreen)
                    canvas.withTranslation(place[0].toFloat(), place[1].toFloat()) { window.draw(this) }
                }
            }
            bytes.rewind()
            bitmap.copyPixelsToBuffer(bytes)
            encoder!!.outputStream.write(bytes.array())
            finger?.let { notes.append("touch $frames ${it.x.toInt()} ${it.y.toInt()}\n") }
            frames++
        }

        fun hold(count: Int) = repeat(count) { shoot() }

        /** The newest window is the one in front. */
        private fun front() = compose.onAllNodes(isRoot()).onLast()

        fun centre(node: SemanticsNodeInteraction): Offset = node.fetchSemanticsNode().boundsInWindow.center

        fun tap(at: Offset) {
            finger = at
            front().performTouchInput { down(at) }
            hold(5)
            front().performTouchInput { up() }
            finger = null
        }

        /** Slows down at both ends, as a hand does. */
        fun drag(from: Offset, to: Offset, count: Int, settle: Int = 6) {
            finger = from
            front().performTouchInput { down(from) }
            hold(7)
            for (i in 1..count) {
                val part = ((1 - cos(PI * i / count)) / 2).toFloat()
                val at = from + (to - from) * part
                finger = at
                front().performTouchInput { moveTo(at) }
                shoot()
            }
            hold(settle)
            front().performTouchInput { moveTo(to) }
            front().performTouchInput { up() }
            finger = null
        }

        fun end() {
            encoder!!.outputStream.close()
            check(encoder!!.waitFor() == 0) { File(folder, "$name.log").readText() }
            notes.append("frames $frames ${bitmap.width} ${bitmap.height}\n")
            File(folder, "$name.txt").writeText(notes.toString())
        }
    }

    private fun words(text: String) = compose.onAllNodes(hasText(text), useUnmergedTree = true).onLast()
    private fun described(text: String) = compose.onAllNodes(hasContentDescription(text), useUnmergedTree = true).onLast()
    private fun ui(what: () -> Unit) = compose.runOnUiThread(what)

    @Test
    fun order() = Film("order").run {
        begin(listOf(WATCH, HEADSET, CAR))
        hold(30)
        val from = centre(described("Move Headset"))
        val to = centre(described("Move Watch"))
        mark("drag")
        drag(from, Offset(from.x, to.y - 12f), 26)
        mark("dropped")
        hold(60)
        ui { change { it.copy(call = CallSound.OnDevice(HEADSET)) } }
        mark("call")
        hold(75)
        ui { change { it.copy(call = null, history = listOf(Entry(today(21, 42), Mark.CALL, "Moved a call to Headset", device = HEADSET))) } }
        mark("hung up")
        hold(26)
        ui { change(setOf(WATCH)) { it } }
        mark("left")
        hold(70)
        ui { change(setOf(HEADSET, WATCH)) { it } }
        mark("back")
        hold(45)
        end()
    }

    private val rules = listOf(
        Rule("car", Trigger.Connects(CAR), actions = listOf(Action.Calls(CAR, CallTurn.FIRST)), name = "Car first"),
        Rule("battery", Trigger.BatteryLow(WATCH, 15), actions = listOf(Action.Remind("Time to charge"))),
    )

    @Test
    fun rule() = Film("rule").run {
        begin(listOf(HEADSET, WATCH, CAR), rules, tab = Tab.RULES)
        hold(30)
        mark("starter")
        tap(centre(words("Quieter at night")))
        hold(80)
        mark("volume")
        tap(centre(words("Set music volume to 30%")))
        hold(22)
        val slider = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNode().boundsInWindow
        fun at(part: Float) = Offset(slider.left + 25f + (slider.width - 50f) * part, slider.center.y)
        mark("slide")
        drag(at(0.30f), at(0.167f), 26, settle = 4)
        hold(16)
        mark("add")
        tap(centre(words("Add something to do")))
        hold(34)
        mark("play")
        tap(centre(words("Play or pause music")))
        hold(40)
        val name = compose.onNode(hasSetTextAction())
        mark("name")
        tap(centre(name))
        hold(6)
        for (letter in "Quiet nights") {
            name.performTextInput(letter.toString())
            hold(2)
        }
        hold(16)
        mark("save")
        tap(centre(words("Save rule")))
        hold(70)
        end()
    }

    private fun today(hour: Int, minute: Int) =
        LocalDate.now().atTime(LocalTime.of(hour, minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun quiet() = Entry(today(21, 42), Mark.RULE, "Quiet nights", "Set music volume to 20% and play music\nDone in 0.2 seconds", HEADSET)

    @Test
    fun history() = Film("history").run {
        val old = listOf(
            Entry(today(19, 15), Mark.CALL, "Moved a call to Headset", device = HEADSET),
            Entry(today(18, 58), Mark.LEFT, "Car disconnected", device = CAR),
            Entry(today(18, 20), Mark.RULE, "Car first", "Car gets calls first", device = CAR),
            Entry(today(18, 20), Mark.CONNECTED, "Car connected", device = CAR),
        )
        begin(listOf(HEADSET, WATCH, CAR), rules, old, tab = Tab.HISTORY)
        hold(24)
        val came = listOf(Entry(today(21, 42), Mark.CONNECTED, "Headset connected", device = HEADSET)) + old
        ui { change { it.copy(history = came) } }
        mark("connected")
        hold(14)
        ui { change { it.copy(history = listOf(quiet()) + came) } }
        mark("rule")
        hold(90)
        end()
    }

    @Test
    fun look() = Film("look").run {
        begin(listOf(HEADSET, WATCH, CAR), rules, listOf(quiet()))
        hold(20)
        mark("open")
        tap(centre(words("Headset")))
        hold(24)
        // Scrolls down to the colours.
        mark("scroll")
        drag(Offset(515f, 1750f), Offset(515f, 560f), 28, settle = 5)
        hold(12)
        for (colour in listOf(5, 7, 4)) {
            mark("colour")
            tap(centre(described("Colour $colour")))
            hold(18)
        }
        mark("back")
        drag(Offset(515f, 560f), Offset(515f, 2050f), 20, settle = 4)
        tap(centre(described("Back")))
        hold(40)
        end()
    }

    @Test
    fun dark() = Film("dark").run {
        begin(listOf(HEADSET, WATCH, CAR), rules, listOf(quiet()), tab = Tab.SETTINGS, headset = 3)
        hold(16)
        mark("scroll")
        drag(Offset(515f, 1500f), Offset(515f, 1050f), 16, settle = 5)
        hold(6)
        mark("dark")
        tap(centre(words("Dark")))
        mark("is dark")
        hold(34)
        mark("devices")
        tap(centre(words("Devices")))
        hold(50)
        end()
    }
}
