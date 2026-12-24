package io.github.mehulkumars.wearablefreedom.auto

import android.media.AudioManager
import android.util.Log
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.rules.CallLine
import io.github.mehulkumars.wearablefreedom.rules.changesFrom
import io.github.mehulkumars.wearablefreedom.rules.planSwitches
import io.github.mehulkumars.wearablefreedom.rules.under
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState
import kotlinx.coroutines.CancellationException

/**
 * @property byHand switches the owner has to move, because this app cannot without Shizuku
 * @property afterCall whether some switches are waiting for a call to end
 * @property failure what went wrong, in Android's words
 */
data class Outcome(
    val byHand: Map<String, Boolean> = emptyMap(),
    val afterCall: Boolean = false,
    val failure: String? = null,
)

/**
 * For phones without a linked watch: compares the line with the real calls switches and moves the
 * ones that are wrong. With a link, the call router moves the sound during the call, and all that
 * is left to do here is to turn switches back on that were turned off before.
 */
class RuleKeeper(private val app: App) {
    suspend fun apply(): Outcome {
        val linked = app.links.managesCalls()
        val setup = app.setup.now
        val world = currentWorld(app)
        val known = app.memory.switches()
        val plan = planSwitches(
            line = if (linked) CallLine() else setup.line.under(setup.rules, world),
            paired = app.paired.list().filter { it.takesCalls }.map { it.address },
            connected = world.connected,
            turnedOff = known.filterValues { !it }.keys,
            inCall = app.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL,
        )
        val afterCall = plan.postponed.isNotEmpty()
        if (plan.wanted.isEmpty()) return Outcome(afterCall = afterCall)

        if (app.shizuku.settledState() != ShizukuState.READY) {
            // Until the owner has decided about the link, moving switches by hand is wasted work.
            if (!linked && !setup.noWatch) return Outcome()
            return Outcome(byHand = plan.changesFrom(known), afterCall = afterCall)
        }
        return try {
            val stuck = app.shizuku.use { switch ->
                val addresses = plan.wanted.keys.toTypedArray()
                val current = addresses.zip(switch.read(addresses).toList()).toMap()
                val changes = plan.changesFrom(current)
                val stuck = changes.filterNot { (address, on) -> switch.set(address, on) }
                app.memory.rememberSwitches(current + (changes - stuck.keys))
                stuck
            }
            app.memory.reminded = false
            Outcome(
                afterCall = afterCall,
                failure = if (stuck.isEmpty()) null else "Android put the switch back",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("WearableFreedom", "Could not move a calls switch", e)
            Outcome(afterCall = afterCall, failure = e.message ?: e.javaClass.simpleName)
        }
    }
}
