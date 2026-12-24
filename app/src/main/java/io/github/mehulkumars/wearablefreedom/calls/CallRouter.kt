package io.github.mehulkumars.wearablefreedom.calls

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.util.Log
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.BuildConfig
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.auto.currentWorld
import io.github.mehulkumars.wearablefreedom.rules.CallFollower
import io.github.mehulkumars.wearablefreedom.rules.CallLine
import io.github.mehulkumars.wearablefreedom.rules.CallSound
import io.github.mehulkumars.wearablefreedom.rules.Event
import io.github.mehulkumars.wearablefreedom.rules.under
import io.github.mehulkumars.wearablefreedom.store.Entry
import io.github.mehulkumars.wearablefreedom.store.Mark
import kotlinx.coroutines.launch

/**
 * Moves the sound of a call to the device that stands first in line. Android starts this service
 * when a call begins and stops it afterwards, so it needs no background work of its own.
 *
 * It looks at devices by address. Android's newer call for this only knows names, and two devices
 * can share one, or carry a name the owner has changed.
 */
@Suppress("DEPRECATION")
class CallRouter : InCallService() {
    private val app get() = application as App
    private val handler = Handler(Looper.getMainLooper())
    private val lookAgain = Runnable { follow() }
    private var follower: CallFollower? = null
    private var line = CallLine()
    private var devicesBefore: Set<String>? = null
    private var talking = false

    /** The device the app moved this call to, for the history. */
    private var movedTo: CallSound? = null

    private val callWatcher = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state == Call.STATE_ACTIVE && !talking) {
                talking = true
                happened(Event.CallAnswered)
            }
            if (state == Call.STATE_ACTIVE || state == Call.STATE_DIALING) moment()
        }
    }

    override fun onCallAdded(call: Call) {
        if (follower == null) {
            follower = CallFollower()
            talking = false
            movedTo = null
        }
        call.registerCallback(callWatcher, handler)
        if (call.state == Call.STATE_RINGING) happened(Event.CallRings)
        moment()
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callWatcher)
        if (calls.isNotEmpty()) return
        handler.removeCallbacks(lookAgain)
        follower = null
        app.call.value = null
        (movedTo as? CallSound.OnDevice)?.let {
            val name = app.runner.text().name(it.address)
            app.history.add(Entry(System.currentTimeMillis(), Mark.CALL, getString(R.string.history_call, name), device = it.address))
        }
        happened(Event.CallEnds)
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState) = follow()

    private fun happened(event: Event) {
        app.scope.launch { app.watcher.happened(event) }
    }

    private fun moment() {
        follower?.moment(SystemClock.elapsedRealtime())
        devicesBefore = null
        follow()
    }

    private fun follow() {
        val follower = follower ?: return
        val now = callAudioState ?: return
        val devices = now.supportedBluetoothDevices
        val addresses = devices.map { it.address }.toSet()
        if (addresses != devicesBefore) {
            // Rules about calls depend on the time and on who is connected, so ask at every moment.
            devicesBefore = addresses
            line = app.setup.now.line.under(app.setup.now.rules, currentWorld(app))
        }
        val sound = when (now.route) {
            CallAudioState.ROUTE_BLUETOOTH -> now.activeBluetoothDevice?.let { CallSound.OnDevice(it.address) }
                // While it rings, Android has not decided yet, and asking would only confuse it.
                ?: if (talking) CallSound.Unsettled else CallSound.Elsewhere

            CallAudioState.ROUTE_EARPIECE, CallAudioState.ROUTE_WIRED_HEADSET -> CallSound.OnPhone
            else -> CallSound.Elsewhere
        }
        app.call.value = sound
        val place = follower.next(SystemClock.elapsedRealtime(), sound, addresses, line)
        if (BuildConfig.DEBUG) Log.d(TAG, "sound=$sound devices=${devices.size} move=$place")
        when (place) {
            is CallSound.OnDevice -> devices.find { it.address == place.address }?.let(::requestBluetoothAudio)
            CallSound.OnPhone -> setAudioRoute(CallAudioState.ROUTE_WIRED_OR_EARPIECE)
            else -> return
        }
        movedTo = place
        // Android may ignore a request while it is still switching, and then says nothing.
        handler.removeCallbacks(lookAgain)
        handler.postDelayed(lookAgain, LOOK_AGAIN_MS)
    }

    private companion object {
        const val TAG = "CallRouter"
        const val LOOK_AGAIN_MS = 600L
    }
}
