package com.spadewise.engine

/**
 * Returns 32 cryptographically strong random bits from the host platform CSPRNG.
 */
expect fun cryptoNextIntBits(): Int
