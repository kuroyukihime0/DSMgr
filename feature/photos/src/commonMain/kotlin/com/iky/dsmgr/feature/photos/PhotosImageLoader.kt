package com.iky.dsmgr.feature.photos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.request.crossfade
import com.iky.dsmgr.core.data.AppCacheManager
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoSpace
import kotlinx.coroutines.CancellationException
import okio.Buffer
import okio.Path

data class PhotoThumbnailRequest(
    val namespace: String,
    val space: PhotoSpace,
    val unitId: Long,
    val cacheKey: String,
    val size: String = "sm",
    val thumbnailType: String = "unit",
) {
    val stableKey: String
        get() = "syno_photo_${namespace}_${space.name}_${thumbnailType}_${unitId}_${size}_$cacheKey"
}

private class PhotoThumbnailKeyer : Keyer<PhotoThumbnailRequest> {
    override fun key(data: PhotoThumbnailRequest, options: Options): String = data.stableKey
}

private class SynologyPhotoFetcher(
    private val data: PhotoThumbnailRequest,
    private val options: Options,
    private val photosRepository: PhotosRepository,
    private val diskCache: Lazy<DiskCache?>,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val cache = diskCache.value
        fun openDiskSnapshot(size: String): SourceFetchResult? {
            if (!options.diskCachePolicy.readEnabled || cache == null) return null
            val key = data.copy(size = size).stableKey
            val snapshot = cache.openSnapshot(key) ?: return null
            return SourceFetchResult(
                source = ImageSource(
                    file = snapshot.data,
                    fileSystem = cache.fileSystem,
                    diskCacheKey = key,
                    closeable = snapshot,
                ),
                mimeType = null,
                dataSource = DataSource.DISK,
            )
        }

        openDiskSnapshot(data.size)?.let { return it }

        val primary = photosRepository.fetchTypedThumbnailBytes(
            space = data.space,
            unitId = data.unitId,
            cacheKey = data.cacheKey,
            size = data.size,
            thumbnailType = data.thumbnailType,
        )

        var resolved: DsmResult<ByteArray> = primary
        var resolvedSize: String = data.size

        val shouldFallback = when (primary) {
            is DsmResult.Success -> primary.data.isEmpty()
            is DsmResult.Failure -> primary.error !is DsmError.Network && primary.error !is DsmError.SessionExpired
        }
        if (shouldFallback) {
            val fallbackSizes = when (data.size) {
                "xl" -> listOf("m", "sm")
                "m" -> listOf("sm")
                else -> emptyList()
            }
            for (fallbackSize in fallbackSizes) {
                openDiskSnapshot(fallbackSize)?.let { return it }
                val candidate = photosRepository.fetchTypedThumbnailBytes(
                    space = data.space,
                    unitId = data.unitId,
                    cacheKey = data.cacheKey,
                    size = fallbackSize,
                    thumbnailType = data.thumbnailType,
                )
                if (candidate is DsmResult.Success && candidate.data.isNotEmpty()) {
                    resolved = candidate
                    resolvedSize = fallbackSize
                    break
                }
                if (candidate is DsmResult.Failure &&
                    (candidate.error is DsmError.Network || candidate.error is DsmError.SessionExpired)
                ) {
                    resolved = candidate
                    break
                }
            }
        }

        val bytes = when (resolved) {
            is DsmResult.Success -> {
                if (resolved.data.isEmpty()) {
                    throw IllegalStateException("Empty thumbnail response for unit ${data.unitId}")
                }
                resolved.data
            }
            is DsmResult.Failure -> {
                throw IllegalStateException("Failed to fetch thumbnail (${data.unitId}): ${resolved.error}")
            }
        }

        val targetDiskKey = data.copy(size = resolvedSize).stableKey
        if (options.diskCachePolicy.writeEnabled && cache != null) {
            val editor = cache.openEditor(targetDiskKey)
            if (editor != null) {
                var committed = false
                try {
                    cache.fileSystem.write(editor.data) {
                        write(bytes)
                    }
                    val snapshot = editor.commitAndOpenSnapshot()
                    if (snapshot != null) {
                        committed = true
                        return SourceFetchResult(
                            source = ImageSource(
                                file = snapshot.data,
                                fileSystem = cache.fileSystem,
                                diskCacheKey = targetDiskKey,
                                closeable = snapshot,
                            ),
                            mimeType = null,
                            dataSource = DataSource.NETWORK,
                        )
                    }
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    // Fall back to in-memory buffer if disk write fails.
                } finally {
                    if (!committed) {
                        runCatching { editor.abort() }
                    }
                }
            }
        }

        return SourceFetchResult(
            source = ImageSource(
                source = Buffer().write(bytes),
                fileSystem = options.fileSystem,
            ),
            mimeType = null,
            dataSource = DataSource.NETWORK,
        )
    }

    class Factory(
        private val photosRepository: PhotosRepository,
    ) : Fetcher.Factory<PhotoThumbnailRequest> {
        override fun create(
            data: PhotoThumbnailRequest,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = SynologyPhotoFetcher(
            data = data,
            options = options,
            photosRepository = photosRepository,
            diskCache = lazy { imageLoader.diskCache },
        )
    }
}

internal expect fun photosDiskCacheDirectory(context: PlatformContext): Path

private object PhotosImageLoaderHolder {
    private const val MIN_DISK_CACHE_BYTES = 10L * 1024L * 1024L
    private const val MAX_DISK_CACHE_BYTES = 500L * 1024L * 1024L
    private const val DISK_CACHE_PERCENT = 0.02

    private var cachedRepo: PhotosRepository? = null
    private var cachedLoader: ImageLoader? = null

    fun getOrCreate(
        platformContext: PlatformContext,
        photosRepository: PhotosRepository,
    ): ImageLoader {
        val existing = cachedLoader
        if (existing != null && cachedRepo === photosRepository) {
            return existing
        }
        val created = ImageLoader.Builder(platformContext)
            .crossfade(true)
            .diskCache {
                DiskCache.Builder()
                    .directory(photosDiskCacheDirectory(platformContext))
                    .maxSizePercent(DISK_CACHE_PERCENT)
                    .minimumMaxSizeBytes(MIN_DISK_CACHE_BYTES)
                    .maximumMaxSizeBytes(MAX_DISK_CACHE_BYTES)
                    .build()
            }
            .components {
                add(PhotoThumbnailKeyer())
                add(SynologyPhotoFetcher.Factory(photosRepository))
            }
            .build()
        cachedRepo = photosRepository
        cachedLoader = created
        AppCacheManager.registerPhotosCacheClearHook {
            created.memoryCache?.clear()
            created.diskCache?.clear()
        }
        return created
    }
}

@Composable
internal fun rememberPhotosImageLoader(
    photosRepository: PhotosRepository,
): ImageLoader {
    val platformContext = LocalPlatformContext.current
    return remember(platformContext, photosRepository) {
        PhotosImageLoaderHolder.getOrCreate(platformContext, photosRepository)
    }
}
