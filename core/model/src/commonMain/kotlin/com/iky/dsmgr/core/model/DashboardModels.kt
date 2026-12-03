package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class SystemUtilization(
    val cpuTotalPercent: Int = 0,
    val cpuUserPercent: Int = 0,
    val cpuSystemPercent: Int = 0,
    val memoryUsagePercent: Int = 0,
    val memoryTotalKb: Long = 0,
    val memoryUsedKb: Long = 0,
    val networkRxBytesPerSec: Long = 0,
    val networkTxBytesPerSec: Long = 0,
)

@Serializable
data class StorageVolumeInfo(
    val id: String,
    val displayName: String,
    val status: String,
    val fsType: String = "",
    val totalBytes: Long = 0,
    val usedBytes: Long = 0,
) {
    val usageFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

@Serializable
data class StoragePoolInfo(
    val id: String,
    val status: String,
    val raidType: String = "",
)

@Serializable
data class ConnectedUser(
    val username: String,
    val ipAddress: String,
    val protocol: String,
    val connectedAt: String = "",
)

data class DashboardSnapshot(
    val systemInfo: DsmSystemInfo? = null,
    val utilization: SystemUtilization? = null,
    val volumes: List<StorageVolumeInfo> = emptyList(),
    val pools: List<StoragePoolInfo> = emptyList(),
    val connections: List<ConnectedUser> = emptyList(),
)
