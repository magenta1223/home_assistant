package com.homeassistant.app.setup

import com.homeassistant.app.CONFIG_FILE
import com.homeassistant.feature.memory.xmemory.adapter.outbound.embedding.ollama.install.OllamaEmbeddingSetup
import io.ktor.server.config.ApplicationConfig

/**
 * Gradle entry point for the root `setupEmbedding` task: prepares the embedding model of [CONFIG_FILE].
 *
 * The invocation chain is `setupEmbedding` -> `:app:setupEmbedding` -> this function ->
 * [OllamaEmbeddingSetup.prepare].
 */
fun main() {
    val model = ApplicationConfig(CONFIG_FILE).property("homeassistant.embeddingModel").getString()
    OllamaEmbeddingSetup.prepare(model = model)
    println("Managed Ollama and embedding model '$model' are ready")
}
