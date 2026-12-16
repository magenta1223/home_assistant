package com.homeassistant.feature.identity.adapter.outbound.persistence

import com.homeassistant.feature.identity.port.outbound.StoredSession
import com.homeassistant.feature.identity.port.outbound.UserSessionRepository
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll

class UserSessionRepositoryImpl(
    private val db: SqliteDatabases,
) : UserSessionRepository {
    override fun findUnexpired(idHash: String, now: Long): StoredSession? = db.read {
        UserSessionTable.selectAll()
            .where { (UserSessionTable.idHash eq idHash) and (UserSessionTable.expiresAt greater now) }
            .singleOrNull()
            ?.let {
                StoredSession(
                    idHash = it[UserSessionTable.idHash],
                    userId = UserId(it[UserSessionTable.userId]),
                    expiresAt = it[UserSessionTable.expiresAt],
                )
            }
    }

    override fun save(session: StoredSession): StoredSession = db.write {
        UserSessionTable.insert {
            it[idHash] = session.idHash
            it[userId] = session.userId.value
            it[expiresAt] = session.expiresAt
        }
        session
    }

    override fun deleteByIdHash(idHash: String) {
        db.write { UserSessionTable.deleteWhere { UserSessionTable.idHash eq idHash } }
    }

    override fun deleteExpiredBy(now: Long) {
        db.write { UserSessionTable.deleteWhere { expiresAt lessEq now } }
    }
}
