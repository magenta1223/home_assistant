package com.homeassistant.platform.liveupdate.api.port.inbound

import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.sharedkernel.UserId

/** Tells the open pages of users to read again what changed. */
fun interface PublishLiveUpdate {
    /**
     * Tells the open pages of [viewers] that the data of [topic] changed, without waiting for them. Call it once the
     * change is committed, since a page reads again at once. It carries no data, so a page still sees only what it may.
     */
    fun publish(topic: LiveUpdateTopic, viewers: Set<UserId>)
}
