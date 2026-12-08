package com.homeassistant.platform.notification.api.domain

import com.homeassistant.sharedkernel.UserId

/**
 * A browser of [owner] that accepts pushed notifications at [endpoint], as the Push API subscribed it: [p256dh] and
 * [auth] are its Base64url-encoded keys that messages are encrypted for.
 */
data class PushSubscription(
    val owner: UserId,
    val endpoint: String,
    val p256dh: String,
    val auth: String,
) {
    init {
        require(endpoint.startsWith("https://")) { "endpoint must be an https URL" }
        require(p256dh.isNotBlank() && auth.isNotBlank()) { "keys are required" }
    }
}
