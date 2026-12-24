package com.example.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.core.content.edit

enum class UnlockMethod(val id: String, val labelEs: String) {
    PIN("pin", "PIN (4 a 6 dígitos)"),
    PATTERN("pattern", "Patrón (mín. 4 puntos)");

    companion object {
        fun fromId(id: String?): UnlockMethod =
            entries.firstOrNull { it.id == id } ?: PIN
    }
}

enum class AutoLockTimeout(val seconds: Int, val labelEs: String) {
    IMMEDIATE(0, "Inmediato"),
    THIRTY_SECONDS(30, "30 segundos"),
    ONE_MINUTE(60, "1 minuto"),
    FIVE_MINUTES(300, "5 minutos"),
    FIFTEEN_MINUTES(900, "15 minutos");

    companion object {
        fun fromSeconds(seconds: Int): AutoLockTimeout =
            entries.firstOrNull { it.seconds == seconds } ?: IMMEDIATE
    }
}

enum class AccentPalette(val id: String, val labelEs: String) {
    ELECTRIC_BLUE("electric_blue", "Azul eléctrico"),
    ARCTIC_CYAN("arctic_cyan", "Cian ártico"),
    INDIGO_PULSE("indigo_pulse", "Índigo profundo"),
    TACTICAL_EMERALD("tactical_emerald", "Esmeralda táctico");

    companion object {
        fun fromId(id: String?): AccentPalette =
            entries.firstOrNull { it.id == id } ?: ELECTRIC_BLUE
    }
}

data class SecuritySettingsState(
    val isPinConfigured: Boolean = false,
    val isPatternConfigured: Boolean = false,
    val unlockMethod: UnlockMethod = UnlockMethod.PIN,
    val pinLength: Int = 4,
    val hasBackupPassword: Boolean = false,
    val biometricEnabled: Boolean = true,
    val faceRecognitionPreferred: Boolean = true,
    val autoLockOnBackground: Boolean = true,
    val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.IMMEDIATE,
    val screenshotProtectionEnabled: Boolean = true,
    val trashRetentionDays: Int = 30,
    val darkModeEnabled: Boolean = true,
    val accentPalette: AccentPalette = AccentPalette.ELECTRIC_BLUE,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long = 0L,
    val lowStorageWarningMb: Long = 500L
) {
    val isVaultConfigured: Boolean get() = isPinConfigured || isPatternConfigured
}

/**
 * Stores non-secret preferences in private SharedPreferences and seals all password/PIN/pattern
 * verification records using AndroidKeyStore AES-256-GCM before persisting.
 */
class SecurityPreferences(
    context: Context,
    private val cryptoEngine: VaultCryptoEngine
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "private_vault_security_prefs"
        private const val KEY_PIN_SEALED = "pin_record_sealed"
        private const val KEY_PIN_LENGTH = "pin_length"
        private const val KEY_PATTERN_SEALED = "pattern_record_sealed"
        private const val KEY_UNLOCK_METHOD = "unlock_method"
        private const val KEY_BACKUP_PW_SEALED = "backup_pw_sealed"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_FACE_PREFERRED = "face_preferred"
        private const val KEY_AUTO_LOCK_BG = "auto_lock_bg"
        private const val KEY_AUTO_LOCK_TIMEOUT = "auto_lock_timeout_sec"
        private const val KEY_SCREENSHOT_PROTECT = "screenshot_protect"
        private const val KEY_TRASH_RETENTION = "trash_retention_days"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_ACCENT_PALETTE = "accent_palette"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until_ms"
        private const val KEY_LAST_BG_TIME = "last_background_ms"
        private const val KEY_SEEDED_FOLDERS = "seeded_default_folders"
        const val MIN_PATTERN_NODES = 4
    }

    fun loadState(): SecuritySettingsState {
        val hasPin = prefs.contains(KEY_PIN_SEALED)
        val hasPattern = prefs.contains(KEY_PATTERN_SEALED)
        val rawMethod = UnlockMethod.fromId(prefs.getString(KEY_UNLOCK_METHOD, null))
        val effectiveMethod = when {
            rawMethod == UnlockMethod.PATTERN && hasPattern -> UnlockMethod.PATTERN
            rawMethod == UnlockMethod.PIN && hasPin -> UnlockMethod.PIN
            hasPattern -> UnlockMethod.PATTERN
            else -> UnlockMethod.PIN
        }
        return SecuritySettingsState(
            isPinConfigured = hasPin,
            isPatternConfigured = hasPattern,
            unlockMethod = effectiveMethod,
            pinLength = prefs.getInt(KEY_PIN_LENGTH, 4).coerceIn(4, 6),
            hasBackupPassword = prefs.contains(KEY_BACKUP_PW_SEALED),
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true),
            faceRecognitionPreferred = prefs.getBoolean(KEY_FACE_PREFERRED, true),
            autoLockOnBackground = prefs.getBoolean(KEY_AUTO_LOCK_BG, true),
            autoLockTimeout = AutoLockTimeout.fromSeconds(prefs.getInt(KEY_AUTO_LOCK_TIMEOUT, 0)),
            screenshotProtectionEnabled = prefs.getBoolean(KEY_SCREENSHOT_PROTECT, true),
            trashRetentionDays = prefs.getInt(KEY_TRASH_RETENTION, 30),
            darkModeEnabled = prefs.getBoolean(KEY_DARK_MODE, true),
            accentPalette = AccentPalette.fromId(prefs.getString(KEY_ACCENT_PALETTE, null)),
            failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0),
            lockoutUntilMillis = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        )
    }

    fun savePin(pin: String, setAsActive: Boolean = true) {
        require(pin.length in 4..6 && pin.all { it.isDigit() }) { "El PIN debe tener entre 4 y 6 dígitos" }
        val result = VaultCryptoEngine.hashSecret(pin.toCharArray())
        val payload = "${result.iterations}:${result.saltHex}:${result.hashHex}"
        val sealed = cryptoEngine.sealBytes(payload.toByteArray(Charsets.UTF_8))
        prefs.edit {
            putString(KEY_PIN_SEALED, Base64.encodeToString(sealed, Base64.NO_WRAP))
            putInt(KEY_PIN_LENGTH, pin.length)
            if (setAsActive) putString(KEY_UNLOCK_METHOD, UnlockMethod.PIN.id)
            putInt(KEY_FAILED_ATTEMPTS, 0)
            putLong(KEY_LOCKOUT_UNTIL, 0L)
        }
    }

    fun verifyPin(pin: String): Boolean {
        val record = readSealedSecret(KEY_PIN_SEALED) ?: return false
        return VaultCryptoEngine.verifySecret(pin.toCharArray(), record.third, record.second, record.first)
    }

    fun savePattern(nodes: List<Int>, setAsActive: Boolean = true) {
        require(nodes.size >= MIN_PATTERN_NODES && nodes.all { it in 0..8 } && nodes.distinct().size == nodes.size) {
            "El patrón debe conectar al menos 4 puntos distintos"
        }
        val serialized = nodes.joinToString("-")
        val result = VaultCryptoEngine.hashSecret(serialized.toCharArray())
        val payload = "${result.iterations}:${result.saltHex}:${result.hashHex}"
        val sealed = cryptoEngine.sealBytes(payload.toByteArray(Charsets.UTF_8))
        prefs.edit {
            putString(KEY_PATTERN_SEALED, Base64.encodeToString(sealed, Base64.NO_WRAP))
            if (setAsActive) putString(KEY_UNLOCK_METHOD, UnlockMethod.PATTERN.id)
            putInt(KEY_FAILED_ATTEMPTS, 0)
            putLong(KEY_LOCKOUT_UNTIL, 0L)
        }
    }

    fun verifyPattern(nodes: List<Int>): Boolean {
        if (nodes.size < MIN_PATTERN_NODES) return false
        val record = readSealedSecret(KEY_PATTERN_SEALED) ?: return false
        val serialized = nodes.joinToString("-")
        return VaultCryptoEngine.verifySecret(serialized.toCharArray(), record.third, record.second, record.first)
    }

    fun setUnlockMethod(method: UnlockMethod) {
        prefs.edit { putString(KEY_UNLOCK_METHOD, method.id) }
    }

    fun saveBackupPassword(password: String) {
        require(password.length >= 6) { "La contraseña debe tener al menos 6 caracteres" }
        val result = VaultCryptoEngine.hashSecret(password.toCharArray())
        val payload = "${result.iterations}:${result.saltHex}:${result.hashHex}"
        val sealed = cryptoEngine.sealBytes(payload.toByteArray(Charsets.UTF_8))
        prefs.edit {
            putString(KEY_BACKUP_PW_SEALED, Base64.encodeToString(sealed, Base64.NO_WRAP))
        }
    }

    fun verifyBackupPassword(password: String): Boolean {
        val record = readSealedSecret(KEY_BACKUP_PW_SEALED) ?: return false
        return VaultCryptoEngine.verifySecret(password.toCharArray(), record.third, record.second, record.first)
    }

    fun recordFailedAttempt(): Pair<Int, Long> {
        val attempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
        val now = System.currentTimeMillis()
        val lockoutUntil = when {
            attempts >= 10 -> now + 15 * 60_000L // 15 min
            attempts >= 8 -> now + 5 * 60_000L   // 5 min
            attempts >= 5 -> now + 30_000L       // 30 seg
            else -> 0L
        }
        val finalLockout = maxOf(lockoutUntil, prefs.getLong(KEY_LOCKOUT_UNTIL, 0L))
        prefs.edit {
            putInt(KEY_FAILED_ATTEMPTS, attempts)
            putLong(KEY_LOCKOUT_UNTIL, finalLockout)
        }
        return attempts to finalLockout
    }

    fun resetFailedAttempts() {
        prefs.edit {
            putInt(KEY_FAILED_ATTEMPTS, 0)
            putLong(KEY_LOCKOUT_UNTIL, 0L)
        }
    }

    fun getRemainingLockoutMillis(): Long {
        val until = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        val remaining = until - System.currentTimeMillis()
        return if (remaining > 0L) remaining else 0L
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_BIOMETRIC_ENABLED, enabled) }
    }

    fun setFaceRecognitionPreferred(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_FACE_PREFERRED, enabled) }
    }

    fun setAutoLockOnBackground(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_LOCK_BG, enabled) }
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        prefs.edit { putInt(KEY_AUTO_LOCK_TIMEOUT, timeout.seconds) }
    }

    fun setScreenshotProtection(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SCREENSHOT_PROTECT, enabled) }
    }

    fun setTrashRetentionDays(days: Int) {
        prefs.edit { putInt(KEY_TRASH_RETENTION, days.coerceIn(7, 365)) }
    }

    fun setDarkModeEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_DARK_MODE, enabled) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        prefs.edit { putString(KEY_ACCENT_PALETTE, palette.id) }
    }

    fun markBackgroundedNow() {
        prefs.edit { putLong(KEY_LAST_BG_TIME, System.currentTimeMillis()) }
    }

    fun shouldAutoLockNow(): Boolean {
        val state = loadState()
        if (!state.isVaultConfigured || !state.autoLockOnBackground) return false
        val lastBg = prefs.getLong(KEY_LAST_BG_TIME, 0L)
        if (lastBg == 0L) return false
        val elapsedMs = System.currentTimeMillis() - lastBg
        return elapsedMs >= state.autoLockTimeout.seconds * 1000L
    }

    fun clearBackgroundedMarker() {
        prefs.edit { putLong(KEY_LAST_BG_TIME, 0L) }
    }

    fun isFoldersSeeded(): Boolean = prefs.getBoolean(KEY_SEEDED_FOLDERS, false)

    fun markFoldersSeeded() {
        prefs.edit { putBoolean(KEY_SEEDED_FOLDERS, true) }
    }

    private fun readSealedSecret(key: String): Triple<Int, String, String>? {
        val encoded = prefs.getString(key, null) ?: return null
        return try {
            val sealed = Base64.decode(encoded, Base64.NO_WRAP)
            val plain = String(cryptoEngine.openBytes(sealed), Charsets.UTF_8)
            val parts = plain.split(":")
            if (parts.size != 3) return null
            Triple(parts[0].toInt(), parts[1], parts[2])
        } catch (_: Exception) {
            null
        }
    }
}
