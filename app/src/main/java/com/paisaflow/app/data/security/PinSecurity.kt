package com.paisaflow.app.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PinHashResult(
    val hashBase64: String,
    val saltBase64: String
)

enum class AutoLockTimeout(val label: String, val millis: Long) {
    IMMEDIATE("Now", 0L),
    SECONDS_30("30s", 30_000L),
    MINUTE_1("1m", 60_000L),
    MINUTES_5("5m", 300_000L);

    companion object {
        fun fromMillis(millis: Long): AutoLockTimeout =
            entries.firstOrNull { it.millis == millis } ?: IMMEDIATE
    }
}

/**
 * Pure JVM cryptographic PIN hashing and lockout policy so it can be unit tested directly.
 * Uses PBKDF2WithHmacSHA256 with a random 16-byte salt and constant-time digest comparison.
 */
object PinSecurity {
    const val PIN_LENGTH = 4
    const val MAX_FAILED_ATTEMPTS = 5
    const val LOCKOUT_DURATION_MS = 30_000L

    private const val ITERATIONS = 12_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    fun isValidPin(pin: String): Boolean =
        pin.length == PIN_LENGTH && pin.all { it.isDigit() }

    fun hashPin(pin: String, saltBytes: ByteArray = generateSalt()): PinHashResult {
        require(isValidPin(pin)) { "PIN must be exactly $PIN_LENGTH digits." }
        val derived = deriveKey(pin, saltBytes)
        val encoder = Base64.getEncoder()
        return PinHashResult(
            hashBase64 = encoder.encodeToString(derived),
            saltBase64 = encoder.encodeToString(saltBytes)
        )
    }

    fun verifyPin(pin: String, expectedHashBase64: String, saltBase64: String): Boolean {
        if (!isValidPin(pin) || expectedHashBase64.isBlank() || saltBase64.isBlank()) {
            return false
        }
        return runCatching {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(saltBase64)
            val expectedHash = decoder.decode(expectedHashBase64)
            val actualHash = deriveKey(pin, salt)
            MessageDigest.isEqual(actualHash, expectedHash)
        }.getOrDefault(false)
    }

    fun shouldAutoLock(
        appLockEnabled: Boolean,
        hasPin: Boolean,
        lastBackgroundedAtMillis: Long,
        nowMillis: Long,
        timeoutMillis: Long
    ): Boolean {
        if (!appLockEnabled || !hasPin || lastBackgroundedAtMillis <= 0L) return false
        return (nowMillis - lastBackgroundedAtMillis) >= timeoutMillis
    }

    fun remainingLockoutSeconds(lockoutUntilMillis: Long, nowMillis: Long): Int {
        val diff = lockoutUntilMillis - nowMillis
        return if (diff <= 0L) 0 else ((diff + 999L) / 1000L).toInt()
    }

    private fun generateSalt(): ByteArray {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return bytes
    }

    private fun deriveKey(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
    }
}
