package com.homeassistant.architecture

import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/** Adapters reach the use cases of every feature and platform module only through ports. */
class AdapterUseCaseDependencyTest {
    @Test
    fun `adapters do not import use case implementations`() {
        ModuleAdapters.scope()
            .files
            .assertTrue { file -> file.imports.none { USE_CASE_PACKAGE.matches(it.name) } }
    }

    private companion object {
        val USE_CASE_PACKAGE = Regex("""com\.homeassistant\.(feature|platform)\.[\w.]+\.usecase\..+""")
    }
}
