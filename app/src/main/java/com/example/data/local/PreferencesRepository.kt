package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.pastelitoDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pastelito_prefs",
)

data class PastelitoPrefs(
    val selectedCurrencyCode: String = "USD",
    val enabledCurrencyCodes: Set<String> = setOf("USD"),
    val biometricEnabled: Boolean = false,
    val backupUri: String? = null,
    val backupFileName: String? = null,
    val lastSyncMillis: Long = 0L,
    val lastRatesFetchMillis: Long = 0L,
    val hasSeededDefaults: Boolean = false,
    val hasWrappedPassphrase: Boolean = false,
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val SELECTED_CURRENCY = stringPreferencesKey("selected_currency_code")
        val ENABLED_CURRENCIES = stringSetPreferencesKey("enabled_currency_codes")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val BACKUP_URI = stringPreferencesKey("backup_uri")
        val BACKUP_FILE_NAME = stringPreferencesKey("backup_file_name")
        val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
        val LAST_RATES_FETCH_MILLIS = longPreferencesKey("last_rates_fetch_millis")
        val HAS_SEEDED_DEFAULTS = booleanPreferencesKey("has_seeded_defaults")
        val WRAPPED_PASSPHRASE = stringPreferencesKey("wrapped_backup_passphrase")
    }

    val prefsFlow: Flow<PastelitoPrefs> = context.pastelitoDataStore.data.map { prefs ->
        val rawEnabled = prefs[Keys.ENABLED_CURRENCIES] ?: setOf("USD")
        val selected = prefs[Keys.SELECTED_CURRENCY] ?: "USD"
        PastelitoPrefs(
            selectedCurrencyCode = selected,
            enabledCurrencyCodes = rawEnabled + "USD",
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            backupUri = prefs[Keys.BACKUP_URI],
            backupFileName = prefs[Keys.BACKUP_FILE_NAME],
            lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS] ?: 0L,
            lastRatesFetchMillis = prefs[Keys.LAST_RATES_FETCH_MILLIS] ?: 0L,
            hasSeededDefaults = prefs[Keys.HAS_SEEDED_DEFAULTS] ?: false,
            hasWrappedPassphrase = !prefs[Keys.WRAPPED_PASSPHRASE].isNullOrEmpty(),
        )
    }

    suspend fun setSelectedCurrencyCode(code: String) {
        context.pastelitoDataStore.edit { it[Keys.SELECTED_CURRENCY] = code }
    }

    suspend fun enableCurrencyCode(code: String) {
        context.pastelitoDataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_CURRENCIES] ?: setOf("USD")
            prefs[Keys.ENABLED_CURRENCIES] = current + "USD" + code
        }
    }

    suspend fun disableCurrencyCode(code: String) {
        if (code == "USD") return
        context.pastelitoDataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_CURRENCIES] ?: setOf("USD")
            prefs[Keys.ENABLED_CURRENCIES] = (current - code) + "USD"
            if (prefs[Keys.SELECTED_CURRENCY] == code) {
                prefs[Keys.SELECTED_CURRENCY] = "USD"
            }
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.pastelitoDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setBackupFile(uri: String, displayName: String) {
        context.pastelitoDataStore.edit {
            it[Keys.BACKUP_URI] = uri
            it[Keys.BACKUP_FILE_NAME] = displayName
        }
    }

    suspend fun clearBackupFile() {
        context.pastelitoDataStore.edit {
            it.remove(Keys.BACKUP_URI)
            it.remove(Keys.BACKUP_FILE_NAME)
            it.remove(Keys.LAST_SYNC_MILLIS)
            it.remove(Keys.WRAPPED_PASSPHRASE)
        }
    }

    suspend fun setLastSyncMillis(millis: Long) {
        context.pastelitoDataStore.edit { it[Keys.LAST_SYNC_MILLIS] = millis }
    }

    suspend fun setLastRatesFetchMillis(millis: Long) {
        context.pastelitoDataStore.edit { it[Keys.LAST_RATES_FETCH_MILLIS] = millis }
    }

    suspend fun setHasSeededDefaults(seeded: Boolean) {
        context.pastelitoDataStore.edit { it[Keys.HAS_SEEDED_DEFAULTS] = seeded }
    }

    // Encrypts the user's backup passphrase with an Android Keystore AES-256-GCM key
    // so automatic background sync to the chosen SAF file works without storing plaintext secrets.
    suspend fun saveBackupPassphrase(passphrase: String) {
        val wrapped = wrapWithKeystore(passphrase)
        if (wrapped != null) {
            context.pastelitoDataStore.edit { it[Keys.WRAPPED_PASSPHRASE] = wrapped }
        }
    }

    suspend fun readBackupPassphrase(): String? {
        val wrapped = context.pastelitoDataStore.data.first()[Keys.WRAPPED_PASSPHRASE] ?: return null
        return unwrapWithKeystore(wrapped)
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun wrapWithKeystore(value: String): String? {
        return runCatching {
            val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + ciphertext.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun unwrapWithKeystore(encoded: String): String? {
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return null
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size <= 1 + ivLen) return null
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "pastelito_backup_wrap_key"
        private const val GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
