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
