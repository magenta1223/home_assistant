package com.homeassistant.feature.identity.adapter.outbound.persistence

import com.homeassistant.feature.identity.adapter.outbound.UserRepositoryImpl
import com.homeassistant.feature.identity.port.outbound.PasswordHash
import com.homeassistant.feature.identity.port.outbound.StoredCredential
import com.homeassistant.feature.identity.port.outbound.UserNameConflict
import com.homeassistant.feature.identity.port.outbound.UserRegistration
import com.homeassistant.feature.identity.port.outbound.UserRepository
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class UserRepositoryTest {
    @Test
    fun `a display name can be registered once and is found with its hash`() = withUsers { users, _ ->
        assertEquals(FIRST, users.save(UserRegistration(FIRST, HASH)))
        assertEquals(SECOND, users.save(UserRegistration(SECOND, HASH)))
        assertFailsWith<UserNameConflict> {
            users.save(UserRegistration(RegisteredUser(UserId("member-3"), SECOND.displayName), HASH))
        }

        assertEquals(StoredCredential(SECOND.userId, HASH), users.findCredentialByName(SECOND.displayName))
        assertNull(users.findCredentialByName("없는사람"))
    }

    private fun withUsers(block: (UserRepository, Path) -> Unit) {
        val path = Files.createTempFile("registered-user", ".db")
        try {
            block(UserRepositoryImpl(DatabaseFactory.init(path.toString())), path)
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val FIRST = RegisteredUser(UserId("member-1"), "김동훈")
        val SECOND = RegisteredUser(UserId("member-2"), "홍승민")
        val HASH = PasswordHash("encoded-hash")
    }
}
