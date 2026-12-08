package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * Platform modules serve every feature, so they know no feature, and features use a platform module that has an api
 * module only through that api module; a platform library they import directly.
 */
class PlatformDependencyTest {
    @Test
    fun `a platform module imports no feature`() {
        Konsist.scopeFromProduction()
            .slice { it.hasPackage("com.homeassistant.platform..") }
            .files
            .assertTrue { file -> file.imports.none { it.name.startsWith(FEATURE_PACKAGE) } }
    }

    @Test
    fun `a feature imports from a platform module with an api module only that api module`() {
        Konsist.scopeFromProduction()
            .slice { it.hasPackage("com.homeassistant.feature..") }
            .files
            .assertTrue { file ->
                file.imports
                    .filter { it.name.startsWith(PLATFORM_PACKAGE) }
                    .all { PLATFORM_API.matches(it.name) || PlatformLibraries.contains(it.name) }
            }
    }

    private companion object {
        const val FEATURE_PACKAGE = "com.homeassistant.feature."
        const val PLATFORM_PACKAGE = "com.homeassistant.platform."
        val PLATFORM_API = Regex("""com\.homeassistant\.platform\.\w+\.api\..+""")
    }
}
