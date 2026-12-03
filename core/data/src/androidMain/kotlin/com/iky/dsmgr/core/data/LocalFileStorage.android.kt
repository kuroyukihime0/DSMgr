package com.iky.dsmgr.core.data

import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.iky.dsmgr.core.security.AndroidSecurityContext
import java.io.File

actual fun saveDownloadedFile(fileName: String, bytes: ByteArray): String {
    val safeName = sanitizeFileName(fileName)
    val context = AndroidSecurityContext.requireContext()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/DSMgr"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Failed to create MediaStore entry for $safeName")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Failed to open output stream for $safeName")

            val completed = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(uri, completed, null, null)
            return "$relativePath/$safeName"
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    }

    val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    val dir = File(baseDir, "DSMgr")
    if (!dir.exists() && !dir.mkdirs()) {
        error("Failed to create download directory: ${dir.absolutePath}")
    }
    val target = File(dir, safeName)
    target.writeBytes(bytes)
    return target.absolutePath
}

private fun sanitizeFileName(fileName: String): String {
    val cleaned = fileName
        .replace(Regex("[/\\\\:*?\"<>|\\u0000-\\u001F]"), "_")
        .trim()
    return if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "download.bin" else cleaned
}
