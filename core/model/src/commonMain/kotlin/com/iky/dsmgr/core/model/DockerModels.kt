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

@Serializable
data class DockerProject(
    val id: String,
    val name: String,
    val status: String,
    val path: String = "",
    val isRunning: Boolean = false,
    val content: String = "",
)

@Serializable
data class DockerImage(
    val id: String,
    val repository: String,
    val tags: List<String> = emptyList(),
    val sizeBytes: Long = 0L,
)
