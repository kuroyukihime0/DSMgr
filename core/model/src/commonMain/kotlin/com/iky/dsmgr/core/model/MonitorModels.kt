package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class ProcessInfo(
    val pid: Int,
    val command: String,
    val status: String = "",
    val cpuPermille: Int = 0,
    val memoryKb: Long = 0L,
) {
    val cpuPercent: Double
        get() = cpuPermille / 10.0
}
