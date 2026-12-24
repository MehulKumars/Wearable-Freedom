package io.github.mehulkumars.wearablefreedom

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {
    /** For work that starts with a Bluetooth event and has no screen to belong to. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
