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

@Serializable
enum class PhotoSystemAlbumKind(val isCategoryList: Boolean) {
    RECENTLY_ADDED(false),
    FAVORITES(false),
    PEOPLE(true),
    CONCEPTS(true),
    SIMILAR(true),
    PLACES(true),
    TAGS(true),
    VIDEOS(false),
}

@Serializable
data class PhotoPage<T>(
    val items: List<T>,
    val totalCount: Int? = null,
)

@Serializable
data class PhotoTimelineMonth(
    val year: Int,
    val month: Int,
    val itemCount: Int,
    val cumulativeOffset: Int = 0,
) {
    val label: String
        get() = "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}"
}

@Serializable
data class PhotoCategoryItem(
    val id: Long,
    val name: String,
    val itemCount: Int = 0,
    val coverUnitId: Long? = null,
    val coverCacheKey: String = "",
    val coverThumbnailType: String = "unit",
    val kind: PhotoSystemAlbumKind,
    val space: PhotoSpace = PhotoSpace.PERSONAL,
    val memberItemIds: List<Long> = emptyList(),
)

@Serializable
data class PhotoDetailInfo(
    val id: Long,
    val filename: String,
    val filePath: String = "",
    val type: String,
    val space: PhotoSpace,
    val fileSizeBytes: Long = 0L,
    val timeEpochSec: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val unitId: Long = id,
    val cacheKey: String = "",
    val orientation: Int? = null,
    val description: String = "",
    val rating: Int = 0,
    val camera: String = "",
    val lens: String = "",
    val aperture: String = "",
    val exposureTime: String = "",
    val iso: String = "",
    val focalLength: String = "",
    val address: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val tags: List<String> = emptyList(),
    val durationMs: Long? = null,
    val videoCodec: String = "",
    val audioCodec: String = "",
)
