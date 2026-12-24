package io.github.mehulkumars.wearablefreedom.ui

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mehulkumars.wearablefreedom.calls.WatchLink
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuCalls
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    private var askedBefore = false
    private val askForDevices = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // After two refusals Android stops asking, and only the settings page helps.
        if (!granted && askedBefore && !shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)) {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        askedBefore = true
        model.refresh()
    }
    private val linkPrompt = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        model.refresh()
    }
    private val askForReminders = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val shizukuCame = Shizuku.OnBinderReceivedListener { model.refresh() }
    private val shizukuLeft = Shizuku.OnBinderDeadListener { model.refresh() }
    private val shizukuAnswered = Shizuku.OnRequestPermissionResultListener { _, _ -> model.refresh() }

    private val connections = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = model.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Shizuku.addBinderReceivedListener(shizukuCame)
        Shizuku.addBinderDeadListener(shizukuLeft)
        Shizuku.addRequestPermissionResultListener(shizukuAnswered)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            AppTheme {
                MainScreen(
                    state = state,
                    actions = Actions(
                        allowDevices = { askForDevices.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                        openBluetooth = { open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                        linkWatch = ::linkWatch,
                        haveNoWatch = model::haveNoWatch,
                        getShizuku = { open(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/"))) },
                        openShizuku = {
                            packageManager.getLaunchIntentForPackage(ShizukuCalls.SHIZUKU_PACKAGE)?.let(::open)
                        },
                        allowShizuku = { Shizuku.requestPermission(0) },
                        setRule = ::setRule,
                        doneByHand = model::doneByHand,
                        putEverythingBack = model::putEverythingBack,
                    ),
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val changes = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        // Android's Bluetooth process is not the system user, so it counts as another app here.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(connections, changes, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(connections, changes)
        }
        model.refresh()
    }

    override fun onStop() {
        unregisterReceiver(connections)
        super.onStop()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(shizukuCame)
        Shizuku.removeBinderDeadListener(shizukuLeft)
        Shizuku.removeRequestPermissionResultListener(shizukuAnswered)
        super.onDestroy()
    }

    private fun setRule(address: String, rule: CallRule) {
        // Only this rule moves switches while the app is closed, so only this one needs a reminder.
        if (rule == CallRule.WHEN_FREE && model.state.value.way == Way.Switches && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askForReminders.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        model.setRule(address, rule)
    }

    private fun linkWatch(address: String) = WatchLink(this).start(
        address = address,
        showPrompt = { linkPrompt.launch(IntentSenderRequest.Builder(it).build()) },
        failed = model::linkFailed,
    )

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No browser or no such settings page. The text on the screen still says what to do.
        }
    }
}
