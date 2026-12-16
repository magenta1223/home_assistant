package com.homeassistant.feature.chat.adapter.inbound.scheduler

import com.homeassistant.feature.chat.port.inbound.ExpireIdleChats
import com.homeassistant.platform.runtime.ScheduledWorker

/**
 * Runs [com.homeassistant.feature.chat.port.inbound.ExpireIdleChats] every [EXPIRY_CHECK_SECONDS].
 */
class IdleChatExpiryWorker(
    private val expireIdle: ExpireIdleChats,
) : ScheduledWorker("episode-conversation-expiry", EXPIRY_CHECK_SECONDS) {
    override fun execute() {
        expireIdle.execute()
    }

    private companion object {
        const val EXPIRY_CHECK_SECONDS = 1L
    }
}