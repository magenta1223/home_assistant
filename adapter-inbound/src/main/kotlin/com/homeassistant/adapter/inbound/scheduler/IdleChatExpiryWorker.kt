package com.homeassistant.adapter.inbound.scheduler

import com.homeassistant.application.port.inbound.chat.ExpireIdleChats

/**
 * Runs [ExpireIdleChats] every [EXPIRY_CHECK_SECONDS].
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
