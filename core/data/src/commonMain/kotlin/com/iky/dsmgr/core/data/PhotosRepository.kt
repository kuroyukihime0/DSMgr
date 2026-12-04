package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.PhotosApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface PhotosRepository {
    suspend fun listItems(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        albumId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
    ): DsmResult<List<PhotoItem>>

    suspend fun listAlbums(offset: Int = 0, limit: Int = 100): DsmResult<List<PhotoAlbum>>

    suspend fun fetchThumbnailBytes(
        space: PhotoSpace,
        unitId: Long,
        cacheKey: String,
        size: String = "m",
    ): DsmResult<ByteArray>

    suspend fun downloadOriginal(item: PhotoItem): DsmResult<String>
}

class DefaultPhotosRepository(
    private val authRepository: AuthRepository,
) : PhotosRepository {

    private val cacheMutex = Mutex()
    private val thumbCache = LinkedHashMap<String, ByteArray>()

    override suspend fun listItems(
        space: PhotoSpace,
        albumId: Long?,
        offset: Int,
        limit: Int,
    ): DsmResult<List<PhotoItem>> =
        authRepository.withActiveClient { PhotosApi(it).listItems(space, albumId, offset, limit) }

    override suspend fun listAlbums(offset: Int, limit: Int): DsmResult<List<PhotoAlbum>> =
        authRepository.withActiveClient { PhotosApi(it).listAlbums(offset, limit) }

    override suspend fun fetchThumbnailBytes(
        space: PhotoSpace,
        unitId: Long,
        cacheKey: String,
        size: String,
    ): DsmResult<ByteArray> {
        val key = "${space.name}_${unitId}_${size}_$cacheKey"
        cacheMutex.withLock {
            thumbCache[key]?.let { cached ->
                return DsmResult.Success(cached)
            }
        }
        val result = authRepository.withActiveClient {
            PhotosApi(it).fetchThumbnailBytes(space, unitId, cacheKey, size)
        }
        if (result is DsmResult.Success && result.data.isNotEmpty() && size != "xl") {
            cacheMutex.withLock {
                if (thumbCache.size >= MAX_THUMB_CACHE_ENTRIES) {
                    val oldestKey = thumbCache.keys.firstOrNull()
                    if (oldestKey != null) thumbCache.remove(oldestKey)
                }
                thumbCache[key] = result.data
            }
        }
        return result
    }

    override suspend fun downloadOriginal(item: PhotoItem): DsmResult<String> {
        return authRepository.withActiveClient { client ->
            withContext(ioDispatcher) {
                var sink: DownloadedFileSink? = null
                try {
                    val res = PhotosApi(client).downloadOriginalStream(
                        space = item.space,
                        itemId = item.id,
                        onChunk = { buffer, length ->
                            val target = sink ?: openDownloadedFileSink(item.filename).also { sink = it }
                            target.write(buffer, length)
                        },
                    )
                    when (res) {
                        is DsmResult.Success -> {
                            val target = sink ?: openDownloadedFileSink(item.filename).also { sink = it }
                            val savedPath = target.commit()
                            sink = null
                            DsmResult.Success(savedPath)
                        }
                        is DsmResult.Failure -> {
                            sink?.abort()
                            res
                        }
                    }
                } catch (t: Throwable) {
                    sink?.abort()
                    if (t is CancellationException) throw t
                    DsmResult.Failure(DsmError.Network(t.message ?: "Failed to save photo", t))
                }
            }
        }
    }

    companion object {
        private const val MAX_THUMB_CACHE_ENTRIES = 80
    }
}
