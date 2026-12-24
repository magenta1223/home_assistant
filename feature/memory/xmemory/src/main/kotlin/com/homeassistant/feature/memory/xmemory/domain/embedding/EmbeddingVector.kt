package com.homeassistant.feature.memory.xmemory.domain.embedding

import kotlin.math.sqrt

/**
 * Finite, nonzero unit vector held as float32 coordinates, the precision embedding models produce, so a search
 * compares vectors without boxing. Copying input prevents provider-owned buffers from changing decisions.
 */
class EmbeddingVector private constructor(private val coordinates: FloatArray) {
    val dimension: Int get() = coordinates.size

    /** The coordinate on [axis]. */
    operator fun get(axis: Int): Float = coordinates[axis]

    override fun equals(other: Any?): Boolean = other is EmbeddingVector && coordinates.contentEquals(other.coordinates)
    override fun hashCode(): Int = coordinates.contentHashCode()

    companion object {
        private const val STORED_LENGTH_TOLERANCE = 1e-6

        /** The unit vector in the direction of [values], computed in double precision and then held as float32. */
        fun normalized(values: List<Double>): EmbeddingVector {
            require(values.isNotEmpty() && values.all { it.isFinite() }) { "invalid vector coordinates" }
            val scale = values.maxOf { kotlin.math.abs(it) }
            require(scale > 0.0) { "zero vector" }
            val scaled = values.map { it / scale }
            val length = sqrt(scaled.sumOf { it * it })
            return EmbeddingVector(FloatArray(scaled.size) { axis -> (scaled[axis] / length).toFloat() })
        }

        /**
         * Restores persisted normalized coordinates without accumulating normalization rounding errors. Rounding each
         * coordinate to float32 moves the squared length away from 1 by up to about 1e-7, hence the tolerance of 1e-6.
         */
        fun restore(values: FloatArray): EmbeddingVector {
            require(values.isNotEmpty() && values.all { it.isFinite() })
            val squaredLength = values.sumOf { it.toDouble() * it }
            require(kotlin.math.abs(squaredLength - 1.0) < STORED_LENGTH_TOLERANCE) {
                "stored vector is not normalized"
            }
            return EmbeddingVector(values.copyOf())
        }
    }
}
