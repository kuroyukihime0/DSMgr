package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.PhotosApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoCategoryItem
import com.iky.dsmgr.core.model.PhotoDetailInfo
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoPage
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.model.PhotoSystemAlbumKind
import com.iky.dsmgr.core.model.PhotoTimelineMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class PhotoCoverRef(
    val unitId: Long,
    val cacheKey: String,
)

interface PhotosRepository {
    fun activeCacheNamespace(): String
    fun getCachedItems(space: PhotoSpace, albumId: Long?, folderId: Long?): List<PhotoItem>? = null
    fun getCachedItemsTotal(space: PhotoSpace, albumId: Long?, folderId: Long?): Int? = null
    fun getCachedFolders(space: PhotoSpace, parentId: Long?): List<PhotoFolder>? = null
    fun getCachedFoldersTotal(space: PhotoSpace, parentId: Long?): Int? = null
    fun getCachedAlbums(): List<PhotoAlbum>? = null
    fun clearSessionCache() {}

    suspend fun listItems(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        albumId: Long? = null,
        folderId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
    ): DsmResult<List<PhotoItem>>

    suspend fun listItemsPage(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        albumId: Long? = null,
        folderId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
        endTimeSec: Long? = null,
    ): DsmResult<PhotoPage<PhotoItem>> = when (val res = listItems(space, albumId, folderId, offset, limit)) {
        is DsmResult.Success -> DsmResult.Success(PhotoPage(res.data, null))
        is DsmResult.Failure -> res
    }

    suspend fun listAlbums(offset: Int = 0, limit: Int = 100): DsmResult<List<PhotoAlbum>>

    suspend fun listFolders(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        parentId: Long? = null,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<List<PhotoFolder>>

    suspend fun listFoldersPage(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        parentId: Long? = null,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<PhotoPage<PhotoFolder>> = when (val res = listFolders(space, parentId, offset, limit)) {
        is DsmResult.Success -> DsmResult.Success(PhotoPage(res.data, null))
        is DsmResult.Failure -> res
    }

    suspend fun resolveRootFolderId(space: PhotoSpace): Long? = null

    suspend fun listSystemAlbumItems(
        kind: PhotoSystemAlbumKind,
        categoryId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
        space: PhotoSpace = PhotoSpace.PERSONAL,
        memberItemIds: List<Long> = emptyList(),
    ): DsmResult<List<PhotoItem>> = DsmResult.Success(emptyList())

    suspend fun listSystemAlbumItemsPage(
        kind: PhotoSystemAlbumKind,
        categoryId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
        space: PhotoSpace = PhotoSpace.PERSONAL,
        memberItemIds: List<Long> = emptyList(),
    ): DsmResult<PhotoPage<PhotoItem>> = when (val res = listSystemAlbumItems(kind, categoryId, offset, limit, space, memberItemIds)) {
        is DsmResult.Success -> DsmResult.Success(PhotoPage(res.data, null))
        is DsmResult.Failure -> res
    }

    suspend fun listSystemCategories(
        kind: PhotoSystemAlbumKind,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<List<PhotoCategoryItem>> = DsmResult.Success(emptyList())

    suspend fun listSystemCategoriesPage(
        kind: PhotoSystemAlbumKind,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<PhotoPage<PhotoCategoryItem>> = when (val res = listSystemCategories(kind, offset, limit)) {
        is DsmResult.Success -> DsmResult.Success(PhotoPage(res.data, null))
        is DsmResult.Failure -> res
    }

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

    suspend fun fetchTypedThumbnailBytes(
        space: PhotoSpace,
        unitId: Long,
        cacheKey: String,
        size: String = "m",
        thumbnailType: String = "unit",
    ): DsmResult<ByteArray> = fetchThumbnailBytes(space, unitId, cacheKey, size)

    suspend fun fetchOriginalBytes(
        item: PhotoItem,
        onProgress: (loadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): DsmResult<ByteArray>

    suspend fun downloadOriginal(item: PhotoItem): DsmResult<String>

    suspend fun downloadVideoToCache(
        item: PhotoItem,
        onProgress: (loadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): DsmResult<String> = downloadOriginal(item)

    suspend fun getItemDetail(item: PhotoItem): DsmResult<PhotoDetailInfo> = DsmResult.Success(
        PhotoDetailInfo(
            id = item.id,
            filename = item.filename,
            type = item.type,
            space = item.space,
            fileSizeBytes = item.fileSizeBytes,
            timeEpochSec = item.timeEpochSec,
            width = item.width,
            height = item.height,
        ),
    )

    suspend fun deleteItem(item: PhotoItem): DsmResult<Unit> = DsmResult.Success(Unit)

    suspend fun createAlbum(name: String, itemIds: List<Long> = emptyList()): DsmResult<PhotoAlbum> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.Foto.Browse.NormalAlbum"))

    suspend fun addItemsToAlbum(albumId: Long, itemIds: List<Long>): DsmResult<Unit> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.Foto.Browse.NormalAlbum"))

    suspend fun searchItems(
        keyword: String,
        space: PhotoSpace = PhotoSpace.PERSONAL,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<List<PhotoItem>> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.Foto.Search.Search"))

    suspend fun uploadPhoto(
        space: PhotoSpace,
        fileName: String,
        bytes: ByteArray,
        folderId: Long? = null,
    ): DsmResult<Unit> = DsmResult.Failure(DsmError.ApiUnsupported("SYNO.Foto.Upload.Item"))

    fun getCachedTimelineMonths(space: PhotoSpace): List<PhotoTimelineMonth>? = null

    suspend fun listTimelineMonths(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        forceRefresh: Boolean = false,
    ): DsmResult<List<PhotoTimelineMonth>> = DsmResult.Success(emptyList())
}

class DefaultPhotosRepository(
    private val authRepository: AuthRepository,
) : PhotosRepository {

    private val folderCoverCache = MutableStateFlow<Map<String, PhotoCoverRef?>>(emptyMap())
    private val rootFolderIdCache = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val itemsCache = MutableStateFlow<Map<String, List<PhotoItem>>>(emptyMap())
    private val itemsTotalCache = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val foldersCache = MutableStateFlow<Map<String, List<PhotoFolder>>>(emptyMap())
    private val foldersTotalCache = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val albumsCache = MutableStateFlow<Map<String, List<PhotoAlbum>>>(emptyMap())
    private val timelineMonthsCache = MutableStateFlow<Map<String, List<PhotoTimelineMonth>>>(emptyMap())
    private val coverProbeSemaphore = Semaphore(4)

    init {
        authRepository.addSessionChangeListener { clearSessionCache() }
    }

    private fun currentSessionNamespace(): String? {
        val session = authRepository.activeSession.value ?: return null
        val profileId = session.profile.id
        if (profileId.isBlank()) return null
        return "${profileId}::${session.sid}"
    }

    override fun activeCacheNamespace(): String =
        authRepository.activeSession.value?.profile?.id?.takeIf { it.isNotBlank() } ?: "no_session"

    private fun itemsKey(ns: String, space: PhotoSpace, albumId: Long?, folderId: Long?): String =
        "${ns}_${space.name}_${albumId}_${folderId}"

    private fun foldersKey(ns: String, space: PhotoSpace, parentId: Long?): String =
        "${ns}_${space.name}_${parentId}"

    override fun getCachedItems(space: PhotoSpace, albumId: Long?, folderId: Long?): List<PhotoItem>? {
        val ns = currentSessionNamespace() ?: return null
        return itemsCache.value[itemsKey(ns, space, albumId, folderId)]
    }

    override fun getCachedItemsTotal(space: PhotoSpace, albumId: Long?, folderId: Long?): Int? {
        val ns = currentSessionNamespace() ?: return null
        return itemsTotalCache.value[itemsKey(ns, space, albumId, folderId)]
    }

    override fun getCachedFolders(space: PhotoSpace, parentId: Long?): List<PhotoFolder>? {
        val ns = currentSessionNamespace() ?: return null
        return foldersCache.value[foldersKey(ns, space, parentId)]
    }

    override fun getCachedFoldersTotal(space: PhotoSpace, parentId: Long?): Int? {
        val ns = currentSessionNamespace() ?: return null
        return foldersTotalCache.value[foldersKey(ns, space, parentId)]
    }

    override fun getCachedAlbums(): List<PhotoAlbum>? {
        val ns = currentSessionNamespace() ?: return null
        return albumsCache.value[ns]
    }

    override fun clearSessionCache() {
        folderCoverCache.value = emptyMap()
        rootFolderIdCache.value = emptyMap()
        itemsCache.value = emptyMap()
        itemsTotalCache.value = emptyMap()
        foldersCache.value = emptyMap()
        foldersTotalCache.value = emptyMap()
        albumsCache.value = emptyMap()
        timelineMonthsCache.value = emptyMap()
    }

    override suspend fun listItems(
        space: PhotoSpace,
        albumId: Long?,
        folderId: Long?,
        offset: Int,
        limit: Int,
    ): DsmResult<List<PhotoItem>> =
        authRepository.withActiveClient { PhotosApi(it).listItems(space, albumId, folderId, offset, limit) }

    override suspend fun listItemsPage(
        space: PhotoSpace,
        albumId: Long?,
        folderId: Long?,
        offset: Int,
        limit: Int,
        endTimeSec: Long?,
    ): DsmResult<PhotoPage<PhotoItem>> {
        val ns = currentSessionNamespace()
        val res = authRepository.withActiveClient {
            PhotosApi(it).listItemsPage(
                space = space,
                albumId = albumId,
                folderId = folderId,
                offset = offset,
                limit = limit,
                endTimeSec = endTimeSec,
            )
        }
        if (res is DsmResult.Success && offset == 0 && endTimeSec == null && ns != null && currentSessionNamespace() == ns) {
            val key = itemsKey(ns, space, albumId, folderId)
            itemsCache.update { prev -> putBounded(prev, key, res.data.items, MAX_LIST_CACHE_ENTRIES) }
            val total = res.data.totalCount
            if (total != null) {
                itemsTotalCache.update { prev -> putBounded(prev, key, total, MAX_LIST_CACHE_ENTRIES) }
            } else {
                itemsTotalCache.update { prev -> prev - key }
            }
        }
        return res
    }

    override suspend fun listAlbums(offset: Int, limit: Int): DsmResult<List<PhotoAlbum>> {
        val ns = currentSessionNamespace()
        val res = authRepository.withActiveClient { PhotosApi(it).listAlbums(offset, limit) }
        if (res is DsmResult.Success && offset == 0 && ns != null && currentSessionNamespace() == ns) {
            albumsCache.update { prev -> putBounded(prev, ns, res.data, MAX_ALBUMS_CACHE_ENTRIES) }
        }
        return res
    }

    override suspend fun listFolders(
        space: PhotoSpace,
        parentId: Long?,
        offset: Int,
        limit: Int,
    ): DsmResult<List<PhotoFolder>> =
        authRepository.withActiveClient { PhotosApi(it).listFolders(space, parentId, offset, limit) }

    override suspend fun listFoldersPage(
        space: PhotoSpace,
        parentId: Long?,
        offset: Int,
        limit: Int,
    ): DsmResult<PhotoPage<PhotoFolder>> {
        val ns = currentSessionNamespace()
        val res = authRepository.withActiveClient { PhotosApi(it).listFoldersPage(space, parentId, offset, limit) }
        if (res is DsmResult.Success && offset == 0 && ns != null && currentSessionNamespace() == ns) {
            val key = foldersKey(ns, space, parentId)
            foldersCache.update { prev -> putBounded(prev, key, res.data.items, MAX_LIST_CACHE_ENTRIES) }
            val total = res.data.totalCount
            if (total != null) {
                foldersTotalCache.update { prev -> putBounded(prev, key, total, MAX_LIST_CACHE_ENTRIES) }
            } else {
                foldersTotalCache.update { prev -> prev - key }
            }
        }
        return res
    }

    override suspend fun resolveRootFolderId(space: PhotoSpace): Long? {
        val ns = currentSessionNamespace() ?: return null
        val key = "${ns}_${space.name}"
        rootFolderIdCache.value[key]?.let { return it }
        val resolved = when (val res = authRepository.withActiveClient { DsmResult.Success(PhotosApi(it).resolveRootFolderId(space)) }) {
            is DsmResult.Success -> res.data
            is DsmResult.Failure -> null
        }
        if (resolved != null && currentSessionNamespace() == ns) {
            rootFolderIdCache.update { prev -> prev + (key to resolved) }
        }
        return resolved
    }

    override suspend fun listSystemAlbumItems(
        kind: PhotoSystemAlbumKind,
        categoryId: Long?,
        offset: Int,
        limit: Int,
        space: PhotoSpace,
        memberItemIds: List<Long>,
    ): DsmResult<List<PhotoItem>> =
        authRepository.withActiveClient { PhotosApi(it).listSystemAlbumItems(kind, categoryId, offset, limit, space, memberItemIds) }

    override suspend fun listSystemAlbumItemsPage(
        kind: PhotoSystemAlbumKind,
        categoryId: Long?,
        offset: Int,
        limit: Int,
        space: PhotoSpace,
        memberItemIds: List<Long>,
    ): DsmResult<PhotoPage<PhotoItem>> =
        authRepository.withActiveClient {
            PhotosApi(it).listSystemAlbumItemsPage(
                kind = kind,
                categoryId = categoryId,
                offset = offset,
                limit = limit,
                space = space,
                memberItemIds = memberItemIds,
            )
        }

    override suspend fun listSystemCategories(
        kind: PhotoSystemAlbumKind,
        offset: Int,
        limit: Int,
    ): DsmResult<List<PhotoCategoryItem>> =
        authRepository.withActiveClient { PhotosApi(it).listSystemCategories(kind, offset, limit) }

    override suspend fun listSystemCategoriesPage(
        kind: PhotoSystemAlbumKind,
        offset: Int,
        limit: Int,
    ): DsmResult<PhotoPage<PhotoCategoryItem>> =
        authRepository.withActiveClient { PhotosApi(it).listSystemCategoriesPage(kind, offset, limit) }

    override suspend fun resolveFolderCover(
        space: PhotoSpace,
        folderId: Long,
    ): PhotoCoverRef? {
        val ns = currentSessionNamespace() ?: return null
        val key = "${ns}_${space.name}_$folderId"
        val snapshot = folderCoverCache.value
        if (snapshot.containsKey(key)) {
            return snapshot[key]
        }
        // Query PhotosApi directly under a bounded semaphore so folder cover probes never starve page loads.
        val res = coverProbeSemaphore.withPermit {
            val freshSnapshot = folderCoverCache.value
            if (freshSnapshot.containsKey(key)) {
                return freshSnapshot[key]
            }
            authRepository.withActiveClient {
                PhotosApi(it).listItems(space = space, albumId = null, folderId = folderId, offset = 0, limit = 1)
            }
        }
        if (res !is DsmResult.Success) {
            // Do not cache transient network/auth errors so retries can succeed later.
            return null
        }
        val cover = res.data.firstOrNull()?.let { PhotoCoverRef(unitId = it.unitId, cacheKey = it.cacheKey) }
        if (currentSessionNamespace() == ns) {
            folderCoverCache.update { prev -> putBounded(prev, key, cover, MAX_COVER_CACHE_ENTRIES) }
        }
        return cover
    }

    override suspend fun fetchThumbnailBytes(
        space: PhotoSpace,
        unitId: Long,
        cacheKey: String,
        size: String,
    ): DsmResult<ByteArray> =
        fetchTypedThumbnailBytes(space, unitId, cacheKey, size, thumbnailType = "unit")

    override suspend fun fetchTypedThumbnailBytes(
        space: PhotoSpace,
        unitId: Long,
        cacheKey: String,
        size: String,
        thumbnailType: String,
    ): DsmResult<ByteArray> =
        authRepository.withActiveClient {
            PhotosApi(it).fetchThumbnailBytes(space, unitId, cacheKey, size, thumbnailType)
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
                val expectedTotal = item.fileSizeBytes
                var directBuffer: ByteArray? = if (expectedTotal in 1L..MAX_ORIGINAL_PREVIEW_BYTES) {
                    ByteArray(expectedTotal.toInt())
                } else {
                    null
                }
                val chunks = ArrayList<ByteArray>()
                var totalLoaded = 0L
                var lastReportedBytes = 0L
                var exceededLimit = false
                val res = try {
                    PhotosApi(client).downloadOriginalStream(
                        space = item.space,
                        unitId = item.unitId,
                        onChunk = { buffer, length ->
                            if (length > 0) {
                                val nextTotal = totalLoaded + length
                                if (nextTotal > MAX_ORIGINAL_PREVIEW_BYTES) {
                                    exceededLimit = true
                                    throw IllegalStateException("ORIGINAL_TOO_LARGE")
                                }
                                val direct = directBuffer
                                if (direct != null && nextTotal <= direct.size) {
                                    buffer.copyInto(direct, destinationOffset = totalLoaded.toInt(), startIndex = 0, endIndex = length)
                                } else {
                                    if (direct != null) {
                                        if (totalLoaded > 0L) {
                                            chunks.add(direct.copyOf(totalLoaded.toInt()))
                                        }
                                        directBuffer = null
                                    }
                                    chunks.add(buffer.copyOf(length))
                                }
                                totalLoaded = nextTotal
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
                    directBuffer = null
                    chunks.clear()
                    if (exceededLimit) {
                        return@withContext DsmResult.Failure(
                            DsmError.ServerError(-1, "原图体积超过 50 MB，请点击右上角「下载原图」保存后查看"),
                        )
                    }
                    return@withContext DsmResult.Failure(DsmError.Network(t.message ?: "Failed to load original photo", t))
                }
                if (exceededLimit) {
                    directBuffer = null
                    chunks.clear()
                    return@withContext DsmResult.Failure(
                        DsmError.ServerError(-1, "原图体积超过 50 MB，请点击右上角「下载原图」保存后查看"),
                    )
                }
                when (res) {
                    is DsmResult.Success -> {
                        val direct = directBuffer
                        val merged = if (direct != null) {
                            directBuffer = null
                            if (totalLoaded.toInt() == direct.size) direct else direct.copyOf(totalLoaded.toInt())
                        } else {
                            val out = ByteArray(totalLoaded.toInt())
                            var pos = 0
                            for (i in chunks.indices) {
                                val chunk = chunks[i]
                                chunk.copyInto(out, pos)
                                pos += chunk.size
                            }
                            chunks.clear()
                            out
                        }
                        onProgress(totalLoaded, if (expectedTotal > 0L) expectedTotal else totalLoaded)
                        DsmResult.Success(merged)
                    }
                    is DsmResult.Failure -> {
                        directBuffer = null
                        chunks.clear()
                        res
                    }
                }
            }
        }
    }

    override suspend fun downloadVideoToCache(
        item: PhotoItem,
        onProgress: (loadedBytes: Long, totalBytes: Long) -> Unit,
    ): DsmResult<String> {
        return authRepository.withActiveClient { client ->
            withContext(ioDispatcher) {
                var sink: DownloadedFileSink? = null
                val expectedTotal = item.fileSizeBytes.coerceAtLeast(0L)
                var loaded = 0L
                var lastReported = 0L
                val cacheName = "photo_${item.space.name.lowercase()}_${item.id}_${item.filename}"
                try {
                    val res = PhotosApi(client).downloadOriginalStream(
                        space = item.space,
                        unitId = item.unitId,
                        onChunk = { buffer, length ->
                            if (length > 0) {
                                val target = sink ?: openMediaPreviewCacheSink(cacheName).also { sink = it }
                                target.write(buffer, length)
                                loaded += length
                                val step = if (expectedTotal > 0L) (expectedTotal / 50L).coerceAtLeast(131_072L) else 262_144L
                                if (loaded - lastReported >= step) {
                                    lastReported = loaded
                                    onProgress(loaded, expectedTotal)
                                }
                            }
                        },
                    )
                    when (res) {
                        is DsmResult.Success -> {
                            val target = sink ?: openMediaPreviewCacheSink(cacheName).also { sink = it }
                            val cachedPath = target.commit()
                            sink = null
                            onProgress(loaded, if (expectedTotal > 0L) expectedTotal else loaded)
                            DsmResult.Success(cachedPath)
                        }
                        is DsmResult.Failure -> {
                            sink?.abort()
                            res
                        }
                    }
                } catch (t: Throwable) {
                    sink?.abort()
                    if (t is CancellationException) throw t
                    DsmResult.Failure(DsmError.Network(t.message ?: "Failed to cache video", t))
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

    override suspend fun getItemDetail(item: PhotoItem): DsmResult<PhotoDetailInfo> =
        authRepository.withActiveClient { PhotosApi(it).getItemDetail(item) }

    override suspend fun deleteItem(item: PhotoItem): DsmResult<Unit> {
        val res = authRepository.withActiveClient { PhotosApi(it).deleteItem(item) }
        if (res is DsmResult.Success) {
            val previousItems = itemsCache.getAndUpdate { prev ->
                prev.mapValues { (_, list) ->
                    list.filterNot { it.id == item.id && it.space == item.space }
                }
            }
            val removedKeys = previousItems.mapNotNullTo(mutableSetOf()) { (key, list) ->
                if (list.any { it.id == item.id && it.space == item.space }) key else null
            }
            val spaceToken = "_${item.space.name}_"
            itemsTotalCache.update { prev ->
                buildMap {
                    prev.forEach { (key, total) ->
                        when {
                            key in removedKeys -> put(key, (total - 1).coerceAtLeast(0))
                            key.contains(spaceToken) || !key.contains("_a-") -> {
                                // Invalidate totals for views in the same space or custom albums when
                                // deleting an item that may have lived on page 2+ (not in itemsCache).
                            }
                            else -> put(key, total)
                        }
                    }
                }
            }
            folderCoverCache.update { prev ->
                prev.filterValues { cover -> cover == null || cover.unitId != item.unitId }
            }
            albumsCache.value = emptyMap()
            timelineMonthsCache.update { prev -> prev.filterKeys { !it.endsWith("_${item.space.name}") } }
        }
        return res
    }

    override suspend fun createAlbum(name: String, itemIds: List<Long>): DsmResult<PhotoAlbum> {
        val res = authRepository.withActiveClient { PhotosApi(it).createAlbum(name, itemIds) }
        if (res is DsmResult.Success) {
            albumsCache.value = emptyMap()
        }
        return res
    }

    override suspend fun addItemsToAlbum(albumId: Long, itemIds: List<Long>): DsmResult<Unit> {
        val res = authRepository.withActiveClient { PhotosApi(it).addItemsToAlbum(albumId, itemIds) }
        if (res is DsmResult.Success) {
            albumsCache.value = emptyMap()
            itemsCache.update { prev -> prev.filterKeys { !it.contains("_${albumId}_") } }
            itemsTotalCache.update { prev -> prev.filterKeys { !it.contains("_${albumId}_") } }
        }
        return res
    }

    override suspend fun searchItems(
        keyword: String,
        space: PhotoSpace,
        offset: Int,
        limit: Int,
    ): DsmResult<List<PhotoItem>> =
        authRepository.withActiveClient { PhotosApi(it).searchItems(keyword, space, offset, limit) }

    override suspend fun uploadPhoto(
        space: PhotoSpace,
        fileName: String,
        bytes: ByteArray,
        folderId: Long?,
    ): DsmResult<Unit> {
        val targetFolderId = folderId ?: resolveRootFolderId(space)
        val res = authRepository.withActiveClient { PhotosApi(it).uploadPhoto(space, fileName, bytes, targetFolderId) }
        if (res is DsmResult.Success) {
            val spaceToken = "_${space.name}_"
            itemsCache.update { prev -> prev.filterKeys { !it.contains(spaceToken) } }
            itemsTotalCache.update { prev -> prev.filterKeys { !it.contains(spaceToken) } }
            folderCoverCache.update { prev -> prev.filterKeys { !it.contains(spaceToken) } }
            timelineMonthsCache.update { prev -> prev.filterKeys { !it.endsWith("_${space.name}") } }
        }
        return res
    }

    override fun getCachedTimelineMonths(space: PhotoSpace): List<PhotoTimelineMonth>? {
        val ns = currentSessionNamespace() ?: return null
        return timelineMonthsCache.value["${ns}_${space.name}"]
    }

    override suspend fun listTimelineMonths(
        space: PhotoSpace,
        forceRefresh: Boolean,
    ): DsmResult<List<PhotoTimelineMonth>> {
        val ns = currentSessionNamespace()
        val key = ns?.let { "${it}_${space.name}" }
        if (!forceRefresh && key != null) {
            timelineMonthsCache.value[key]?.let { return DsmResult.Success(it) }
        }
        val res = authRepository.withActiveClient { PhotosApi(it).listTimelineMonths(space) }
        if (res is DsmResult.Success && key != null && currentSessionNamespace() == ns) {
            timelineMonthsCache.update { prev -> putBounded(prev, key, res.data, MAX_ALBUMS_CACHE_ENTRIES) }
        }
        return res
    }

    companion object {
        private const val MAX_LIST_CACHE_ENTRIES = 24
        private const val MAX_ALBUMS_CACHE_ENTRIES = 8
        private const val MAX_COVER_CACHE_ENTRIES = 200
        private const val MAX_ORIGINAL_PREVIEW_BYTES = 50L * 1024L * 1024L

        private fun <V> putBounded(
            prev: Map<String, V>,
            key: String,
            value: V,
            maxSize: Int,
        ): Map<String, V> {
            val next = LinkedHashMap<String, V>(prev.size + 1)
            next.putAll(prev)
            next.remove(key)
            while (next.size >= maxSize) {
                val oldest = next.keys.firstOrNull() ?: break
                next.remove(oldest)
            }
            next[key] = value
            return next
        }
    }
}
