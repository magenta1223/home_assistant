package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/** Outbound adapters implement the outbound ports of feature and platform modules and use nothing else of them. */
class OutboundAdapterDependencyTest {
    @Test
    fun `outbound adapters import from feature and platform modules only their outbound ports`() {
        Konsist.scopeFromProduction(moduleName = "adapter-outbound")
            .files
            .assertTrue { file ->
                file.imports
                    .filter { import -> MODULE_PACKAGES.any(import.name::startsWith) }
                    .all { it.name.contains(OUTBOUND_PORT_PACKAGE) }
            }
    }

    private companion object {
        val MODULE_PACKAGES = listOf("com.homeassistant.feature.", "com.homeassistant.platform.")
        const val OUTBOUND_PORT_PACKAGE = ".port.outbound."
    }
}
