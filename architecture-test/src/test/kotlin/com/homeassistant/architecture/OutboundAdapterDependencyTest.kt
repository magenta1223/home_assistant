package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * Outbound adapters implement the outbound ports of feature and platform modules and use nothing else of them but
 * their domain types and the inbound ports of the api modules they call, besides the platform libraries they build on.
 */
class OutboundAdapterDependencyTest {
    @Test
    fun `outbound adapters import from feature and platform modules only their outbound ports, domain types, api inbound ports and platform libraries`() {
        Konsist.scopeFromProduction(moduleName = "adapter-outbound")
            .files
            .assertTrue { file ->
                file.imports
                    .filter { import -> MODULE_PACKAGES.any(import.name::startsWith) }
                    .all { import ->
                        ALLOWED_PACKAGES.any(import.name::contains) || PlatformLibraries.contains(import.name)
                    }
            }
    }

    private companion object {
        val MODULE_PACKAGES = listOf("com.homeassistant.feature.", "com.homeassistant.platform.")
        val ALLOWED_PACKAGES = listOf(".port.outbound.", ".domain.", ".api.port.inbound.")
    }
}
