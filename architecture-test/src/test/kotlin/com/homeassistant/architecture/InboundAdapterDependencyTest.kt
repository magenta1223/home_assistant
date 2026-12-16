package com.homeassistant.architecture

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/**
 * Inbound adapters drive their own module only through its inbound ports, those of its api module or of the module
 * itself, and use platform libraries and the other inbound adapters of their own module directly. Of another module
 * they see only the events it publishes, so a subscriber can implement their listeners.
 */
class InboundAdapterDependencyTest {
    @Test
    fun `inbound adapters import from feature and platform modules only their own inbound ports and adapters, published events, or platform libraries`() {
        ModuleAdapters.scope("inbound")
            .files
            .assertTrue { file ->
                val module = file.module()
                file.imports
                    .filter { import -> MODULE_PACKAGES.any(import.name::startsWith) }
                    .all {
                        it.name.startsWith("${ownApi(module)}.") ||
                            it.name.startsWith("$module.port.inbound.") ||
                            it.name.startsWith("$module.adapter.inbound.") ||
                            PUBLISHED_EVENT.matches(it.name) ||
                            PlatformLibraries.contains(it.name)
                    }
            }
    }

    /**
     * A scheduler worker only times calls to its own module's inbound ports, so besides those it uses the project
     * runtime lifecycle and the standard, logging and coroutine libraries.
     */
    @Test
    fun `scheduler workers depend only on inbound ports, the runtime lifecycle, and standard libraries`() {
        ModuleAdapters.scope("inbound")
            .slice { it.hasPackage("..adapter.inbound.scheduler..") }
            .files
            .assertTrue { file ->
                val module = file.module()
                file.imports.all { import ->
                    import.name.startsWith("${ownApi(module)}.port.inbound.") ||
                        import.name.startsWith("$module.port.inbound.") ||
                        SCHEDULER_ALLOWED_PACKAGES.any { import.name.startsWith(it) }
                }
            }
    }

    /** The package of the module that owns this adapter file, such as `com.homeassistant.feature.memory.xmemory`. */
    private fun KoFileDeclaration.module(): String = ModuleAdapters.moduleOf(packagee!!.name)!!

    /** The api package of the feature or platform module that [module] belongs to, such as `com.homeassistant.feature.memory.api`. */
    private fun ownApi(module: String): String = "${MODULE_ROOT.find(module)!!.value}.api"

    private companion object {
        val MODULE_PACKAGES = listOf("com.homeassistant.feature.", "com.homeassistant.platform.")
        val MODULE_ROOT = Regex("""com\.homeassistant\.(feature|platform)\.\w+""")
        val PUBLISHED_EVENT = Regex("""com\.homeassistant\.(feature|platform)\.\w+\.api\.event\..+""")
        val SCHEDULER_ALLOWED_PACKAGES = listOf(
            "com.homeassistant.platform.runtime.",
            "java.",
            "kotlin.",
            "kotlinx.coroutines.",
            "org.slf4j.",
        )
    }
}
