package com.homeassistant.feature.memory.xmemory.domain.embedding

/** Comparisons between vectors of the shared embedding space. */
object EmbeddingGeometry {
    /** The cosine similarity of two vectors of the same dimension, summed in double precision. */
    fun cosine(first: EmbeddingVector, second: EmbeddingVector): Double {
        require(first.dimension == second.dimension) { "vector dimension mismatch" }
        var sum = 0.0
        for (axis in 0 until first.dimension) sum += first[axis].toDouble() * second[axis]
        return sum.coerceIn(-1.0, 1.0)
    }

    /** The [k] ids whose vectors are nearest to [center], nearest first with their cosine; an equal cosine keeps the smaller id. */
    fun nearest(center: EmbeddingVector, vectors: Map<Int, EmbeddingVector>, k: Int): List<Pair<Int, Double>> =
        vectors.map { (id, vector) -> id to cosine(center, vector) }
            .sortedWith(compareByDescending<Pair<Int, Double>> { it.second }.thenBy { it.first })
            .take(k)

    /** Only the direction of the equal-weight mean is needed for cosine comparisons. */
    fun centroid(vectors: Collection<EmbeddingVector>): EmbeddingVector {
        require(vectors.isNotEmpty())
        val dimension = vectors.first().dimension
        require(vectors.all { it.dimension == dimension }) { "vector dimension mismatch" }
        val mean = List(dimension) { axis -> vectors.sumOf { it[axis].toDouble() / vectors.size } }
        return EmbeddingVector.normalized(mean)
    }
}
