package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist

/**
 * The platform modules that are libraries, such as persistence or web: they have no api module, so every module that
 * may use them imports them directly. A platform module with an api module is used only through that api module.
 */
internal object PlatformLibraries {
    private val PLATFORM_PACKAGE = Regex("""com\.homeassistant\.platform\.(\w+)\..+""")
    private val PLATFORM_API_PACKAGE = Regex("""com\.homeassistant\.platform\.(\w+)\.api(\..+)?""")

    private val platformsWithApi: Set<String> = Konsist.scopeFromProduction().files
        .mapNotNull { file -> PLATFORM_API_PACKAGE.matchEntire(file.packagee?.name.orEmpty())?.groupValues?.get(1) }
        .toSet()

    /** Whether [importName] names a declaration of a platform module that has no api module. */
    fun contains(importName: String): Boolean =
        PLATFORM_PACKAGE.matchEntire(importName)?.groupValues?.get(1)?.let { it !in platformsWithApi } ?: false
}
