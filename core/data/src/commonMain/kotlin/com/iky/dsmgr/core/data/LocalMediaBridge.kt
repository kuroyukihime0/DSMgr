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
 * Maximum single file size accepted for in-memory upload via the local file picker (64 MB).
 */
const val MAX_PICKED_UPLOAD_BYTES: Long = 64L * 1024L * 1024L

/**
 * Maximum cumulative bytes accepted across a single multi-file pick batch (128 MB) to prevent OOM.
 */
const val MAX_BATCH_PICKED_UPLOAD_BYTES: Long = 128L * 1024L * 1024L

/**
 * Opens a native OS file picker so the user can choose a local file to upload to NAS.
 * Returns null if cancelled or unavailable.
 */
expect suspend fun pickLocalFileForUpload(): PickedLocalFile?

/**
 * Opens a native OS multi-file picker so the user can choose multiple local files to upload to NAS.
 * Returns an empty list if cancelled or unavailable.
 */
expect suspend fun pickLocalFilesForUpload(): List<PickedLocalFile>

/**
 * Opens a cached local media file (such as a video) in the platform's native player.
 */
expect suspend fun openLocalMediaWithSystemPlayer(filePath: String, mimeType: String): Boolean

/**
 * Opens or presents the native OS share/open sheet for a downloaded local file
 * (on iOS this lets users save photos/videos directly to Camera Roll or AirDrop/share).
 */
expect suspend fun shareOrOpenLocalFile(filePath: String): Boolean

/**
 * Opens a writable sink inside the app's cache directory (`media_preview/`) so cached previews
 * are automatically cleaned up when the user clears local cache in Settings.
 */
expect fun openMediaPreviewCacheSink(fileName: String): DownloadedFileSink
