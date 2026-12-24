package io.github.mehulkumars.wearablefreedom.store

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit

/** What the app last saw. Unlike the owner's choices, all of this can be found out again. */
class Memory(private val context: Context) {
    private val seen = context.getSharedPreferences("seen", Context.MODE_PRIVATE)
    private val switches = context.getSharedPreferences("switches", Context.MODE_PRIVATE)

    /** The devices that were connected at the last look, or null when the phone has restarted since. */
    fun connected(): Set<String>? =
        if (seen.getInt("boot", -1) == boot()) seen.getStringSet("connected", null)?.toSet() else null

    fun rememberConnected(devices: Set<String>, now: Long = System.currentTimeMillis()) = seen.edit {
        val left = connected().orEmpty() - devices
        putInt("boot", boot())
        putStringSet("connected", devices)
        (devices + left).forEach { putLong("last $it", now) }
    }

    /** When the device was last connected. */
    fun lastSeen(device: String): Long? = seen.getLong("last $device", 0).takeIf { it > 0 }

    fun battery(device: String): Int? = seen.getInt("battery $device", -1).takeIf { it >= 0 }

    fun rememberBattery(device: String, percent: Int) = seen.edit { putInt("battery $device", percent) }

    /** Where this app last saw or put each calls switch. */
    fun switches(): Map<String, Boolean> =
        switches.all.mapNotNull { (address, on) -> (on as? Boolean)?.let { address to it } }.toMap()

    fun rememberSwitches(positions: Map<String, Boolean>) = switches.edit {
        positions.forEach { (address, on) -> putBoolean(address, on) }
    }

    /** So that a stopped Shizuku leads to one reminder, not one for every time earphones connect. */
    var reminded: Boolean
        get() = seen.getBoolean("reminded", false)
        set(value) = seen.edit { putBoolean("reminded", value) }

    private fun boot() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}
