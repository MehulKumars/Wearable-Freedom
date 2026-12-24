package io.github.mehulkumars.wearablefreedom.switcher

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.Process
import io.github.mehulkumars.wearablefreedom.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.UUID

enum class ShizukuState {
    /** Android 12, where Shizuku has the right to move the switch only on a rooted phone. */
    NO_USE,
    NOT_INSTALLED,
    NOT_RUNNING,
    NEEDS_PERMISSION,
    READY,
}

/** Reaches [CallsSwitchService] through Shizuku. */
class ShizukuCalls(private val context: Context) {

    fun state(): ShizukuState = when {
        Build.VERSION.SDK_INT < CallsSwitch.FIRST_ANDROID && !runsAsRoot() -> ShizukuState.NO_USE
        !Shizuku.pingBinder() -> if (isInstalled()) ShizukuState.NOT_RUNNING else ShizukuState.NOT_INSTALLED
        Shizuku.isPreV11() -> ShizukuState.NOT_RUNNING
        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> ShizukuState.NEEDS_PERMISSION
        else -> ShizukuState.READY
    }

    /** Shizuku reports in a moment after the app's process starts, so give it that moment. */
    suspend fun settledState(): ShizukuState {
        if (!Shizuku.pingBinder() && isInstalled()) {
            val arrived = CompletableDeferred<Unit>()
            val listener = Shizuku.OnBinderReceivedListener { arrived.complete(Unit) }
            Shizuku.addBinderReceivedListenerSticky(listener)
            withTimeoutOrNull(2_500) { arrived.await() }
            Shizuku.removeBinderReceivedListener(listener)
        }
        return state()
    }

    /**
     * Starts the service, runs [block] and stops the service again, so nothing stays behind.
     *
     * Every visit gets its own tag. Shizuku's library keeps one entry per tag, and when a visit
     * follows closely on another with the same tag, the late notice that the first service has
     * ended also throws away the second visit's connection.
     */
    suspend fun <T> use(block: (ICallsSwitch) -> T): T = turn.withLock {
        val args = Shizuku.UserServiceArgs(ComponentName(context, CallsSwitchService::class.java))
            .daemon(false)
            .processNameSuffix("calls")
            .tag("calls-${UUID.randomUUID()}")
            .version(BuildConfig.VERSION_CODE)
        val connected = CompletableDeferred<ICallsSwitch>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                connected.complete(ICallsSwitch.Stub.asInterface(binder))
            }

            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        Shizuku.bindUserService(args, connection)
        try {
            val service = withTimeout(6_000) { connected.await() }
            withContext(Dispatchers.IO) { block(service) }
        } finally {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
        }
    }

    private fun runsAsRoot() = Shizuku.pingBinder() && Shizuku.getUid() == Process.ROOT_UID

    private fun isInstalled() = try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private val turn = Mutex()
    }
}
