package com.homeassistant.app.services

/** How stored source records are memorized and searched; chosen once at startup from the `MEMORY_METHOD` environment variable. */
internal enum class MemoryMethod {
    /** Episodes extracted from source records, organized into Components and Groups ([XMemoryModule]). */
    XMEMORY,
}
