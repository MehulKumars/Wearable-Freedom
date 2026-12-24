package io.github.mehulkumars.wearablefreedom.auto

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import io.github.mehulkumars.wearablefreedom.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps the app awake for the second or two that a rule takes, and no longer.
 *
 * Android stops an app soon after it has woken it, and since Android 17 it also ignores volume
 * changes from an app without a screen or a service like this one. Android shows the notification
 * only when a service stays for ten seconds, so in practice nobody sees it.
 */
class AwakeService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.awake_channel), NotificationManager.IMPORTANCE_MIN),
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_rules)
            .setContentTitle(getString(R.string.awake_title))
            .build()
        try {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            running.value = true
        } catch (e: Exception) {
            // The rule still runs. Only a change of volume on Android 17 needs this service.
            Log.w("WearableFreedom", "Android did not allow the service", e)
            stopSelf()
        }
        if (users == 0) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running.value = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "awake"
        private const val ID = 2
        private val running = MutableStateFlow(false)

        /** Only touched on the main thread, where the service itself lives. */
        private var users = 0

        suspend fun during(context: Context, block: suspend () -> Unit) {
            val intent = Intent(context, AwakeService::class.java)
            withContext(Dispatchers.Main) {
                users++
                val started = running.value || runCatching { context.startForegroundService(intent) }
                    .onFailure { Log.i("WearableFreedom", "No service for this rule", it) }.isSuccess
                if (started) withTimeoutOrNull(1_500) { running.first { it } }
            }
            try {
                block()
            } finally {
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) {
                    // Stopping a service that has not reported in yet would crash the app. If that is
                    // the case, it finds nobody left and stops by itself.
                    if (--users == 0 && running.value) context.stopService(intent)
                }
            }
        }
    }
}
