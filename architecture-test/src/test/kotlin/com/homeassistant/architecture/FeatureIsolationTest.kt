package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * Features do not depend on one another, not even on another feature's api. A feature that needs something of
 * another declares its own outbound port, and the outbound adapters connect the two.
 */
class FeatureIsolationTest {
    @Test
    fun `a feature imports no other feature`() {
        Konsist.scopeFromProduction()
            .slice { it.hasPackage("com.homeassistant.feature..") }
            .files
            .assertTrue { file ->
                val feature = featureOf(file.packagee?.name.orEmpty())
                file.imports.mapNotNull { featureOf(it.name) }.all { it == feature }
            }
    }

    /** The feature [name] belongs to, such as `memory` for both `feature.memory.api` and `feature.memory.xmemory`. */
    private fun featureOf(name: String): String? =
        FEATURE_PACKAGE.matchAt(name, 0)?.groupValues?.get(1)

    private companion object {
        val FEATURE_PACKAGE = Regex("""com\.homeassistant\.feature\.(\w+)""")
    }
}
