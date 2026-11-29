package com.homeassistant.feature.identity.usecase

import com.homeassistant.application.port.inbound.identity.UserRegistry
import com.homeassistant.feature.identity.port.outbound.UserRepository
import com.homeassistant.domain.identity.RegisteredUser

class UserRegistryService(
    private val users: UserRepository,
) : UserRegistry {
    override fun list(): List<RegisteredUser> = users.findAll()
}
