package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.port.inbound.ContextAccess
import com.homeassistant.feature.chat.port.outbound.HouseholdMembership
import com.homeassistant.sharedkernel.UserId
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * Issues the tokens an agent presents to read context. A token stands for the user it was issued for, so the agent
 * never names a user itself; each user has at most one, which is revoked when the user's chat session ends. Tokens
 * live only in this process, so a restart ends them. Context is read only while its user is in a household, as
 * [householdMembership] tells.
 */
class ContextGrants(
    private val householdMembership: HouseholdMembership,
) : ContextAccess {
    private val tokens = ConcurrentHashMap<UserId, String>()

    /** The token that reads [userId]'s context, issued now when the user has none. */
    fun getOrIssueToken(userId: UserId): String = tokens.computeIfAbsent(userId) { newToken() }

    /** Ends [userId]'s token; reading with it fails afterwards. */
    fun revoke(userId: UserId) {
        tokens.remove(userId)
    }

    override fun ownerOf(contextToken: String): UserId? =
        tokens.entries.firstOrNull { it.value == contextToken }?.key

    override fun mayReadContext(user: UserId): Boolean = householdMembership.isInHousehold(user)

    private fun newToken(): String {
        val bytes = ByteArray(TOKEN_BYTES).also(SecureRandom()::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private companion object {
        const val TOKEN_BYTES = 32
    }
}
