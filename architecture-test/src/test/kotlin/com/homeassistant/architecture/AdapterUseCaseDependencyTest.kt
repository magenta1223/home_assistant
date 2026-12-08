package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/** Adapters reach the use cases of every feature and platform module only through ports. */
class AdapterUseCaseDependencyTest {
    @Test
    fun `adapters do not import use case implementations`() {
        ADAPTER_MODULES
            .map { Konsist.scopeFromProduction(moduleName = it) }
            .flatMap { it.files }
            .assertTrue { file -> file.imports.none { USE_CASE_PACKAGE.matches(it.name) } }
    }

    private companion object {
        val ADAPTER_MODULES = listOf("adapter-inbound", "adapter-outbound")
        val USE_CASE_PACKAGE = Regex("""com\.homeassistant\.(feature|platform)\.[\w.]+\.usecase\..+""")
    }
}
