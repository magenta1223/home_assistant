package com.homeassistant.adapter.outbound.persistence.repo

import com.homeassistant.adapter.outbound.persistence.repo.chat.ChatSessionRepositoryImpl
import com.homeassistant.platform.persistence.SqliteDatabases

object RepositoryFactory {
    /** Builds the repositories that read and write [db]. */
    fun create(db: SqliteDatabases): RepositoryStores {
        return RepositoryStores(
            chatSessions = ChatSessionRepositoryImpl(db),
        )
    }
}
