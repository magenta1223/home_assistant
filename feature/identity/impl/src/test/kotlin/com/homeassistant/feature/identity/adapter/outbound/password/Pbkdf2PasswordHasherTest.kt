package com.homeassistant.feature.identity.adapter.outbound.password

import com.homeassistant.feature.identity.adapter.outbound.Pbkdf2PasswordHasher
import com.homeassistant.feature.identity.api.domain.Password
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class Pbkdf2PasswordHasherTest {
    @Test
    fun `password hashes are salted and verify only the same password`() {
        val hasher = Pbkdf2PasswordHasher(iterations = 1_000)
        val password = Password("correct-password")

        val hash = hasher.hash(password)

        assertTrue(hasher.matches(password, hash))
        assertFalse(hasher.matches(Password("wrong-password"), hash))
        assertNotEquals(hash, hasher.hash(password))
        assertFalse(hash.encoded.contains(password.value))
    }
}
