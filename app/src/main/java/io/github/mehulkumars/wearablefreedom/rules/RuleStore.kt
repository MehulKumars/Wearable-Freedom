package io.github.mehulkumars.wearablefreedom.rules

import android.content.Context
import androidx.core.content.edit

/** The owner's rules, and where this app last saw or put each switch. */
class RuleStore(context: Context) {
    private val rules = context.getSharedPreferences("rules", Context.MODE_PRIVATE)
    private val switches = context.getSharedPreferences("switches", Context.MODE_PRIVATE)
    private val flags = context.getSharedPreferences("flags", Context.MODE_PRIVATE)

    fun all(): Map<String, CallRule> = rules.all.mapNotNull { (address, name) ->
        CallRule.entries.find { it.name == name }?.let { address to it }
    }.toMap()

    fun set(address: String, rule: CallRule) = rules.edit { putString(address, rule.name) }

    fun forgetRules() = rules.edit { clear() }

    fun knownSwitches(): Map<String, Boolean> =
        switches.all.mapNotNull { (address, on) -> (on as? Boolean)?.let { address to it } }.toMap()

    fun rememberSwitches(positions: Map<String, Boolean>) = switches.edit {
        positions.forEach { (address, on) -> putBoolean(address, on) }
    }

    /** The owner said there is no watch to link, so the calls switch has to do the work. */
    var noWatch: Boolean
        get() = flags.getBoolean("noWatch", false)
        set(value) = flags.edit { putBoolean("noWatch", value) }

    /** So that a stopped Shizuku leads to one reminder, not one for every time earphones connect. */
    var reminded: Boolean
        get() = flags.getBoolean("reminded", false)
        set(value) = flags.edit { putBoolean("reminded", value) }
}
