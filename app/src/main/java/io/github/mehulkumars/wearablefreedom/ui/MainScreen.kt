package io.github.mehulkumars.wearablefreedom.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import io.github.mehulkumars.wearablefreedom.devices.PairedDevice
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState

class Actions(
    val allowDevices: () -> Unit = {},
    val openBluetooth: () -> Unit = {},
    val linkWatch: (address: String) -> Unit = {},
    val haveNoWatch: () -> Unit = {},
    val getShizuku: () -> Unit = {},
    val openShizuku: () -> Unit = {},
    val allowShizuku: () -> Unit = {},
    val setRule: (address: String, rule: CallRule) -> Unit = { _, _ -> },
    val doneByHand: (address: String, on: Boolean) -> Unit = { _, _ -> },
    val putEverythingBack: () -> Unit = {},
)

@Composable
fun MainScreen(state: ScreenState, actions: Actions) {
    var choosing by rememberSaveable { mutableStateOf<String?>(null) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        val direction = LocalLayoutDirection.current
        LazyColumn(
            contentPadding = PaddingValues(
                start = safe.calculateStartPadding(direction) + 16.dp,
                end = safe.calculateEndPadding(direction) + 16.dp,
                top = safe.calculateTopPadding() + 24.dp,
                bottom = safe.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item { Header() }
            when {
                !state.allowed -> item {
                    Notice(
                        title = stringResource(R.string.allow_title),
                        text = stringResource(R.string.allow_text),
                        button = stringResource(R.string.allow_button),
                        onClick = actions.allowDevices,
                    )
                }

                !state.bluetoothOn -> item {
                    Notice(
                        title = stringResource(R.string.bluetooth_off_title),
                        text = stringResource(R.string.bluetooth_off_text),
                        button = stringResource(R.string.open_bluetooth),
                        onClick = actions.openBluetooth,
                    )
                }

                state.devices.isEmpty() -> if (state.loaded) item {
                    Notice(
                        title = stringResource(R.string.no_devices_title),
                        text = stringResource(R.string.no_devices_text),
                        button = stringResource(R.string.open_bluetooth),
                        onClick = actions.openBluetooth,
                    )
                }

                else -> {
                    item {
                        when (state.way) {
                            Way.Linked -> Fine(stringResource(R.string.linked))
                            is Way.CanLink -> LinkNotice(state.way.watches, actions)
                            Way.Switches -> ShizukuNotice(state.shizuku, actions)
                        }
                    }
                    state.failure?.let { reason ->
                        item { Notice(stringResource(R.string.failed_title), stringResource(R.string.failed_text, reason)) }
                    }
                    if (state.afterCall) item { Notice(stringResource(R.string.after_call_title), stringResource(R.string.after_call_text)) }
                    if (state.nothingToGiveWayTo) item {
                        Notice(stringResource(R.string.no_partner_title), stringResource(R.string.no_partner_text))
                    }
                    items(state.devices, key = { it.device.address }) { row ->
                        DeviceCard(row, onChoose = { choosing = row.device.address }, actions)
                    }
                    if (state.hasRules) item { PutBack(actions.putEverythingBack) }
                }
            }
        }
    }

    state.devices.find { it.device.address == choosing }?.let { row ->
        RuleDialog(
            row = row,
            // Moving the switch by hand every time the earphones come and go helps nobody.
            automatic = state.way != Way.Switches || state.shizuku != ShizukuState.NO_USE,
            linked = state.way != Way.Switches,
            onPick = { rule ->
                choosing = null
                actions.setRule(row.device.address, rule)
            },
            onDismiss = { choosing = null },
        )
    }
}

@Composable
private fun Header() {
    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            stringResource(R.string.title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Fine(text: String) = Text(
    text,
    Modifier.widthIn(max = 560.dp).fillMaxWidth(),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.primary,
)

@Composable
private fun LinkNotice(watches: List<PairedDevice>, actions: Actions) {
    Surface(
        Modifier.widthIn(max = 560.dp).fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.link_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.link_text), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            for (watch in watches) {
                Button({ actions.linkWatch(watch.address) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.link_button, watch.name))
                }
            }
            TextButton(actions.haveNoWatch, Modifier.fillMaxWidth()) { Text(stringResource(R.string.link_no_watch)) }
        }
    }
}

@Composable
private fun ShizukuNotice(state: ShizukuState, actions: Actions) = when (state) {
    ShizukuState.READY -> Fine(stringResource(R.string.shizuku_ready))

    ShizukuState.NO_USE -> Notice(
        title = stringResource(R.string.shizuku_no_use_title),
        text = stringResource(R.string.shizuku_no_use_text),
    )

    ShizukuState.NOT_INSTALLED -> Notice(
        title = stringResource(R.string.shizuku_missing_title),
        text = stringResource(R.string.shizuku_missing_text),
        button = stringResource(R.string.shizuku_missing_button),
        onClick = actions.getShizuku,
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
        button = stringResource(R.string.shizuku_permission_button),
        onClick = actions.allowShizuku,
    )
}

@Composable
private fun Notice(title: String, text: String, button: String? = null, onClick: () -> Unit = {}) {
    Surface(
        Modifier.widthIn(max = 560.dp).fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (button != null) {
                Spacer(Modifier.height(12.dp))
                Button(onClick) { Text(button) }
            }
        }
    }
}

@Composable
private fun DeviceCard(row: DeviceRow, onChoose: () -> Unit, actions: Actions) {
    Surface(
        Modifier.widthIn(max = 560.dp).fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(iconOf(row.device.kind)),
                    contentDescription = null,
                    Modifier.size(32.dp),
                    tint = if (row.device.connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.device.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(if (row.device.connected) R.string.connected else R.string.not_connected),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(nameOf(row.rule)), style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onChoose) { Text(stringResource(R.string.change)) }
            }
            if (row.byHand != null) ByHand(row.device.address, row.byHand, actions)
        }
    }
}

@Composable
private fun ByHand(address: String, on: Boolean, actions: Actions) {
    Surface(
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(if (on) R.string.by_hand_on else R.string.by_hand_off),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            Button(actions.openBluetooth, Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_bluetooth)) }
            TextButton({ actions.doneByHand(address, on) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.by_hand_done))
            }
        }
    }
}

@Composable
private fun PutBack(onClick: () -> Unit) {
    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(top = 12.dp)) {
        OutlinedButton(onClick, Modifier.fillMaxWidth()) { Text(stringResource(R.string.put_back)) }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.put_back_text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RuleDialog(row: DeviceRow, automatic: Boolean, linked: Boolean, onPick: (CallRule) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.choose_title, row.device.name)) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                for (rule in listOf(CallRule.ALWAYS, CallRule.WHEN_FREE, CallRule.NEVER, CallRule.LEAVE_ALONE)) {
                    if (rule == CallRule.WHEN_FREE && !automatic) continue
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = rule == row.rule, role = Role.RadioButton) { onPick(rule) }
                            .padding(vertical = 10.dp),
                    ) {
                        RadioButton(selected = rule == row.rule, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                stringResource(nameOf(rule)),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(stringResource(meaningOf(rule, linked)), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
    )
}

private fun iconOf(kind: DeviceKind) = when (kind) {
    DeviceKind.WATCH -> R.drawable.ic_watch
    DeviceKind.EARPHONES -> R.drawable.ic_earphones
    DeviceKind.SPEAKER -> R.drawable.ic_speaker
    DeviceKind.CAR -> R.drawable.ic_car
}

private fun nameOf(rule: CallRule) = when (rule) {
    CallRule.ALWAYS -> R.string.rule_always
    CallRule.WHEN_FREE -> R.string.rule_when_free
    CallRule.NEVER -> R.string.rule_never
    CallRule.LEAVE_ALONE -> R.string.rule_leave_alone
}

private fun meaningOf(rule: CallRule, linked: Boolean) = when (rule) {
    CallRule.ALWAYS -> R.string.rule_always_meaning
    CallRule.WHEN_FREE -> R.string.rule_when_free_meaning
    CallRule.NEVER -> if (linked) R.string.rule_never_meaning_linked else R.string.rule_never_meaning
    CallRule.LEAVE_ALONE -> R.string.rule_leave_alone_meaning
}
