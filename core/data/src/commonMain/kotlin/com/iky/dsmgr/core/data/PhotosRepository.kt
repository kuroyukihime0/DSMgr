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
    fun getCachedItems(space: PhotoSpace, albumId: Long?, folderId: Long?): List<PhotoItem>? = null
    fun getCachedFolders(space: PhotoSpace, parentId: Long?): List<PhotoFolder>? = null
    fun getCachedAlbums(): List<PhotoAlbum>? = null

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
    private val itemsCache = LinkedHashMap<String, List<PhotoItem>>()
    private val foldersCache = LinkedHashMap<String, List<PhotoFolder>>()
    private val albumsCache = LinkedHashMap<String, List<PhotoAlbum>>()

    override fun activeCacheNamespace(): String =
        authRepository.activeSession.value?.profile?.id?.ifBlank { "default" } ?: "default"

    private fun itemsKey(space: PhotoSpace, albumId: Long?, folderId: Long?): String =
        "${activeCacheNamespace()}_${space.name}_${albumId}_${folderId}"

    private fun foldersKey(space: PhotoSpace, parentId: Long?): String =
        "${activeCacheNamespace()}_${space.name}_${parentId}"

    override fun getCachedItems(space: PhotoSpace, albumId: Long?, folderId: Long?): List<PhotoItem>? =
        itemsCache[itemsKey(space, albumId, folderId)]

    override fun getCachedFolders(space: PhotoSpace, parentId: Long?): List<PhotoFolder>? =
        foldersCache[foldersKey(space, parentId)]

    override fun getCachedAlbums(): List<PhotoAlbum>? =
        albumsCache[activeCacheNamespace()]

    override suspend fun listItems(
        space: PhotoSpace,
        albumId: Long?,
        folderId: Long?,
        offset: Int,
        limit: Int,
    ): DsmResult<List<PhotoItem>> {
        val key = itemsKey(space, albumId, folderId)
        val res = authRepository.withActiveClient { PhotosApi(it).listItems(space, albumId, folderId, offset, limit) }
        if (res is DsmResult.Success && offset == 0) {
            if (itemsCache.size >= 24) {
                itemsCache.keys.firstOrNull()?.let { itemsCache.remove(it) }
            }
            itemsCache[key] = res.data
        }
        return res
    }

    override suspend fun listAlbums(offset: Int, limit: Int): DsmResult<List<PhotoAlbum>> {
        val ns = activeCacheNamespace()
        val res = authRepository.withActiveClient { PhotosApi(it).listAlbums(offset, limit) }
        if (res is DsmResult.Success && offset == 0) {
            albumsCache[ns] = res.data
        }
        return res
    }

    override suspend fun listFolders(
        space: PhotoSpace,
        parentId: Long?,
        offset: Int,
        limit: Int,
    ): DsmResult<List<PhotoFolder>> {
        val key = foldersKey(space, parentId)
        val res = authRepository.withActiveClient { PhotosApi(it).listFolders(space, parentId, offset, limit) }
        if (res is DsmResult.Success && offset == 0) {
            if (foldersCache.size >= 24) {
                foldersCache.keys.firstOrNull()?.let { foldersCache.remove(it) }
            }
            foldersCache[key] = res.data
        }
        return res
    }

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
        if (item.fileSizeBytes > MAX_ORIGINAL_PREVIEW_BYTES) {
            return DsmResult.Failure(
                DsmError.ServerError(
                    -1,
                    "原图体积超过 50 MB，请点击右上角「下载原图」保存后查看",
                ),
            )
        }
        return authRepository.withActiveClient { client ->
            withContext(ioDispatcher) {
                val chunks = ArrayList<ByteArray>()
                var totalLoaded = 0L
                var lastReportedBytes = 0L
                val expectedTotal = item.fileSizeBytes
                var exceededLimit = false
                val res = try {
                    PhotosApi(client).downloadOriginalStream(
                        space = item.space,
                        unitId = item.unitId,
                        onChunk = { buffer, length ->
                            if (length > 0) {
                                totalLoaded += length
                                if (totalLoaded > MAX_ORIGINAL_PREVIEW_BYTES) {
                                    exceededLimit = true
                                    throw IllegalStateException("ORIGINAL_TOO_LARGE")
                                }
                                chunks.add(buffer.copyOf(length))
                                val minStep = if (expectedTotal > 0L) (expectedTotal / 60L).coerceAtLeast(64L * 1024L) else 128L * 1024L
                                if (totalLoaded - lastReportedBytes >= minStep || (expectedTotal > 0L && totalLoaded >= expectedTotal)) {
                                    lastReportedBytes = totalLoaded
                                    onProgress(totalLoaded, expectedTotal)
                                }
                            }
                        },
                    )
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    if (exceededLimit) {
                        chunks.clear()
                        return@withContext DsmResult.Failure(
                            DsmError.ServerError(-1, "原图体积超过 50 MB，请点击右上角「下载原图」保存后查看"),
                        )
                    }
                    chunks.clear()
                    return@withContext DsmResult.Failure(DsmError.Network(t.message ?: "Failed to load original photo", t))
                }
                if (exceededLimit) {
                    chunks.clear()
                    return@withContext DsmResult.Failure(
                        DsmError.ServerError(-1, "原图体积超过 50 MB，请点击右上角「下载原图」保存后查看"),
                    )
                }
                when (res) {
                    is DsmResult.Success -> {
                        val merged = ByteArray(totalLoaded.toInt())
                        var pos = 0
                        for (chunk in chunks) {
                            chunk.copyInto(merged, pos)
                            pos += chunk.size
                        }
                        chunks.clear()
                        onProgress(totalLoaded, if (expectedTotal > 0L) expectedTotal else totalLoaded)
                        DsmResult.Success(merged)
                    }
                    is DsmResult.Failure -> {
                        chunks.clear()
                        res
                    }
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
        private const val MAX_ORIGINAL_PREVIEW_BYTES = 50L * 1024L * 1024L
    }
}
