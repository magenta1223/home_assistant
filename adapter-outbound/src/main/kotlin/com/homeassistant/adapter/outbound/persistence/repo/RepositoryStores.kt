package com.homeassistant.adapter.outbound.persistence.repo

import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository

data class RepositoryStores(
    val chatSessions: ChatSessionRepository,
)
