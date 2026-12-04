package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.FileStationApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection

interface FileStationRepository {
    fun getCachedDirectory(path: String?): List<FileEntry>? = null

    suspend fun listDirectory(
        path: String?,
        sortBy: FileSortBy = FileSortBy.NAME,
        sortDirection: SortDirection = SortDirection.ASC,
    ): DsmResult<List<FileEntry>>

    suspend fun createFolder(parentPath: String, name: String): DsmResult<Unit>
    suspend fun rename(path: String, newName: String): DsmResult<Unit>
    suspend fun delete(path: String): DsmResult<Unit>
    suspend fun listSharingLinks(): DsmResult<List<SharedLink>>
    suspend fun createSharingLink(path: String, password: String? = null): DsmResult<SharedLink>
    suspend fun deleteSharingLink(linkId: String): DsmResult<Unit>
    suspend fun readTextPreview(path: String): DsmResult<String>
}

class DefaultFileStationRepository(
    private val authRepository: AuthRepository,
) : FileStationRepository {

    private val dirCache = LinkedHashMap<String, List<FileEntry>>()

    private fun cacheKey(path: String?): String {
        val profileId = authRepository.activeSession.value?.profile?.id ?: "default"
        val normPath = path?.takeIf { it.isNotBlank() } ?: "/"
        return "${profileId}::$normPath"
    }

    override fun getCachedDirectory(path: String?): List<FileEntry>? = dirCache[cacheKey(path)]

    override suspend fun listDirectory(
        path: String?,
        sortBy: FileSortBy,
        sortDirection: SortDirection,
    ): DsmResult<List<FileEntry>> {
        val key = cacheKey(path)
        val res = authRepository.withActiveClient { client ->
            val api = FileStationApi(client)
            if (path.isNullOrBlank() || path == "/") {
                api.listShares(sortBy, sortDirection)
            } else {
                api.listFolder(path, sortBy, sortDirection)
            }
        }
        if (res is DsmResult.Success) {
            if (dirCache.size >= 24) {
                val oldest = dirCache.keys.firstOrNull()
                if (oldest != null) dirCache.remove(oldest)
            }
            dirCache[key] = res.data
        }
        return res
    }

    override suspend fun createFolder(parentPath: String, name: String): DsmResult<Unit> =
        authRepository.withActiveClient { FileStationApi(it).createFolder(parentPath, name) }

    override suspend fun rename(path: String, newName: String): DsmResult<Unit> =
        authRepository.withActiveClient { FileStationApi(it).rename(path, newName) }

    override suspend fun delete(path: String): DsmResult<Unit> =
        authRepository.withActiveClient { FileStationApi(it).delete(listOf(path)) }

    override suspend fun listSharingLinks(): DsmResult<List<SharedLink>> =
        authRepository.withActiveClient { FileStationApi(it).listSharingLinks() }

    override suspend fun createSharingLink(path: String, password: String?): DsmResult<SharedLink> =
        authRepository.withActiveClient { FileStationApi(it).createSharingLink(path, password) }

    override suspend fun deleteSharingLink(linkId: String): DsmResult<Unit> =
        authRepository.withActiveClient { FileStationApi(it).deleteSharingLink(linkId) }

    override suspend fun readTextPreview(path: String): DsmResult<String> =
        authRepository.withActiveClient { FileStationApi(it).readTextPreview(path) }
}
