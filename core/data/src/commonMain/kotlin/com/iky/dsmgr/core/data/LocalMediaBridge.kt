package com.iky.dsmgr.core.data

data class PickedLocalFile(
    val name: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PickedLocalFile) return false
        return name == other.name && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * name.hashCode() + bytes.contentHashCode()
}

/**
 * Maximum file size accepted for in-memory upload via the local file picker (64 MB).
 */
const val MAX_PICKED_UPLOAD_BYTES: Long = 64L * 1024L * 1024L

/**
 * Opens a native OS file picker so the user can choose a local file to upload to NAS.
 * Returns null if cancelled or unavailable.
 */
expect suspend fun pickLocalFileForUpload(): PickedLocalFile?

/**
 * Opens a cached local media file (such as a video) in the platform's native player.
 */
expect suspend fun openLocalMediaWithSystemPlayer(filePath: String, mimeType: String): Boolean

/**
 * Opens a writable sink inside the app's cache directory (`media_preview/`) so cached previews
 * are automatically cleaned up when the user clears local cache in Settings.
 */
expect fun openMediaPreviewCacheSink(fileName: String): DownloadedFileSink
