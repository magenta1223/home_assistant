package com.homeassistant.architecture

import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/** Adapters reach the use cases of every feature and platform module, and their collaborators, only through ports. */
class AdapterUseCaseDependencyTest {
    @Test
    fun `adapters do not import use case implementations or their collaborators`() {
        ModuleAdapters.scope()
            .files
            .assertTrue { file -> file.imports.none { APPLICATION_PACKAGE.matches(it.name) } }
    }

    private companion object {
        val APPLICATION_PACKAGE = Regex("""com\.homeassistant\.(feature|platform)\.[\w.]+\.(usecase|collaborator)\..+""")
    }
}
