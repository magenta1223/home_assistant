package com.homeassistant.domain.notification

import com.homeassistant.domain.identity.UserId

/** A message pushed to every device of [recipient]; tapping it opens the app page at [path]. */
data class Notification(
    val recipient: UserId,
    val title: String,
    val body: String,
    val path: String,
) {
    init {
        require(title.isNotBlank()) { "title is required" }
        require(path.startsWith("/")) { "path must be an app path" }
    }
}
