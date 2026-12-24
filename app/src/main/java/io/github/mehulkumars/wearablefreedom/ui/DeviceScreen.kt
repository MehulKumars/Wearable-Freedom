package io.github.mehulkumars.wearablefreedom.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Trigger
import io.github.mehulkumars.wearablefreedom.rules.devices
import java.util.UUID

/** Everything about one device. */
@Composable
fun DeviceScreen(device: DeviceView, state: UiState, actions: Actions, onBack: () -> Unit, edit: (Rule) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column {
            BackRow(onBack)
            Row(Modifier.padding(horizontal = EDGE, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Node(iconOf(device.kind), wire(device.look.colour), size = 68.dp, hollow = !device.connected)
                Spacer(Modifier.width(18.dp))
                Column {
                    Text(device.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Quiet(
                        when {
                            !device.connected -> standing(device.copy(byHand = null, decidedBy = null), state)
                            device.battery != null -> stringResource(R.string.connected_battery, device.battery)
                            else -> stringResource(R.string.connected)
                        },
                    )
                }
            }
        }
        Buttons(device, actions)
        Calls(device, state, actions)
        Rules(device, state, actions, edit)
        LookOf(device, actions)
        if (state.canWake) Awake(device, actions)
    }
}

@Composable
private fun Buttons(device: DeviceView, actions: Actions) {
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(device.address) { onDispose { actions.playSound(null) } }
    Column(Modifier.padding(horizontal = EDGE), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!device.connected) {
            MainButton(stringResource(R.string.connect), { actions.connect(device.address, true) }, Modifier.fillMaxWidth())
            return@Column
        }
        Sheet {
            LinkRow(
                R.drawable.ic_volume,
                stringResource(if (playing) R.string.find_stop else R.string.find),
                stringResource(R.string.find_text),
            ) {
                playing = !playing
                actions.playSound(device.address.takeIf { playing })
            }
            LinkRow(R.drawable.ic_unlink, stringResource(R.string.disconnect), stringResource(R.string.disconnect_text)) {
                actions.connect(device.address, false)
            }
        }
    }
}

@Composable
private fun Calls(device: DeviceView, state: UiState, actions: Actions) = Section(R.string.section_calls) {
    if (!device.takesCalls) return@Section Text(
        stringResource(R.string.calls_impossible),
        Modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
    val own = state.setup.line.ruleFor(device.address)
    Sheet(Modifier.selectableGroup()) {
        for (rule in CallRule.entries) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(rule == own, role = Role.RadioButton) { actions.setCalls(device.address, rule) }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                RadioButton(rule == own, onClick = null)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(stringResource(nameOf(rule)), style = MaterialTheme.typography.bodyLarge)
                    Quiet(stringResource(meaningOf(rule, state.way)), Modifier.padding(top = 2.dp))
                }
            }
        }
    }
    if (device.decidedBy != null) {
        val text = rememberRuleText(state.setup.looks)
        Notice(
            stringResource(if (device.rule == CallRule.NEVER) R.string.decided_never else R.string.decided_first),
            stringResource(R.string.decided_text, plain(text.title(device.decidedBy))),
        )
    }
    if (device.byHand != null) Notice(
        title = stringResource(R.string.by_hand_title),
        text = stringResource(if (device.byHand) R.string.by_hand_on else R.string.by_hand_off),
        button = stringResource(R.string.open_bluetooth),
        onClick = actions.openBluetooth,
        other = stringResource(R.string.by_hand_done),
        onOther = { actions.doneByHand(device.address, device.byHand) },
    )
}

@Composable
private fun Rules(device: DeviceView, state: UiState, actions: Actions, edit: (Rule) -> Unit) = Section(R.string.section_rules) {
    val rules = state.setup.rules.filter { device.address in it.devices }
    Sheet {
        for (rule in rules) RuleRow(rule, state, Modifier.padding(horizontal = 20.dp), onOpen = { edit(rule) }, onSwitch = { actions.saveRule(rule.copy(on = it)) })
        LinkRow(R.drawable.ic_add, stringResource(R.string.new_rule_for, device.name)) {
            edit(Rule(UUID.randomUUID().toString(), Trigger.Connects(device.address)))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookOf(device: DeviceView, actions: Actions) = Section(R.string.section_look) {
    val focus = LocalFocusManager.current
    var name by rememberSaveable(device.address) { mutableStateOf(device.name) }
    val keep = {
        val wanted = name.trim().take(60)
        // An empty field, or the device's own name, means that the owner has no name for it.
        actions.setLook(device.address, device.look.copy(name = if (wanted == device.look.seenAs) "" else wanted))
        if (wanted.isEmpty()) name = device.look.seenAs
    }
    var typing by remember { mutableStateOf(false) }
    OutlinedTextField(
        name,
        onValueChange = { name = it },
        Modifier.fillMaxWidth().onFocusChanged {
            if (typing && !it.isFocused) keep()
            typing = it.isFocused
        },
        label = { Text(stringResource(R.string.name)) },
        singleLine = true,
        shape = SocketShape,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
    val colours = stringResource(R.string.colour)
    FlowRow(
        Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LocalBoard.current.wires.forEachIndexed { i, colour ->
            val chosen = i == device.look.colour
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(chosen, role = Role.RadioButton) { actions.setLook(device.address, device.look.copy(colour = i)) }
                    .semantics { contentDescription = "$colours ${i + 1}" }
                    .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier)
                    .padding(7.dp)
                    .clip(CircleShape)
                    .background(colour),
            )
        }
    }
    Choices(DeviceKind.entries, device.kind, { actions.setLook(device.address, device.look.copy(kind = it)) }) { kind ->
        Icon(painterResource(iconOf(kind)), contentDescription = null, Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(nameOf(kind)), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Awake(device: DeviceView, actions: Actions) = Section(R.string.section_awake) {
    if (device.linked) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.awake_done, device.name), style = MaterialTheme.typography.bodyMedium)
        }
    } else {
        Notice(
            title = stringResource(R.string.awake_ask, device.name),
            text = stringResource(R.string.awake_text),
            button = stringResource(R.string.awake_button),
            onClick = { actions.link(device.address, false) },
        )
    }
}

@Composable
private fun Section(@StringRes title: Int, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = EDGE), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Heading(stringResource(title))
        content()
    }
}

@StringRes
fun nameOf(kind: DeviceKind) = when (kind) {
    DeviceKind.EARPHONES -> R.string.kind_earphones
    DeviceKind.WATCH -> R.string.kind_watch
    DeviceKind.CAR -> R.string.kind_car
    DeviceKind.SPEAKER -> R.string.kind_speaker
}

@StringRes
private fun nameOf(rule: CallRule) = when (rule) {
    CallRule.IN_LINE -> R.string.calls_in_line
    CallRule.NEVER -> R.string.calls_never
    CallRule.LEAVE_ALONE -> R.string.calls_android
}

@StringRes
private fun meaningOf(rule: CallRule, way: Way) = when (rule) {
    CallRule.IN_LINE -> R.string.calls_in_line_text
    CallRule.NEVER -> if (way == Way.SWITCHES) R.string.calls_never_text_switch else R.string.calls_never_text
    CallRule.LEAVE_ALONE -> R.string.calls_android_text
}
