package io.github.mehulkumars.wearablefreedom.auto

import android.media.AudioManager
import android.os.BatteryManager
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.rules.World
import java.time.LocalDateTime

/** Looks at the phone and says what is true right now. */
fun currentWorld(app: App, now: LocalDateTime = LocalDateTime.now()) = World(
    connected = app.paired.connected(),
    minute = now.hour * 60 + now.minute,
    day = now.dayOfWeek.value,
    musicPlaying = app.getSystemService(AudioManager::class.java).isMusicActive,
    charging = app.getSystemService(BatteryManager::class.java).isCharging,
)
