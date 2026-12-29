package com.homeassistant.platform.liveupdate.api.domain

/** Which data changed, named by the feature that owns it, such as `todos`. */
@JvmInline
value class LiveUpdateTopic(val name: String) {
    init {
        require(name.isNotBlank()) { "a live update topic needs a name" }
    }
}
