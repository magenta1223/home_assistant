package com.homeassistant.adapter.outbound.persistence.repo.identity

import com.homeassistant.adapter.outbound.persistence.db.SqliteDatabases
import com.homeassistant.adapter.outbound.persistence.db.tables.UserCredentialTable
import com.homeassistant.adapter.outbound.persistence.db.tables.UserTable
import com.homeassistant.feature.identity.port.outbound.PasswordHash
import com.homeassistant.feature.identity.port.outbound.StoredCredential
import com.homeassistant.feature.identity.port.outbound.UserNameConflict
import com.homeassistant.feature.identity.port.outbound.UserRegistration
import com.homeassistant.feature.identity.port.outbound.UserRepository
import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId
import org.jetbrains.exposed.sql.JoinType
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll

internal class UserRepositoryImpl(
    private val db: SqliteDatabases,
    private val clock: () -> Long = System::currentTimeMillis,
) : UserRepository {
    override fun findCredentialByName(name: String): StoredCredential? = db.read {
        UserTable.join(UserCredentialTable, JoinType.INNER, UserTable.userId, UserCredentialTable.userId)
            .selectAll()
            .where { UserTable.displayName eq name }
            .singleOrNull()
            ?.let { StoredCredential(UserId(it[UserTable.userId]), PasswordHash(it[UserCredentialTable.passwordHash])) }
    }

    override fun save(registration: UserRegistration): RegisteredUser = db.write {
        val user = registration.user
        val nameTaken = UserTable.selectAll().where { UserTable.displayName eq user.displayName }.any()
        if (nameTaken) throw UserNameConflict(user.displayName)
        insert(user, registration.passwordHash)
        user
    }

    private fun insert(user: RegisteredUser, passwordHash: PasswordHash) {
        val now = clock()
        UserTable.insert {
            it[userId] = user.userId.value
            it[displayName] = user.displayName
            it[createdAt] = now
            it[updatedAt] = now
        }
        UserCredentialTable.insert {
            it[userId] = user.userId.value
            it[UserCredentialTable.passwordHash] = passwordHash.encoded
        }
    }
}
