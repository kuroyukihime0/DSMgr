package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DiskDriveInfo(
    val id: String,
    val name: String,
    val model: String = "",
    val vendor: String = "",
    val serial: String = "",
    val diskType: String = "",
    val sizeBytes: Long = 0L,
    val temperature: Int? = null,
    val status: String = "unknown",
    val smartStatus: String = "unknown",
    val remainLifePercent: Int? = null,
    val badSectorCount: Int? = null,
    val exceedBadSectorThr: Boolean = false,
    val powerOnHours: Int? = null,
    val isSsd: Boolean = false,
)

@Serializable
data class SsdCacheInfo(
    val id: String,
    val status: String = "unknown",
    val raidType: String = "",
    val mode: String = "",
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
)

data class StorageOverviewSnapshot(
    val volumes: List<StorageVolumeInfo> = emptyList(),
    val pools: List<StoragePoolInfo> = emptyList(),
    val disks: List<DiskDriveInfo> = emptyList(),
    val ssdCaches: List<SsdCacheInfo> = emptyList(),
)
