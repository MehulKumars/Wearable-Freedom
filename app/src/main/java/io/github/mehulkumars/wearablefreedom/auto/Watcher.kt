package io.github.mehulkumars.wearablefreedom.auto

import android.os.SystemClock
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.rules.Event
import io.github.mehulkumars.wearablefreedom.rules.rulesFor
import io.github.mehulkumars.wearablefreedom.store.Entry
import io.github.mehulkumars.wearablefreedom.store.Mark
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Notices what changed and starts the rules for it.
 *
 * It never trusts a signal on its own. Each signal only makes it look at which devices are really
 * connected and compare that with the last look. So two signals for one device start a rule once,
 * and a signal that never came is made up for at the next look.
 */
class Watcher(private val app: App) {
    private val turn = Mutex()

    /**
     * @param inTime whether Android woke the app for this. If not, something may have happened a
     * while ago: rules that set the volume an hour late would only surprise the owner, so those
     * are reported and not run.
     */
    suspend fun look(inTime: Boolean, since: Long = SystemClock.elapsedRealtime()) {
        val events = turn.withLock {
            val now = app.paired.connected()
            val before = app.memory.connected()
            if (before == null && !inTime) {
                app.memory.rememberConnected(now)
                return
            }
            app.memory.rememberConnected(now)
            val batteries = app.paired.list().filter { it.connected }.mapNotNull { device ->
                val percent = device.battery ?: return@mapNotNull null
                batteryEvent(device.address, percent)
            }
            (before.orEmpty() - now).map(Event::Left) + (now - before.orEmpty()).map(Event::Connected) + batteries
        }
        if (inTime) {
            events.flatMap { start(it, since) }.joinAll()
        } else {
            events.forEach(::missed)
        }
    }

    suspend fun batteryIs(device: String, percent: Int) {
        turn.withLock { batteryEvent(device, percent) }?.let { start(it, SystemClock.elapsedRealtime()).joinAll() }
    }

    /** For everything that is not about a device coming or going. */
    suspend fun happened(event: Event) = start(event, SystemClock.elapsedRealtime()).joinAll()

    private fun batteryEvent(device: String, percent: Int): Event? {
        val before = app.memory.battery(device)
        if (before == percent) return null
        app.memory.rememberBattery(device, percent)
        return Event.Battery(device, before, percent)
    }

    /** The rules run in the app's own scope, so they finish even when whoever woke the app cannot wait. */
    private fun start(event: Event, since: Long): List<Job> {
        note(event)
        val rules = rulesFor(event, app.setup.now.rules, currentWorld(app))
        if (rules.isEmpty()) return emptyList()
        // One after the other, so that the rule lower in the list really has the last word.
        return listOf(app.scope.launch { rules.forEach { app.runner.run(it, event, since) } })
    }

    private fun note(event: Event) {
        val name = app.runner.text()::name
        val entry = when (event) {
            is Event.Connected -> Entry(System.currentTimeMillis(), Mark.CONNECTED, app.getString(R.string.history_connected, name(event.device)), device = event.device)
            is Event.Left -> Entry(System.currentTimeMillis(), Mark.LEFT, app.getString(R.string.history_left, name(event.device)), device = event.device)
            else -> return
        }
        // Only devices the owner can see in the list; a keyboard is nobody's business here.
        if (event.device in app.setup.now.looks) app.history.add(entry)
    }

    /** Nobody knows when it happened, so only a rule that should have run is worth a line. */
    private fun missed(event: Event) {
        val text = app.runner.text()
        for (rule in rulesFor(event, app.setup.now.rules, currentWorld(app))) app.history.add(
            Entry(System.currentTimeMillis(), Mark.PROBLEM, text.title(rule), app.getString(R.string.history_missed), event.device),
        )
    }
}

val Event.device: String?
    get() = when (this) {
        is Event.Connected -> device
        is Event.Left -> device
        is Event.Battery -> device
        else -> null
    }
