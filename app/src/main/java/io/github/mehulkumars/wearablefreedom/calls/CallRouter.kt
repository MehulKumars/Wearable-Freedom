package io.github.mehulkumars.wearablefreedom.calls

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.util.Log
import io.github.mehulkumars.wearablefreedom.BuildConfig
import io.github.mehulkumars.wearablefreedom.rules.CallFollower
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.CallSound
import io.github.mehulkumars.wearablefreedom.rules.RuleStore

/**
 * Moves the sound of a call to the device the owner chose. Android starts this service when a call
 * begins and stops it afterwards, so it needs no background work of its own.
 *
 * It looks at devices by address. Android's newer call for this only knows names, and two devices
 * can share one, or carry a name the owner has changed.
 */
@Suppress("DEPRECATION")
class CallRouter : InCallService() {
    private val handler = Handler(Looper.getMainLooper())
    private val lookAgain = Runnable { follow() }
    private var follower: CallFollower? = null

    private val callWatcher = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state == Call.STATE_ACTIVE || state == Call.STATE_DIALING) moment()
        }
    }

    override fun onCallAdded(call: Call) {
        if (follower == null) {
            val rules = RuleStore(this).all().filterValues { it != CallRule.LEAVE_ALONE }
            if (rules.isEmpty()) return
            follower = CallFollower(rules)
        }
        call.registerCallback(callWatcher, handler)
        moment()
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callWatcher)
        if (calls.isEmpty()) {
            handler.removeCallbacks(lookAgain)
            follower = null
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState) = follow()

    private fun moment() {
        follower?.moment(SystemClock.elapsedRealtime())
        follow()
    }

    private fun follow() {
        val follower = follower ?: return
        val now = callAudioState ?: return
        val devices = now.supportedBluetoothDevices
        val sound = when (now.route) {
            CallAudioState.ROUTE_BLUETOOTH ->
                now.activeBluetoothDevice?.let { CallSound.OnDevice(it.address) } ?: CallSound.Elsewhere

            CallAudioState.ROUTE_EARPIECE, CallAudioState.ROUTE_WIRED_HEADSET -> CallSound.OnPhone
            else -> CallSound.Elsewhere
        }
        val place = follower.next(SystemClock.elapsedRealtime(), sound, devices.map { it.address }.toSet())
        if (BuildConfig.DEBUG) Log.d(TAG, "sound=$sound devices=${devices.size} move=$place")
        when (place) {
            is CallSound.OnDevice -> devices.find { it.address == place.address }?.let(::requestBluetoothAudio)
            CallSound.OnPhone -> setAudioRoute(CallAudioState.ROUTE_WIRED_OR_EARPIECE)
            CallSound.Elsewhere, null -> return
        }
        // Android may ignore a request while it is still switching, and then says nothing.
        handler.removeCallbacks(lookAgain)
        handler.postDelayed(lookAgain, LOOK_AGAIN_MS)
    }

    private companion object {
        const val TAG = "CallRouter"
        const val LOOK_AGAIN_MS = 600L
    }
}
