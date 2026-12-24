package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import kotlin.test.Test
import kotlin.test.assertEquals

class EmbeddingVectorCodecTest {
    @Test fun `a stored vector is read back exactly`() {
        val vector = EmbeddingVector.normalized(listOf(0.1, -0.2, 0.3, 0.7))

        assertEquals(vector, EmbeddingVectorCodec.decode(EmbeddingVectorCodec.encode(vector)))
    }

    @Test fun `a vector is stored as little-endian float32 coordinates`() {
        val stored = EmbeddingVectorCodec.encode(EmbeddingVector.normalized(listOf(0.6, 0.8)))

        assertEquals("9A99193FCDCC4C3F", stored.joinToString("") { "%02X".format(it) })
        assertEquals(8, EmbeddingVectorCodec.byteLength(2))
    }
}
