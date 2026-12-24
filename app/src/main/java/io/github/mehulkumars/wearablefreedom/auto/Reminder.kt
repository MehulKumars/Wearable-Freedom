package io.github.mehulkumars.wearablefreedom.auto

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.rules.RuleStore
import io.github.mehulkumars.wearablefreedom.ui.MainActivity

/** Tells the owner, once, that calls may go to the wrong device until they step in. */
object Reminder {
    private const val CHANNEL = "attention"
    private const val ID = 1

    /** The app is open and shows the same thing, so a leftover reminder can go once it is solved. */
    fun clear(context: Context, outcome: Outcome) {
        if (outcome.byHand.isEmpty() && outcome.failure == null) {
            context.getSystemService(NotificationManager::class.java).cancel(ID)
        }
    }

    fun after(context: Context, outcome: Outcome) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (outcome.byHand.isEmpty()) return clear(context, outcome)
        val store = RuleStore(context)
        if (store.reminded || !isAllowed(context)) return
        store.reminded = true

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.reminder_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_earphones)
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(context.getString(R.string.reminder_text))
                .setStyle(Notification.BigTextStyle().bigText(context.getString(R.string.reminder_text)))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun isAllowed(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}
