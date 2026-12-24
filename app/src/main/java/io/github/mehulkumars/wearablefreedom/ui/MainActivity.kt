package io.github.mehulkumars.wearablefreedom.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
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
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mehulkumars.wearablefreedom.App
import io.github.mehulkumars.wearablefreedom.devices.PairedDevices
import io.github.mehulkumars.wearablefreedom.rules.Action
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Shade
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuCalls
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    private var askedBefore = false
    private val askForDevices = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // After two refusals Android stops asking, and only the settings page helps.
        if (!granted && askedBefore && !shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)) {
            open(appSettings())
        }
        askedBefore = true
        model.refresh()
    }
    private val linkPrompt = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { model.refresh() }
    private val askForNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && notificationsAskedByHand) open(appSettings())
        model.refresh()
    }
    private var notificationsAskedByHand = false
    private val saveCopy = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(model::saveCopy) }
    private val openCopy = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::openCopy) }

    private val shizukuCame = Shizuku.OnBinderReceivedListener { model.refresh() }
    private val shizukuLeft = Shizuku.OnBinderDeadListener { model.refresh() }
    private val shizukuAnswered = Shizuku.OnRequestPermissionResultListener { _, _ -> model.refresh() }

    private val changes = object : BroadcastReceiver() {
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
            val dark = when (state.setup.shade) {
                Shade.SYSTEM -> isSystemInDarkTheme()
                else -> state.setup.shade == Shade.DARK
            }
            LaunchedEffect(dark) {
                // The clock and battery at the top have to be readable on the shade chosen here.
                val bars = if (dark) SystemBarStyle.dark(TRANSPARENT) else SystemBarStyle.light(TRANSPARENT, TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            val actions = remember { actions() }
            AppTheme(state.setup.shade, state.setup.phoneColours) { AppScreen(state, actions) }
        }
    }

    private fun actions() = Actions(
        allowDevices = { askForDevices.launch(Manifest.permission.BLUETOOTH_CONNECT) },
        allowNotifications = { askForNotifications(byHand = true) },
        openBluetooth = { open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        openAutostart = { if (Autostart.pages().none(::open)) open(appSettings()) },
        openBattery = { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
        link = ::link,
        setNoWatch = model::setNoWatch,
        getShizuku = { open(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/"))) },
        openShizuku = {
            open(packageManager.getLaunchIntentForPackage(ShizukuCalls.SHIZUKU_PACKAGE) ?: Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        },
        allowShizuku = { Shizuku.requestPermission(0) },
        setCalls = model::setCalls,
        setOrder = model::setOrder,
        doneByHand = model::doneByHand,
        connect = { address, connect -> model.connect(address, connect) { open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } },
        playSound = model::playSound,
        setLook = model::setLook,
        saveRule = ::saveRule,
        deleteRule = model::deleteRule,
        lastWord = model::lastWord,
        tryRule = model::tryRule,
        clearHistory = model::clearHistory,
        setShade = model::setShade,
        setPhoneColours = model::setPhoneColours,
        setKeepHistory = model::setKeepHistory,
        saveCopy = { saveCopy.launch("wearable-freedom.json") },
        openCopy = { openCopy.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
        openSource = { open(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/MehulKumars/Wearable-Freedom"))) },
        putEverythingBack = model::putEverythingBack,
        messageShown = model::messageShown,
    )

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(PairedDevices.BATTERY_CHANGED)
        }
        // Android's Bluetooth process is not the system user, so it counts as another app here.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(changes, filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(changes, filter)
        }
        (application as App).runner.visible = true
        model.refresh(opened = true)
    }

    override fun onStop() {
        (application as App).runner.visible = false
        model.playSound(null)
        unregisterReceiver(changes)
        super.onStop()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(shizukuCame)
        Shizuku.removeBinderDeadListener(shizukuLeft)
        Shizuku.removeRequestPermissionResultListener(shizukuAnswered)
        super.onDestroy()
    }

    private fun saveRule(rule: Rule) {
        // Asked for at the moment it starts to matter, and not before.
        if (rule.on && rule.actions.any { it is Action.Remind || it is Action.OpenApp }) askForNotifications(byHand = false)
        model.saveRule(rule)
    }

    private fun askForNotifications(byHand: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        notificationsAskedByHand = byHand
        askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun link(address: String, asWatch: Boolean) = (application as App).links.start(
        address = address,
        asWatch = asWatch,
        showPrompt = { linkPrompt.launch(IntentSenderRequest.Builder(it).build()) },
        failed = model::linkFailed,
    )

    private fun appSettings() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

    /** @return whether there was such a page. If not, the text on the screen still says what to do. */
    private fun open(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private companion object {
        const val TRANSPARENT = android.graphics.Color.TRANSPARENT
    }
}
