package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * The api module of a feature or platform module holds only the inbound ports other modules call, the domain types they
 * expose, and the domain events it publishes with their listener interfaces; the module itself implements its inbound
 * ports, and its subscribers implement the listeners.
 */
class ApiModuleContractTest {
    /**
     * No api class or object implements an inbound port. Sealed interfaces are closed result types rather than ports,
     * so their subtypes are not implementations.
     */
    @Test
    fun `api modules declare inbound ports without implementing them`() {
        val api = apiModules()

        (api.classes() + api.objects()).assertFalse { declaration ->
            declaration.hasParent { parent ->
                parent.sourceDeclaration?.hasInterfaceDeclaration { port ->
                    port.resideInPackage("..port.inbound..") && !port.hasSealedModifier
                } == true
            }
        }
    }

    /**
     * An api module declares no outbound port: every interface it declares outside `..port.inbound..` and `..event..`
     * is a closed result type. Outbound ports live in the module that uses them.
     */
    @Test
    fun `api modules declare no outbound ports`() {
        apiModules()
            .interfaces()
            .filterNot { it.resideInPackage("..port.inbound..") || it.resideInPackage("..event..") }
            .assertTrue { it.hasSealedModifier }
    }

    /** The declarations of every feature and platform api module. */
    private fun apiModules(): KoScope =
        Konsist.scopeFromProduction().slice { file -> API_PACKAGES.any(file::hasPackage) }

    private companion object {
        val API_PACKAGES = listOf("com.homeassistant.feature..api..", "com.homeassistant.platform..api..")
    }
}
