package io.github.mehulkumars.wearablefreedom.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.rules.ANY_DEVICE
import io.github.mehulkumars.wearablefreedom.rules.Action
import io.github.mehulkumars.wearablefreedom.rules.Condition
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Setup
import io.github.mehulkumars.wearablefreedom.rules.Starter
import io.github.mehulkumars.wearablefreedom.rules.Trigger
import io.github.mehulkumars.wearablefreedom.rules.device
import io.github.mehulkumars.wearablefreedom.rules.overruledBy
import io.github.mehulkumars.wearablefreedom.rules.starters
import java.util.UUID

/** All rules, each as a chain that reads from left to right, and some to start from. */
@Composable
fun RulesScreen(state: UiState, actions: Actions, edit: (Rule) -> Unit) {
    val setup = state.setup
    val charge = stringResource(R.string.starter_battery_text)
    val ready = remember(setup.looks, setup.line, setup.rules) {
        val ids = { UUID.randomUUID().toString() }
        // One that the owner already has would only be in the way.
        starters(setup, charge, ids).filter { (_, rule) -> setup.rules.none { it.trigger == rule.trigger && it.actions == rule.actions } }
    }
    LazyColumn(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(top = 28.dp, bottom = 28.dp),
    ) {
        item(key = "title") {
            Row(Modifier.fillMaxWidth().padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.tab_rules),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.displaySmall,
                )
                MainButton(stringResource(R.string.new_rule), { edit(newRule(setup)) })
            }
        }
        if (setup.rules.isEmpty()) item(key = "empty") {
            Text(
                stringResource(R.string.no_rules),
                Modifier.padding(start = EDGE, end = EDGE, top = 16.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(setup.rules, key = { it.id }) { rule ->
            Column(Modifier.animateItem().padding(top = 8.dp)) {
                RuleRow(rule, state, Modifier.padding(horizontal = EDGE), onOpen = { edit(rule) }, onSwitch = { actions.saveRule(rule.copy(on = it)) })
                HorizontalDivider(Modifier.padding(horizontal = EDGE), thickness = 1.5.dp)
            }
        }
        if (ready.isNotEmpty()) item(key = "starters") { Heading(stringResource(R.string.starters), Modifier.padding(start = EDGE, end = EDGE, top = 28.dp, bottom = 8.dp)) }
        items(ready, key = { it.first.name }) { (starter, rule) ->
            val (icon, title) = signOf(starter)
            Box(Modifier.animateItem().padding(horizontal = EDGE - 20.dp)) {
                LinkRow(icon, stringResource(title)) { edit(rule) }
            }
        }
    }
}

fun newRule(setup: Setup) =
    Rule(UUID.randomUUID().toString(), Trigger.Connects(setup.line.order.firstOrNull() ?: ANY_DEVICE))

/** A rule in a list: its chain, what it says, and its switch. */
@Composable
fun RuleRow(rule: Rule, state: UiState, modifier: Modifier, onOpen: () -> Unit, onSwitch: (Boolean) -> Unit) {
    val text = rememberRuleText(state.setup.looks)
    val sentence = text.sentence(rule)
    val overruled = remember(rule, state.setup.rules) { overruledBy(rule, state.setup.rules) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).then(modifier).padding(vertical = 16.dp)) {
        Column(Modifier.weight(1f).alpha(if (rule.on) 1f else 0.55f)) {
            Chain(rule, state.setup)
            Spacer(Modifier.height(10.dp))
            if (rule.name.isNotEmpty()) Text(rule.name, style = MaterialTheme.typography.titleSmall)
            Text(emphasised(sentence), style = MaterialTheme.typography.bodyMedium)
            if (overruled != null) {
                Spacer(Modifier.height(4.dp))
                Quiet(stringResource(R.string.overruled, plain(text.title(overruled))))
            }
        }
        Spacer(Modifier.width(16.dp))
        val name = plain(text.title(rule))
        Switch(rule.on, onSwitch, Modifier.semantics { contentDescription = name })
    }
}

/** The signs of a rule in a row, joined by a line in the colour of whatever starts it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chain(rule: Rule, setup: Setup) {
    val start = signOf(rule.trigger, setup)
    val signs = listOf(start) + rule.conditions.map { signOf(it) } + rule.actions.map { signOf(it, setup) }
    FlowRow(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        signs.forEachIndexed { i, sign ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (i > 0) Box(Modifier.size(18.dp, 4.dp).background(start.colour))
                Node(sign.icon, sign.colour, size = 36.dp)
            }
        }
    }
}

/** How a part of a rule looks: devices in their own colour, conditions in ink, actions in blue. */
class Sign(@param:DrawableRes val icon: Int, val colour: Color)

@Composable
fun signOf(trigger: Trigger, setup: Setup): Sign {
    val blue = MaterialTheme.colorScheme.primary
    return when (trigger) {
        is Trigger.Connects, is Trigger.Leaves -> deviceSign(trigger.device.orEmpty(), setup, R.drawable.ic_link)
        is Trigger.BatteryLow -> Sign(R.drawable.ic_battery, deviceSign(trigger.device, setup, R.drawable.ic_battery).colour)
        Trigger.CallRings, Trigger.CallAnswered -> Sign(R.drawable.ic_call, blue)
        Trigger.CallEnds -> Sign(R.drawable.ic_call_end, blue)
        is Trigger.AtTime -> Sign(R.drawable.ic_history, blue)
    }
}

@Composable
fun signOf(condition: Condition) = Sign(
    when (condition) {
        is Condition.DeviceIs -> if (condition.connected) R.drawable.ic_link else R.drawable.ic_unlink
        is Condition.Between -> R.drawable.ic_moon
        is Condition.OnDays -> R.drawable.ic_days
        is Condition.MusicIs -> R.drawable.ic_music
        is Condition.PhoneIs -> R.drawable.ic_charge
    },
    MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
fun signOf(action: Action, setup: Setup): Sign = when (action) {
    is Action.Calls -> deviceSign(action.device, setup, R.drawable.ic_call)
    is Action.Connect -> deviceSign(action.device, setup, R.drawable.ic_link)
    else -> Sign(
        when (action) {
            is Action.SetVolume -> R.drawable.ic_volume
            is Action.Music -> if (action.play) R.drawable.ic_play else R.drawable.ic_pause
            is Action.OpenApp -> R.drawable.ic_app
            is Action.Ringer -> if (action.vibrate) R.drawable.ic_vibrate else R.drawable.ic_bell
            else -> R.drawable.ic_note
        },
        MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun deviceSign(address: String, setup: Setup, @DrawableRes otherwise: Int): Sign {
    val look = setup.looks[address] ?: return Sign(otherwise, MaterialTheme.colorScheme.primary)
    return Sign(iconOf(look.kind), wire(look.colour))
}

private fun signOf(starter: Starter): Pair<Int, Int> = when (starter) {
    Starter.RESUME -> R.drawable.ic_play to R.string.starter_resume
    Starter.NIGHT -> R.drawable.ic_moon to R.string.starter_night
    Starter.CAR -> R.drawable.ic_car to R.string.starter_car
    Starter.WATCH_NIGHT -> R.drawable.ic_watch to R.string.starter_watch_night
    Starter.BATTERY -> R.drawable.ic_battery to R.string.starter_battery
    Starter.VIBRATE -> R.drawable.ic_vibrate to R.string.starter_vibrate
    Starter.LOUD_CALLS -> R.drawable.ic_call to R.string.starter_loud_calls
    Starter.TOGETHER -> R.drawable.ic_link to R.string.starter_together
}
