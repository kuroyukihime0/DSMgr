package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class InstalledPackage(
    val id: String,
    val name: String,
    val version: String,
    val status: String,
    val isRunning: Boolean,
    val description: String = "",
    val availableUpdateVersion: String? = null,
    val upgradeUrl: String? = null,
)
