
package com.bapa.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class DatabaseKeyManager(context: Context) {

    private val appContext = context.applicationContext

    private val preferences = appContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    /**
     * Returns the SQLCipher passphrase.
     *
     * Creates a new random passphrase on first use.
     * On subsequent calls, decrypts the existing passphrase.
     */
    @Synchronized
    fun getOrCreatePassphrase(): ByteArray {
        val encryptedValue = preferences.getString(
            ENCRYPTED_PASSPHRASE_KEY,
            null
        )

        val keyStore = getKeyStore()
        val keyExists = keyStore.containsAlias(KEY_ALIAS)

        if (encryptedValue != null) {
            check(keyExists) {
                "Database encryption key is missing. " +
                    "Database recovery may be required."
            }

            return decryptPassphrase(
                encryptedValue,
                keyStore
            )
        }

        check(!keyExists) {
            "Encryption key exists but its encrypted passphrase " +
                "is missing. Refusing to generate a replacement."
        }

        return createAndStorePassphrase()
    }

    private fun createAndStorePassphrase(): ByteArray {
        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )

        val keySpec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or
                KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(
                KeyProperties.ENCRYPTION_PADDING_NONE
            )
            .setRandomizedEncryptionRequired(true)
            .build()

        keyGenerator.init(keySpec)

        val secretKey = keyGenerator.generateKey()

        val passphrase = ByteArray(PASSPHRASE_LENGTH)
        SecureRandom().nextBytes(passphrase)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)

        val encryptedBytes = cipher.doFinal(passphrase)
        val initializationVector = cipher.iv

        val combined = initializationVector + encryptedBytes

        val encoded = Base64.encodeToString(
            combined,
            Base64.NO_WRAP
        )

        val saved = preferences.edit()
            .putString(ENCRYPTED_PASSPHRASE_KEY, encoded)
            .commit()

        if (!saved) {
            getKeyStore().deleteEntry(KEY_ALIAS)

            throw IllegalStateException(
                "Could not securely save the database passphrase."
            )
        }

        return passphrase
    }

    private fun decryptPassphrase(
        encodedValue: String,
        keyStore: KeyStore
    ): ByteArray {

        val combined = Base64.decode(
            encodedValue,
            Base64.NO_WRAP
        )

        check(combined.size > GCM_IV_LENGTH) {
            "Stored database encryption data is invalid."
        }

        val initializationVector = combined.copyOfRange(
            0,
            GCM_IV_LENGTH
        )

        val encryptedBytes = combined.copyOfRange(
            GCM_IV_LENGTH,
            combined.size
        )

        val secretKey = keyStore.getKey(
            KEY_ALIAS,
            null
        )

        val cipher = Cipher.getInstance(TRANSFORMATION)

        cipher.init(
            Cipher.DECRYPT_MODE,
            secretKey,
            GCMParameterSpec(GCM_TAG_LENGTH, initializationVector)
        )

        return cipher.doFinal(encryptedBytes)
    }

    private fun getKeyStore(): KeyStore {
        return KeyStore.getInstance(ANDROID_KEYSTORE).apply {
            load(null)
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"

        const val KEY_ALIAS = "bapa_database_encryption_key"

        const val PREFERENCES_NAME = "bapa_secure_database_preferences"

        const val ENCRYPTED_PASSPHRASE_KEY = "encrypted_database_passphrase"

        const val TRANSFORMATION = "AES/GCM/NoPadding"

        const val PASSPHRASE_LENGTH = 32

        const val GCM_IV_LENGTH = 12

        const val GCM_TAG_LENGTH = 128
    }
}
