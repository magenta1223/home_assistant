package com.homeassistant.platform.liveupdate.usecase

import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.platform.liveupdate.port.inbound.WatchLiveUpdates
import com.homeassistant.sharedkernel.UserId
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import java.util.concurrent.ConcurrentHashMap

/** Hands each published update to the pages open now; one published while no page is open is gone. */
class LiveUpdateService : PublishLiveUpdate, WatchLiveUpdates {
    private val watchers: MutableSet<Watcher> = ConcurrentHashMap.newKeySet()

    override fun publish(topic: LiveUpdateTopic, viewers: Set<UserId>) {
        watchers.filter { it.viewer in viewers }.forEach { it.sendOrClose(topic) }
    }

    override fun watch(viewer: UserId): ReceiveChannel<LiveUpdateTopic> {
        val watcher = Watcher(viewer)
        watchers += watcher
        watcher.topics.invokeOnClose { watchers -= watcher }
        return watcher.topics
    }

    /** One open page of [viewer]. */
    private class Watcher(val viewer: UserId) {
        val topics = Channel<LiveUpdateTopic>(MAX_UNREAD)

        fun sendOrClose(topic: LiveUpdateTopic) {
            if (topics.trySend(topic).isFailure) topics.close()
        }
    }

    private companion object {
        /** How many updates may wait for a page that reads slowly. */
        const val MAX_UNREAD = 64
    }
}
