package com.homeassistant.app.setup

import com.homeassistant.app.services.ENV_VAR_EMBEDDING_MODEL
import com.homeassistant.feature.memory.xmemory.adapter.outbound.embedding.ollama.ManagedOllamaEmbeddingFactory
import com.homeassistant.feature.memory.xmemory.adapter.outbound.embedding.ollama.install.OllamaEmbeddingSetup
import com.homeassistant.platform.config.Env

/**
 * Gradle entry point for the root `setupEmbedding` task.
 *
 * The invocation chain is `setupEmbedding` -> `:app:setupEmbedding` -> this function ->
 * [OllamaEmbeddingSetup.prepare].
 */
fun main() {
    val model = Env[ENV_VAR_EMBEDDING_MODEL]
        ?.takeIf(String::isNotBlank)
        ?: ManagedOllamaEmbeddingFactory.DEFAULT_MODEL
    OllamaEmbeddingSetup.prepare(model = model)
    println("Managed Ollama and embedding model '$model' are ready")
}
