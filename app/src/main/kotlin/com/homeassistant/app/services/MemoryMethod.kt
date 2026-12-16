package com.homeassistant.app.services

/** How stored source records are memorized and searched; chosen once at startup. */
internal enum class MemoryMethod {
    /** Episodes extracted from source records, organized into Components and Groups ([XMemoryModule]). */
    XMEMORY;

    companion object {
        /** The method called [name], in any case; an unknown name stops startup instead of silently using another. */
        fun named(name: String): MemoryMethod =
            entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
                ?: error("Unknown memory method: $name (expected one of ${entries.joinToString { it.name.lowercase() }})")
    }
}
