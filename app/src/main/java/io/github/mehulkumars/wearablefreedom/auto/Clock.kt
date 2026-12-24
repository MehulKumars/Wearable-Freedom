package io.github.mehulkumars.wearablefreedom.auto

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.rules.Event
import io.github.mehulkumars.wearablefreedom.rules.nextClock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Wakes the app for rules about the time. There is one alarm, for the next moment that matters, and
 * none at all without such a rule. It does not use Android's exact alarms, which need a permission,
 * so on a sleeping phone a rule can start some minutes late.
 */
object Clock {
    internal const val MINUTE = "minute"
    internal const val DAY = "day"

    fun set(app: App) {
        val alarms = app.getSystemService(AlarmManager::class.java)
        val next = nextClock(app.setup.now.rules, LocalDateTime.now())
        val intent = Intent(app, ClockReceiver::class.java)
        if (next == null) {
            PendingIntent.getBroadcast(app, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE)
                ?.let(alarms::cancel)
            return
        }
        intent.putExtra(MINUTE, next.hour * 60 + next.minute).putExtra(DAY, next.dayOfWeek.value)
        alarms.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            PendingIntent.getBroadcast(app, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
    }
}

/** The alarm itself, and the moments at which Android forgets alarms or the time jumps. */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        val minute = intent.getIntExtra(Clock.MINUTE, -1)
        val day = intent.getIntExtra(Clock.DAY, -1)
        val pending = goAsync()
        app.scope.launch {
            try {
                Clock.set(app)
                if (minute >= 0) withTimeoutOrNull(9_000) {
                    if (!app.links.managesCalls()) app.keeper.apply()
                    app.watcher.happened(Event.Clock(minute, day))
                }
            } finally {
                pending.finish()
            }
        }
    }
}
