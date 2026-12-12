package com.homeassistant.architecture

import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * Outbound adapters implement the outbound ports of their module and use nothing else of the feature and platform
 * modules but domain types, the inbound ports of the api modules they call, the platform libraries they build on, and
 * the other outbound adapters of their own module.
 */
class OutboundAdapterDependencyTest {
    @Test
    fun `outbound adapters import from feature and platform modules only outbound ports, domain types, api inbound ports, platform libraries or their own outbound adapters`() {
        ModuleAdapters.scope("outbound")
            .files
            .assertTrue { file ->
                val ownOutboundAdapters = "${ModuleAdapters.moduleOf(file.packagee!!.name)}.adapter.outbound."
                file.imports
                    .filter { import -> MODULE_PACKAGES.any(import.name::startsWith) }
                    .all { import ->
                        ALLOWED_PACKAGES.any(import.name::contains) ||
                            import.name.startsWith(ownOutboundAdapters) ||
                            PlatformLibraries.contains(import.name)
                    }
            }
    }

    private companion object {
        val MODULE_PACKAGES = listOf("com.homeassistant.feature.", "com.homeassistant.platform.")
        val ALLOWED_PACKAGES = listOf(".port.outbound.", ".domain.", ".api.port.inbound.")
    }
}
