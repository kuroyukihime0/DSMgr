package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AppThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("亮色"),
    DARK("暗色"),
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
