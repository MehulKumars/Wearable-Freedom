package io.github.mehulkumars.wearablefreedom.store

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import io.github.mehulkumars.wearablefreedom.rules.CallLine
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.Setup
import io.github.mehulkumars.wearablefreedom.rules.SetupFile
import io.github.mehulkumars.wearablefreedom.rules.UnreadableFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** The owner's choices, kept in one small file that only this app can read. */
class SetupStore(private val context: Context) {
    private val file = AtomicFile(File(context.filesDir, "setup.json"))
    private val state = MutableStateFlow(load())
    val flow: StateFlow<Setup> = state.asStateFlow()
    val now: Setup get() = state.value

    @Synchronized
    fun update(change: (Setup) -> Setup) {
        val before = state.value
        val after = change(before)
        if (after == before) return
        state.value = after
        save(after)
    }

    private fun save(setup: Setup) {
        val out = file.startWrite()
        try {
            out.write(SetupFile.write(setup).toByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            Log.w("WearableFreedom", "Could not save", e)
        }
    }

    private fun load(): Setup = try {
        SetupFile.read(file.readFully().decodeToString()).setup
    } catch (_: FileNotFoundException) {
        fromVersion02()
    } catch (e: UnreadableFile) {
        // Keep the damaged file for whoever wants to look at it, and carry on.
        Log.w("WearableFreedom", "The saved choices are damaged", e)
        file.baseFile.renameTo(File(context.filesDir, "setup.damaged.json"))
        Setup()
    }

    /** Version 0.2 had one rule per device and no order. "When it is alone" now means later in line. */
    private fun fromVersion02(): Setup {
        val old = context.getSharedPreferences("rules", Context.MODE_PRIVATE).all
        val order = listOf("ALWAYS", "WHEN_FREE", "NEVER", "LEAVE_ALONE")
            .flatMap { rule -> old.filterValues { it == rule }.keys.sorted() }
        val rules = order.associateWith {
            when (old[it]) {
                "ALWAYS", "WHEN_FREE" -> CallRule.IN_LINE
                "NEVER" -> CallRule.NEVER
                else -> CallRule.LEAVE_ALONE
            }
        }
        val noWatch = context.getSharedPreferences("flags", Context.MODE_PRIVATE).getBoolean("noWatch", false)
        return Setup(line = CallLine(order, rules), noWatch = noWatch)
    }
}
