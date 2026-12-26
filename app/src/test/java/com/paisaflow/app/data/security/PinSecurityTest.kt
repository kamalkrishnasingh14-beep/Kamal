package com.paisaflow.app.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinSecurityTest {

    @Test
    fun validatesFourDigitNumericPinsOnly() {
        assertTrue(PinSecurity.isValidPin("1234"))
        assertTrue(PinSecurity.isValidPin("0000"))
        assertFalse(PinSecurity.isValidPin("123"))
        assertFalse(PinSecurity.isValidPin("12345"))
        assertFalse(PinSecurity.isValidPin("12ab"))
        assertFalse(PinSecurity.isValidPin(""))
    }

    @Test
    fun hashesAndVerifiesPinWithRandomSalts() {
        val first = PinSecurity.hashPin("4829")
        val second = PinSecurity.hashPin("4829")

        // Distinct random salts produce different hashes for the same PIN
        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)

        assertTrue(PinSecurity.verifyPin("4829", first.hashBase64, first.saltBase64))
        assertTrue(PinSecurity.verifyPin("4829", second.hashBase64, second.saltBase64))
        assertFalse(PinSecurity.verifyPin("9284", first.hashBase64, first.saltBase64))
        assertFalse(PinSecurity.verifyPin("4829", first.hashBase64, second.saltBase64))
    }

    @Test
    fun handlesCorruptedHashGracefully() {
        assertFalse(PinSecurity.verifyPin("1234", "not-valid-base64!!!", "also-bad"))
        assertFalse(PinSecurity.verifyPin("1234", "", ""))
    }

    @Test
    fun evaluatesAutoLockTimeoutCorrectly() {
        val bgTime = 1_000_000L
        assertFalse(
            PinSecurity.shouldAutoLock(
                appLockEnabled = false,
                hasPin = true,
                lastBackgroundedAtMillis = bgTime,
                nowMillis = bgTime + 600_000L,
                timeoutMillis = 0L
            )
        )
        assertFalse(
            PinSecurity.shouldAutoLock(
                appLockEnabled = true,
                hasPin = false,
                lastBackgroundedAtMillis = bgTime,
                nowMillis = bgTime + 600_000L,
                timeoutMillis = 0L
            )
        )
        assertTrue(
            PinSecurity.shouldAutoLock(
                appLockEnabled = true,
                hasPin = true,
                lastBackgroundedAtMillis = bgTime,
                nowMillis = bgTime + 100L,
                timeoutMillis = AutoLockTimeout.IMMEDIATE.millis
            )
        )
        assertFalse(
            PinSecurity.shouldAutoLock(
                appLockEnabled = true,
                hasPin = true,
                lastBackgroundedAtMillis = bgTime,
                nowMillis = bgTime + 15_000L,
                timeoutMillis = AutoLockTimeout.SECONDS_30.millis
            )
        )
        assertTrue(
            PinSecurity.shouldAutoLock(
                appLockEnabled = true,
                hasPin = true,
                lastBackgroundedAtMillis = bgTime,
                nowMillis = bgTime + 30_000L,
                timeoutMillis = AutoLockTimeout.SECONDS_30.millis
            )
        )
    }

    @Test
    fun computesRemainingLockoutSecondsWithCeiling() {
        val now = 50_000L
        assertEquals(0, PinSecurity.remainingLockoutSeconds(now, now))
        assertEquals(0, PinSecurity.remainingLockoutSeconds(now - 5_000L, now))
        assertEquals(1, PinSecurity.remainingLockoutSeconds(now + 100L, now))
        assertEquals(30, PinSecurity.remainingLockoutSeconds(now + 30_000L, now))
    }
}
