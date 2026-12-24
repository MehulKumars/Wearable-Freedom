package io.github.mehulkumars.wearablefreedom.auto

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.calls.WatchLink
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.RuleStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * For phones without a linked watch: wakes the app when a Bluetooth device connects or leaves.
 * Android starts the app for this and lets it stop again afterwards, so nothing has to run in the
 * background all day.
 */
class ConnectionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        if (RuleStore(app).all().values.all { it == CallRule.LEAVE_ALONE }) return
        // With a linked watch the sound moves during the call, so there is nothing to prepare.
        if (WatchLink(app).isLinked()) return
        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                val pending = goAsync()
                app.scope.launch {
                    try {
                        withTimeoutOrNull(9_000) {
                            val outcome = RuleKeeper(app).apply()
                            Reminder.after(app, outcome)
                            if (outcome.afterCall) RecheckJob.afterCall(app)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }

            BluetoothDevice.ACTION_ACL_DISCONNECTED -> RecheckJob.afterLeaving(app)
        }
    }
}
