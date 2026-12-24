package io.github.mehulkumars.wearablefreedom.auto

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.rules.Action
import io.github.mehulkumars.wearablefreedom.rules.Event
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Sound
import io.github.mehulkumars.wearablefreedom.store.Entry
import io.github.mehulkumars.wearablefreedom.store.Mark
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState
import io.github.mehulkumars.wearablefreedom.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** Does what a rule says, and writes down what came of it. */
class Runner(private val app: App) {
    private val audio = app.getSystemService(AudioManager::class.java)

    /** @property visible whether a screen of this app is open, which decides what Android allows */
    @Volatile
    var visible = false

    fun text() = RuleText(app.resources, app.setup.now.looks, app)

    /** @param since when the thing happened that started the rule, for telling how quick it was */
    suspend fun run(rule: Rule, event: Event?, since: Long): Entry {
        // Rules about who gets calls hold by themselves. There is nothing to do for them here.
        val steps = rule.actions.filter { it !is Action.Calls }
        val text = text()
        val done = mutableListOf<String>()
        val problems = mutableListOf<String>()
        if (steps.isNotEmpty()) AwakeService.during(app) {
            // Music only reaches a device a moment after it connects. Until then the volume that
            // would change is the phone's own.
            val device = (event as? Event.Connected)?.device
            val arrived = device == null || steps.none(::isAboutMusic) || soundReaches(device)
            for (step in steps) {
                val problem = if (!arrived && isAboutMusic(step)) {
                    app.getString(R.string.problem_no_music, text.name(device.orEmpty()))
                } else {
                    try {
                        perform(step)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        app.getString(R.string.problem_android, e.message ?: e.javaClass.simpleName)
                    }
                }
                if (problem == null) done += text.action(step) else problems += problem
            }
        }
        done += rule.actions.filterIsInstance<Action.Calls>().map(text::action)
        val seconds = (SystemClock.elapsedRealtime() - since) / 1000f
        val detail = buildList {
            if (done.isNotEmpty()) add(text.capital(text.list(done)))
            addAll(problems)
            if (steps.isNotEmpty() && problems.isEmpty()) add(app.getString(R.string.history_took, seconds))
        }.joinToString("\n")
        return Entry(System.currentTimeMillis(), if (problems.isEmpty()) Mark.RULE else Mark.PROBLEM, text.title(rule), detail, event?.device)
            .also(app.history::add)
    }

    private fun isAboutMusic(action: Action) =
        action is Action.SetVolume && action.sound == Sound.MUSIC || action == Action.Music(play = true)

    /** @return what went wrong, or null when it worked */
    private suspend fun perform(action: Action): String? = when (action) {
        is Action.SetVolume -> setVolume(action.sound, action.percent)
        is Action.Music -> {
            val key = if (action.play) KeyEvent.KEYCODE_MEDIA_PLAY else KeyEvent.KEYCODE_MEDIA_PAUSE
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            null
        }

        is Action.Ringer -> {
            val wanted = if (action.vibrate) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
            try {
                audio.ringerMode = wanted
            } catch (_: SecurityException) {
                // Only the owner may end Do Not Disturb.
            }
            if (audio.ringerMode == wanted) null else app.getString(R.string.problem_ringer)
        }

        is Action.OpenApp -> openApp(action)
        is Action.Remind -> if (notify(action.text, null)) null else app.getString(R.string.problem_notifications)
        is Action.Connect -> connect(action.device, action.connect)
        is Action.Calls -> null
    }

    private suspend fun setVolume(sound: Sound, percent: Int): String? {
        val streams = when (sound) {
            Sound.MUSIC -> listOf(AudioManager.STREAM_MUSIC)
            // A call has one volume on the phone and another one on Bluetooth.
            Sound.CALL -> listOf(AudioManager.STREAM_VOICE_CALL, BLUETOOTH_CALL)
            Sound.RING -> listOf(AudioManager.STREAM_RING)
        }
        repeat(3) { attempt ->
            if (attempt > 0) delay(300)
            val worked = streams.map { stream ->
                runCatching {
                    val max = audio.getStreamMaxVolume(stream)
                    // Below one, the ringer would turn on Do Not Disturb.
                    val wanted = (max * percent / 100f).roundToInt().coerceIn(if (sound == Sound.MUSIC) 0 else 1, max)
                    audio.setStreamVolume(stream, wanted, 0)
                    audio.getStreamVolume(stream) == wanted
                }.getOrDefault(false)
            }
            if (worked.any { it }) return null
        }
        return app.getString(R.string.problem_volume)
    }

    /** Waits until music really comes out of [device]. */
    private suspend fun soundReaches(device: String): Boolean {
        val name = app.setup.now.looks[device]?.seenAs
        val asked = SystemClock.elapsedRealtime()
        val arrived = withTimeoutOrNull(ROUTE_PATIENCE_MS) {
            while (true) {
                val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type in BLUETOOTH_OUTPUTS }
                if (outputs.any { it.address.equals(device, ignoreCase = true) || it.productName?.toString() == name }) break
                // Some phones hide the address and shorten the name. After a while, any one will do.
                if (outputs.isNotEmpty() && SystemClock.elapsedRealtime() - asked > 3_000) break
                delay(100)
            }
            true
        } ?: return false
        // Android puts back the device's own last volume right after it arrives.
        delay(300)
        return arrived
    }

    private fun openApp(action: Action.OpenApp): String? {
        val intent = app.packageManager.getLaunchIntentForPackage(action.app)
            ?: return app.getString(R.string.problem_app_gone, action.label)
        // Android lets an app that is linked with a device open screens from the background.
        if (visible || app.links.devices().isNotEmpty()) {
            app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return null
        }
        return if (notify(app.getString(R.string.open_app_tap, action.label), intent)) null else app.getString(R.string.problem_notifications)
    }

    suspend fun connect(device: String, connect: Boolean): String? {
        if (app.shizuku.settledState() != ShizukuState.READY) return app.getString(R.string.problem_shizuku)
        val accepted = app.shizuku.use { it.connect(device, connect) }
        if (!accepted) return app.getString(R.string.problem_connect, text().name(device))
        // Ten seconds is how long Android itself keeps calling a device that does not answer.
        val done = withTimeoutOrNull(10_000) {
            while ((device in app.paired.connected()) != connect) delay(200)
            true
        }
        return if (done == true) null else app.getString(R.string.problem_connect, text().name(device))
    }

    private fun notify(message: String, open: Intent?): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, app.getString(R.string.rules_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val target = open ?: Intent(app, MainActivity::class.java)
        manager.notify(
            message.hashCode(),
            Notification.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_rules)
                .setContentTitle(message)
                .setStyle(Notification.BigTextStyle().bigText(message))
                .setContentIntent(PendingIntent.getActivity(app, message.hashCode(), target, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build(),
        )
        return true
    }

    private companion object {
        const val CHANNEL = "rules"
        const val ROUTE_PATIENCE_MS = 12_000L

        /** AudioManager.STREAM_BLUETOOTH_SCO, which is hidden from apps. */
        const val BLUETOOTH_CALL = 6
        val BLUETOOTH_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID,
        )
    }
}
