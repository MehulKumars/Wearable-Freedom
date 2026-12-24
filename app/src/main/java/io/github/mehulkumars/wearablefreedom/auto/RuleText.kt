package io.github.mehulkumars.wearablefreedom.auto

import android.content.Context
import android.content.res.Resources
import android.icu.text.ListFormatter
import android.text.format.DateFormat
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.rules.ANY_DEVICE
import io.github.mehulkumars.wearablefreedom.rules.Action
import io.github.mehulkumars.wearablefreedom.rules.CallTurn
import io.github.mehulkumars.wearablefreedom.rules.Condition
import io.github.mehulkumars.wearablefreedom.rules.Look
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Sound
import io.github.mehulkumars.wearablefreedom.rules.Trigger
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/**
 * Says rules in plain words.
 *
 * @param mark is applied to the names of devices, so that a screen can make them stand out
 */
class RuleText(
    private val resources: Resources,
    private val looks: Map<String, Look>,
    context: Context,
    private val mark: (String) -> String = { it },
) {
    private val locale = resources.configuration.locales[0]
    private val clock = DateTimeFormatter.ofPattern(
        DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hma"),
        locale,
    )

    fun name(device: String): String {
        if (device == ANY_DEVICE) return resources.getString(R.string.any_device)
        val look = looks[device] ?: return device
        return look.name.ifEmpty { look.seenAs }.ifEmpty { device }
    }

    private fun marked(device: String) = if (device == ANY_DEVICE) name(device) else mark(name(device))

    fun time(minute: Int): String = LocalTime.of(minute / 60, minute % 60).format(clock)

    fun day(day: Int, style: TextStyle = TextStyle.SHORT): String = DayOfWeek.of(day).getDisplayName(style, locale)

    fun days(days: Set<Int>): String = when (days) {
        (1..7).toSet() -> resources.getString(R.string.every_day)
        (1..5).toSet() -> resources.getString(R.string.weekdays)
        setOf(6, 7) -> resources.getString(R.string.weekends)
        else -> list(days.sorted().map(::day))
    }

    fun list(parts: List<String>): String = ListFormatter.getInstance(locale).format(parts)

    fun capital(text: String) = text.replaceFirstChar { it.titlecase(locale) }

    fun trigger(trigger: Trigger): String = when (trigger) {
        is Trigger.Connects -> resources.getString(R.string.when_connects, marked(trigger.device))
        is Trigger.Leaves -> resources.getString(R.string.when_leaves, marked(trigger.device))
        is Trigger.BatteryLow -> resources.getString(R.string.when_battery, marked(trigger.device), trigger.percent)
        Trigger.CallRings -> resources.getString(R.string.when_rings)
        Trigger.CallAnswered -> resources.getString(R.string.when_answered)
        Trigger.CallEnds -> resources.getString(R.string.when_ends)
        is Trigger.AtTime ->
            if (trigger.days.size == 7) resources.getString(R.string.when_time, time(trigger.minute))
            else resources.getString(R.string.when_time_days, time(trigger.minute), days(trigger.days))
    }

    fun condition(condition: Condition): String = when (condition) {
        is Condition.DeviceIs -> when {
            condition.device == ANY_DEVICE && !condition.connected -> resources.getString(R.string.if_none)
            condition.connected -> resources.getString(R.string.if_connected, marked(condition.device))
            else -> resources.getString(R.string.if_away, marked(condition.device))
        }

        is Condition.Between -> resources.getString(R.string.if_between, time(condition.from), time(condition.to))
        is Condition.OnDays -> resources.getString(R.string.if_days, days(condition.days))
        is Condition.MusicIs -> resources.getString(if (condition.playing) R.string.if_music else R.string.if_silence)
        is Condition.PhoneIs -> resources.getString(if (condition.charging) R.string.if_charging else R.string.if_not_charging)
    }

    /** A condition in the middle of a sentence. */
    private fun limit(condition: Condition) = when (condition) {
        is Condition.Between, is Condition.OnDays -> condition(condition)
        else -> resources.getString(R.string.rule_while, condition(condition))
    }

    fun action(action: Action): String = when (action) {
        is Action.SetVolume -> resources.getString(
            when (action.sound) {
                Sound.MUSIC -> R.string.do_volume_music
                Sound.CALL -> R.string.do_volume_call
                Sound.RING -> R.string.do_volume_ring
            },
            action.percent,
        )

        is Action.Music -> resources.getString(if (action.play) R.string.do_play else R.string.do_pause)
        is Action.OpenApp -> resources.getString(R.string.do_open, action.label)
        is Action.Ringer -> resources.getString(if (action.vibrate) R.string.do_vibrate else R.string.do_ring)
        is Action.Remind -> resources.getString(R.string.do_remind, action.text)
        is Action.Calls ->
            resources.getString(if (action.turn == CallTurn.FIRST) R.string.do_calls_first else R.string.do_calls_never, marked(action.device))

        is Action.Connect -> resources.getString(if (action.connect) R.string.do_connect else R.string.do_disconnect, marked(action.device))
    }

    fun sentence(rule: Rule): String {
        val start = (listOf(resources.getString(R.string.rule_when, trigger(rule.trigger))) + rule.conditions.map(::limit)).joinToString(" ")
        return resources.getString(R.string.rule_sentence, start, list(rule.actions.map(::action)))
    }

    /** The owner's own name for the rule, or else what starts it. */
    fun title(rule: Rule): String = rule.name.ifEmpty { resources.getString(R.string.rule_when, trigger(rule.trigger)) }
}
