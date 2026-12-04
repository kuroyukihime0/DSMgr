package com.iky.dsmgr.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PhotoSpace {
    PERSONAL,
    SHARED,
}

@Serializable
data class PhotoItem(
    val id: Long,
    val filename: String,
    val type: String,
    val fileSizeBytes: Long = 0L,
    val timeEpochSec: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val unitId: Long = id,
    val cacheKey: String = "",
    val space: PhotoSpace = PhotoSpace.PERSONAL,
) {
    val isVideo: Boolean
        get() = type.equals("video", ignoreCase = true) ||
            filename.endsWith(".mp4", ignoreCase = true) ||
            filename.endsWith(".mov", ignoreCase = true) ||
            filename.endsWith(".mkv", ignoreCase = true)
}

@Serializable
data class PhotoAlbum(
    val id: Long,
    val name: String,
    val itemCount: Int = 0,
    val shared: Boolean = false,
    val coverUnitId: Long? = null,
    val coverCacheKey: String = "",
)

@Serializable
data class PhotoFolder(
    val id: Long,
    val name: String,
    val parentId: Long = 0L,
    val shared: Boolean = false,
    val space: PhotoSpace = PhotoSpace.PERSONAL,
    val coverUnitId: Long? = null,
    val coverCacheKey: String = "",
)
