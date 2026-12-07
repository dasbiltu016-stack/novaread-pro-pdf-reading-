package com.example.security

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.securityDataStore: DataStore<Preferences> by preferencesDataStore(name = "novaread_security")

data class SecuritySettings(
    val hasPin: Boolean = false,
    val isAppLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val lockedShelves: Set<String> = emptySet()
)

class SecurityRepository(private val context: Context) {

    private object Keys {
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val LOCKED_SHELVES = stringSetPreferencesKey("locked_shelves")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_HASH = stringPreferencesKey("pin_hash")
    }

    val securitySettingsFlow: Flow<SecuritySettings> = context.securityDataStore.data.map { prefs ->
        SecuritySettings(
            hasPin = !prefs[Keys.PIN_HASH].isNullOrBlank(),
            isAppLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            lockedShelves = prefs[Keys.LOCKED_SHELVES] ?: emptySet()
        )
    }

    // Session-level unlock flags (reset on cold launch)
    private val _isAppUnlockedThisSession = MutableStateFlow(false)
    val isAppUnlockedThisSession: StateFlow<Boolean> = _isAppUnlockedThisSession.asStateFlow()

    private val _unlockedShelvesThisSession = MutableStateFlow<Set<String>>(emptySet())
    val unlockedShelvesThisSession: StateFlow<Set<String>> = _unlockedShelvesThisSession.asStateFlow()

    suspend fun setPin(rawPin: String) {
        require(rawPin.length in 4..6 && rawPin.all { it.isDigit() }) {
            "PIN must be 4 to 6 digits"
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = hashPin(rawPin, salt)
        context.securityDataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = saltB64
            prefs[Keys.PIN_HASH] = hashB64
        }
        _isAppUnlockedThisSession.value = true
    }

    suspend fun verifyPin(rawPin: String): Boolean {
        val prefs = context.securityDataStore.data.first()
        val saltB64 = prefs[Keys.PIN_SALT] ?: return false
        val expectedHashB64 = prefs[Keys.PIN_HASH] ?: return false
        val salt = runCatching { Base64.decode(saltB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val actualHash = hashPinBytes(rawPin, salt)
        val expectedHash = runCatching { Base64.decode(expectedHashB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        return MessageDigest.isEqual(actualHash, expectedHash)
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_ENABLED] = enabled
        }
        if (enabled) {
            // Keep current session unlocked while user is inside Settings configuring it
            _isAppUnlockedThisSession.value = true
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun toggleShelfLocked(shelfName: String) {
        context.securityDataStore.edit { prefs ->
            val current = prefs[Keys.LOCKED_SHELVES]?.toMutableSet() ?: mutableSetOf()
            if (shelfName in current) {
                current.remove(shelfName)
            } else {
                current.add(shelfName)
            }
            prefs[Keys.LOCKED_SHELVES] = current
        }
    }

    suspend fun removePinAndLocks() {
        context.securityDataStore.edit { prefs ->
            prefs.remove(Keys.PIN_SALT)
            prefs.remove(Keys.PIN_HASH)
            prefs[Keys.APP_LOCK_ENABLED] = false
            prefs[Keys.BIOMETRIC_ENABLED] = false
            prefs[Keys.LOCKED_SHELVES] = emptySet()
        }
        _isAppUnlockedThisSession.value = true
        _unlockedShelvesThisSession.value = emptySet()
    }

    fun markAppUnlocked() {
        _isAppUnlockedThisSession.value = true
    }

    fun lockAppNow() {
        _isAppUnlockedThisSession.value = false
    }

    fun unlockShelf(shelfName: String) {
        _unlockedShelvesThisSession.value = _unlockedShelvesThisSession.value + shelfName
    }

    fun lockAllShelvesNow() {
        _unlockedShelvesThisSession.value = emptySet()
    }

    companion object {
        fun hashPin(pin: String, salt: ByteArray): String {
            return Base64.encodeToString(hashPinBytes(pin, salt), Base64.NO_WRAP)
        }

        private fun hashPinBytes(pin: String, salt: ByteArray): ByteArray {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            digest.update(pin.toByteArray(Charsets.UTF_8))
            return digest.digest()
        }
    }
}
