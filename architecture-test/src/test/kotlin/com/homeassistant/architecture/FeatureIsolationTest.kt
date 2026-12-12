package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * A feature uses another feature only through its api module. A feature that needs something of another declares its
 * own outbound port, and its adapter calls the other feature's inbound port.
 */
class FeatureIsolationTest {
    @Test
    fun `a feature imports from another feature only its api module`() {
        Konsist.scopeFromProduction()
            .slice { it.hasPackage("com.homeassistant.feature..") }
            .files
            .assertTrue { file ->
                val feature = featureOf(file.packagee?.name.orEmpty())
                file.imports
                    .filter { featureOf(it.name).let { other -> other != null && other != feature } }
                    .all { FEATURE_API_PACKAGE.matchesAt(it.name, 0) }
            }
    }

    /** The feature [name] belongs to, such as `memory` for both `feature.memory.api` and `feature.memory.xmemory`. */
    private fun featureOf(name: String): String? =
        FEATURE_PACKAGE.matchAt(name, 0)?.groupValues?.get(1)

    private companion object {
        val FEATURE_PACKAGE = Regex("""com\.homeassistant\.feature\.(\w+)""")
        val FEATURE_API_PACKAGE = Regex("""com\.homeassistant\.feature\.\w+\.api\.""")
    }
}
