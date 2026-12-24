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

/**
 * The one-time link between this app and the owner's watch.
 *
 * Android lets the companion app of a watch manage calls, which includes choosing the device that
 * carries the sound. The owner grants it in a single system prompt. Android words that prompt the
 * same for every watch app, so it also mentions contacts and messages; an app only gets what its
 * manifest asks for, and this one does not ask for those.
 */
class WatchLink(private val context: Context) {
    private val manager = context.getSystemService(CompanionDeviceManager::class.java)

    fun isPossible() = manager != null &&
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)

    /** Asks about the right itself, because that is what makes Android tell [CallRouter] about calls. */
    fun isLinked(): Boolean = try {
        context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(MANAGE_CALLS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    } catch (_: IllegalArgumentException) {
        false
    }

    /** Has Android look for the watch, then hands its prompt to [showPrompt]. */
    fun start(address: String, showPrompt: (IntentSender) -> Unit, failed: (String) -> Unit) {
        val request = AssociationRequest.Builder()
            .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(address).build())
            .setSingleDevice(true)
            .setDeviceProfile(AssociationRequest.DEVICE_PROFILE_WATCH)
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

    fun remove() {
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
