package io.github.mehulkumars.wearablefreedom.calls

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.media.AudioDeviceInfo
import android.media.AudioManager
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
    private val bluetooth get() = getSystemService(BluetoothManager::class.java)?.adapter
    private val handler = Handler(Looper.getMainLooper())
    private val lookAgain = Runnable { follow() }
    private val variant by lazy { runCatching { java.io.File(filesDir, "variant").readText().trim() }.getOrDefault("") }
    private var follower: CallFollower? = null
    private var line = CallLine()
    private var devicesBefore: Set<String>? = null
    private var talking = false

    /** The device the app moved this call to, for the history. */
    private var movedTo: CallSound? = null

    /** Knows whether sound really reaches a headset. Null until Android has connected it. */
    private var headsets: BluetoothHeadset? = null

    private val headsetWatcher = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            headsets = proxy as? BluetoothHeadset
        }

        override fun onServiceDisconnected(profile: Int) {
            headsets = null
        }
    }

    private val callWatcher = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state == Call.STATE_ACTIVE && !talking) {
                talking = true
                happened(Event.CallAnswered)
            }
            if (state == Call.STATE_ACTIVE || state == Call.STATE_DIALING) moment()
        }
    }

    override fun onCreate() {
        super.onCreate()
        bluetooth?.getProfileProxy(this, headsetWatcher, BluetoothProfile.HEADSET)
    }

    override fun onDestroy() {
        handler.removeCallbacks(lookAgain)
        headsets?.let { bluetooth?.closeProfileProxy(BluetoothProfile.HEADSET, it) }
        super.onDestroy()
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
            // A tablet has nothing but its speaker, so there it is nobody's choice.
            CallAudioState.ROUTE_SPEAKER -> if (now.supportedRouteMask and QUIET_ROUTES == 0) CallSound.OnPhone else CallSound.Elsewhere
            else -> CallSound.Elsewhere
        }
        app.call.value = sound
        if ('r' in variant && !talking) return
        follower.quiet = if ('q' in variant) 1_500 else CallFollower.QUIET_MS
        val heard = now.activeBluetoothDevice.takeIf { sound is CallSound.OnDevice }?.let(::hears)
        val step = follower.next(SystemClock.elapsedRealtime(), sound, addresses, line, heard)
        if (BuildConfig.DEBUG) Log.d(TAG, "[$variant] sound=$sound heard=$heard devices=${devices.size} $step")
        handler.removeCallbacks(lookAgain)
        step.lookAgainIn?.let { handler.postDelayed(lookAgain, it) }
        when (val place = step.move) {
            is CallSound.OnDevice -> devices.find { it.address == place.address }?.let {
                if ('p' in variant && sound is CallSound.OnDevice) {
                    setAudioRoute(QUIET_ROUTES)
                    handler.postDelayed({ requestBluetoothAudio(it) }, 700)
                } else {
                    requestBluetoothAudio(it)
                }
            }
            CallSound.OnPhone -> setAudioRoute(QUIET_ROUTES)
            else -> return
        }
        movedTo = step.move
    }

    /** Whether the call really plays on this device. Null before it is picked up, and when Android does not say. */
    @SuppressLint("MissingPermission")
    private fun hears(device: BluetoothDevice): Boolean? {
        val headsets = headsets
        // Earphones on Bluetooth LE Audio play calls in another way, which this cannot see.
        val usesLowEnergy = getSystemService(AudioManager::class.java)?.communicationDevice?.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        if (!talking || headsets == null || usesLowEnergy || !app.paired.isAllowed()) return null
        return runCatching {
            if (headsets.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED) headsets.isAudioConnected(device) else null
        }.getOrNull()
    }

    private companion object {
        const val TAG = "CallRouter"
        const val QUIET_ROUTES = CallAudioState.ROUTE_WIRED_OR_EARPIECE
    }
}
