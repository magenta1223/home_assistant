package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import kotlinx.serialization.json.*

/**
 * JSON text of stored vectors, shared by every table that stores one; domain and application remain independent of
 * JSON. Each coordinate is read as float32, so a vector stored with double coordinates is read rounded to float32.
 */
internal object EmbeddingVectorCodec {
    fun encode(value: EmbeddingVector): String =
        JsonArray(List(value.dimension) { JsonPrimitive(value[it]) }).toString()
    fun decode(value: String): EmbeddingVector =
        EmbeddingVector.restore(Json.parseToJsonElement(value).jsonArray.map { it.jsonPrimitive.float }.toFloatArray())
}
