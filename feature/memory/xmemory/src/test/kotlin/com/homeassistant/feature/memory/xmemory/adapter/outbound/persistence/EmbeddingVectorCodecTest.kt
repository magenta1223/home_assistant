package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals

class EmbeddingVectorCodecTest {
    @Test fun `a stored vector is read back exactly`() {
        val vector = EmbeddingVector.normalized(listOf(0.1, -0.2, 0.3, 0.7))

        assertEquals(vector, EmbeddingVectorCodec.decode(EmbeddingVectorCodec.encode(vector)))
    }

    @Test fun `a vector stored with double coordinates is read rounded to float32`() {
        val coordinates = listOf(1.0, 2.0, 3.0).map { it / sqrt(14.0) }

        assertEquals(
            EmbeddingVector.restore(coordinates.map { it.toFloat() }.toFloatArray()),
            EmbeddingVectorCodec.decode(coordinates.joinToString(",", "[", "]")),
        )
    }
}
