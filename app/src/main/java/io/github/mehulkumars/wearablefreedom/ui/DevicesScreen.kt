package io.github.mehulkumars.wearablefreedom.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.CallSound
import io.github.mehulkumars.wearablefreedom.rules.Look
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/** The switchboard: this phone, every device on a line of its own, and calls on the thick one. */
@Composable
fun DevicesScreen(state: UiState, actions: Actions, openDevice: (String) -> Unit, openHistory: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = 28.dp, bottom = 28.dp),
    ) {
        Text(
            headline(state),
            Modifier.padding(horizontal = EDGE).semantics { heading() },
            style = MaterialTheme.typography.displaySmall,
        )
        Spacer(Modifier.height(16.dp))
        val ready = state.allowed && state.bluetoothOn && state.devices.isNotEmpty()
        Column(Modifier.padding(horizontal = EDGE), verticalArrangement = Arrangement.spacedBy(12.dp)) { Todo(state, actions) }
        if (!state.allowed || state.loaded && state.bluetoothOn && state.devices.isEmpty()) {
            Heading(stringResource(R.string.example), Modifier.padding(start = EDGE, end = EDGE, top = 28.dp))
            Board(exampleState(), actions, openDevice = null)
        }
        if (!ready) return@Column
        Board(state, actions, openDevice)
        val last = state.history.firstOrNull() ?: return@Column
        HorizontalDivider(Modifier.padding(start = EDGE, end = EDGE, top = 20.dp), thickness = 1.5.dp)
        Row(Modifier.fillMaxWidth().clickable(onClick = openHistory).padding(horizontal = EDGE, vertical = 16.dp)) {
            Text(
                timeOf(last.at),
                Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.alignByBaseline()) {
                Text(last.title, style = MaterialTheme.typography.bodyMedium)
                if (last.detail.isNotEmpty()) Quiet(last.detail.substringBefore('\n'))
            }
        }
    }
}

@Composable
private fun headline(state: UiState): String {
    fun name(address: String) = state.devices.find { it.address == address }?.name ?: address
    val call = state.call
    return when {
        !state.allowed -> stringResource(R.string.headline_welcome)
        !state.bluetoothOn -> stringResource(R.string.headline_bluetooth_off)
        state.devices.isEmpty() -> stringResource(if (state.loaded) R.string.headline_no_devices else R.string.headline_looking)
        call is CallSound.OnDevice -> stringResource(R.string.headline_call_on, name(call.address))
        call == CallSound.OnPhone -> stringResource(R.string.headline_call_on_phone)
        !state.steers -> stringResource(R.string.headline_choose)
        state.taker != null -> stringResource(R.string.headline_calls_to, name(state.taker))
        state.setup.line.isEmpty -> stringResource(R.string.headline_choose)
        else -> stringResource(R.string.headline_phone)
    }
}

/** What still has to be done before calls can follow the line, one thing at a time. */
@Composable
private fun Todo(state: UiState, actions: Actions) {
    if (!state.allowed) return Notice(
        title = stringResource(R.string.allow_title),
        text = stringResource(R.string.allow_text),
        button = stringResource(R.string.allow_button),
        onClick = actions.allowDevices,
    )
    if (!state.bluetoothOn || state.devices.isEmpty()) {
        if (state.loaded) Notice(
            title = stringResource(if (state.bluetoothOn) R.string.no_devices_title else R.string.bluetooth_off_title),
            text = stringResource(if (state.bluetoothOn) R.string.no_devices_text else R.string.bluetooth_off_text),
            button = stringResource(R.string.open_bluetooth),
            onClick = actions.openBluetooth,
        )
        return
    }
    when {
        state.way == Way.CAN_LINK -> LinkNotice(state, actions)
        state.way == Way.SWITCHES && state.shizuku != ShizukuState.READY -> ShizukuNotice(state.shizuku, actions)
    }
    if (state.failure != null) {
        Notice(stringResource(R.string.failed_title), stringResource(R.string.failed_text, state.failure), urgent = true)
    }
    if (state.afterCall) Notice(stringResource(R.string.after_call_title), stringResource(R.string.after_call_text))
}

/** Asks for the one link that lets calls go where the owner wants, on the device that can give it. */
@Composable
fun LinkNotice(state: UiState, actions: Actions) {
    // Many watches have names that say nothing, so when none is recognised the owner picks.
    val watches = state.devices.filter { it.kind == DeviceKind.WATCH }.ifEmpty { state.devices }
    Sheet(colour = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(stringResource(R.string.link_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.link_text), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(14.dp))
            for (watch in watches) {
                MainButton(stringResource(R.string.link_button, watch.name), { actions.link(watch.address, true) }, Modifier.fillMaxWidth())
            }
            QuietButton(stringResource(R.string.link_no_watch), { actions.setNoWatch(true) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ShizukuNotice(state: ShizukuState, actions: Actions) = when (state) {
    ShizukuState.READY -> Unit
    ShizukuState.NO_USE -> Notice(stringResource(R.string.shizuku_no_use_title), stringResource(R.string.shizuku_no_use_text))
    ShizukuState.NOT_INSTALLED -> Notice(
        title = stringResource(R.string.shizuku_missing_title),
        text = stringResource(R.string.shizuku_missing_text),
        button = stringResource(R.string.shizuku_missing_button),
        onClick = actions.getShizuku,
        other = stringResource(R.string.link_have_watch),
        onOther = { actions.setNoWatch(false) },
    )

    ShizukuState.NOT_RUNNING -> Notice(
        title = stringResource(R.string.shizuku_stopped_title),
        text = stringResource(R.string.shizuku_stopped_text),
        button = stringResource(R.string.shizuku_stopped_button),
        onClick = actions.openShizuku,
    )

    ShizukuState.NEEDS_PERMISSION -> Notice(
        title = stringResource(R.string.shizuku_permission_title),
        text = stringResource(R.string.shizuku_permission_text),
        button = stringResource(R.string.allow_button),
        onClick = actions.allowShizuku,
    )
}

/** What the app is about, for somebody whose own devices it cannot show yet. */
@Composable
private fun exampleState(): UiState {
    val devices = listOf(DeviceKind.EARPHONES, DeviceKind.WATCH, DeviceKind.CAR).map { kind ->
        DeviceView(
            kind.name, stringResource(nameOf(kind)), Look(colour = kind.ordinal, kind = kind),
            connected = kind != DeviceKind.CAR, rule = CallRule.IN_LINE,
        )
    }
    return UiState(loaded = true, devices = devices, taker = devices.first().address)
}

private val NODE = 48.dp

/** Where the devices begin, measured from the edge of the screen. The lines run to its left. */
private val NODES_AT = 92.dp

/** How a device's line looks. */
private class Wire(val colour: Color, val width: State<Dp>, val connected: Boolean, val cut: Boolean)

@Composable
private fun Board(state: UiState, actions: Actions, openDevice: ((String) -> Unit)?) {
    val byAddress = state.devices.associateBy { it.address }
    val given = state.devices.map { it.address }
    var order by remember(given) { mutableStateOf(given) }
    val heights = remember { mutableStateMapOf<String, Int>() }
    val nodes = remember { mutableStateMapOf<String, Offset>() }
    var board by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var held by remember { mutableStateOf<String?>(null) }
    var shift by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val away = MaterialTheme.colorScheme.outlineVariant

    fun move(address: String, by: Int) {
        val from = order.indexOf(address)
        val to = from + by
        if (to !in order.indices) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun drag(address: String, by: Float) {
        shift += by
        val place = order.indexOf(address)
        val below = order.getOrNull(place + 1)?.let(heights::get)
        val above = order.getOrNull(place - 1)?.let(heights::get)
        if (below != null && shift > below / 2f) {
            move(address, 1)
            shift -= below
        } else if (above != null && shift < -above / 2f) {
            move(address, -1)
            shift += above
        } else {
            return
        }
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    val wires = order.mapNotNull { byAddress[it] }.associate { device ->
        val width = animateDpAsState(if (device.address == state.taker && state.steers) 12.dp else 5.dp, label = "line")
        device.address to Wire(wire(device.look.colour), width, device.connected, cut = device.rule == CallRule.NEVER || !device.takesCalls)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .onGloballyPositioned { board = it }
            .drawBehind {
                // From the last to the first, so that the line with the calls lies on top.
                for (i in order.indices.reversed()) {
                    val end = nodes[order[i]] ?: continue
                    drawWire(wires[order[i]] ?: continue, i, order.size, end, away)
                }
            },
    ) {
        PhoneRow(state)
        Spacer(Modifier.height(12.dp))
        for (device in order.mapNotNull(byAddress::get)) key(device.address) {
            val address = device.address
            val up = stringResource(R.string.move_up)
            val down = stringResource(R.string.move_down)
            DeviceRow(
                device, state,
                onOpen = openDevice?.let { open -> { open(address) } },
                handle = if (openDevice == null) null else dragHandle(
                    address,
                    onStart = {
                        held = address
                        shift = 0f
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    },
                    onDrag = { drag(address, it) },
                    onDrop = {
                        scope.launch {
                            animate(shift, 0f) { value, _ -> shift = value }
                            held = null
                        }
                        if (order != given) actions.setOrder(order)
                    },
                ),
                node = Modifier.onGloballyPositioned { node ->
                    val around = board?.takeIf { it.isAttached } ?: return@onGloballyPositioned
                    nodes[address] = around.localPositionOf(node, Offset(0f, node.size.height / 2f))
                },
                modifier = Modifier
                    .zIndex(if (held == address) 1f else 0f)
                    .onSizeChanged { heights[address] = it.height }
                    .then(if (held == address) Modifier.offset { IntOffset(0, shift.roundToInt()) } else Modifier.glides())
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(up) { move(address, -1); actions.setOrder(order); true },
                            CustomAccessibilityAction(down) { move(address, 1); actions.setOrder(order); true },
                        )
                    },
            )
        }
    }
}

/** The gesture lives as long as the row, so it always asks for the newest version of what to do. */
@Composable
private fun dragHandle(key: Any, onStart: () -> Unit, onDrag: (Float) -> Unit, onDrop: () -> Unit): Modifier {
    val start = rememberUpdatedState(onStart)
    val drag = rememberUpdatedState(onDrag)
    val drop = rememberUpdatedState(onDrop)
    return Modifier.pointerInput(key) {
        detectDragGestures(
            onDragStart = { start.value() },
            onDragEnd = { drop.value() },
            onDragCancel = { drop.value() },
        ) { change, amount ->
            change.consume()
            drag.value(amount.y)
        }
    }
}

private fun DrawScope.drawWire(wire: Wire, place: Int, count: Int, end: Offset, away: Color) {
    val mirrored = layoutDirection == LayoutDirection.Rtl
    val step = min(9f, 36f / count.coerceAtLeast(1))
    val fromEdge = (68f - place * step).dp.toPx()
    val x = if (mirrored) size.width - fromEdge else fromEdge
    // The reported place is a corner on the far side when the screen is mirrored.
    val target = if (mirrored) end.x + NODE.toPx() else end.x
    val towards = if (mirrored) -1 else 1
    val stop = if (wire.connected && wire.cut) target - towards * 14.dp.toPx() else target + towards * 4.dp.toPx()
    val bend = min(32.dp.toPx(), kotlin.math.abs(stop - x))
    val path = Path().apply {
        moveTo(x, 40.dp.toPx())
        lineTo(x, end.y - bend)
        quadraticTo(x, end.y, x + towards * bend, end.y)
        lineTo(stop, end.y)
    }
    if (!wire.connected) {
        val dots = PathEffect.dashPathEffect(floatArrayOf(0.1f, 9.dp.toPx()))
        drawPath(path, away, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, pathEffect = dots))
        return
    }
    drawPath(path, wire.colour, style = Stroke(wire.width.value.toPx(), cap = StrokeCap.Round))
    if (wire.cut) {
        // The device is there, but calls do not get through.
        val half = 9.dp.toPx()
        drawLine(wire.colour, Offset(stop, end.y - half), Offset(stop, end.y + half), 5.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun PhoneRow(state: UiState) {
    Row(Modifier.padding(start = EDGE, end = EDGE), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(56.dp, 64.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.onBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_phone), contentDescription = null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.background)
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(stringResource(R.string.this_phone), style = MaterialTheme.typography.bodyLarge)
            Quiet(stringResource(if (state.call == null) R.string.no_call else R.string.in_call))
        }
    }
}

@Composable
private fun DeviceRow(device: DeviceView, state: UiState, onOpen: (() -> Unit)?, handle: Modifier?, node: Modifier, modifier: Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .defaultMinSize(minHeight = 88.dp)
            .padding(start = NODES_AT, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Node(iconOf(device.kind), wire(device.look.colour), node, NODE, hollow = !device.connected)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                device.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Quiet(standing(device, state), Modifier.padding(top = 1.dp))
        }
        if (device.battery != null) {
            Text(
                stringResource(R.string.percent, device.battery),
                Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (device.battery <= 15) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (handle != null) Box(handle.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_grip),
                contentDescription = stringResource(R.string.move, device.name),
                Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** What the device is doing in the line, in a few words. */
@Composable
fun standing(device: DeviceView, state: UiState): String {
    val taker = state.devices.find { it.address == state.taker }
    val because = device.decidedBy?.let { rememberRuleText(state.setup.looks).title(it) }?.let(::plain)
    val words = when {
        device.byHand != null -> stringResource(R.string.standing_by_hand)
        !device.connected -> return device.lastSeen?.let { stringResource(R.string.standing_away_since, momentOf(it)) }
            ?: stringResource(R.string.standing_away)

        !device.takesCalls -> return stringResource(R.string.standing_music)
        device.rule == CallRule.NEVER -> stringResource(R.string.standing_never)
        device.rule == CallRule.LEAVE_ALONE -> stringResource(R.string.standing_android)
        device == taker -> stringResource(R.string.standing_first)
        taker != null -> stringResource(R.string.standing_after, taker.name)
        else -> stringResource(R.string.standing_in_line)
    }
    return if (because == null) words else stringResource(R.string.standing_because, words, because)
}
