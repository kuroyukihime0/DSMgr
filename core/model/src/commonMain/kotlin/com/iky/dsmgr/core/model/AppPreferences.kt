package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AppThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("亮色"),
    DARK("暗色"),
}

@Serializable
enum class AppLanguage(val nativeLabel: String) {
    SYSTEM("System"),
    ZH_HANS("简体中文"),
    ZH_HANT("繁體中文"),
    EN("English"),
    ES("Español"),
    DE("Deutsch"),
}

fun resolveLanguageTagOrNull(rawTag: String?): AppLanguage? {
    val tag = rawTag?.trim()?.substringBefore('@')?.replace('_', '-')?.lowercase().orEmpty()
    if (tag.isEmpty()) return null
    val subtags = tag.split('-').filter { it.isNotEmpty() }
    val primary = subtags.firstOrNull().orEmpty()
    return when (primary) {
        "zh" -> when {
            "hans" in subtags -> AppLanguage.ZH_HANS
            "hant" in subtags -> AppLanguage.ZH_HANT
            "tw" in subtags || "hk" in subtags || "mo" in subtags -> AppLanguage.ZH_HANT
            else -> AppLanguage.ZH_HANS
        }
        "es" -> AppLanguage.ES
        "de" -> AppLanguage.DE
        "en" -> AppLanguage.EN
        else -> null
    }
}

fun resolveLanguageTag(rawTag: String?): AppLanguage =
    resolveLanguageTagOrNull(rawTag) ?: AppLanguage.EN

fun resolvePreferredLanguageTags(tags: List<String>): AppLanguage =
    tags.firstNotNullOfOrNull { resolveLanguageTagOrNull(it) } ?: AppLanguage.EN

enum class TransferDirection {
    DOWNLOAD,
    UPLOAD,
}

enum class TransferStatus {
    RUNNING,
    COMPLETED,
    FAILED,
}

data class TransferTask(
    val id: String,
    val fileName: String,
    val remotePath: String,
    val direction: TransferDirection,
    val status: TransferStatus,
    val sizeBytes: Long = 0L,
    val localPath: String? = null,
    val errorMessage: String? = null,
    val error: DsmError? = null,
)
