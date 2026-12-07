package com.iky.dsmgr.core.security

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private class DesktopAesKeyValueStore : KeyValueStore {
    private val dir = File(System.getProperty("user.home"), ".dsmgr").apply {
        if (!exists()) mkdirs()
        setReadable(false, false)
        setWritable(false, false)
        setExecutable(false, false)
        setReadable(true, true)
        setWritable(true, true)
        setExecutable(true, true)
    }
    private val keyFile = File(dir, "vault.key")
    private val dataFile = File(dir, "vault.dat")
    private val json = Json { ignoreUnknownKeys = true }
    private val mapSerializer = MapSerializer(String.serializer(), String.serializer())
    private val lock = Any()

    override fun getString(key: String): String? = synchronized(lock) {
        readMapOrNull()?.get(key)
    }

    override fun putString(key: String, value: String) = synchronized(lock) {
        val current = readMapOrNull()?.toMutableMap() ?: run {
            if (dataFile.exists()) {
                runCatching {
                    val backup = File(dir, "vault.dat.corrupt.bak")
                    dataFile.copyTo(backup, overwrite = true)
                    restrictFilePermissions(backup)
                }
            }
            mutableMapOf()
        }
        current[key] = value
        writeMap(current)
    }

    override fun remove(key: String) = synchronized(lock) {
        val current = readMapOrNull()?.toMutableMap() ?: return@synchronized
        if (current.remove(key) != null) {
            writeMap(current)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        if (keyFile.exists()) {
            val existing = runCatching {
                val raw = Base64.getDecoder().decode(keyFile.readText().trim())
                if (raw.size == 16 || raw.size == 24 || raw.size == 32) {
                    SecretKeySpec(raw, "AES")
                } else {
                    null
                }
            }.getOrNull()
            if (existing != null) return existing
        }
        return regenerateKey()
    }

    private fun regenerateKey(): SecretKey {
        val keyGen = KeyGenerator.getInstance("AES").apply { init(256, SecureRandom()) }
        val key = keyGen.generateKey()
        writeTextAtomically(keyFile, Base64.getEncoder().encodeToString(key.encoded))
        return key
    }

    private fun readMapOrNull(): Map<String, String>? {
        if (!dataFile.exists()) return emptyMap()
        return runCatching {
            val combined = Base64.getDecoder().decode(dataFile.readText().trim())
            val iv = combined.copyOfRange(0, 12)
            val cipherBytes = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            json.decodeFromString(mapSerializer, plain)
        }.getOrNull()
    }

    private fun writeMap(map: Map<String, String>) {
        val plain = json.encodeToString(mapSerializer, map).toByteArray(Charsets.UTF_8)
        fun encryptWith(key: SecretKey): String {
            val iv = ByteArray(12).apply { SecureRandom().nextBytes(this) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val cipherBytes = cipher.doFinal(plain)
            val combined = ByteArray(iv.size + cipherBytes.size)
            iv.copyInto(combined, destinationOffset = 0)
            cipherBytes.copyInto(combined, destinationOffset = iv.size)
            return Base64.getEncoder().encodeToString(combined)
        }
        val encoded = runCatching { encryptWith(getOrCreateKey()) }.getOrElse {
            encryptWith(regenerateKey())
        }
        writeTextAtomically(dataFile, encoded)
    }

    private fun writeTextAtomically(target: File, content: String) {
        val tmpFile = File(target.parentFile, "${target.name}.tmp")
        if (!tmpFile.exists()) {
            tmpFile.createNewFile()
        }
        restrictFilePermissions(tmpFile)
        tmpFile.writeText(content)
        try {
            Files.move(
                tmpFile.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                tmpFile.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        restrictFilePermissions(target)
    }

    private fun restrictFilePermissions(file: File) {
        file.setReadable(false, false)
        file.setWritable(false, false)
        file.setReadable(true, true)
        file.setWritable(true, true)
    }
}

private val sharedDesktopStore: KeyValueStore by lazy { DesktopAesKeyValueStore() }

actual fun createSecureKeyValueStore(): KeyValueStore = sharedDesktopStore
