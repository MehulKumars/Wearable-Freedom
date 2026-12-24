package io.github.mehulkumars.wearablefreedom.devices

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Plays a bright chirp again and again on one device, to find it by ear. */
class FindSound(private val context: Context) {
    private var track: AudioTrack? = null

    /** @return false when the device does not play sound for this phone */
    fun start(address: String): Boolean {
        stop()
        val output = context.getSystemService(AudioManager::class.java)
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type in OUTPUTS }
            .let { outputs -> outputs.find { it.address.equals(address, ignoreCase = true) } ?: outputs.singleOrNull() }
            ?: return false
        val sound = chirp()
        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setBufferSizeInBytes(sound.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            .apply {
                write(sound, 0, sound.size)
                setLoopPoints(0, sound.size, -1)
                preferredDevice = output
                play()
            }
        return true
    }

    fun stop() {
        track?.release()
        track = null
    }

    /** Two rising notes and a pause. High notes are the easiest to place in a room. */
    private fun chirp() = ShortArray(RATE) { i ->
        val t = i.toDouble() / RATE
        val note = when (t) {
            in 0.0..0.16 -> t to 2_000.0
            in 0.22..0.38 -> t - 0.22 to 2_800.0
            else -> return@ShortArray 0
        }
        // Soft edges, so that it chirps and does not click.
        val volume = min(1.0, min(note.first, 0.16 - note.first) / 0.015)
        (sin(2 * PI * note.second * t) * volume * 0.7 * Short.MAX_VALUE).toInt().toShort()
    }

    private companion object {
        const val RATE = 44_100
        val OUTPUTS = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }
}
