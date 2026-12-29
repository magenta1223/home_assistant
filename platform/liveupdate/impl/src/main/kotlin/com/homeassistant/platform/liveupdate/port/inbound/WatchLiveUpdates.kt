package com.homeassistant.platform.liveupdate.port.inbound

import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.sharedkernel.UserId
import kotlinx.coroutines.channels.ReceiveChannel

/** Follows the live updates of a user while one of their pages is open. */
fun interface WatchLiveUpdates {
    /**
     * The topics published for [viewer] from now on, until the caller cancels the channel. It closes by itself when the
     * caller falls too far behind, and updates are then missing: the caller watches again and reads everything again.
     */
    fun watch(viewer: UserId): ReceiveChannel<LiveUpdateTopic>
}
