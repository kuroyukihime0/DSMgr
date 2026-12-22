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
    val projectId: String = "",
    val projectName: String = "",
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
    val createdEpochSec: Long = 0L,
    val digest: String = "",
    val remoteDigest: String = "",
    val dsmUpgradable: Boolean = false,
)

@Serializable
enum class ImageUpdateState {
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    SKIPPED_PINNED,
    CHECK_FAILED,
}

@Serializable
data class ImageUpdateInfo(
    val imageKey: String,
    val repository: String,
    val tag: String,
    val localImageId: String,
    val state: ImageUpdateState,
    val remoteDigest: String = "",
    val source: String = "",
    val errorMessage: String = "",
    val checkedAtEpochMs: Long = 0L,
)

data class DockerTaskProgress(
    val taskId: String,
    val finished: Boolean,
    val downloadedBytes: Long = 0L,
    val message: String = "",
)

enum class DockerUpdatePhase {
    PULLING_IMAGE,
    UPGRADING_NATIVE,
    REBUILDING_PROJECTS,
    RECREATING_CONTAINERS,
    PRUNING_IMAGES,
    COMPLETED,
}

data class DockerUpdateProgress(
    val phase: DockerUpdatePhase,
    val detail: String = "",
    val downloadedBytes: Long = 0L,
    val currentStep: Int = 0,
    val totalSteps: Int = 0,
)

@Serializable
data class DockerPortBinding(
    val hostPort: Int = 0,
    val containerPort: Int,
    val protocol: String = "tcp",
)

@Serializable
data class DockerVolumeBinding(
    val hostPath: String,
    val mountPoint: String,
    val mode: String = "rw",
)

@Serializable
data class DockerEnvVariable(
    val key: String,
    val value: String,
)

@Serializable
data class CreateContainerRequest(
    val name: String,
    val image: String,
    val networkMode: String = "bridge",
    val ports: List<DockerPortBinding> = emptyList(),
    val volumes: List<DockerVolumeBinding> = emptyList(),
    val envVars: List<DockerEnvVariable> = emptyList(),
    val enableRestartPolicy: Boolean = true,
    val isPrivileged: Boolean = false,
    val cpuPriority: Int = 50,
    val memoryLimitBytes: Long = 0L,
    val command: String = "",
    val startImmediately: Boolean = true,
)
