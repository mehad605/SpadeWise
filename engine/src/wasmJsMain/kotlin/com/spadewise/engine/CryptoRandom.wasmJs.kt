package com.spadewise.engine

private fun jsCryptoNextIntBits(): Int = js(
    """(() => {
        const c = globalThis.crypto;
        if (!c || typeof c.getRandomValues !== 'function') {
            throw new Error('Cryptographic RNG (crypto.getRandomValues) is unavailable');
        }
        const buf = new Int32Array(1);
        c.getRandomValues(buf);
        return buf[0];
    })()""",
)

actual fun cryptoNextIntBits(): Int = jsCryptoNextIntBits()
