package com.iky.dsmgr.feature.photos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import coil3.ImageLoader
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
import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoSpace
import okio.Buffer

data class PhotoThumbnailRequest(
    val space: PhotoSpace,
    val unitId: Long,
    val cacheKey: String,
    val size: String = "sm",
) {
    val stableKey: String
        get() = "syno_photo_${space.name}_${unitId}_${size}_$cacheKey"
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

    override suspend fun fetch(): FetchResult? {
        val cache = diskCache.value
        val diskKey = data.stableKey

        if (options.diskCachePolicy.readEnabled && cache != null) {
            val snapshot = cache.openSnapshot(diskKey)
            if (snapshot != null) {
                return SourceFetchResult(
                    source = ImageSource(
                        file = snapshot.data,
                        fileSystem = options.fileSystem,
                        diskCacheKey = diskKey,
                        closeable = snapshot,
                    ),
                    mimeType = null,
                    dataSource = DataSource.DISK,
                )
            }
        }

        val primary = photosRepository.fetchThumbnailBytes(
            space = data.space,
            unitId = data.unitId,
            cacheKey = data.cacheKey,
            size = data.size,
        )
        val resolved = if (primary is DsmResult.Success && primary.data.isNotEmpty()) {
            primary
        } else if (data.size == "xl") {
            photosRepository.fetchThumbnailBytes(
                space = data.space,
                unitId = data.unitId,
                cacheKey = data.cacheKey,
                size = "m",
            )
        } else {
            primary
        }

        val bytes = (resolved as? DsmResult.Success)?.data ?: return null
        if (bytes.isEmpty()) return null

        if (options.diskCachePolicy.writeEnabled && cache != null) {
            val editor = cache.openEditor(diskKey)
            if (editor != null) {
                var committed = false
                try {
                    options.fileSystem.write(editor.data) {
                        write(bytes)
                    }
                    val snapshot = editor.commitAndOpenSnapshot()
                    if (snapshot != null) {
                        committed = true
                        return SourceFetchResult(
                            source = ImageSource(
                                file = snapshot.data,
                                fileSystem = options.fileSystem,
                                diskCacheKey = diskKey,
                                closeable = snapshot,
                            ),
                            mimeType = null,
                            dataSource = DataSource.NETWORK,
                        )
                    }
                } catch (_: Throwable) {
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

@Composable
internal fun rememberPhotosImageLoader(
    photosRepository: PhotosRepository,
): ImageLoader {
    val platformContext = LocalPlatformContext.current
    return remember(platformContext, photosRepository) {
        ImageLoader.Builder(platformContext)
            .crossfade(true)
            .components {
                add(PhotoThumbnailKeyer())
                add(SynologyPhotoFetcher.Factory(photosRepository))
            }
            .build()
    }
}
