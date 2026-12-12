package com.homeassistant.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope

/** The adapters every feature and platform module keeps under its own `adapter` package. */
internal object ModuleAdapters {
    private val ADAPTER_PACKAGE = Regex("""(com\.homeassistant\.(feature|platform)\.[\w.]+?)\.adapter\.(inbound|outbound)(\..+)?""")

    /** The production files of the adapters in the [direction] package, `inbound` or `outbound`, of every module. */
    fun scope(direction: String): KoScope =
        Konsist.scopeFromProduction().slice { file ->
            ADAPTER_PACKAGE.matchEntire(file.packagee?.name.orEmpty())?.groupValues?.get(3) == direction
        }

    /** The production files of every module's adapters. */
    fun scope(): KoScope =
        Konsist.scopeFromProduction().slice { file -> ADAPTER_PACKAGE.matches(file.packagee?.name.orEmpty()) }

    /** The package of the module that owns the adapter package [packageName], such as `com.homeassistant.feature.todo`. */
    fun moduleOf(packageName: String): String? = ADAPTER_PACKAGE.matchEntire(packageName)?.groupValues?.get(1)
}
