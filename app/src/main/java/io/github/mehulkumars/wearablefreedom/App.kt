package io.github.mehulkumars.wearablefreedom

import android.app.Application
import io.github.mehulkumars.wearablefreedom.auto.Clock
import io.github.mehulkumars.wearablefreedom.auto.RuleKeeper
import io.github.mehulkumars.wearablefreedom.auto.Runner
import io.github.mehulkumars.wearablefreedom.auto.Watcher
import io.github.mehulkumars.wearablefreedom.calls.Links
import io.github.mehulkumars.wearablefreedom.devices.PairedDevices
import io.github.mehulkumars.wearablefreedom.rules.CallSound
import io.github.mehulkumars.wearablefreedom.store.History
import io.github.mehulkumars.wearablefreedom.store.Memory
import io.github.mehulkumars.wearablefreedom.store.SetupStore
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuCalls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Holds the few things that the screens and the background work share. Each is made when first needed. */
class App : Application() {
    /** For work that starts with a Bluetooth event and has no screen to belong to. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val setup by lazy { SetupStore(this) }
    val memory by lazy { Memory(this) }
    val history by lazy { History(this, setup) }
    val paired by lazy { PairedDevices(this) }
    val links by lazy { Links(this) }
    val shizuku by lazy { ShizukuCalls(this) }
    val keeper by lazy { RuleKeeper(this) }
    val runner by lazy { Runner(this) }
    val watcher by lazy { Watcher(this) }

    /** Where the sound of the current call is, or null when there is no call or no linked watch. */
    val call = MutableStateFlow<CallSound?>(null)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            links.watchForDevices()
            Clock.set(this@App)
        }
    }
}
