package com.homeassistant.feature.memory.xmemory.adapter.outbound.distribution

import java.net.URI
import java.nio.file.Path

internal data class DistributionManifest(
    val productName: String,
    val version: String,
    val assetUri: URI,
    val assetSha256: String,
    val minimumFreeSpaceBytes: Long = 0L,
    val entryPoint: Path = Path.of(""),
) {
    /** Resolves the installed entry point under [distributionRoot] for this pinned version. */
    fun resolveEntryPoint(distributionRoot: Path): Path =
        distributionRoot.resolve(version).resolve(entryPoint)
}
