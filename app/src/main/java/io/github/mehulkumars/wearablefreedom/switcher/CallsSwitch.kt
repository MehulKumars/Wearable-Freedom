package io.github.mehulkumars.wearablefreedom.switcher

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Process
import androidx.annotation.RequiresApi
import java.io.Closeable
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The "Phone calls" switch on a device's page in Bluetooth settings.
 *
 * Android keeps the switch as the connection policy of the headset profile and only lets the
 * system and the adb shell change it. This class therefore works only inside a process that runs
 * as the shell user: the one Shizuku starts for [CallsSwitchService], or `adb shell` through
 * [CallsSwitchCli]. Android stores the position itself, so it outlives the process, the app and
 * a restart of the phone.
 */
// Android blocks these calls in processes that belong to an app. The shell's processes are exempt,
// and scripts/ci-emulator.sh checks on real Android versions that they work there.
@SuppressLint("MissingPermission", "PrivateApi", "DiscouragedPrivateApi", "BlockedPrivateApi")
internal class CallsSwitch private constructor(
    val adapter: BluetoothAdapter,
    val headset: BluetoothProfile,
) : Closeable {

    fun isOn(address: String): Boolean = policy(address) != POLICY_FORBIDDEN

    fun set(address: String, on: Boolean): Boolean {
        val policy = if (on) POLICY_ALLOWED else POLICY_FORBIDDEN
        unwrapped {
            headset.javaClass
                .getMethod("setConnectionPolicy", BluetoothDevice::class.java, Int::class.javaPrimitiveType)
                .invoke(headset, adapter.getRemoteDevice(address), policy)
        }
        return isOn(address) == on
    }

    /** Asks Android to connect or disconnect everything the device can do. The answer only means "I will try". */
    fun connect(address: String, connect: Boolean): Boolean {
        val device = adapter.getRemoteDevice(address)
        val answer = unwrapped {
            BluetoothDevice::class.java.getMethod(if (connect) "connect" else "disconnect").invoke(device)
        }
        return answer == BluetoothStatusCodes.SUCCESS
    }

    fun pairedDevices(): List<BluetoothDevice> = adapter.bondedDevices.orEmpty().toList()

    override fun close() = adapter.closeProfileProxy(BluetoothProfile.HEADSET, headset)

    private fun policy(address: String): Int = unwrapped {
        headset.javaClass
            .getMethod("getConnectionPolicy", BluetoothDevice::class.java)
            .invoke(headset, adapter.getRemoteDevice(address)) as Int
    }

    companion object {
        // BluetoothProfile.CONNECTION_POLICY_*, which are hidden from apps.
        private const val POLICY_FORBIDDEN = 0
        private const val POLICY_ALLOWED = 100
        private const val SHELL_PACKAGE = "com.android.shell"
        private const val ROOT_PACKAGE = "root"

        /** The first Android version whose shell may move the switch. */
        const val FIRST_ANDROID = Build.VERSION_CODES.TIRAMISU

        /** Must not run on the main thread, which delivers the answer this waits for. */
        fun open(): CallsSwitch {
            // Android 12 knows the switch but does not let the shell near it.
            check(Build.VERSION.SDK_INT >= FIRST_ANDROID || Process.myUid() == Process.ROOT_UID) {
                "Android 12 only lets you move this switch by hand, in Bluetooth settings"
            }
            registerBluetoothServices()
            val context = ShellContext(systemContext())
            val adapter = adapterFor(context) ?: error("This phone has no Bluetooth")
            check(adapter.isEnabled) { "Bluetooth is off" }

            var headset: BluetoothProfile? = null
            val answered = CountDownLatch(1)
            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    headset = proxy
                    answered.countDown()
                }

                override fun onServiceDisconnected(profile: Int) = Unit
            }
            check(adapter.getProfileProxy(context, listener, BluetoothProfile.HEADSET)) {
                "Android refused access to its headset settings"
            }
            answered.await(5, TimeUnit.SECONDS)
            return CallsSwitch(adapter, headset ?: error("Android's headset settings did not answer"))
        }

        private fun adapterFor(context: Context): BluetoothAdapter? = try {
            BluetoothAdapter::class.java
                .getDeclaredMethod("createAdapter", AttributionSource::class.java)
                .apply { isAccessible = true }
                .let { unwrapped { it.invoke(null, context.attributionSource) } } as BluetoothAdapter?
        } catch (_: NoSuchMethodException) {
            // Android 17 no longer has it. Its Bluetooth manager makes an adapter from the context.
            BluetoothManager::class.java
                .getDeclaredConstructor(Context::class.java)
                .apply { isAccessible = true }
                .let { unwrapped { it.newInstance(context) } }
                .adapter
        }

        /**
         * Apps get this done while they start; a bare shell process does not. Android 12 looks the
         * service up on its own and has neither class.
         */
        private fun registerBluetoothServices() {
            val initializer = runCatching {
                Class.forName("android.bluetooth.BluetoothFrameworkInitializer")
            }.getOrNull() ?: return
            val manager = runCatching {
                Class.forName("android.os.BluetoothServiceManager")
            }.getOrNull() ?: return
            val current = initializer.getMethod("getBluetoothServiceManager").invoke(null)
            if (current == null) {
                initializer.getMethod("setBluetoothServiceManager", manager)
                    .invoke(null, manager.getConstructor().newInstance())
            }
        }

        /** A process without an app must call this once on its main thread before [open]. */
        fun systemContext(): Context {
            val activityThread = Class.forName("android.app.ActivityThread")
            val thread = activityThread.getMethod("currentActivityThread").invoke(null)
                ?: activityThread.getMethod("systemMain").invoke(null)
            return activityThread.getMethod("getSystemContext").invoke(thread) as Context
        }

        private inline fun <T> unwrapped(call: () -> T): T = try {
            call()
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }
    }

    /** Signs requests with the shell's name, because Android checks that name and user match. */
    private class ShellContext(base: Context) : ContextWrapper(base) {
        private val shellPackage = if (Process.myUid() == Process.ROOT_UID) ROOT_PACKAGE else SHELL_PACKAGE

        override fun getPackageName() = shellPackage
        override fun getOpPackageName() = shellPackage
        override fun getAttributionTag(): String? = null
        override fun getAttributionSource(): AttributionSource =
            AttributionSource.Builder(Process.myUid()).setPackageName(shellPackage).build()

        override fun getApplicationContext(): Context = this

        /** Android's Bluetooth manager asks for a context of its own, which has to keep the shell's name. */
        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        override fun createDeviceContext(deviceId: Int): Context = this
    }
}
