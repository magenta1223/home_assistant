package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * Inbound adapters drive the feature and platform modules only through the inbound ports of their api modules, and use
 * platform libraries directly; the route assembly also mounts the inbound adapters the feature and platform modules own.
 */
class InboundAdapterDependencyTest {
    @Test
    fun `inbound adapters import from feature and platform modules only their api modules or platform libraries`() {
        Konsist.scopeFromProduction(moduleName = "adapter-inbound")
            .files
            .assertTrue { file ->
                file.imports
                    .filter { import -> MODULE_PACKAGES.any(import.name::startsWith) }
                    .all { API.matches(it.name) || MODULE_INBOUND_ADAPTER.matches(it.name) || PlatformLibraries.contains(it.name) }
            }
    }

    /**
     * A scheduler worker only times calls to inbound ports, so besides those it uses the project runtime lifecycle and
     * the standard, logging and coroutine libraries.
     */
    @Test
    fun `scheduler workers depend only on inbound ports, the runtime lifecycle, and standard libraries`() {
        Konsist.scopeFromPackage("..adapter.inbound.scheduler..", moduleName = "adapter-inbound", sourceSetName = "main")
            .files
            .assertTrue { file ->
                file.imports.all { import ->
                    API_INBOUND_PORT.matches(import.name) ||
                        SCHEDULER_ALLOWED_PACKAGES.any { import.name.startsWith(it) }
                }
            }
    }

    private companion object {
        val MODULE_PACKAGES = listOf("com.homeassistant.feature.", "com.homeassistant.platform.")
        val API = Regex("""com\.homeassistant\.(feature|platform)\.\w+\.api\..+""")
        val MODULE_INBOUND_ADAPTER = Regex("""com\.homeassistant\.(feature|platform)\.[\w.]+\.adapter\.inbound\..+""")
        val API_INBOUND_PORT = Regex("""com\.homeassistant\.(feature|platform)\.[\w.]+\.api\.port\.inbound\..+""")
        val SCHEDULER_ALLOWED_PACKAGES = listOf(
            "com.homeassistant.platform.runtime.",
            "java.",
            "kotlin.",
            "kotlinx.coroutines.",
            "org.slf4j.",
        )
    }
}
