package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class VmmGuest(
    val id: String,
    val name: String,
    val status: String,
    val isRunning: Boolean,
    val vcpuCount: Int = 0,
    val vramMb: Long = 0L,
    val description: String = "",
)

@Serializable
data class SystemLogEntry(
    val level: String,
    val time: String,
    val user: String = "",
    val description: String = "",
    val logType: String = "",
)
