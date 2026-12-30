package com.homeassistant.feature.todo.adapter.inbound.mcp

import com.homeassistant.feature.todo.api.domain.Recurrence
import com.homeassistant.platform.llm.mcp.asRule
import com.homeassistant.platform.llm.mcp.recurrenceRuleOf
import com.homeassistant.platform.llm.mcp.ruleOf

/** The basis of a recurrence on the days its rule sets. */
internal const val SCHEDULE = "schedule"

/** The basis of a recurrence counted from the day a round is closed. */
internal const val COMPLETION = "completion"

/**
 * The recurrence that [rule] is on [basis], or on [SCHEDULE] when none is given. On [COMPLETION] the rule names no
 * days.
 */
internal fun recurrenceOf(rule: String, basis: String?): Recurrence {
    val written = recurrenceRuleOf(rule)
    return when (basis) {
        null, SCHEDULE -> Recurrence.OnSchedule(written.toSchedule())
        COMPLETION -> {
            written.requireNoDays()
            Recurrence.AfterCompletion(written.frequency, written.interval)
        }
        else -> throw IllegalArgumentException("the basis must be $SCHEDULE or $COMPLETION, not $basis")
    }
}

/** This recurrence as the rule [recurrenceOf] reads, followed by its basis when that is [COMPLETION]. */
internal fun Recurrence.asRule(): String = when (this) {
    is Recurrence.OnSchedule -> schedule.asRule()
    is Recurrence.AfterCompletion -> "${ruleOf(frequency, interval)} from $COMPLETION"
}
