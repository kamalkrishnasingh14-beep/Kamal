package com.paisaflow.app.data.security

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SecuritySettings(
    val appLockEnabled: Boolean = false,
    val hasPin: Boolean = false,
    val biometricEnabled: Boolean = true,
    val screenshotProtectionEnabled: Boolean = true,
    val hideBalances: Boolean = false,
    val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.IMMEDIATE,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long = 0L
)

sealed interface PinCheckResult {
    data object Success : PinCheckResult
    data class Incorrect(val remainingAttempts: Int) : PinCheckResult
    data class LockedOut(val remainingSeconds: Int) : PinCheckResult
}

/**
 * Manages PaisaFlow app lock state, salted PBKDF2 PIN storage, biometric preference,
 * screenshot/Recents protection (FLAG_SECURE), balance masking, and brute-force lockout.
 */
class AppLockManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<SecuritySettings> = _settings.asStateFlow()

    private val _isLocked = MutableStateFlow(shouldStartLocked())
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private var backgroundedAtMillis: Long = 0L
    private var suppressNextLock: Boolean = false

    fun suppressNextAutoLock() {
        suppressNextLock = true
    }

    fun clearSuppressAutoLock() {
        suppressNextLock = false
    }

    private fun shouldStartLocked(): Boolean {
        val s = _settings.value
        return s.appLockEnabled && s.hasPin
    }

    private fun loadSettings(): SecuritySettings {
        val hash = prefs.getString(KEY_PIN_HASH, null).orEmpty()
        val salt = prefs.getString(KEY_PIN_SALT, null).orEmpty()
        val hasPin = hash.isNotBlank() && salt.isNotBlank()
        val appLockEnabled = hasPin && prefs.getBoolean(KEY_APP_LOCK_ENABLED, false)
        return SecuritySettings(
            appLockEnabled = appLockEnabled,
            hasPin = hasPin,
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true),
            screenshotProtectionEnabled = prefs.getBoolean(KEY_SCREENSHOT_PROTECT, true),
            hideBalances = prefs.getBoolean(KEY_HIDE_BALANCES, false),
            autoLockTimeout = AutoLockTimeout.fromMillis(
                prefs.getLong(KEY_AUTO_LOCK_TIMEOUT, AutoLockTimeout.IMMEDIATE.millis)
            ),
            failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0),
            lockoutUntilMillis = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        )
    }

    fun setPinAndEnableLock(pin: String) {
        val hashed = PinSecurity.hashPin(pin)
        prefs.edit()
            .putString(KEY_PIN_HASH, hashed.hashBase64)
            .putString(KEY_PIN_SALT, hashed.saltBase64)
            .putBoolean(KEY_APP_LOCK_ENABLED, true)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
        _settings.value = loadSettings()
    }

    fun verifyPin(pin: String, unlockOnSuccess: Boolean = true): PinCheckResult {
        val now = System.currentTimeMillis()
        val currentLockout = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        val remainingLock = PinSecurity.remainingLockoutSeconds(currentLockout, now)
        if (remainingLock > 0) {
            return PinCheckResult.LockedOut(remainingLock)
        }

        val expectedHash = prefs.getString(KEY_PIN_HASH, null).orEmpty()
        val salt = prefs.getString(KEY_PIN_SALT, null).orEmpty()
        if (PinSecurity.verifyPin(pin, expectedHash, salt)) {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL, 0L)
                .apply()
            _settings.value = loadSettings()
            if (unlockOnSuccess) {
                unlock()
            }
            return PinCheckResult.Success
        }

        val nextFailed = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
        return if (nextFailed >= PinSecurity.MAX_FAILED_ATTEMPTS) {
            val until = now + PinSecurity.LOCKOUT_DURATION_MS
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL, until)
                .apply()
            _settings.value = loadSettings()
            PinCheckResult.LockedOut(PinSecurity.remainingLockoutSeconds(until, now))
        } else {
            prefs.edit().putInt(KEY_FAILED_ATTEMPTS, nextFailed).apply()
            _settings.value = loadSettings()
            PinCheckResult.Incorrect(PinSecurity.MAX_FAILED_ATTEMPTS - nextFailed)
        }
    }

    fun disableAppLock() {
        prefs.edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, false)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
        _settings.value = loadSettings()
        _isLocked.value = false
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        _settings.value = loadSettings()
    }

    fun setScreenshotProtectionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREENSHOT_PROTECT, enabled).apply()
        _settings.value = loadSettings()
    }

    fun setHideBalances(hide: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_BALANCES, hide).apply()
        _settings.value = loadSettings()
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        prefs.edit().putLong(KEY_AUTO_LOCK_TIMEOUT, timeout.millis).apply()
        _settings.value = loadSettings()
    }

    fun onAppBackgrounded() {
        if (suppressNextLock) {
            backgroundedAtMillis = 0L
            return
        }
        if (_settings.value.appLockEnabled && _settings.value.hasPin) {
            backgroundedAtMillis = System.currentTimeMillis()
        }
    }

    fun onAppForegrounded() {
        if (suppressNextLock) {
            suppressNextLock = false
            backgroundedAtMillis = 0L
            return
        }
        val s = _settings.value
        val shouldLock = PinSecurity.shouldAutoLock(
            appLockEnabled = s.appLockEnabled,
            hasPin = s.hasPin,
            lastBackgroundedAtMillis = backgroundedAtMillis,
            nowMillis = System.currentTimeMillis(),
            timeoutMillis = s.autoLockTimeout.millis
        )
        backgroundedAtMillis = 0L
        if (shouldLock) {
            _isLocked.value = true
        }
    }

    fun lockNow() {
        if (_settings.value.appLockEnabled && _settings.value.hasPin) {
            _isLocked.value = true
        }
    }

    fun unlock() {
        backgroundedAtMillis = 0L
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
        _settings.value = loadSettings()
        _isLocked.value = false
    }

    companion object {
        private const val PREFS_NAME = "paisaflow_security"
        private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_SCREENSHOT_PROTECT = "screenshot_protection_enabled"
        private const val KEY_HIDE_BALANCES = "hide_balances"
        private const val KEY_AUTO_LOCK_TIMEOUT = "auto_lock_timeout_ms"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until_ms"
    }
}
