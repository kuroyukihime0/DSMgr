package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.PhotosApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class PhotoCoverRef(
    val unitId: Long,
    val cacheKey: String,
)

interface PhotosRepository {
    fun activeCacheNamespace(): String

    suspend fun listItems(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        albumId: Long? = null,
        folderId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
    ): DsmResult<List<PhotoItem>>

    suspend fun listAlbums(offset: Int = 0, limit: Int = 100): DsmResult<List<PhotoAlbum>>

    suspend fun listFolders(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        parentId: Long? = null,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<List<PhotoFolder>>

    suspend fun resolveFolderCover(
        space: PhotoSpace,
        folderId: Long,
    ): PhotoCoverRef?

    suspend fun fetchThumbnailBytes(
        space: PhotoSpace,
        unitId: Long,
        cacheKey: String,
        size: String = "m",
    ): DsmResult<ByteArray>

    suspend fun fetchOriginalBytes(
        item: PhotoItem,
        onProgress: (loadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): DsmResult<ByteArray>

    suspend fun downloadOriginal(item: PhotoItem): DsmResult<String>
}

class DefaultPhotosRepository(
    private val authRepository: AuthRepository,
) : PhotosRepository {

    private val coverCacheMutex = Mutex()
    private val folderCoverCache = LinkedHashMap<String, PhotoCoverRef?>()

    override fun activeCacheNamespace(): String =
        authRepository.activeSession.value?.profile?.id?.ifBlank { "default" } ?: "default"

    override suspend fun listItems(
        space: PhotoSpace,
        albumId: Long?,
        folderId: Long?,
        offset: Int,
        limit: Int,
    ): DsmResult<List<PhotoItem>> =
        authRepository.withActiveClient { PhotosApi(it).listItems(space, albumId, folderId, offset, limit) }

    override suspend fun listAlbums(offset: Int, limit: Int): DsmResult<List<PhotoAlbum>> =
        authRepository.withActiveClient { PhotosApi(it).listAlbums(offset, limit) }

    override suspend fun listFolders(
        space: PhotoSpace,
        parentId: Long?,
        offset: Int,
        limit: Int,
    ): DsmResult<List<PhotoFolder>> =
        authRepository.withActiveClient { PhotosApi(it).listFolders(space, parentId, offset, limit) }

    override suspend fun resolveFolderCover(
        space: PhotoSpace,
        folderId: Long,
    ): PhotoCoverRef? {
        val ns = activeCacheNamespace()
        val key = "${ns}_${space.name}_$folderId"
        coverCacheMutex.withLock {
            if (folderCoverCache.containsKey(key)) {
                return folderCoverCache[key]
            }
        }
        val res = listItems(space = space, folderId = folderId, offset = 0, limit = 1)
        if (res !is DsmResult.Success) {
            // Do not cache transient network/auth errors so retries can succeed later.
            return null
        }
        val cover = res.data.firstOrNull()?.let { PhotoCoverRef(unitId = it.unitId, cacheKey = it.cacheKey) }
        coverCacheMutex.withLock {
            if (folderCoverCache.size >= MAX_COVER_CACHE_ENTRIES) {
                val oldestKey = folderCoverCache.keys.firstOrNull()
                if (oldestKey != null) folderCoverCache.remove(oldestKey)
            }
            folderCoverCache[key] = cover
        }
        return cover
    }

    override suspend fun fetchThumbnailBytes(
        space: PhotoSpace,
        unitId: Long,
        cacheKey: String,
        size: String,
    ): DsmResult<ByteArray> =
        authRepository.withActiveClient {
            PhotosApi(it).fetchThumbnailBytes(space, unitId, cacheKey, size)
        }

    override suspend fun fetchOriginalBytes(
        item: PhotoItem,
        onProgress: (loadedBytes: Long, totalBytes: Long) -> Unit,
    ): DsmResult<ByteArray> {
        return authRepository.withActiveClient { client ->
            withContext(ioDispatcher) {
                val chunks = ArrayList<ByteArray>()
                var totalLoaded = 0L
                val expectedTotal = item.fileSizeBytes
                val res = PhotosApi(client).downloadOriginalStream(
                    space = item.space,
                    unitId = item.unitId,
                    onChunk = { buffer, length ->
                        if (length > 0) {
                            chunks.add(buffer.copyOf(length))
                            totalLoaded += length
                            onProgress(totalLoaded, expectedTotal)
                        }
                    },
                )
                when (res) {
                    is DsmResult.Success -> {
                        val merged = ByteArray(totalLoaded.toInt())
                        var pos = 0
                        for (chunk in chunks) {
                            chunk.copyInto(merged, pos)
                            pos += chunk.size
                        }
                        DsmResult.Success(merged)
                    }
                    is DsmResult.Failure -> res
                }
            }
        }
    }

    override suspend fun downloadOriginal(item: PhotoItem): DsmResult<String> {
        return authRepository.withActiveClient { client ->
            withContext(ioDispatcher) {
                var sink: DownloadedFileSink? = null
                try {
                    val res = PhotosApi(client).downloadOriginalStream(
                        space = item.space,
                        unitId = item.unitId,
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
        private const val MAX_COVER_CACHE_ENTRIES = 200
    }
}
