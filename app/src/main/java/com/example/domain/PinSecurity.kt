package com.example.domain

import com.example.data.PinState
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinSecurity {
    private const val DEFAULT_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    fun createPin(pin: String): PinState {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = derive(pin, salt, DEFAULT_ITERATIONS)
        return PinState(
            saltBase64 = salt.toHex(),
            hashBase64 = hash.toHex(),
            iterations = DEFAULT_ITERATIONS,
            failCount = 0,
            lockedUntilMillis = 0L
        )
    }

    fun verifyPin(pin: String, state: PinState): Boolean {
        return runCatching {
            val salt = state.saltBase64.fromHex()
            val expected = state.hashBase64.fromHex()
            val actual = derive(pin, salt, state.iterations)
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    fun nextLockoutMillis(failCount: Int, nowMillis: Long): Long {
        if (failCount < 5) return 0L
        val multiplier = (failCount - 4).coerceAtMost(8)
        return nowMillis + 30_000L * multiplier
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHex(): ByteArray {
        require(length % 2 == 0) { "Invalid hex length" }
        return ByteArray(length / 2) { i ->
            substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
