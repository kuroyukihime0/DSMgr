package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.FileStationApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection

interface FileStationRepository {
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

    private fun apiOrError(): Pair<FileStationApi?, DsmError?> {
        val client = authRepository.activeClient
            ?: return null to DsmError.SessionExpired(119)
        return FileStationApi(client) to null
    }

    override suspend fun listDirectory(
        path: String?,
        sortBy: FileSortBy,
        sortDirection: SortDirection,
    ): DsmResult<List<FileEntry>> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return if (path.isNullOrBlank() || path == "/") {
            api.listShares(sortBy, sortDirection)
        } else {
            api.listFolder(path, sortBy, sortDirection)
        }
    }

    override suspend fun createFolder(parentPath: String, name: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.createFolder(parentPath, name)
    }

    override suspend fun rename(path: String, newName: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.rename(path, newName)
    }

    override suspend fun delete(path: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.delete(listOf(path))
    }

    override suspend fun listSharingLinks(): DsmResult<List<SharedLink>> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.listSharingLinks()
    }

    override suspend fun createSharingLink(path: String, password: String?): DsmResult<SharedLink> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.createSharingLink(path, password)
    }

    override suspend fun deleteSharingLink(linkId: String): DsmResult<Unit> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.deleteSharingLink(linkId)
    }

    override suspend fun readTextPreview(path: String): DsmResult<String> {
        val (api, err) = apiOrError()
        if (api == null) return DsmResult.Failure(err!!)
        return api.readTextPreview(path)
    }
}
