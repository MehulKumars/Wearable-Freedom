package io.github.mehulkumars.wearablefreedom.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.auto.Clock
import io.github.mehulkumars.wearablefreedom.auto.Outcome
import io.github.mehulkumars.wearablefreedom.auto.RecheckJob
import io.github.mehulkumars.wearablefreedom.auto.Reminder
import io.github.mehulkumars.wearablefreedom.auto.currentWorld
import io.github.mehulkumars.wearablefreedom.devices.FindSound
import io.github.mehulkumars.wearablefreedom.rules.CallLine
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.Look
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Setup
import io.github.mehulkumars.wearablefreedom.rules.SetupFile
import io.github.mehulkumars.wearablefreedom.rules.Shade
import io.github.mehulkumars.wearablefreedom.rules.UnreadableFile
import io.github.mehulkumars.wearablefreedom.rules.including
import io.github.mehulkumars.wearablefreedom.rules.ruleBehind
import io.github.mehulkumars.wearablefreedom.rules.under
import io.github.mehulkumars.wearablefreedom.rules.withFirstLine
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val turn = Mutex()
    private val findSound = FindSound(app)

    private val _state = MutableStateFlow(UiState(setup = app.setup.now))
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch { app.history.flow.collect { entries -> _state.update { it.copy(history = entries) } } }
        viewModelScope.launch { app.call.collect { call -> _state.update { it.copy(call = call) } } }
        // The tile and the background can change things too while a screen is open.
        viewModelScope.launch { app.setup.flow.collect { show(outcome = null) } }
    }

    /**
     * Shows what is true now, then moves any switch that is out of place.
     *
     * @param opened whether the owner has just opened the app. That is the moment to notice what
     * the app slept through. At any other time the background hears about changes by itself.
     */
    fun refresh(opened: Boolean = false) {
        viewModelScope.launch {
            turn.withLock {
                withContext(Dispatchers.Default) {
                    if (opened) app.watcher.look(inTime = false)
                    val found = app.paired.list().map { Triple(it.address, it.name, it.kind) }
                    app.setup.update { setup -> setup.including(found).let { if (app.links.managesCalls()) it.withFirstLine() else it } }
                    app.links.watchForDevices()
                }
                show(outcome = null)
                val outcome = withContext(Dispatchers.Default) { app.keeper.apply() }
                if (outcome.afterCall) RecheckJob.afterCall(app)
                Reminder.clear(app, outcome)
                show(outcome)
            }
        }
    }

    private suspend fun show(outcome: Outcome?) {
        val new = withContext(Dispatchers.Default) {
            val setup = app.setup.now
            val world = currentWorld(app)
            val line = setup.line.under(setup.rules, world)
            val linked = app.links.devices()
            val old = _state.value
            val byHand = if (outcome != null) outcome.byHand else old.devices.mapNotNull { d -> d.byHand?.let { d.address to it } }.toMap()
            val paired = app.paired.list().associateBy { it.address }
            val devices = setup.line.including(paired.keys).order.mapNotNull(paired::get).map { device ->
                val look = setup.looks[device.address] ?: Look(seenAs = device.name, kind = device.kind)
                DeviceView(
                    address = device.address,
                    name = look.name.ifEmpty { device.name },
                    look = look,
                    connected = device.connected,
                    takesCalls = device.takesCalls,
                    battery = device.battery,
                    rule = line.ruleFor(device.address),
                    decidedBy = ruleBehind(device.address, setup.rules, world),
                    byHand = byHand[device.address],
                    linked = device.address in linked,
                    lastSeen = app.memory.lastSeen(device.address),
                )
            }
            old.copy(
                loaded = true,
                allowed = app.paired.isAllowed(),
                bluetoothOn = app.paired.isBluetoothOn(),
                way = when {
                    app.links.managesCalls() -> Way.LINKED
                    setup.noWatch || !app.links.arePossible() -> Way.SWITCHES
                    else -> Way.CAN_LINK
                },
                shizuku = app.shizuku.state(),
                canWake = app.links.arePossible(),
                devices = devices,
                taker = line.taker(devices.filter { it.takesCalls }.map { it.address }.toSet() intersect world.connected),
                setup = setup,
                afterCall = outcome?.afterCall ?: old.afterCall,
                failure = if (outcome == null) old.failure else outcome.failure,
                notifications = mayNotify(),
                restricted = !app.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(app.packageName) && linked.isEmpty(),
                hasAutostart = Autostart.exists,
            )
        }
        // The call, the history and the message come from elsewhere and may have moved on meanwhile.
        _state.update { new.copy(call = it.call, history = it.history, message = it.message) }
    }

    private fun mayNotify() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun change(what: (Setup) -> Setup) {
        viewModelScope.launch(Dispatchers.Default) { app.setup.update(what) }
    }

    private fun changeCalls(what: (Setup) -> Setup) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { app.setup.update(what) }
            refresh()
        }
    }

    fun say(message: String) = _state.update { it.copy(message = message) }
    fun messageShown() = _state.update { it.copy(message = null) }

    fun setCalls(address: String, rule: CallRule) = changeCalls { it.copy(line = it.line.with(address, rule)) }

    fun setOrder(order: List<String>) = changeCalls { setup ->
        // Devices that are not paired right now keep their place behind the others.
        setup.copy(line = setup.line.copy(order = order + (setup.line.order - order.toSet())))
    }

    fun setLook(address: String, look: Look) = change { it.copy(looks = it.looks + (address to look)) }

    fun saveRule(rule: Rule) {
        changeCalls { setup ->
            val known = setup.rules.any { it.id == rule.id }
            setup.copy(rules = if (known) setup.rules.map { if (it.id == rule.id) rule else it } else setup.rules + rule)
        }
        resetClock()
    }

    fun deleteRule(id: String) {
        changeCalls { setup -> setup.copy(rules = setup.rules.filter { it.id != id }) }
        resetClock()
    }

    fun lastWord(id: String) = changeCalls { setup ->
        val rule = setup.rules.find { it.id == id } ?: return@changeCalls setup
        setup.copy(rules = setup.rules - rule + rule)
    }

    private fun resetClock() {
        viewModelScope.launch(Dispatchers.Default) { Clock.set(app) }
    }

    fun tryRule(rule: Rule) {
        app.scope.launch {
            val entry = app.runner.run(rule, event = null, since = SystemClock.elapsedRealtime())
            say(entry.detail.ifEmpty { entry.title })
        }
    }

    /** @param byHand opens Android's own list, for when the app may not connect a device itself */
    fun connect(address: String, connect: Boolean, byHand: () -> Unit) {
        viewModelScope.launch {
            if (app.shizuku.state() != ShizukuState.READY) return@launch byHand()
            val problem = withContext(Dispatchers.Default) {
                runCatching { app.runner.connect(address, connect) }.getOrElse { it.message ?: it.javaClass.simpleName }
            }
            if (problem != null) say(problem)
            refresh()
        }
    }

    fun playSound(address: String?) {
        if (address == null) return findSound.stop()
        if (!findSound.start(address)) say(app.getString(R.string.find_impossible))
    }

    fun setNoWatch(noWatch: Boolean) = changeCalls { it.copy(noWatch = noWatch) }
    fun setShade(shade: Shade) = change { it.copy(shade = shade) }
    fun setPhoneColours(on: Boolean) = change { it.copy(phoneColours = on) }
    fun setKeepHistory(on: Boolean) = change { it.copy(keepHistory = on) }
    fun clearHistory() = app.history.clear()

    fun linkFailed(reason: String) = _state.update { it.copy(failure = reason.ifEmpty { "no answer" }) }

    /** The owner says they moved the switch in Bluetooth settings. */
    fun doneByHand(address: String, on: Boolean) {
        app.memory.rememberSwitches(mapOf(address to on))
        refresh()
    }

    /** Leaves the phone as it was before the app came. Rules stay in the list, switched off. */
    fun putEverythingBack() {
        changeCalls { setup ->
            setup.copy(line = CallLine(setup.line.order), rules = setup.rules.map { it.copy(on = false) }, noWatch = false)
        }
        app.links.removeAll()
        resetClock()
    }

    fun saveCopy(to: Uri) {
        viewModelScope.launch {
            val done = withContext(Dispatchers.IO) {
                try {
                    app.contentResolver.openOutputStream(to, "wt")?.use { it.write(SetupFile.write(app.setup.now).toByteArray()) } != null
                } catch (_: IOException) {
                    false
                }
            }
            say(app.getString(if (done) R.string.copy_saved else R.string.copy_not_saved))
        }
    }

    fun openCopy(from: Uri) {
        viewModelScope.launch {
            val message = withContext(Dispatchers.IO) {
                try {
                    val text = app.contentResolver.openInputStream(from)?.bufferedReader()?.use { file ->
                        // One character more than allowed, so that a file that is too long is noticed.
                        val start = CharArray(SetupFile.MAX_LENGTH + 1)
                        var length = 0
                        while (length < start.size) {
                            val more = file.read(start, length, start.size - length)
                            if (more < 0) break
                            length += more
                        }
                        String(start, 0, length)
                    }
                    val read = SetupFile.read(text ?: throw IOException())
                    app.setup.update { read.setup }
                    val rules = read.setup.rules.size
                    app.resources.getQuantityString(R.plurals.copy_opened, rules, rules)
                } catch (_: UnreadableFile) {
                    app.getString(R.string.copy_unreadable)
                } catch (_: IOException) {
                    app.getString(R.string.copy_unreadable)
                }
            }
            say(message)
            resetClock()
            refresh()
        }
    }

    override fun onCleared() = findSound.stop()
}
