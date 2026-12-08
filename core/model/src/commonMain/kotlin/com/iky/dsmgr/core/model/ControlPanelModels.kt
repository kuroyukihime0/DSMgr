package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class ScheduledTask(
    val id: Int,
    val name: String,
    val owner: String = "",
    val type: String = "",
    val enabled: Boolean = false,
    val nextTriggerTime: String = "",
    val appName: String = "",
    val action: String = "",
)

@Serializable
data class SharedFolderInfo(
    val name: String,
    val volPath: String = "",
    val description: String = "",
    val enableRecycleBin: Boolean = false,
    val isEncrypted: Boolean = false,
)

@Serializable
data class DsmUserInfo(
    val name: String,
    val description: String = "",
    val email: String = "",
    val expired: String = "normal",
)

@Serializable
data class SshSettings(
    val enabled: Boolean = false,
    val port: Int = 22,
    val enableTelnet: Boolean = false,
)

@Serializable
data class DsmNotification(
    val id: String,
    val title: String,
    val message: String,
    val timeEpochSec: Long = 0L,
    val level: String = "info",
)
