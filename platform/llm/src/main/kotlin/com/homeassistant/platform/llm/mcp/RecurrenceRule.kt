package com.homeassistant.platform.llm.mcp

import com.homeassistant.sharedkernel.RecurrenceFrequency
import com.homeassistant.sharedkernel.RecurrenceSchedule
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.MonthDay

/** How a tool describes the rule [recurrenceRuleOf] reads to the agent. */
const val RECURRENCE_RULE_FORMAT = "an RFC 5545 rule of FREQ and INTERVAL with BYDAY for FREQ=WEEKLY, BYMONTHDAY for " +
    "FREQ=MONTHLY, or BYMONTH and BYMONTHDAY for FREQ=YEARLY, such as FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,TH. No other " +
    "parts are taken; a day a month lacks falls on its last day"

/** An RFC 5545 recurrence rule an agent wrote, of [frequency] and [interval] and maybe parts that name its days. */
class RecurrenceRule internal constructor(
    val frequency: RecurrenceFrequency,
    val interval: Int,
    private val otherParts: Map<String, String>,
) {
    /**
     * The schedule this rule sets, which takes the BYDAY of a weekly one, the BYMONTHDAY of a monthly one and the
     * BYMONTH and BYMONTHDAY of a yearly one; a rule without them, or with any other part, is refused.
     */
    fun toSchedule(): RecurrenceSchedule = when (frequency) {
        RecurrenceFrequency.DAILY -> {
            requireOnly()
            RecurrenceSchedule.Daily(interval)
        }
        RecurrenceFrequency.WEEKLY -> {
            requireOnly(BYDAY)
            RecurrenceSchedule.Weekly(interval, otherParts.getValue(BYDAY).split(',').mapTo(linkedSetOf(), ::dayOfWeek))
        }
        RecurrenceFrequency.MONTHLY -> {
            requireOnly(BYMONTHDAY)
            RecurrenceSchedule.Monthly(interval, otherParts.number(BYMONTHDAY))
        }
        RecurrenceFrequency.YEARLY -> {
            requireOnly(BYMONTH, BYMONTHDAY)
            RecurrenceSchedule.Yearly(interval, dayOfYear(otherParts.number(BYMONTH), otherParts.number(BYMONTHDAY)))
        }
    }

    /** Refuses this rule when it has more than a frequency and an interval. */
    fun requireNoDays() = requireOnly()

    private fun requireOnly(vararg names: String) = require(otherParts.keys == names.toSet()) {
        "a rule of $FREQ=$frequency takes $INTERVAL and ${names.joinToString().ifEmpty { "nothing else" }}"
    }
}

/** The rule [text] writes, whose INTERVAL is 1 when it has none. */
fun recurrenceRuleOf(text: String): RecurrenceRule {
    val written = text.uppercase().split(';')
    val parts = written.associate { it.substringBefore('=').trim() to it.substringAfter('=', "").trim() }
    require(parts.size == written.size) { "a rule takes each part once" }
    return RecurrenceRule(
        frequency = requireNotNull(RecurrenceFrequency.entries.firstOrNull { it.name == parts[FREQ] }) {
            "$FREQ must be one of ${RecurrenceFrequency.entries.joinToString()}"
        },
        interval = if (INTERVAL in parts) parts.number(INTERVAL) else 1,
        otherParts = parts - FREQ - INTERVAL,
    )
}

/** The rule of only [frequency] and [interval], as [recurrenceRuleOf] reads it. */
fun ruleOf(frequency: RecurrenceFrequency, interval: Int): String = "$FREQ=$frequency;$INTERVAL=$interval"

/** This schedule as the rule [recurrenceRuleOf] reads. */
fun RecurrenceSchedule.asRule(): String = ruleOf(frequency, interval) + when (this) {
    is RecurrenceSchedule.Daily -> ""
    is RecurrenceSchedule.Weekly -> ";$BYDAY=" + daysOfWeek.sorted().joinToString(",") { it.code }
    is RecurrenceSchedule.Monthly -> ";$BYMONTHDAY=$dayOfMonth"
    is RecurrenceSchedule.Yearly -> ";$BYMONTH=${day.monthValue};$BYMONTHDAY=${day.dayOfMonth}"
}

private fun Map<String, String>.number(part: String): Int =
    requireNotNull(getValue(part).toIntOrNull()) { "$part must be a number" }

private fun dayOfYear(month: Int, dayOfMonth: Int): MonthDay =
    try {
        MonthDay.of(month, dayOfMonth)
    } catch (error: DateTimeException) {
        throw IllegalArgumentException("$BYMONTH and $BYMONTHDAY must be a day of the year", error)
    }

private fun dayOfWeek(code: String): DayOfWeek =
    requireNotNull(DayOfWeek.entries.firstOrNull { it.code == code.trim() }) {
        "$BYDAY must be among ${DayOfWeek.entries.joinToString { it.code }}"
    }

private val DayOfWeek.code: String get() = name.take(2)

private const val FREQ = "FREQ"
private const val INTERVAL = "INTERVAL"
private const val BYDAY = "BYDAY"
private const val BYMONTH = "BYMONTH"
private const val BYMONTHDAY = "BYMONTHDAY"
