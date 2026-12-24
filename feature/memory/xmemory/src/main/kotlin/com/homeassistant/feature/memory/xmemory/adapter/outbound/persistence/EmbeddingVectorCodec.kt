package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Little-endian float32 bytes of stored vectors, shared by every table that stores one; domain and application remain
 * independent of the stored format.
 */
internal object EmbeddingVectorCodec {
    /** The stored bytes of [value]. */
    fun encode(value: EmbeddingVector): ByteArray {
        val bytes = ByteBuffer.allocate(byteLength(value.dimension)).order(ByteOrder.LITTLE_ENDIAN)
        repeat(value.dimension) { bytes.putFloat(value[it]) }
        return bytes.array()
    }

    /** The vector stored as [value]. */
    fun decode(value: ByteArray): EmbeddingVector {
        val coordinates = ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return EmbeddingVector.restore(FloatArray(coordinates.remaining()).also(coordinates::get))
    }

    /** The number of bytes a stored vector of [dimension] coordinates takes. */
    fun byteLength(dimension: Int): Int = dimension * Float.SIZE_BYTES
}
