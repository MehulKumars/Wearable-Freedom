package io.github.mehulkumars.wearablefreedom.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mehulkumars.wearablefreedom.BuildConfig
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.rules.Action
import io.github.mehulkumars.wearablefreedom.rules.Shade
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState

@Composable
fun SettingsScreen(state: UiState, actions: Actions) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = EDGE, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Text(
            stringResource(R.string.tab_settings),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.displaySmall,
        )
        CheckUp(state, actions)
        Appearance(state, actions)
        Part(R.string.section_data) {
            Sheet {
                SwitchRow(stringResource(R.string.keep_history), stringResource(R.string.keep_history_text), state.setup.keepHistory, actions.setKeepHistory)
                LinkRow(R.drawable.ic_note, stringResource(R.string.save_copy), stringResource(R.string.save_copy_text), onClick = actions.saveCopy)
                LinkRow(R.drawable.ic_rules, stringResource(R.string.open_copy), stringResource(R.string.open_copy_text), onClick = actions.openCopy)
            }
        }
        Part(R.string.section_privacy) {
            Text(stringResource(R.string.privacy_text), style = MaterialTheme.typography.bodyMedium)
        }
        PutBack(actions)
        Column {
            Quiet(stringResource(R.string.about, BuildConfig.VERSION_NAME))
            QuietButton(stringResource(R.string.open_source), actions.openSource)
        }
    }
}

/** Whether everything is in place for rules to hold, and how to fix what is not. */
@Composable
private fun CheckUp(state: UiState, actions: Actions) = Part(R.string.section_check) {
    val good = MaterialTheme.colorScheme.primary
    val bad = MaterialTheme.colorScheme.error

    @Composable
    fun row(fine: Boolean, @StringRes title: Int, @StringRes text: Int, onClick: (() -> Unit)? = null) = LinkRow(
        if (fine) R.drawable.ic_check else R.drawable.ic_warn,
        stringResource(title), stringResource(text), if (fine) good else bad, onClick,
    )

    val switches = state.way == Way.SWITCHES
    Sheet {
        when {
            !state.allowed -> row(false, R.string.check_devices, R.string.check_devices_bad, actions.allowDevices)
            state.way == Way.LINKED -> row(true, R.string.check_calls, R.string.check_calls_linked)
            switches && state.shizuku == ShizukuState.READY -> row(true, R.string.check_calls, R.string.check_calls_shizuku)
            switches -> row(false, R.string.check_calls, R.string.check_calls_by_hand, actions.openShizuku)
        }
        if (state.restricted) row(false, R.string.check_battery, R.string.check_battery_bad, actions.openBattery)
        else row(true, R.string.check_battery, R.string.check_battery_good)
        if (state.hasAutostart) LinkRow(
            R.drawable.ic_settings, stringResource(R.string.check_autostart), stringResource(R.string.check_autostart_text), onClick = actions.openAutostart,
        )
        if (!state.notifications && state.setup.rules.any { rule -> rule.actions.any { it is Action.Remind || it is Action.OpenApp } }) {
            row(false, R.string.check_notifications, R.string.check_notifications_bad, actions.allowNotifications)
        }
    }
    if (state.allowed && state.way == Way.CAN_LINK && state.devices.isNotEmpty()) LinkNotice(state, actions)
    if (switches) ShizukuNotice(state.shizuku, actions)
}

@Composable
private fun Appearance(state: UiState, actions: Actions) = Part(R.string.section_look) {
    Choices(Shade.entries, state.setup.shade, actions.setShade) { shade ->
        Text(
            stringResource(
                when (shade) {
                    Shade.SYSTEM -> R.string.shade_system
                    Shade.LIGHT -> R.string.shade_light
                    Shade.DARK -> R.string.shade_dark
                },
            ),
            style = MaterialTheme.typography.labelLarge,
        )
    }
    Sheet {
        SwitchRow(stringResource(R.string.phone_colours), stringResource(R.string.phone_colours_text), state.setup.phoneColours, actions.setPhoneColours)
    }
}

@Composable
private fun PutBack(actions: Actions) = Part(R.string.put_back) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.put_back_text), style = MaterialTheme.typography.bodyMedium)
    Sheet { LinkRow(R.drawable.ic_unlink, stringResource(R.string.put_back_button), tint = MaterialTheme.colorScheme.error) { asking = true } }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.put_back_ask)) },
        text = { Text(stringResource(R.string.put_back_ask_text)) },
        confirmButton = {
            QuietButton(stringResource(R.string.put_back_button), {
                asking = false
                actions.putEverythingBack()
            })
        },
        dismissButton = { QuietButton(stringResource(R.string.cancel), { asking = false }) },
    )
}

@Composable
private fun Part(@StringRes title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Heading(stringResource(title))
        content()
    }
}
