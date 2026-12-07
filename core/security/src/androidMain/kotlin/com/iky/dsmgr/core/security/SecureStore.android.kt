package com.iky.dsmgr.core.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object AndroidSecurityContext {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun requireContext(): Context =
        appContext ?: error("AndroidSecurityContext.init(context) must be called in MainActivity.onCreate")
}

private class AndroidKeystoreKeyValueStore(
    private val prefs: SharedPreferences,
) : KeyValueStore {

    private val keyLock = Any()

    override fun getString(key: String): String? = synchronized(keyLock) {
        val encoded = prefs.getString(key, null) ?: return null
        runCatching { decrypt(encoded) }.getOrNull()
    }

    override fun putString(key: String, value: String) = synchronized(keyLock) {
        val encrypted = try {
            encrypt(value)
        } catch (_: KeyPermanentlyInvalidatedException) {
            resetKeyAndClearPrefs()
            encrypt(value)
        }
        prefs.edit().putString(key, encrypted).apply()
    }

    override fun remove(key: String) = synchronized(keyLock) {
        prefs.edit().remove(key).apply()
    }

    private fun getOrCreateKey(): SecretKey = synchronized(keyLock) {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = runCatching { keyStore.getKey(KEY_ALIAS, null) as? SecretKey }.getOrNull()
        if (existing != null) return existing
        generateKey()
    }

    private fun generateKey(): SecretKey {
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

    private fun resetKeyAndClearPrefs() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        }
        prefs.edit().clear().apply()
        generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        iv.copyInto(combined, destinationOffset = 1)
        cipherBytes.copyInto(combined, destinationOffset = 1 + iv.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLen = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "com.iky.dsmgr.secure_store_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

@Volatile
private var cachedAndroidStore: KeyValueStore? = null
private val androidStoreInitLock = Any()

actual fun createSecureKeyValueStore(): KeyValueStore {
    cachedAndroidStore?.let { return it }
    return synchronized(androidStoreInitLock) {
        cachedAndroidStore ?: run {
            val prefs = AndroidSecurityContext.requireContext()
                .getSharedPreferences("dsmgr_secure_store", Context.MODE_PRIVATE)
            AndroidKeystoreKeyValueStore(prefs).also { cachedAndroidStore = it }
        }
    }
}
