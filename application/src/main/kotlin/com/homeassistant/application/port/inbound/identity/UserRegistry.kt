package com.homeassistant.application.port.inbound.identity

import com.homeassistant.domain.identity.RegisteredUser

/** Lists registered application users. */
interface UserRegistry {
    fun list(): List<RegisteredUser>
}
