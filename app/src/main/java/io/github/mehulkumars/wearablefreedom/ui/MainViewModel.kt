package io.github.mehulkumars.wearablefreedom.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.mehulkumars.wearablefreedom.auto.Outcome
import io.github.mehulkumars.wearablefreedom.auto.RecheckJob
import io.github.mehulkumars.wearablefreedom.auto.Reminder
import io.github.mehulkumars.wearablefreedom.auto.RuleKeeper
import io.github.mehulkumars.wearablefreedom.calls.WatchLink
import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import io.github.mehulkumars.wearablefreedom.devices.PairedDevice
import io.github.mehulkumars.wearablefreedom.devices.PairedDevices
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.RuleStore
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuCalls
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class DeviceRow(
    val device: PairedDevice,
    val rule: CallRule,
    /** Where the owner must put the switch themselves, or null when there is nothing to do. */
    val byHand: Boolean? = null,
)

/** How calls get to the right device. */
sealed interface Way {
    /** Linked with the watch. Nothing else is needed. */
    data object Linked : Way

    /** Not linked yet. [watches] are the devices that could be the watch. */
    data class CanLink(val watches: List<PairedDevice>) : Way

    /** No watch, so the calls switch has to move, by Shizuku or by hand. */
    data object Switches : Way
}

data class ScreenState(
    val allowed: Boolean = true,
    val bluetoothOn: Boolean = true,
    val way: Way = Way.Linked,
    val shizuku: ShizukuState = ShizukuState.READY,
    val devices: List<DeviceRow> = emptyList(),
    val afterCall: Boolean = false,
    val failure: String? = null,
    val loaded: Boolean = false,
) {
    val hasRules get() = devices.any { it.rule != CallRule.LEAVE_ALONE }

    /** "Only when the others are away" needs another device to give way to. */
    val nothingToGiveWayTo
        get() = devices.any { it.rule == CallRule.WHEN_FREE } && devices.none { it.rule == CallRule.ALWAYS }
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = RuleStore(app)
    private val paired = PairedDevices(app)
    private val shizuku = ShizukuCalls(app)
    private val link = WatchLink(app)
    private val keeper = RuleKeeper(app)
    private val turn = Mutex()

    private val _state = MutableStateFlow(ScreenState())
    val state = _state.asStateFlow()

    /** Shows what is true now, then moves any switch that is out of place. */
    fun refresh() {
        viewModelScope.launch {
            turn.withLock {
                show(outcome = null)
                val outcome = withContext(Dispatchers.Default) { keeper.apply() }
                if (outcome.afterCall) RecheckJob.afterCall(getApplication())
                Reminder.clear(getApplication(), outcome)
                show(outcome)
            }
        }
    }

    fun setRule(address: String, rule: CallRule) {
        store.set(address, rule)
        refresh()
    }

    fun haveNoWatch() {
        store.noWatch = true
        refresh()
    }

    fun linkFailed(reason: String) {
        _state.update { it.copy(failure = reason.ifEmpty { "no answer" }) }
    }

    fun putEverythingBack() {
        store.all().keys.forEach { store.set(it, CallRule.LEAVE_ALONE) }
        store.noWatch = false
        link.remove()
        refresh()
    }

    /** The owner says they moved the switch in Bluetooth settings. */
    fun doneByHand(address: String, on: Boolean) {
        store.rememberSwitches(mapOf(address to on))
        refresh()
    }

    private fun wayFor(devices: List<PairedDevice>): Way = when {
        link.isLinked() -> Way.Linked
        store.noWatch || !link.isPossible() -> Way.Switches
        // Many watches have names that say nothing, so when none is recognised the owner picks.
        else -> Way.CanLink(devices.filter { it.kind == DeviceKind.WATCH }.ifEmpty { devices })
    }

    private suspend fun show(outcome: Outcome?) {
        val rules = store.all()
        val devices = withContext(Dispatchers.Default) { paired.list() }
        _state.update { old ->
            val byHand = outcome?.byHand
                ?: old.devices.mapNotNull { row -> row.byHand?.let { row.device.address to it } }.toMap()
            ScreenState(
                allowed = paired.isAllowed(),
                bluetoothOn = paired.isBluetoothOn(),
                way = wayFor(devices),
                shizuku = shizuku.state(),
                devices = devices.map {
                    DeviceRow(it, rules[it.address] ?: CallRule.LEAVE_ALONE, byHand[it.address])
                },
                afterCall = outcome?.afterCall ?: old.afterCall,
                failure = if (outcome == null) old.failure else outcome.failure,
                loaded = outcome != null || old.loaded,
            )
        }
    }
}
