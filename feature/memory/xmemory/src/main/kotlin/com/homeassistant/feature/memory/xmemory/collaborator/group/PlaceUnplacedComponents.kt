package com.homeassistant.feature.memory.xmemory.collaborator.group

import com.homeassistant.feature.memory.xmemory.collaborator.reason
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRebuildRequired
import org.slf4j.LoggerFactory
import java.util.concurrent.CancellationException

/**
 * Places the Components in [components] that are in no Group yet with [organizeComponent]. A failed Component is logged
 * and stays unplaced for the next round; a [GroupRebuildRequired] stops placement, since it affects every Component.
 */
class PlaceUnplacedComponents(
    private val components: ComponentRepository,
    private val organizeComponent: OrganizeComponentIntoGroups,
) {
    /** Places every unplaced Component, reading [batchSize] at a time, and tells whether placement finished. */
    fun execute(batchSize: Int): ComponentPlacement =
        try {
            unplacedComponents(batchSize).forEach(::place)
            ComponentPlacement.Completed
        } catch (rebuild: GroupRebuildRequired) {
            ComponentPlacement.Stopped(rebuild.message.orEmpty())
        }

    /**
     * Every unplaced Component in id order, read [batchSize] at a time after the last one read, so a Component that
     * fails placement is not read again in this round.
     */
    private fun unplacedComponents(batchSize: Int): Sequence<Component> =
        generateSequence(components.findUngroupedAfter(FIRST_COMPONENT_CURSOR, batchSize)) { previous ->
            components.findUngroupedAfter(previous.last().id, batchSize)
        }.takeWhile { it.isNotEmpty() }.flatten()

    /**
     * Places [component]; a failure is logged and leaves it unplaced for the next round, and a [GroupRebuildRequired]
     * is rethrown because it affects every Component.
     */
    private fun place(component: Component) {
        runCatching { organizeComponent.organize(component) }
            .onFailure { failure ->
                if (failure is CancellationException || failure is GroupRebuildRequired) throw failure
                log.warn("Component {} was not placed in Groups: {}", component.id, failure.reason())
            }
    }

    private companion object {
        private const val FIRST_COMPONENT_CURSOR = 0
        private val log = LoggerFactory.getLogger(PlaceUnplacedComponents::class.java)
    }
}

/** How placement ended: every Component tried, or stopped because Group vectors must be rebuilt first. */
sealed interface ComponentPlacement {
    /** Every unplaced Component was tried. */
    data object Completed : ComponentPlacement

    /** Placement stopped for [reason] before every Component was tried. */
    data class Stopped(val reason: String) : ComponentPlacement
}
