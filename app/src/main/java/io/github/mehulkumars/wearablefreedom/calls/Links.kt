package io.github.mehulkumars.wearablefreedom.calls

import android.app.AppOpsManager
import android.bluetooth.BluetoothAdapter
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.util.Log

/**
 * The links between this app and the owner's devices, each made once, in a prompt from Android.
 *
 * A link with a **watch** lets the app manage calls, which includes choosing the device that carries
 * the sound. Android words that prompt the same for every watch app, so it also mentions contacts
 * and messages; an app only gets what its manifest asks for, and this one does not ask for those.
 *
 * A link with **any device** makes Android wake the app whenever that device comes or goes, even on
 * phones that otherwise stop apps to save battery.
 */
class Links(private val context: Context) {
    private val manager = context.getSystemService(CompanionDeviceManager::class.java)

    fun arePossible() = manager != null &&
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)

    /** Asks about the right itself, because that is what makes Android tell [CallRouter] about calls. */
    fun managesCalls(): Boolean = try {
        context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(MANAGE_CALLS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    } catch (_: IllegalArgumentException) {
        false
    }

    /** The linked devices, by address. */
    fun devices(): Set<String> {
        val manager = manager ?: return emptySet()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.myAssociations.mapNotNull { it.deviceMacAddress?.toString()?.uppercase() }
            } else {
                @Suppress("DEPRECATION")
                manager.associations.map { it.uppercase() }.filter(BluetoothAdapter::checkBluetoothAddress)
            }
        }.getOrDefault(emptyList()).toSet()
    }

    /** Has Android look for the device, then hands its prompt to [showPrompt]. */
    fun start(address: String, asWatch: Boolean, showPrompt: (IntentSender) -> Unit, failed: (String) -> Unit) {
        val request = AssociationRequest.Builder()
            .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(address).build())
            .setSingleDevice(true)
            .apply { if (asWatch) setDeviceProfile(AssociationRequest.DEVICE_PROFILE_WATCH) }
            .build()
        val callback = object : CompanionDeviceManager.Callback() {
            // Newer Android versions call a newer method, which passes the prompt on to this one.
            @Deprecated("Deprecated in Java")
            override fun onDeviceFound(prompt: IntentSender) = showPrompt(prompt)

            override fun onFailure(error: CharSequence?) = failed(error?.toString().orEmpty())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager?.associate(request, context.mainExecutor, callback)
        } else {
            @Suppress("DEPRECATION")
            manager?.associate(request, callback, null)
        }
    }

    /** Asks Android to wake the app for every linked device. Asking twice does no harm. */
    fun watchForDevices() {
        val manager = manager ?: return
        for (address in devices()) {
            // The newer way starts with Android 16, which still understands this one.
            @Suppress("DEPRECATION")
            runCatching { manager.startObservingDevicePresence(address) }
                .onFailure { Log.w("WearableFreedom", "Android will not wake the app for a device", it) }
        }
    }

    fun removeAll() {
        val manager = manager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.myAssociations.forEach { manager.disassociate(it.id) }
        } else {
            @Suppress("DEPRECATION")
            manager.associations.filter(BluetoothAdapter::checkBluetoothAddress).forEach(manager::disassociate)
        }
    }

    private companion object {
        /** AppOpsManager.OPSTR_MANAGE_ONGOING_CALLS, which is hidden from apps. */
        const val MANAGE_CALLS = "android:manage_ongoing_calls"
    }
}
