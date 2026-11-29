package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.securityDataStore by preferencesDataStore(name = "rawj_security_prefs")

class SecurityPreferences(private val context: Context) {
    private fun pinKey(uid: String) = stringPreferencesKey("pin_hash_$uid")
    private fun biometricLockKey(uid: String) = booleanPreferencesKey("biometric_lock_$uid")

    fun hasPinFlow(uid: String): Flow<Boolean> =
        context.securityDataStore.data.map { prefs -> !prefs[pinKey(uid)].isNullOrBlank() }

    fun isBiometricLockEnabledFlow(uid: String): Flow<Boolean> =
        context.securityDataStore.data.map { prefs -> prefs[biometricLockKey(uid)] == true }

    suspend fun setBiometricLockEnabled(uid: String, enabled: Boolean) {
        context.securityDataStore.edit { prefs ->
            prefs[biometricLockKey(uid)] = enabled
        }
    }

    suspend fun savePin(uid: String, pin: String) {
        val hash = sha256(pin)
        context.securityDataStore.edit { prefs ->
            prefs[pinKey(uid)] = hash
        }
    }

    suspend fun verifyPin(uid: String, candidatePin: String): Boolean {
        val prefs = context.securityDataStore.data.first()
        return prefs[pinKey(uid)] == sha256(candidatePin)
    }

    suspend fun clearPin(uid: String) {
        context.securityDataStore.edit { prefs ->
            prefs.remove(pinKey(uid))
        }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
