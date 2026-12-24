package io.github.mehulkumars.wearablefreedom.ui

import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.CallSound
import io.github.mehulkumars.wearablefreedom.rules.Look
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Setup
import io.github.mehulkumars.wearablefreedom.rules.Shade
import io.github.mehulkumars.wearablefreedom.store.Entry
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState

/** One device as the screens show it. */
data class DeviceView(
    val address: String,
    val name: String,
    val look: Look,
    val connected: Boolean,
    val takesCalls: Boolean = true,
    val battery: Int? = null,
    /** What happens with calls right now, with rules applied. */
    val rule: CallRule = CallRule.LEAVE_ALONE,
    /** The rule that decided that, when it was not the owner's own line. */
    val decidedBy: Rule? = null,
    /** Where the owner must put the switch themselves, or null when there is nothing to do. */
    val byHand: Boolean? = null,
    /** Android wakes the app for this device. */
    val linked: Boolean = false,
    val lastSeen: Long? = null,
) {
    val kind: DeviceKind get() = look.kind
}

/** How calls get to the right device. */
enum class Way {
    /** Linked with the watch. Nothing else is needed. */
    LINKED,

    /** Not linked yet, and the owner has not said that there is no watch. */
    CAN_LINK,

    /** No watch, so the calls switch has to move, by Shizuku or by hand. */
    SWITCHES,
}

data class UiState(
    val loaded: Boolean = false,
    val allowed: Boolean = true,
    val bluetoothOn: Boolean = true,
    val way: Way = Way.LINKED,
    val shizuku: ShizukuState = ShizukuState.NOT_INSTALLED,
    val canWake: Boolean = true,
    /** In the owner's order. */
    val devices: List<DeviceView> = emptyList(),
    /** Who would get a call that comes in now. */
    val taker: String? = null,
    /** Where the sound of the current call is. */
    val call: CallSound? = null,
    val setup: Setup = Setup(),
    val history: List<Entry> = emptyList(),
    val afterCall: Boolean = false,
    val failure: String? = null,
    val notifications: Boolean = true,
    /** Battery use is set to Restricted, so Android does not start the app by itself. */
    val restricted: Boolean = false,
    /** The phone's maker has a switch of its own that keeps apps from starting. */
    val hasAutostart: Boolean = false,
    /** Something to say once, at the bottom of the screen. */
    val message: String? = null,
) {
    /** Whether the app can really send calls to the first device in line, without the owner's help. */
    val steers get() = way == Way.LINKED || way == Way.SWITCHES && shizuku == ShizukuState.READY
}

/** Everything the screens can ask for. Each has a default, so that a test names only what it needs. */
class Actions(
    val allowDevices: () -> Unit = {},
    val allowNotifications: () -> Unit = {},
    val openBluetooth: () -> Unit = {},
    val openAutostart: () -> Unit = {},
    val openBattery: () -> Unit = {},
    val link: (address: String, asWatch: Boolean) -> Unit = { _, _ -> },
    val setNoWatch: (Boolean) -> Unit = {},
    val getShizuku: () -> Unit = {},
    val openShizuku: () -> Unit = {},
    val allowShizuku: () -> Unit = {},
    val setCalls: (address: String, rule: CallRule) -> Unit = { _, _ -> },
    val setOrder: (List<String>) -> Unit = {},
    val doneByHand: (address: String, on: Boolean) -> Unit = { _, _ -> },
    val connect: (address: String, connect: Boolean) -> Unit = { _, _ -> },
    val playSound: (address: String?) -> Unit = {},
    val setLook: (address: String, look: Look) -> Unit = { _, _ -> },
    val saveRule: (Rule) -> Unit = {},
    val deleteRule: (id: String) -> Unit = {},
    val lastWord: (id: String) -> Unit = {},
    val tryRule: (Rule) -> Unit = {},
    val clearHistory: () -> Unit = {},
    val setShade: (Shade) -> Unit = {},
    val setPhoneColours: (Boolean) -> Unit = {},
    val setKeepHistory: (Boolean) -> Unit = {},
    val saveCopy: () -> Unit = {},
    val openCopy: () -> Unit = {},
    val openSource: () -> Unit = {},
    val putEverythingBack: () -> Unit = {},
    val messageShown: () -> Unit = {},
)
