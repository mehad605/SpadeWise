package com.spadewise.engine

import java.security.SecureRandom

private val jvmSecureRandom: SecureRandom = SecureRandom()

actual fun cryptoNextIntBits(): Int = jvmSecureRandom.nextInt()
