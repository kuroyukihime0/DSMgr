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
)

data class StorageOverviewSnapshot(
    val volumes: List<StorageVolumeInfo> = emptyList(),
    val pools: List<StoragePoolInfo> = emptyList(),
    val disks: List<DiskDriveInfo> = emptyList(),
)
