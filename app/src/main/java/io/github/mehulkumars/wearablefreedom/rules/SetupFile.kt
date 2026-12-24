package io.github.mehulkumars.wearablefreedom.rules

import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The file is not one of this app's, or is damaged. */
class UnreadableFile(cause: Throwable? = null) : Exception(cause)

/** @property skipped rules that this version of the app does not understand */
class ReadSetup(val setup: Setup, val skipped: Int)

/**
 * Turns the owner's choices into text and back.
 *
 * A backup can come from anywhere, so reading accepts only what the app itself could have written:
 * known kinds of rules, real Bluetooth addresses, percentages up to 100, and limited lengths.
 */
object SetupFile {
    const val MAX_LENGTH = 512 * 1024
    private const val VERSION = 1
    private const val APP = "wearable-freedom"
    private const val MAX_RULES = 200
    private const val MAX_PARTS = 20
    private const val MAX_TEXT = 200
    private val ADDRESS = Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")
    private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

    fun write(setup: Setup): String = JSONObject()
        .put("app", APP)
        .put("version", VERSION)
        .put("devices", JSONArray(setup.line.including(setup.looks.keys).order.map { address ->
            val look = setup.looks[address] ?: Look()
            JSONObject()
                .put("address", address)
                .put("name", look.name)
                .put("seenAs", look.seenAs)
                .put("colour", look.colour)
                .put("kind", look.kind.name)
                .put("calls", setup.line.ruleFor(address).name)
        }))
        .put("rules", JSONArray(setup.rules.map(::write)))
        .put("shade", setup.shade.name)
        .put("phoneColours", setup.phoneColours)
        .put("keepHistory", setup.keepHistory)
        .put("noWatch", setup.noWatch)
        .toString(1)

    fun read(text: String): ReadSetup {
        if (text.length > MAX_LENGTH) throw UnreadableFile()
        try {
            val file = JSONObject(text)
            if (file.getString("app") != APP || file.getInt("version") < 1) throw UnreadableFile()
            val order = mutableListOf<String>()
            val calls = mutableMapOf<String, CallRule>()
            val looks = mutableMapOf<String, Look>()
            for (device in file.getJSONArray("devices").objects(MAX_RULES)) {
                val address = device.address("address")
                if (address in order) continue
                order += address
                calls[address] = device.choice<CallRule>("calls")
                looks[address] = Look(
                    name = device.text("name"),
                    seenAs = device.text("seenAs"),
                    colour = device.number("colour", 0 until COLOURS),
                    kind = device.choice<DeviceKind>("kind"),
                )
            }
            val rules = mutableListOf<Rule>()
            var skipped = 0
            for (rule in file.getJSONArray("rules").objects(MAX_RULES)) {
                try {
                    val read = readRule(rule)
                    if (rules.none { it.id == read.id }) rules += read
                } catch (_: JSONException) {
                    skipped++
                }
            }
            val setup = Setup(
                line = CallLine(order, calls),
                looks = looks,
                rules = rules,
                shade = file.choice<Shade>("shade"),
                phoneColours = file.optBoolean("phoneColours"),
                keepHistory = file.optBoolean("keepHistory", true),
                noWatch = file.optBoolean("noWatch"),
            )
            return ReadSetup(setup, skipped)
        } catch (e: JSONException) {
            throw UnreadableFile(e)
        }
    }

    /** One rule by itself, for an editor that Android closes and opens again. */
    fun writeRule(rule: Rule): String = write(rule).toString()

    fun readRule(text: String): Rule? = try {
        readRule(JSONObject(text), finished = false)
    } catch (_: JSONException) {
        null
    }

    private fun write(rule: Rule) = JSONObject()
        .put("id", rule.id)
        .put("name", rule.name)
        .put("on", rule.on)
        .put("when", write(rule.trigger))
        .put("onlyIf", JSONArray(rule.conditions.map(::write)))
        .put("then", JSONArray(rule.actions.map(::write)))

    private fun readRule(json: JSONObject, finished: Boolean = true): Rule {
        val actions = json.getJSONArray("then").objects(MAX_PARTS).map(::readAction)
        if (actions.isEmpty() && finished) throw JSONException("a rule that does nothing")
        return Rule(
            id = json.getString("id").also { if (it.isEmpty() || it.length > 64) throw JSONException("id") },
            name = json.text("name"),
            on = json.getBoolean("on"),
            trigger = readTrigger(json.getJSONObject("when")),
            conditions = json.getJSONArray("onlyIf").objects(MAX_PARTS).map(::readCondition),
            actions = actions,
        )
    }

    private fun write(trigger: Trigger): JSONObject = when (trigger) {
        is Trigger.Connects -> kind("connects").put("device", trigger.device)
        is Trigger.Leaves -> kind("leaves").put("device", trigger.device)
        is Trigger.BatteryLow -> kind("batteryLow").put("device", trigger.device).put("percent", trigger.percent)
        Trigger.CallRings -> kind("callRings")
        Trigger.CallAnswered -> kind("callAnswered")
        Trigger.CallEnds -> kind("callEnds")
        is Trigger.AtTime -> kind("atTime").put("minute", trigger.minute).put("days", JSONArray(trigger.days.sorted()))
    }

    private fun readTrigger(json: JSONObject): Trigger = when (val kind = json.getString("kind")) {
        "connects" -> Trigger.Connects(json.address("device", orAny = true))
        "leaves" -> Trigger.Leaves(json.address("device", orAny = true))
        "batteryLow" -> Trigger.BatteryLow(json.address("device", orAny = true), json.number("percent", 1..100))
        "callRings" -> Trigger.CallRings
        "callAnswered" -> Trigger.CallAnswered
        "callEnds" -> Trigger.CallEnds
        "atTime" -> Trigger.AtTime(json.minute("minute"), json.days())
        else -> throw JSONException(kind)
    }

    private fun write(condition: Condition): JSONObject = when (condition) {
        is Condition.DeviceIs -> kind("deviceIs").put("device", condition.device).put("connected", condition.connected)
        is Condition.Between -> kind("between").put("from", condition.from).put("to", condition.to)
        is Condition.OnDays -> kind("onDays").put("days", JSONArray(condition.days.sorted()))
        is Condition.MusicIs -> kind("musicIs").put("playing", condition.playing)
        is Condition.PhoneIs -> kind("phoneIs").put("charging", condition.charging)
    }

    private fun readCondition(json: JSONObject): Condition = when (val kind = json.getString("kind")) {
        "deviceIs" -> Condition.DeviceIs(json.address("device", orAny = true), json.getBoolean("connected"))
        "between" -> Condition.Between(json.minute("from"), json.minute("to"))
        "onDays" -> Condition.OnDays(json.days())
        "musicIs" -> Condition.MusicIs(json.getBoolean("playing"))
        "phoneIs" -> Condition.PhoneIs(json.getBoolean("charging"))
        else -> throw JSONException(kind)
    }

    private fun write(action: Action): JSONObject = when (action) {
        is Action.SetVolume -> kind("setVolume").put("sound", action.sound.name).put("percent", action.percent)
        is Action.Music -> kind("music").put("play", action.play)
        is Action.OpenApp -> kind("openApp").put("app", action.app).put("label", action.label)
        is Action.Ringer -> kind("ringer").put("vibrate", action.vibrate)
        is Action.Remind -> kind("remind").put("text", action.text)
        is Action.Calls -> kind("calls").put("device", action.device).put("turn", action.turn.name)
        is Action.Connect -> kind("connect").put("device", action.device).put("connect", action.connect)
    }

    private fun readAction(json: JSONObject): Action = when (val kind = json.getString("kind")) {
        "setVolume" -> Action.SetVolume(json.choice<Sound>("sound"), json.number("percent", 0..100))
        "music" -> Action.Music(json.getBoolean("play"))
        "openApp" -> Action.OpenApp(
            app = json.getString("app").also { if (!PACKAGE.matches(it)) throw JSONException("app") },
            label = json.text("label"),
        )
        "ringer" -> Action.Ringer(json.getBoolean("vibrate"))
        "remind" -> Action.Remind(json.text("text"))
        "calls" -> Action.Calls(json.address("device"), json.choice<CallTurn>("turn"))
        "connect" -> Action.Connect(json.address("device"), json.getBoolean("connect"))
        else -> throw JSONException(kind)
    }

    private fun kind(name: String) = JSONObject().put("kind", name)

    private fun JSONArray.objects(most: Int): List<JSONObject> {
        if (length() > most) throw JSONException("too long")
        return List(length()) { getJSONObject(it) }
    }

    private fun JSONObject.text(name: String) =
        optString(name).also { if (it.length > MAX_TEXT) throw JSONException(name) }

    private fun JSONObject.address(name: String, orAny: Boolean = false) = getString(name).also {
        if (!ADDRESS.matches(it) && !(orAny && it == ANY_DEVICE)) throw JSONException(name)
    }

    private fun JSONObject.number(name: String, allowed: IntRange) =
        getInt(name).also { if (it !in allowed) throw JSONException(name) }

    private fun JSONObject.minute(name: String) = number(name, 0 until 24 * 60)

    private fun JSONObject.days(): Set<Int> {
        val days = getJSONArray("days")
        if (days.length() !in 1..7) throw JSONException("days")
        return List(days.length()) { days.getInt(it).also { day -> if (day !in 1..7) throw JSONException("days") } }.toSet()
    }

    private inline fun <reified T : Enum<T>> JSONObject.choice(name: String): T {
        val wanted = getString(name)
        return enumValues<T>().find { it.name == wanted } ?: throw JSONException(name)
    }
}
