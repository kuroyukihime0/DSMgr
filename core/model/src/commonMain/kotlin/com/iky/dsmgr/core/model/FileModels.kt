package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class FileSortBy(val apiValue: String) {
    NAME("name"),
    SIZE("size"),
    MTIME("mtime"),
}

@Serializable
enum class SortDirection(val apiValue: String) {
    ASC("asc"),
    DESC("desc"),
}

@Serializable
data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0,
    val modifiedEpochSeconds: Long = 0,
    val owner: String = "",
    val description: String = "",
)

@Serializable
data class SharedLink(
    val id: String,
    val name: String,
    val path: String,
    val url: String,
    val status: String = "valid",
    val expireDate: String = "",
    val hasPassword: Boolean = false,
)

enum class TextLineEnding(val token: String, val label: String) {
    LF("\n", "LF"),
    CRLF("\r\n", "CRLF"),
}

data class TextFileDocument(
    val path: String,
    val content: String,
    val lineEnding: TextLineEnding = TextLineEnding.LF,
    val hasUtf8Bom: Boolean = false,
    val originalSizeBytes: Int = 0,
) {
    fun toEncodedBytes(): ByteArray {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val restored = if (lineEnding == TextLineEnding.CRLF) normalized.replace("\n", "\r\n") else normalized
        val body = restored.encodeToByteArray()
        return if (hasUtf8Bom) {
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body
        } else {
            body
        }
    }

    companion object {
        const val DEFAULT_EDITABLE_TEXT_MAX_BYTES: Int = 2 * 1024 * 1024
        const val ERROR_FILE_TOO_LARGE: String = "FILE_TOO_LARGE"
        const val ERROR_BINARY_FILE: String = "BINARY_FILE_UNSUPPORTED"
        const val ERROR_UNSUPPORTED_ENCODING: String = "UNSUPPORTED_TEXT_ENCODING"
    }
}
