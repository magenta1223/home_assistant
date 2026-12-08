package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/** The shared kernel is what every feature may share, so it depends on nothing else of the project. */
class SharedKernelDependencyTest {
    @Test
    fun `the shared kernel imports no other project package`() {
        Konsist.scopeFromProduction()
            .slice { it.hasPackage("$SHARED_KERNEL_PACKAGE..") }
            .files
            .assertTrue { file ->
                file.imports
                    .filter { it.name.startsWith(PROJECT_PACKAGE) }
                    .all { it.name.startsWith("$SHARED_KERNEL_PACKAGE.") }
            }
    }

    private companion object {
        const val PROJECT_PACKAGE = "com.homeassistant."
        const val SHARED_KERNEL_PACKAGE = "com.homeassistant.sharedkernel"
    }
}
