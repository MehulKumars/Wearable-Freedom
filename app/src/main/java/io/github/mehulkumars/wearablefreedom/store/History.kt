package io.github.mehulkumars.wearablefreedom.store

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

enum class Mark { CONNECTED, LEFT, CALL, RULE, PROBLEM }

/** @property device the device it was about, if any */
data class Entry(
    val at: Long,
    val mark: Mark,
    val title: String,
    val detail: String = "",
    val device: String? = null,
)

/** What happened and why, newest first. Never holds a name or number of somebody who called. */
class History(context: Context, private val setup: SetupStore) {
    private val file = AtomicFile(File(context.filesDir, "history.json"))
    private val state = MutableStateFlow(load())
    val flow: StateFlow<List<Entry>> = state.asStateFlow()

    @Synchronized
    fun add(entry: Entry) {
        if (!setup.now.keepHistory) return
        state.value = (listOf(entry) + state.value).take(LONGEST)
        save()
    }

    @Synchronized
    fun clear() {
        state.value = emptyList()
        file.delete()
    }

    private fun save() {
        val out = try {
            file.startWrite()
        } catch (e: IOException) {
            Log.w("WearableFreedom", "Could not save the history", e)
            return
        }
        try {
            val entries = state.value.map {
                JSONObject().put("at", it.at).put("mark", it.mark.name).put("title", it.title)
                    .put("detail", it.detail).put("device", it.device.orEmpty())
            }
            out.write(JSONArray(entries).toString().toByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            Log.w("WearableFreedom", "Could not save the history", e)
        }
    }

    private fun load(): List<Entry> = try {
        val saved = JSONArray(file.readFully().decodeToString())
        List(saved.length()) { saved.getJSONObject(it) }.mapNotNull { json ->
            val mark = Mark.entries.find { it.name == json.optString("mark") } ?: return@mapNotNull null
            Entry(json.optLong("at"), mark, json.optString("title"), json.optString("detail"), json.optString("device").ifEmpty { null })
        }
    } catch (_: FileNotFoundException) {
        emptyList()
    } catch (_: JSONException) {
        emptyList()
    }

    private companion object {
        const val LONGEST = 200
    }
}
