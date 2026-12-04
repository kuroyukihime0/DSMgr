package com.iky.dsmgr.core.data

import kotlinx.coroutines.CoroutineDispatcher

interface DownloadedFileSink {
    fun write(buffer: ByteArray, length: Int)
    fun commit(): String
    fun abort()
}

expect val ioDispatcher: CoroutineDispatcher

expect fun openDownloadedFileSink(fileName: String): DownloadedFileSink

expect fun readPrivateDataFile(relativePath: String): String?

expect fun writePrivateDataFile(relativePath: String, content: String)

expect fun deletePrivateDataFile(relativePath: String)

expect fun resolvePrivateDataFilePath(relativePath: String): String

fun saveDownloadedFile(fileName: String, bytes: ByteArray): String {
    val sink = openDownloadedFileSink(fileName)
    return try {
        if (bytes.isNotEmpty()) {
            sink.write(bytes, bytes.size)
        }
        sink.commit()
    } catch (t: Throwable) {
        runCatching { sink.abort() }
        throw t
    }
}

internal fun sanitizeDownloadFileName(fileName: String): String {
    val cleaned = fileName
        .replace(Regex("[/\\\\:*?\"<>|\\u0000-\\u001F]"), "_")
        .trim()
    return if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "download.bin" else cleaned
}
