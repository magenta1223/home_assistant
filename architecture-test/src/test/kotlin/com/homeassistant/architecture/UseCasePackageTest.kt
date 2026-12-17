package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * The `usecase` package of every feature and platform module holds only use cases: the Application Services an outside
 * actor drives through an inbound port. What a use case works with to do its job lives in the module's `collaborator`
 * package instead.
 */
class UseCasePackageTest {
    @Test
    fun `use cases implement an inbound port`() {
        useCases()
            .classes(includeNested = false)
            .assertTrue { useCase ->
                useCase.hasParent { parent ->
                    parent.sourceDeclaration?.hasInterfaceDeclaration { it.resideInPackage("..port.inbound..") } == true
                }
            }
    }

    @Test
    fun `use case packages declare nothing but use case classes`() {
        useCases()
            .files
            .assertTrue { file ->
                file.objects(includeNested = false).isEmpty() &&
                    file.interfaces(includeNested = false).isEmpty() &&
                    file.functions(includeNested = false, includeLocal = false).isEmpty() &&
                    file.properties(includeNested = false).isEmpty() &&
                    file.typeAliases.isEmpty()
            }
    }

    /** The declarations in the `usecase` package of every feature and platform module. */
    private fun useCases(): KoScope =
        Konsist.scopeFromProduction().slice { file -> USE_CASE_PACKAGES.any(file::hasPackage) }

    private companion object {
        val USE_CASE_PACKAGES = listOf("com.homeassistant.feature..usecase..", "com.homeassistant.platform..usecase..")
    }
}
