package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DownloadTask(
    val id: String,
    val title: String,
    val type: String = "",
    val status: String = "",
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val downloadSpeedBytesPerSec: Long = 0L,
    val uploadSpeedBytesPerSec: Long = 0L,
    val destination: String = "",
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val isPaused: Boolean
        get() = status.equals("paused", ignoreCase = true)

    val isFinished: Boolean
        get() = status.equals("finished", ignoreCase = true) || status.equals("seeding", ignoreCase = true)

    val isDownloading: Boolean
        get() = status.equals("downloading", ignoreCase = true) || status.equals("waiting", ignoreCase = true)
}
