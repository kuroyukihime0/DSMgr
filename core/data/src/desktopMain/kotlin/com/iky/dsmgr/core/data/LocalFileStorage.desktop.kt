package com.iky.dsmgr.core.data

import java.io.File

actual fun saveDownloadedFile(fileName: String, bytes: ByteArray): String {
    val cleaned = fileName
        .replace(Regex("[/\\\\:*?\"<>|\\u0000-\\u001F]"), "_")
        .trim()
    val safeName = if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "download.bin" else cleaned
    val dir = File(File(System.getProperty("user.home"), "Downloads"), "DSMgr")
    if (!dir.exists() && !dir.mkdirs()) {
        error("Failed to create download directory: ${dir.absolutePath}")
    }
    val target = File(dir, safeName)
    target.writeBytes(bytes)
    return target.absolutePath
}
