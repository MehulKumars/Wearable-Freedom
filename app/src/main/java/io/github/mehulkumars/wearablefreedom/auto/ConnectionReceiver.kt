package io.github.mehulkumars.wearablefreedom.auto

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import io.github.mehulkumars.wearablefreedom.App
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Wakes the app when a Bluetooth device connects or leaves. Android starts the app for this and
 * lets it stop again afterwards, so nothing has to run in the background all day.
 */
class ConnectionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val since = SystemClock.elapsedRealtime()
        val came = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val app = context.applicationContext as App
        val setup = app.setup.now
        if (setup.rules.none { it.on } && setup.line.isEmpty) return
        val pending = goAsync()
        app.scope.launch {
            try {
                withTimeoutOrNull(9_000) {
                    if (!came) delay(DROPOUT_MS)
                    moveSwitches(app, came)
                    app.watcher.look(inTime = true, since)
                }
            } finally {
                pending.finish()
            }
        }
    }

    /** With a linked watch the sound moves during the call, so there is nothing to prepare. */
    private suspend fun moveSwitches(app: App, came: Boolean) {
        if (app.links.managesCalls() || app.setup.now.let { it.line.isEmpty && it.rules.isEmpty() }) return
        if (!came) return RecheckJob.afterLeaving(app)
        val outcome = app.keeper.apply()
        Reminder.after(app, outcome)
        if (outcome.afterCall) RecheckJob.afterCall(app)
    }

    companion object {
        /** Earphones drop out for a second now and then. That is not leaving. */
        const val DROPOUT_MS = 3_000L
    }
}
