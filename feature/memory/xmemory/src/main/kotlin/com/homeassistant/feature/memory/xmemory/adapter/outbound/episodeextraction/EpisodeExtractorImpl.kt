package com.homeassistant.feature.memory.xmemory.adapter.outbound.episodeextraction

import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySource
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractor
import com.homeassistant.platform.llm.CompletionClient
import com.homeassistant.platform.runtime.serialization.JsonSerializer.encodeToString
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Runs model episode analysis for normalized source documents. */
class EpisodeExtractorImpl(
    private val client: CompletionClient,
    private val chunkSize: Int = CHUNK_SIZE,
    private val chunkOverlap: Int = minOf(CHUNK_OVERLAP, chunkSize - 1),
    private val maxConcurrentChunks: Int = MAX_CONCURRENT_CHUNKS,
) : EpisodeExtractor {
    init {
        require(chunkSize > 0) { "chunkSize must be positive" }
        require(chunkOverlap in 0 until chunkSize) { "chunkOverlap must be between zero and chunkSize" }
        require(maxConcurrentChunks > 0) { "maxConcurrentChunks must be positive" }
    }

    override suspend fun analyze(document: MemorySource): List<EpisodeProposal> {
        val semaphore = Semaphore(maxConcurrentChunks)
        return coroutineScope {
            chunkDocument(document)
                .map { chunk -> async { semaphore.withPermit { analyzeChunk(chunk) } } }
                .awaitAll()
                .flatten()
        }
    }

    private suspend fun analyzeChunk(document: MemorySource): List<EpisodeProposal> {
        val raw = client.complete(
            system = EpisodeAnalysisPrompt.system(),
            userMessage = renderDocument(document),
            outputSchema = EpisodeAnalysisOutputContract.schema,
        )
        return EpisodeAnalysisOutputContract.decode(raw).episodes.map { episode ->
            val evidence = parseEvidence(document, episode.evidenceRecordIds)
            require(episode.title.isNotBlank()) { "Episode title must not be blank" }
            require(episode.text.isNotBlank()) { "Episode text must not be blank" }
            require(evidence.isNotEmpty()) { "Episode must include at least one evidence record" }
            EpisodeProposal(
                title = episode.title.trim(),
                content = episode.text.trim(),
                evidenceIds = evidence.map { it.id },
            )
        }
    }

    private fun chunkDocument(document: MemorySource): List<MemorySource> {
        val step = chunkSize - chunkOverlap
        return generateSequence(0) { it + step }
            .takeWhile { start ->
                start < document.records.size && (start == 0 || start + chunkOverlap < document.records.size)
            }
            .map { start ->
                document.copy(
                    records = document.records.subList(start, minOf(start + chunkSize, document.records.size)),
                )
            }
            .toList()
    }

    private fun parseEvidence(document: MemorySource, evidenceRecordIds: List<String>): List<MemorySourceRecord> =
        evidenceRecordIds.map { recordId ->
            document.records.firstOrNull { it.promptId == recordId }
                ?: throw IllegalArgumentException("Unknown evidence record id: $recordId")
        }.distinctBy { it.id }

    private fun renderDocument(document: MemorySource): String = EpisodeAnalysisInput(
        records = document.records.map { it.toInput() },
    ).encodeToString()

    private companion object {
        const val CHUNK_SIZE = 400
        const val CHUNK_OVERLAP = 20
        const val MAX_CONCURRENT_CHUNKS = 4
    }
}

private fun MemorySourceRecord.toInput() =
    EpisodeAnalysisInputRecord(promptId, content)

private val MemorySourceRecord.promptId: String
    get() = "r$id"
