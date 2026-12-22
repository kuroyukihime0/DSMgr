package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.FileStationApi
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection
import com.iky.dsmgr.core.model.TextFileDocument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

interface FileStationRepository {
    fun getCachedDirectory(
        path: String?,
        sortBy: FileSortBy = FileSortBy.NAME,
        sortDirection: SortDirection = SortDirection.ASC,
    ): List<FileEntry>? = null

    fun invalidateDirectory(path: String?) {}
    fun clearSessionCache() {}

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
    suspend fun readTextFile(
        path: String,
        maxBytes: Int = TextFileDocument.DEFAULT_EDITABLE_TEXT_MAX_BYTES,
    ): DsmResult<TextFileDocument> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.FileStation.Download"))
    suspend fun readImageBytes(path: String, maxBytes: Int = 15 * 1024 * 1024): DsmResult<ByteArray> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.FileStation.Download"))
    suspend fun copyOrMove(paths: List<String>, destFolderPath: String, removeSrc: Boolean): DsmResult<Unit> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.FileStation.CopyMove"))
    suspend fun compressToZip(paths: List<String>, destFilePath: String): DsmResult<Unit> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.FileStation.Compress"))
    suspend fun extractArchive(archivePath: String, destFolderPath: String): DsmResult<Unit> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.FileStation.Extract"))
    suspend fun searchRecursive(folderPath: String, pattern: String, limit: Int = 200): DsmResult<List<FileEntry>> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.FileStation.Search"))
    suspend fun emptyRecycleBin(sharePath: String): DsmResult<Unit> =
        DsmResult.Failure(DsmError.ApiUnsupported("SYNO.FileStation.Delete"))
}

class DefaultFileStationRepository(
    private val authRepository: AuthRepository,
) : FileStationRepository {

    private data class DirCacheKey(
        val sessionNamespace: String,
        val path: String,
        val sortBy: FileSortBy,
        val sortDirection: SortDirection,
    )

    private val dirCache = MutableStateFlow<Map<DirCacheKey, List<FileEntry>>>(emptyMap())

    init {
        authRepository.addSessionChangeListener { clearSessionCache() }
    }

    private fun currentSessionNamespace(): String? {
        val session = authRepository.activeSession.value ?: return null
        val profileId = session.profile.id
        if (profileId.isBlank()) return null
        return "${profileId}::${session.sid}"
    }

    private fun normalizePath(path: String?): String {
        val trimmed = path?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == "/") return "/"
        return trimmed.trimEnd('/').ifEmpty { "/" }
    }

    private fun parentDirectoryOf(path: String): String {
        val norm = normalizePath(path)
        if (norm == "/") return "/"
        val idx = norm.lastIndexOf('/')
        return if (idx <= 0) "/" else norm.substring(0, idx)
    }

    private fun invalidatePathAndDescendants(path: String?) {
        val norm = normalizePath(path)
        val prefix = if (norm == "/") "/" else "$norm/"
        dirCache.update { prev ->
            if (prev.isEmpty()) return@update prev
            val next = LinkedHashMap<DirCacheKey, List<FileEntry>>(prev.size)
            for ((k, v) in prev) {
                val matchesTarget = k.path == norm || (norm != "/" && k.path.startsWith(prefix))
                if (!matchesTarget) next[k] = v
            }
            next
        }
    }

    override fun getCachedDirectory(
        path: String?,
        sortBy: FileSortBy,
        sortDirection: SortDirection,
    ): List<FileEntry>? {
        val ns = currentSessionNamespace() ?: return null
        return dirCache.value[DirCacheKey(ns, normalizePath(path), sortBy, sortDirection)]
    }

    override fun invalidateDirectory(path: String?) {
        val norm = normalizePath(path)
        dirCache.update { prev ->
            if (prev.isEmpty()) return@update prev
            prev.filterKeys { it.path != norm }
        }
    }

    override fun clearSessionCache() {
        dirCache.value = emptyMap()
    }

    override suspend fun listDirectory(
        path: String?,
        sortBy: FileSortBy,
        sortDirection: SortDirection,
    ): DsmResult<List<FileEntry>> {
        val ns = currentSessionNamespace()
        val norm = normalizePath(path)
        val res = authRepository.withActiveClient { client ->
            val api = FileStationApi(client)
            if (norm == "/") {
                api.listShares(sortBy, sortDirection)
            } else {
                api.listFolder(norm, sortBy, sortDirection)
            }
        }
        if (res is DsmResult.Success && ns != null && currentSessionNamespace() == ns) {
            val key = DirCacheKey(ns, norm, sortBy, sortDirection)
            dirCache.update { prev ->
                val next = LinkedHashMap<DirCacheKey, List<FileEntry>>(prev.size + 1)
                next.putAll(prev)
                next.remove(key)
                while (next.size >= MAX_DIR_CACHE_ENTRIES) {
                    val oldest = next.keys.firstOrNull() ?: break
                    next.remove(oldest)
                }
                next[key] = res.data
                next
            }
        }
        return res
    }

    override suspend fun createFolder(parentPath: String, name: String): DsmResult<Unit> {
        val res = authRepository.withActiveClient { FileStationApi(it).createFolder(parentPath, name) }
        if (res is DsmResult.Success) {
            invalidateDirectory(parentPath)
        }
        return res
    }

    override suspend fun rename(path: String, newName: String): DsmResult<Unit> {
        val res = authRepository.withActiveClient { FileStationApi(it).rename(path, newName) }
        if (res is DsmResult.Success) {
            invalidateDirectory(parentDirectoryOf(path))
            invalidatePathAndDescendants(path)
        }
        return res
    }

    override suspend fun delete(path: String): DsmResult<Unit> {
        val res = authRepository.withActiveClient { FileStationApi(it).delete(listOf(path)) }
        if (res is DsmResult.Success) {
            invalidateDirectory(parentDirectoryOf(path))
            invalidatePathAndDescendants(path)
        }
        return res
    }

    override suspend fun listSharingLinks(): DsmResult<List<SharedLink>> =
        authRepository.withActiveClient { FileStationApi(it).listSharingLinks() }

    override suspend fun createSharingLink(path: String, password: String?): DsmResult<SharedLink> =
        authRepository.withActiveClient { FileStationApi(it).createSharingLink(path, password) }

    override suspend fun deleteSharingLink(linkId: String): DsmResult<Unit> =
        authRepository.withActiveClient { FileStationApi(it).deleteSharingLink(linkId) }

    override suspend fun readTextPreview(path: String): DsmResult<String> =
        authRepository.withActiveClient { FileStationApi(it).readTextPreview(path) }

    override suspend fun readTextFile(path: String, maxBytes: Int): DsmResult<TextFileDocument> =
        authRepository.withActiveClient { FileStationApi(it).readTextFile(path, maxBytes) }

    override suspend fun readImageBytes(path: String, maxBytes: Int): DsmResult<ByteArray> =
        authRepository.withActiveClient { FileStationApi(it).readImageBytes(path, maxBytes) }

    override suspend fun copyOrMove(
        paths: List<String>,
        destFolderPath: String,
        removeSrc: Boolean,
    ): DsmResult<Unit> {
        val res = authRepository.withActiveClient { FileStationApi(it).copyOrMove(paths, destFolderPath, removeSrc) }
        if (res is DsmResult.Success) {
            invalidatePathAndDescendants(destFolderPath)
            paths.forEach { p ->
                invalidateDirectory(parentDirectoryOf(p))
                if (removeSrc) invalidatePathAndDescendants(p)
            }
        }
        return res
    }

    override suspend fun compressToZip(paths: List<String>, destFilePath: String): DsmResult<Unit> {
        val res = authRepository.withActiveClient { FileStationApi(it).compressToZip(paths, destFilePath) }
        if (res is DsmResult.Success) {
            invalidateDirectory(parentDirectoryOf(destFilePath))
        }
        return res
    }

    override suspend fun extractArchive(archivePath: String, destFolderPath: String): DsmResult<Unit> {
        val res = authRepository.withActiveClient { FileStationApi(it).extractArchive(archivePath, destFolderPath) }
        if (res is DsmResult.Success) {
            invalidatePathAndDescendants(destFolderPath)
        }
        return res
    }

    override suspend fun searchRecursive(
        folderPath: String,
        pattern: String,
        limit: Int,
    ): DsmResult<List<FileEntry>> =
        authRepository.withActiveClient { FileStationApi(it).searchRecursive(folderPath, pattern, limit) }

    override suspend fun emptyRecycleBin(sharePath: String): DsmResult<Unit> {
        val res = authRepository.withActiveClient { FileStationApi(it).emptyRecycleBin(sharePath) }
        if (res is DsmResult.Success) {
            val normalized = sharePath.trimEnd('/')
            val recyclePath = if (normalized.endsWith("/#recycle")) normalized else "$normalized/#recycle"
            invalidatePathAndDescendants(recyclePath)
        }
        return res
    }

    companion object {
        private const val MAX_DIR_CACHE_ENTRIES = 24
    }
}
