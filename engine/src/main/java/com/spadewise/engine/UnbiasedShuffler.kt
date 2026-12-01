package com.spadewise.engine

/**
 * Cryptographic, modulo-bias-free Fisher-Yates shuffler.
 *
 * Uses 32-bit unsigned rejection sampling over [cryptoNextIntBits] so every permutation
 * of `N` elements has exact uniform probability `1 / N!` across JVM, Android, and Web WasmJs.
 */
object UnbiasedShuffler {

    private const val FULL_32_BIT_RANGE: Long = 1L shl 32
    private const val MASK_32_BITS: Long = 0xFFFF_FFFFL

    /**
     * Returns an unbiased uniform integer in `0 until bound` using unsigned 32-bit rejection sampling.
     */
    fun nextInt(bound: Int, intBitsProvider: () -> Int = ::cryptoNextIntBits): Int {
        require(bound > 0) { "bound must be positive: $bound" }
        if (bound == 1) return 0
        val uBound = bound.toLong()
        val limit = FULL_32_BIT_RANGE - (FULL_32_BIT_RANGE % uBound)
        while (true) {
            val unsigned = intBitsProvider().toLong() and MASK_32_BITS
            if (unsigned < limit) {
                return (unsigned % uBound).toInt()
            }
        }
    }

    /**
     * Returns a newly shuffled copy of [items] using Fisher-Yates and unbiased rejection sampling.
     */
    fun <T> shuffle(items: List<T>, intBitsProvider: () -> Int = ::cryptoNextIntBits): List<T> {
        val copy = items.toMutableList()
        for (i in copy.lastIndex downTo 1) {
            val j = nextInt(i + 1, intBitsProvider)
            val tmp = copy[i]
            copy[i] = copy[j]
            copy[j] = tmp
        }
        return copy
    }

    /**
     * Generates a 64-bit random seed from two independent 32-bit cryptographic draws.
     */
    fun nextLongSeed(intBitsProvider: () -> Int = ::cryptoNextIntBits): Long {
        val hi = (intBitsProvider().toLong() and MASK_32_BITS) shl 32
        val lo = intBitsProvider().toLong() and MASK_32_BITS
        return hi or lo
    }
}
