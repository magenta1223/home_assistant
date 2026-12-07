package com.homeassistant.sharedkernel

@JvmInline
value class UserId(val value: String) {
    init {
        require(value.isNotBlank()) { "userId is required" }
    }
}
