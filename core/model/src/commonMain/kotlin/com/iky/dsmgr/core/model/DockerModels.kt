package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DockerContainer(
    val name: String,
    val image: String,
    val status: String,
    val isRunning: Boolean,
    val cpuPercent: Double = 0.0,
    val memoryBytes: Long = 0L,
    val memoryPercent: Double = 0.0,
)

@Serializable
data class DockerLogEntry(
    val timestamp: String,
    val stream: String,
    val message: String,
)
