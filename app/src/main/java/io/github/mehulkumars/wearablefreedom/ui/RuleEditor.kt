package io.github.mehulkumars.wearablefreedom.ui

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.auto.RuleText
import io.github.mehulkumars.wearablefreedom.rules.ANY_DEVICE
import io.github.mehulkumars.wearablefreedom.rules.Action
import io.github.mehulkumars.wearablefreedom.rules.CallTurn
import io.github.mehulkumars.wearablefreedom.rules.Condition
import io.github.mehulkumars.wearablefreedom.rules.EVERY_DAY
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Setup
import io.github.mehulkumars.wearablefreedom.rules.Sound
import io.github.mehulkumars.wearablefreedom.rules.Trigger
import io.github.mehulkumars.wearablefreedom.rules.lasts
import io.github.mehulkumars.wearablefreedom.rules.overruledBy
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.TextStyle
import kotlin.math.roundToInt

/** Which part of the rule is open for changes. */
private const val TRIGGER = "when"
private fun conditionKey(i: Int) = "if$i"
private fun actionKey(i: Int) = "then$i"

/** A rule as a line of parts to tap: when, only if, then. */
@Composable
fun RuleEditor(rule: Rule, state: UiState, actions: Actions, onChange: (Rule) -> Unit, onClose: () -> Unit) {
    val setup = state.setup
    val text = rememberRuleText(setup.looks)
    val saved = setup.rules.any { it.id == rule.id }
    var open by rememberSaveable { mutableStateOf<String?>(if (saved || rule.actions.isNotEmpty()) null else TRIGGER) }
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    val line = signOf(rule.trigger, setup).colour

    fun show(part: String) { open = if (open == part) null else part }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier
                .weight(1f)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 28.dp),
        ) {
            BackRow(onClose) {
                if (saved) IconButton({ actions.deleteRule(rule.id); onClose() }) {
                    Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete_rule))
                }
            }
            NameField(rule, onChange)
            Spacer(Modifier.height(20.dp))
            Column(
                Modifier.fillMaxWidth().drawBehind {
                    val fromEdge = (EDGE + 20.dp).toPx()
                    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - fromEdge else fromEdge
                    drawLine(line, Offset(x, 30.dp.toPx()), Offset(x, size.height - 30.dp.toPx()), 6.dp.toPx(), StrokeCap.Round)
                },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Label(R.string.part_when)
                Part(
                    signOf(rule.trigger, setup), text.capital(plain(text.trigger(rule.trigger))),
                    open == TRIGGER, { show(TRIGGER) }, onSwap = { adding = TRIGGER }, onRemove = null,
                ) { TriggerControls(rule.trigger, state, text) { onChange(rule.copy(trigger = it).tidy()) } }

                Label(R.string.part_only_if)
                rule.conditions.forEachIndexed { i, condition ->
                    fun put(new: Condition?) = onChange(rule.copy(conditions = rule.conditions.with(i, new)))
                    Part(
                        signOf(condition), text.capital(plain(text.condition(condition))),
                        open == conditionKey(i), { show(conditionKey(i)) }, onRemove = { open = null; put(null) },
                    ) { ConditionControls(condition, state, text, ::put) }
                }
                Add(R.string.add_condition) { adding = conditionKey(0) }

                Label(R.string.part_then)
                rule.actions.forEachIndexed { i, action ->
                    fun put(new: Action?) = onChange(rule.copy(actions = rule.actions.with(i, new)))
                    Part(
                        signOf(action, setup), text.capital(plain(text.action(action))),
                        open == actionKey(i), { show(actionKey(i)) }, onRemove = { open = null; put(null) },
                    ) { ActionControls(action, rule, state, ::put) }
                }
                Add(R.string.add_action) { adding = actionKey(0) }
            }
            Notes(rule, state, actions, text)
        }
        Surface(color = LocalBoard.current.sheet) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = EDGE, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val ready = rule.actions.isNotEmpty()
                QuietButton(stringResource(R.string.try_rule), { actions.tryRule(rule) }, Modifier.weight(1f), enabled = ready && rule.actions.any { it !is Action.Calls })
                MainButton(stringResource(R.string.save_rule), { actions.saveRule(rule); onClose() }, Modifier.weight(1.4f), enabled = ready)
            }
        }
    }

    val part = adding ?: return
    when {
        part == TRIGGER -> Kinds(R.string.part_when, triggerKinds(setup), onClose = { adding = null }) {
            onChange(rule.copy(trigger = it).tidy())
            open = TRIGGER
        }

        part.startsWith("if") -> Kinds(R.string.part_only_if, conditionKinds(setup), onClose = { adding = null }) {
            onChange(rule.copy(conditions = rule.conditions + it))
            open = conditionKey(rule.conditions.size)
        }

        else -> Kinds(R.string.part_then, actionKinds(rule, setup), onClose = { adding = null }) {
            onChange(rule.copy(actions = rule.actions + it))
            open = actionKey(rule.actions.size)
        }
    }
}

private fun <T> List<T>.with(i: Int, new: T?): List<T> =
    toMutableList().apply { if (new == null) removeAt(i) else set(i, new) }

/** Only a rule about a device that comes or goes can hold on to calls. */
private fun Rule.tidy() = if (trigger.lasts) this else copy(actions = actions.filter { it !is Action.Calls })

@Composable
private fun NameField(rule: Rule, onChange: (Rule) -> Unit) {
    val style = MaterialTheme.typography.headlineMedium.copy(color = MaterialTheme.colorScheme.onBackground)
    val label = stringResource(R.string.rule_name)
    BasicTextField(
        rule.name,
        { onChange(rule.copy(name = it.take(60).replace("\n", ""))) },
        Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 8.dp).semantics { contentDescription = label },
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        decorationBox = { field ->
            Box {
                if (rule.name.isEmpty()) Text(label, style = style, color = MaterialTheme.colorScheme.outline)
                field()
            }
        },
    )
}

/** Where the parts begin, measured from the edge of the screen. The line runs to their left. */
private val PARTS_AT = EDGE + 40.dp + 12.dp

@Composable
private fun Label(@StringRes text: Int) = Text(
    stringResource(text),
    Modifier.padding(start = PARTS_AT, top = 14.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Add(@StringRes text: Int, onClick: () -> Unit) =
    QuietButton(stringResource(text), onClick, Modifier.padding(start = PARTS_AT - 4.dp), icon = R.drawable.ic_add)

@Composable
private fun Part(
    sign: Sign,
    words: String,
    open: Boolean,
    onOpen: () -> Unit,
    onSwap: (() -> Unit)? = null,
    onRemove: (() -> Unit)?,
    controls: @Composable () -> Unit,
) {
    Row(Modifier.padding(start = EDGE, end = EDGE)) {
        Node(sign.icon, sign.colour, Modifier.padding(top = 8.dp))
        Spacer(Modifier.width(12.dp))
        Sheet(shape = SocketShape) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onOpen).defaultMinSize(minHeight = 56.dp).padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { Text(words, style = MaterialTheme.typography.bodyLarge) }
            if (open) {
                Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    controls()
                    Row(Modifier.padding(start = 0.dp)) {
                        if (onSwap != null) QuietButton(stringResource(R.string.something_else), onSwap)
                        if (onRemove != null) QuietButton(stringResource(R.string.remove), onRemove)
                    }
                }
            }
        }
    }
}

/** What the owner should know about this rule before relying on it. */
@Composable
private fun Notes(rule: Rule, state: UiState, actions: Actions, text: RuleText) {
    val overruled = remember(rule, state.setup.rules) {
        overruledBy(rule, state.setup.rules.map { if (it.id == rule.id) rule else it })
    }
    val aboutCalls = rule.trigger == Trigger.CallRings || rule.trigger == Trigger.CallAnswered || rule.trigger == Trigger.CallEnds
    val connects = rule.actions.any { it is Action.Connect }
    Column(Modifier.padding(start = EDGE, end = EDGE, top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (rule.actions.any { it is Action.Calls }) Quiet(stringResource(R.string.note_lasts))
        if (rule.trigger is Trigger.AtTime) Quiet(stringResource(R.string.note_time))
        if (aboutCalls && state.way != Way.LINKED) Notice(stringResource(R.string.note_link_title), stringResource(R.string.note_link_text))
        if (connects && state.shizuku != ShizukuState.READY) Notice(stringResource(R.string.note_connect_title), stringResource(R.string.note_connect_text))
        if (overruled != null) Notice(
            title = stringResource(R.string.overruled_title),
            text = stringResource(R.string.overruled, plain(text.title(overruled))),
            button = stringResource(R.string.last_word),
            onClick = { actions.lastWord(rule.id) },
        )
    }
}

/** One kind of part to choose from. */
private class Kind<T>(@param:DrawableRes val icon: Int, @param:StringRes val name: Int, val part: T)

private fun triggerKinds(setup: Setup): List<Kind<Trigger>> {
    val device = setup.line.order.firstOrNull() ?: ANY_DEVICE
    return listOf(
        Kind(R.drawable.ic_link, R.string.kind_connects, Trigger.Connects(device)),
        Kind(R.drawable.ic_unlink, R.string.kind_leaves, Trigger.Leaves(device)),
        Kind(R.drawable.ic_battery, R.string.kind_battery, Trigger.BatteryLow(device, 20)),
        Kind(R.drawable.ic_history, R.string.kind_time, Trigger.AtTime(22 * 60, EVERY_DAY)),
        Kind(R.drawable.ic_call, R.string.kind_rings, Trigger.CallRings),
        Kind(R.drawable.ic_call, R.string.kind_answered, Trigger.CallAnswered),
        Kind(R.drawable.ic_call_end, R.string.kind_ends, Trigger.CallEnds),
    )
}

private fun conditionKinds(setup: Setup): List<Kind<Condition>> {
    val device = setup.line.order.firstOrNull() ?: ANY_DEVICE
    return listOf(
        Kind(R.drawable.ic_moon, R.string.kind_between, Condition.Between(21 * 60, 7 * 60)),
        Kind(R.drawable.ic_days, R.string.kind_days, Condition.OnDays((1..5).toSet())),
        Kind(R.drawable.ic_link, R.string.kind_device, Condition.DeviceIs(device, connected = true)),
        Kind(R.drawable.ic_music, R.string.kind_music, Condition.MusicIs(playing = true)),
        Kind(R.drawable.ic_charge, R.string.kind_charging, Condition.PhoneIs(charging = true)),
    )
}

private fun actionKinds(rule: Rule, setup: Setup): List<Kind<Action>> {
    val device = setup.line.order.firstOrNull().orEmpty()
    return buildList {
        add(Kind(R.drawable.ic_volume, R.string.kind_volume, Action.SetVolume(Sound.MUSIC, 50)))
        add(Kind(R.drawable.ic_play, R.string.kind_play, Action.Music(play = true)))
        if (rule.trigger.lasts && device.isNotEmpty()) add(Kind(R.drawable.ic_call, R.string.kind_calls, Action.Calls(device, CallTurn.FIRST)))
        add(Kind(R.drawable.ic_app, R.string.kind_app, Action.OpenApp("", "")))
        add(Kind(R.drawable.ic_vibrate, R.string.kind_ringer, Action.Ringer(vibrate = true)))
        add(Kind(R.drawable.ic_note, R.string.kind_remind, Action.Remind("")))
        if (device.isNotEmpty()) add(Kind(R.drawable.ic_link, R.string.kind_connect, Action.Connect(device, connect = true)))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Kinds(@StringRes title: Int, kinds: List<Kind<T>>, onClose: () -> Unit, onChoose: (T) -> Unit) {
    // Without an app there is nothing to open, so that kind asks for one first.
    var choosingApp by rememberSaveable { mutableStateOf(false) }
    if (choosingApp) {
        @Suppress("UNCHECKED_CAST")
        return Apps(onClose) { onChoose(it as T); onClose() }
    }
    ModalBottomSheet(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Heading(stringResource(title), Modifier.padding(horizontal = EDGE, vertical = 8.dp))
            for (kind in kinds) LinkRow(kind.icon, stringResource(kind.name)) {
                if (kind.part is Action.OpenApp) {
                    choosingApp = true
                } else {
                    onChoose(kind.part)
                    onClose()
                }
            }
        }
    }
}

private suspend fun installedApps(context: Context): List<Action.OpenApp> = withContext(Dispatchers.IO) {
    val packages = context.packageManager
    packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .filter { it.activityInfo.packageName != context.packageName }
        .map { Action.OpenApp(it.activityInfo.packageName, it.loadLabel(packages).toString().take(60)) }
        .distinctBy { it.app }
        .sortedBy { it.label.lowercase() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Apps(onClose: () -> Unit, onChoose: (Action.OpenApp) -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<Action.OpenApp>?>(null) { value = installedApps(context) }
    ModalBottomSheet(onClose) {
        LazyColumn {
            item { Heading(stringResource(R.string.choose_app), Modifier.padding(horizontal = EDGE, vertical = 8.dp)) }
            if (apps == null) item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() } }
            items(apps.orEmpty(), key = { it.app }) { app ->
                Row(
                    Modifier.fillMaxWidth().clickable { onChoose(app) }.defaultMinSize(minHeight = 52.dp).padding(horizontal = EDGE, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text(app.label, style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }
}

@Composable
private fun TriggerControls(trigger: Trigger, state: UiState, text: RuleText, onChange: (Trigger) -> Unit) {
    when (trigger) {
        is Trigger.Connects -> Devices(trigger.device, state, any = true) { onChange(Trigger.Connects(it)) }
        is Trigger.Leaves -> Devices(trigger.device, state, any = true) { onChange(Trigger.Leaves(it)) }
        is Trigger.BatteryLow -> {
            Devices(trigger.device, state, any = true) { onChange(trigger.copy(device = it)) }
            Percent(trigger.percent, 5..95) { onChange(trigger.copy(percent = it)) }
        }

        is Trigger.AtTime -> {
            Time(trigger.minute, text) { onChange(trigger.copy(minute = it)) }
            Days(trigger.days, text) { onChange(trigger.copy(days = it)) }
        }

        Trigger.CallRings, Trigger.CallAnswered, Trigger.CallEnds -> Unit
    }
}

@Composable
private fun ConditionControls(condition: Condition, state: UiState, text: RuleText, onChange: (Condition) -> Unit) {
    when (condition) {
        is Condition.DeviceIs -> {
            Devices(condition.device, state, any = true) { onChange(condition.copy(device = it)) }
            Either(condition.connected, R.string.is_connected, R.string.is_away) { onChange(condition.copy(connected = it)) }
        }

        is Condition.Between -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Time(condition.from, text) { onChange(condition.copy(from = it)) }
            Text(stringResource(R.string.until), style = MaterialTheme.typography.bodyMedium)
            Time(condition.to, text) { onChange(condition.copy(to = it)) }
        }

        is Condition.OnDays -> Days(condition.days, text) { onChange(condition.copy(days = it)) }
        is Condition.MusicIs -> Either(condition.playing, R.string.is_playing, R.string.is_silent) { onChange(condition.copy(playing = it)) }
        is Condition.PhoneIs -> Either(condition.charging, R.string.is_charging, R.string.is_not_charging) { onChange(condition.copy(charging = it)) }
    }
}

@Composable
private fun ActionControls(action: Action, rule: Rule, state: UiState, onChange: (Action) -> Unit) {
    when (action) {
        is Action.SetVolume -> {
            Percent(action.percent, 0..100) { onChange(action.copy(percent = it)) }
            Choices(Sound.entries, action.sound, { onChange(action.copy(sound = it)) }) {
                Text(
                    stringResource(
                        when (it) {
                            Sound.MUSIC -> R.string.sound_music
                            Sound.CALL -> R.string.sound_call
                            Sound.RING -> R.string.sound_ring
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        is Action.Music -> Either(action.play, R.string.play, R.string.pause) { onChange(action.copy(play = it)) }
        is Action.OpenApp -> {
            var choosing by remember { mutableStateOf(false) }
            QuietButton(stringResource(R.string.other_app), { choosing = true })
            if (choosing) Apps({ choosing = false }) { choosing = false; onChange(it) }
        }

        is Action.Ringer -> Either(action.vibrate, R.string.vibrate, R.string.ring) { onChange(action.copy(vibrate = it)) }
        is Action.Remind -> OutlinedTextField(
            action.text,
            { onChange(action.copy(text = it.take(120))) },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.remind_text)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )

        is Action.Calls -> {
            Devices(action.device, state, any = false) { onChange(action.copy(device = it)) }
            Either(action.turn == CallTurn.FIRST, R.string.turn_first, R.string.turn_never) {
                onChange(action.copy(turn = if (it) CallTurn.FIRST else CallTurn.NEVER))
            }
        }

        is Action.Connect -> {
            Devices(action.device, state, any = false) { onChange(action.copy(device = it)) }
            Either(action.connect, R.string.connect, R.string.disconnect) { onChange(action.copy(connect = it)) }
        }
    }
}

@Composable
private fun Devices(chosen: String, state: UiState, any: Boolean, onChoose: (String) -> Unit) {
    // A rule may name a device that is not paired any more. It stays visible until it is changed.
    val listed = state.devices.map { it.address }
    val options = (if (chosen == ANY_DEVICE || chosen in listed || chosen.isEmpty()) listed else listed + chosen) + (if (any) listOf(ANY_DEVICE) else emptyList())
    Choices(options, chosen, onChoose) { address ->
        val look = state.setup.looks[address]
        if (look != null) {
            Node(iconOf(look.kind), wire(look.colour), size = 26.dp)
            Spacer(Modifier.width(8.dp))
        }
        val name = state.devices.find { it.address == address }?.name ?: look?.seenAs
        Text(if (address == ANY_DEVICE) stringResource(R.string.any) else name ?: address, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Either(first: Boolean, @StringRes yes: Int, @StringRes no: Int, onChoose: (Boolean) -> Unit) =
    Choices(listOf(true, false), first, onChoose) { Text(stringResource(if (it) yes else no), style = MaterialTheme.typography.labelLarge) }

@Composable
private fun Percent(percent: Int, allowed: IntRange, onChange: (Int) -> Unit) {
    // Follows the finger by itself, and tells the rule in steps of five.
    var place by remember(percent) { mutableFloatStateOf(percent.toFloat()) }
    Slider(
        place,
        onValueChange = { place = it },
        valueRange = allowed.first.toFloat()..allowed.last.toFloat(),
        onValueChangeFinished = { onChange(((place / 5).roundToInt() * 5).coerceIn(allowed)) },
    )
}

@Composable
private fun Days(days: Set<Int>, text: RuleText, onChange: (Set<Int>) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (day in 1..7) {
            val on = day in days
            val name = text.day(day, TextStyle.FULL)
            Surface(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .toggleable(on, role = Role.Checkbox) {
                        // A rule for no day at all would never run.
                        val new = if (on) days - day else days + day
                        if (new.isNotEmpty()) onChange(new)
                    }
                    .semantics { contentDescription = name },
                shape = CircleShape,
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            ) {
                Box(contentAlignment = Alignment.Center) { Text(text.day(day, TextStyle.NARROW), style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Time(minute: Int, text: RuleText, onChange: (Int) -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Surface(
        onClick = { asking = true },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) { Text(text.time(minute), Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.labelLarge) }
    if (!asking) return
    val picker = rememberTimePickerState(minute / 60, minute % 60, DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = { asking = false },
        text = { Box(Modifier.fillMaxWidth(), Alignment.Center) { TimePicker(picker) } },
        confirmButton = {
            QuietButton(stringResource(R.string.done), {
                asking = false
                onChange(picker.hour * 60 + picker.minute)
            })
        },
        dismissButton = { QuietButton(stringResource(R.string.cancel), { asking = false }) },
    )
}
