package com.homeassistant.architecture

import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * Inbound adapters drive the feature and platform modules only through the inbound ports of their api modules, and use
 * platform libraries and the other inbound adapters of their own module directly.
 */
class InboundAdapterDependencyTest {
    @Test
    fun `inbound adapters import from feature and platform modules only their api modules, platform libraries or their own inbound adapters`() {
        ModuleAdapters.scope("inbound")
            .files
            .assertTrue { file ->
                val ownInboundAdapters = "${ModuleAdapters.moduleOf(file.packagee!!.name)}.adapter.inbound."
                file.imports
                    .filter { import -> MODULE_PACKAGES.any(import.name::startsWith) }
                    .all { API.matches(it.name) || it.name.startsWith(ownInboundAdapters) || PlatformLibraries.contains(it.name) }
            }
    }

    /**
     * A scheduler worker only times calls to inbound ports, so besides those it uses the project runtime lifecycle and
     * the standard, logging and coroutine libraries.
     */
    @Test
    fun `scheduler workers depend only on inbound ports, the runtime lifecycle, and standard libraries`() {
        ModuleAdapters.scope("inbound")
            .slice { it.hasPackage("..adapter.inbound.scheduler..") }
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
