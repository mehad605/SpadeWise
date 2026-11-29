package com.spadewise.engine

/**
 * Pure Kotlin deterministic SplitMix64 pseudo-random number generator.
 *
 * Guarantees byte-identical shuffles and draws across JVM versions and Android API levels
 * for a given 64-bit seed.
 */
class DeterministicRng(seed: Long) {
    private var state: Long = seed

    /** Returns the next deterministic 64-bit value. */
    fun nextLong(): Long {
        state += GOLDEN_GAMMA
        var z = state
        z = (z xor (z ushr SHIFT_1)) * MIX_1
        z = (z xor (z ushr SHIFT_2)) * MIX_2
        return z xor (z ushr SHIFT_3)
    }

    /** Returns a uniform integer in `0 until bound` using rejection sampling to avoid modulo bias. */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive: $bound" }
        val uBound = bound.toLong()
        val threshold = (1L shl 32) % uBound
        while (true) {
            val bits = nextLong() ushr 32
            if (bits >= threshold) {
                return (bits % uBound).toInt()
            }
        }
    }

    /** Returns a uniform double in `[0.0, 1.0)`. */
    fun nextDouble(): Double = (nextLong() ushr DOUBLE_SHIFT).toDouble() * DOUBLE_UNIT

    /** Returns a deterministically shuffled copy of [items] using Fisher-Yates. */
    fun <T> shuffled(items: List<T>): List<T> {
        val copy = items.toMutableList()
        for (i in copy.lastIndex downTo 1) {
            val j = nextInt(i + 1)
            val tmp = copy[i]
            copy[i] = copy[j]
            copy[j] = tmp
        }
        return copy
    }

    /** Derives an independent deterministic sub-generator from a domain [salt]. */
    fun derive(salt: Long): DeterministicRng = DeterministicRng(nextLong() xor (salt * GOLDEN_GAMMA))

    companion object {
        private const val GOLDEN_GAMMA: Long = -7046029254386353131L // 0x9E3779B97F4A7C15
        private const val MIX_1: Long = -4658895280553007687L // 0xBF58476D1CE4E5B9
        private const val MIX_2: Long = -7723592293110705685L // 0x94D049BB133111EB
        private const val SHIFT_1: Int = 30
        private const val SHIFT_2: Int = 27
        private const val SHIFT_3: Int = 31
        private const val DOUBLE_SHIFT: Int = 11
        private const val DOUBLE_UNIT: Double = 1.0 / (1L shl 53).toDouble()
    }
}
