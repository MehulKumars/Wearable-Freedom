package io.github.mehulkumars.wearablefreedom.auto

import android.content.Context
import android.media.AudioManager
import android.util.Log
import io.github.mehulkumars.wearablefreedom.calls.CallRouter
import io.github.mehulkumars.wearablefreedom.calls.WatchLink
import io.github.mehulkumars.wearablefreedom.devices.PairedDevices
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.DeviceState
import io.github.mehulkumars.wearablefreedom.rules.RuleStore
import io.github.mehulkumars.wearablefreedom.rules.changesFrom
import io.github.mehulkumars.wearablefreedom.rules.planCalls
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuCalls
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
 * For phones without a linked watch: compares the rules with the real calls switches and moves the
 * ones that are wrong. With a link, [CallRouter] moves the sound during the call, and all that is
 * left to do here is to turn switches back on that were turned off before.
 */
class RuleKeeper(private val context: Context) {
    private val store = RuleStore(context)
    private val devices = PairedDevices(context)
    private val shizuku = ShizukuCalls(context)

    suspend fun apply(): Outcome {
        val linked = WatchLink(context).isLinked()
        val rules = if (linked) emptyMap() else store.all()
        val known = store.knownSwitches()
        val states = devices.list().map { device ->
            DeviceState(
                address = device.address,
                rule = rules[device.address] ?: CallRule.LEAVE_ALONE,
                connected = device.connected,
                turnedOff = known[device.address] == false,
            )
        }
        val plan = planCalls(states, inCall())
        val afterCall = plan.postponed.isNotEmpty()
        if (plan.wanted.isEmpty()) return Outcome(afterCall = afterCall)

        if (shizuku.settledState() != ShizukuState.READY) {
            // Until the owner has decided about the link, moving switches by hand is wasted work.
            if (!linked && !store.noWatch) return Outcome()
            return Outcome(byHand = plan.changesFrom(known), afterCall = afterCall)
        }
        return try {
            val stuck = shizuku.use { switch ->
                val addresses = plan.wanted.keys.toTypedArray()
                val current = addresses.zip(switch.read(addresses).toList()).toMap()
                val changes = plan.changesFrom(current)
                val stuck = changes.filterNot { (address, on) -> switch.set(address, on) }
                store.rememberSwitches(current + (changes - stuck.keys))
                stuck
            }
            store.reminded = false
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

    private fun inCall() =
        context.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL
}
