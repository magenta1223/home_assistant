package com.homeassistant.application.port.outbound.identity

import com.homeassistant.domain.identity.UserId

/** Determines whether an application user may access protected features. */
fun interface UserAccessPolicy {
    /** Returns whether the user is authorized to access protected data. */
    fun isAuthorized(userId: UserId): Boolean
}
