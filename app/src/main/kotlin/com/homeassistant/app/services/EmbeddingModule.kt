package com.homeassistant.app.services

import com.homeassistant.feature.memory.xmemory.adapter.outbound.embedding.ollama.ManagedOllamaEmbeddingFactory
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.platform.config.Env
import com.homeassistant.platform.runtime.Runtime
import org.slf4j.LoggerFactory

/** The environment variable that chooses the embedding model the managed Ollama serves. */
internal const val ENV_VAR_EMBEDDING_MODEL = "EMBEDDING_MODEL"

/** Assembles the managed embedding model. */
internal class EmbeddingModule {
    private val model = Env[ENV_VAR_EMBEDDING_MODEL] ?: ManagedOllamaEmbeddingFactory.DEFAULT_MODEL
    private val ollama = ManagedOllamaEmbeddingFactory.create(model = model)

    /** Embeds documents and queries with the managed model. */
    val generator: EmbeddingGenerator = ollama

    /** The managed Ollama server. */
    val runtimes: List<Runtime> = listOf(ollama)

    init {
        LoggerFactory.getLogger(EmbeddingModule::class.java)
            .info("Managed Ollama embedding model={} host={}", model, ManagedOllamaEmbeddingFactory.DEFAULT_HOST)
    }
}
