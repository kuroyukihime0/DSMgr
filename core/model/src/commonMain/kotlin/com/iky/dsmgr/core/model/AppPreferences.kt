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

fun resolveLanguageTag(rawTag: String?): AppLanguage {
    val tag = rawTag?.trim()?.replace('_', '-')?.lowercase().orEmpty()
    if (tag.isEmpty()) return AppLanguage.EN
    return when {
        tag.startsWith("zh") -> {
            if (
                tag.contains("hant") ||
                tag.contains("-tw") ||
                tag.contains("-hk") ||
                tag.contains("-mo")
            ) {
                AppLanguage.ZH_HANT
            } else {
                AppLanguage.ZH_HANS
            }
        }
        tag.startsWith("es") -> AppLanguage.ES
        tag.startsWith("de") -> AppLanguage.DE
        tag.startsWith("en") -> AppLanguage.EN
        else -> AppLanguage.EN
    }
}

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
)
