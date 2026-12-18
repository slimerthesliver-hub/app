package com.one.app.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.one.app.domain.auth.AuthSession
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface AuthSessionStorage {
    fun load(): AuthSession?
    fun save(session: AuthSession)
    fun clear()
}

/**
 * Armazena a sessão autenticada criptografada via Android Keystore (AES-256-GCM)
 * em SharedPreferences privado, sem bibliotecas externas depreciadas.
 */
class KeystoreSessionStorage(
    context: Context,
) : AuthSessionStorage {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    override fun load(): AuthSession? {
        val raw = prefs.getString(KEY_ENCRYPTED_SESSION, null) ?: return null
        return runCatching {
            val parts = raw.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = String(cipher.doFinal(cipherText), Charsets.UTF_8)
            json.decodeFromString<StoredAuthSession>(plain).toDomain()
        }.getOrElse {
            clear()
            null
        }
    }

    override fun save(session: AuthSession) {
        val plainBytes = json.encodeToString(session.toStored()).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val encrypted = Base64.encodeToString(cipher.doFinal(plainBytes), Base64.NO_WRAP)
        prefs.edit().putString(KEY_ENCRYPTED_SESSION, "$iv:$encrypted").apply()
    }

    override fun clear() {
        prefs.edit().remove(KEY_ENCRYPTED_SESSION).apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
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

    @Serializable
    private data class StoredAuthSession(
        val userId: String,
        val email: String,
        val accessToken: String,
        val refreshToken: String,
        val expiresAtEpochSeconds: Long,
    )

    private fun AuthSession.toStored() = StoredAuthSession(
        userId = userId,
        email = email,
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresAtEpochSeconds = expiresAtEpochSeconds,
    )

    private fun StoredAuthSession.toDomain() = AuthSession(
        userId = userId,
        email = email,
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresAtEpochSeconds = expiresAtEpochSeconds,
    )

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "one_app_auth_session_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "one_secure_auth_prefs"
        private const val KEY_ENCRYPTED_SESSION = "encrypted_session"
    }
}
