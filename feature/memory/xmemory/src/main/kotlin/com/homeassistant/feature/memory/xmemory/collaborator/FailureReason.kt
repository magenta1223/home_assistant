package com.homeassistant.feature.memory.xmemory.collaborator

/** Why this failure happened, as recorded on a queue or logged: its message, or its type when it has none. */
internal fun Throwable.reason(): String = message ?: javaClass.simpleName
