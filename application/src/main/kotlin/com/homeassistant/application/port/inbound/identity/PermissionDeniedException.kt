package com.homeassistant.application.port.inbound.identity

/** The requesting user's role in their household does not allow the requested action. */
class PermissionDeniedException : RuntimeException("permission denied")
