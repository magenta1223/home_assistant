package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * A feature uses another feature only through its api module, and only at the call site. A feature that needs something
 * of another declares its own outbound port, and its outbound adapter calls the other feature's inbound port and
 * translates; an event of another feature is received by an inbound adapter, which translates it for its own use case.
 * Its domain, use cases and ports speak only its own types, so a change to another feature's api stays in the adapters.
 */
class FeatureIsolationTest {
    @Test
    fun `a feature imports from another feature only its api module`() {
        featureFiles()
            .files
            .assertTrue { file -> file.otherFeatureImports().all { FEATURE_API_PACKAGE.matchesAt(it, 0) } }
    }

    @Test
    fun `domain, use cases and ports import nothing of another feature`() {
        featureFiles()
            .slice { !it.hasPackage("..adapter..") }
            .files
            .assertTrue { file -> file.otherFeatureImports().isEmpty() }
    }

    @Test
    fun `an inbound adapter does not call another feature's api, only receives its events`() {
        featureFiles()
            .slice { it.hasPackage("..adapter.inbound..") }
            .files
            .assertTrue { file -> file.otherFeatureImports().all { FEATURE_EVENT_PACKAGE.matchesAt(it, 0) } }
    }

    /** The production files of every feature module. */
    private fun featureFiles(): KoScope =
        Konsist.scopeFromProduction().slice { it.hasPackage("com.homeassistant.feature..") }

    /** The imports of this file that name another feature than its own. */
    private fun KoFileDeclaration.otherFeatureImports(): List<String> {
        val feature = featureOf(packagee?.name.orEmpty())
        return imports.map { it.name }.filter { featureOf(it).let { other -> other != null && other != feature } }
    }

    /** The feature [name] belongs to, such as `memory` for both `feature.memory.api` and `feature.memory.xmemory`. */
    private fun featureOf(name: String): String? =
        FEATURE_PACKAGE.matchAt(name, 0)?.groupValues?.get(1)

    private companion object {
        val FEATURE_PACKAGE = Regex("""com\.homeassistant\.feature\.(\w+)""")
        val FEATURE_API_PACKAGE = Regex("""com\.homeassistant\.feature\.\w+\.api\.""")
        val FEATURE_EVENT_PACKAGE = Regex("""com\.homeassistant\.feature\.\w+\.api\.event\.""")
    }
}
