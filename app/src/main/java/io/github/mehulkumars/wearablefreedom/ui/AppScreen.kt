package io.github.mehulkumars.wearablefreedom.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.SetupFile

enum class Tab(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    DEVICES(R.string.tab_devices, R.drawable.ic_earphones),
    RULES(R.string.tab_rules, R.drawable.ic_rules),
    HISTORY(R.string.tab_history, R.drawable.ic_history),
    SETTINGS(R.string.tab_settings, R.drawable.ic_settings),
}

/** Which page is in front. */
private sealed interface Place {
    data class On(val tab: Tab) : Place
    data class Device(val address: String) : Place
    data object Editor : Place
}

private val DraftSaver = Saver<Rule?, String>(
    save = { it?.let(SetupFile::writeRule).orEmpty() },
    restore = { if (it.isEmpty()) null else SetupFile.readRule(it) },
)

@Composable
fun AppScreen(state: UiState, actions: Actions, firstTab: Tab = Tab.DEVICES, firstDraft: Rule? = null) {
    var tab by rememberSaveable { mutableStateOf(firstTab) }
    var device by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(firstDraft) }

    val openDevice = device
    val place = when {
        draft != null -> Place.Editor
        openDevice != null && state.devices.any { it.address == openDevice } -> Place.Device(openDevice)
        else -> Place.On(tab)
    }
    BackHandler(place != Place.On(Tab.DEVICES)) {
        when (place) {
            Place.Editor -> draft = null
            is Place.Device -> device = null
            is Place.On -> tab = Tab.DEVICES
        }
    }

    val messages = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            messages.showSnackbar(it)
            actions.messageShown()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints {
            val wide = maxWidth >= 640.dp
            Row(Modifier.fillMaxSize()) {
                if (wide) SideBar(tab, onChoose = { tab = it; device = null; draft = null })
                Column(Modifier.weight(1f)) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Pages(
                            place, state, actions,
                            openTab = { tab = it; device = null },
                            openDevice = { device = it },
                            closeDevice = { device = null },
                            edit = { draft = it },
                        ) { draft }
                        SnackbarHost(messages, Modifier.align(Alignment.BottomCenter))
                    }
                    if (!wide && place != Place.Editor) BottomBar(tab, onChoose = { tab = it; device = null })
                }
            }
        }
    }
}

@Composable
private fun Pages(
    place: Place,
    state: UiState,
    actions: Actions,
    openTab: (Tab) -> Unit,
    openDevice: (String) -> Unit,
    closeDevice: () -> Unit,
    edit: (Rule?) -> Unit,
    draft: () -> Rule?,
) {
    val pages = rememberSaveableStateHolder()
    AnimatedContent(
        place,
        Modifier.widthIn(max = 640.dp).fillMaxSize(),
        transitionSpec = {
            val deeper = targetState !is Place.On
            val arrive = if (deeper) fadeIn(tween(200)) + slideInHorizontally(tween(260)) { it / 10 } else fadeIn(tween(160))
            // Every page fills the space it gets. Without this, one hops when the bar at the bottom goes away.
            arrive togetherWith fadeOut(tween(90)) using null
        },
        label = "page",
    ) { shown ->
        pages.SaveableStateProvider(shown.toString()) {
            when (shown) {
                is Place.On -> when (shown.tab) {
                    Tab.DEVICES -> DevicesScreen(state, actions, openDevice, openHistory = { openTab(Tab.HISTORY) })
                    Tab.RULES -> RulesScreen(state, actions, edit)
                    Tab.HISTORY -> HistoryScreen(state, actions)
                    Tab.SETTINGS -> SettingsScreen(state, actions)
                }

                is Place.Device -> state.devices.find { it.address == shown.address }?.let { DeviceScreen(it, state, actions, closeDevice, edit) }
                Place.Editor -> draft()?.let { RuleEditor(it, state, actions, onChange = edit, onClose = { edit(null) }) }
            }
        }
    }
}

@Composable
private fun BottomBar(chosen: Tab, onChoose: (Tab) -> Unit) {
    Surface(color = LocalBoard.current.sheet) {
        Row(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .selectableGroup(),
        ) {
            for (tab in Tab.entries) TabButton(tab, tab == chosen, onChoose, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SideBar(chosen: Tab, onChoose: (Tab) -> Unit) {
    Surface(color = LocalBoard.current.sheet) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
                .fillMaxHeight()
                .width(104.dp)
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            for (tab in Tab.entries) TabButton(tab, tab == chosen, onChoose, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TabButton(tab: Tab, chosen: Boolean, onChoose: (Tab) -> Unit, modifier: Modifier) {
    val colour = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .selectable(chosen, role = Role.Tab) { onChoose(tab) }
            .defaultMinSize(minHeight = 72.dp)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(tab.icon), contentDescription = null, Modifier.size(28.dp), tint = colour)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(tab.title), style = MaterialTheme.typography.labelMedium, color = colour, textAlign = TextAlign.Center, maxLines = 1)
    }
}
