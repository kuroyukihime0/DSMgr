package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.SortDirection
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement

@Serializable
private data class FileTimeDto(
    val mtime: Long = 0,
)

@Serializable
private data class FileOwnerDto(
    val user: String = "",
)

@Serializable
private data class FileAdditionalDto(
    val size: Long = 0,
    val time: FileTimeDto? = null,
    val owner: FileOwnerDto? = null,
    val description: String = "",
)

@Serializable
private data class FileItemDto(
    val name: String = "",
    val path: String = "",
    @SerialName("isdir")
    val isDir: Boolean = false,
    val additional: FileAdditionalDto? = null,
)

@Serializable
private data class ShareListDataDto(
    val shares: List<FileItemDto> = emptyList(),
)

@Serializable
private data class FolderListDataDto(
    val files: List<FileItemDto> = emptyList(),
)

class FileStationApi(
    private val client: SynologyApiClient,
) {
    suspend fun listShares(
        sortBy: FileSortBy = FileSortBy.NAME,
        sortDirection: SortDirection = SortDirection.ASC,
    ): DsmResult<List<FileEntry>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationList)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationList.apiName))

        return safeCall(CoreApiSpecs.FileStationList.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list_share",
                extraParams = mapOf(
                    "offset" to "0",
                    "limit" to "1000",
                    "sort_by" to sortBy.apiValue,
                    "sort_direction" to sortDirection.apiValue,
                    "additional" to """["size","time","owner","description"]""",
                ),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(ShareListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                DsmResult.Success(envelope.data.shares.map { it.toDomain(forceDirectory = true) })
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.FileStationList.apiName, envelope.error))
            }
        }
    }

    suspend fun listFolder(
        folderPath: String,
        sortBy: FileSortBy = FileSortBy.NAME,
        sortDirection: SortDirection = SortDirection.ASC,
    ): DsmResult<List<FileEntry>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationList)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationList.apiName))

        return safeCall(CoreApiSpecs.FileStationList.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = mapOf(
                    "folder_path" to folderPath,
                    "offset" to "0",
                    "limit" to "1000",
                    "sort_by" to sortBy.apiValue,
                    "sort_direction" to sortDirection.apiValue,
                    "additional" to """["size","time","owner"]""",
                ),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(FolderListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                val sorted = envelope.data.files
                    .map { it.toDomain() }
                    .sortedByDescending { it.isDirectory }
                DsmResult.Success(sorted)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.FileStationList.apiName, envelope.error))
            }
        }
    }

    suspend fun createFolder(parentPath: String, folderName: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationCreateFolder)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationCreateFolder.apiName))

        return safeCall(CoreApiSpecs.FileStationCreateFolder.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "create",
                extraParams = mapOf(
                    "folder_path" to encodeStringList(listOf(parentPath)),
                    "name" to encodeStringList(listOf(folderName)),
                    "force_parent" to "false",
                ),
            )
            decodeUnitResult(CoreApiSpecs.FileStationCreateFolder.apiName, raw)
        }
    }

    suspend fun rename(path: String, newName: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationRename)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationRename.apiName))

        return safeCall(CoreApiSpecs.FileStationRename.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "rename",
                extraParams = mapOf(
                    "path" to encodeStringList(listOf(path)),
                    "name" to encodeStringList(listOf(newName)),
                ),
            )
            decodeUnitResult(CoreApiSpecs.FileStationRename.apiName, raw)
        }
    }

    suspend fun delete(paths: List<String>): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationDelete)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationDelete.apiName))

        return safeCall(CoreApiSpecs.FileStationDelete.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "delete",
                extraParams = mapOf(
                    "path" to encodeStringList(paths),
                    "recursive" to "true",
                ),
            )
            decodeUnitResult(CoreApiSpecs.FileStationDelete.apiName, raw)
        }
    }

    private fun decodeUnitResult(apiName: String, raw: String): DsmResult<Unit> {
        val envelope = DsmJson.decodeFromString(
            SynoEnvelope.serializer(JsonElement.serializer()),
            raw,
        )
        return if (envelope.success) {
            DsmResult.Success(Unit)
        } else {
            DsmResult.Failure(SynoErrorMapper.map(apiName, envelope.error))
        }
    }

    private fun encodeStringList(items: List<String>): String =
        DsmJson.encodeToString(ListSerializer(String.serializer()), items)

    private fun FileItemDto.toDomain(forceDirectory: Boolean = false): FileEntry = FileEntry(
        name = name,
        path = path,
        isDirectory = forceDirectory || isDir,
        sizeBytes = additional?.size ?: 0L,
        modifiedEpochSeconds = additional?.time?.mtime ?: 0L,
        owner = additional?.owner?.user.orEmpty(),
        description = additional?.description.orEmpty(),
    )

    private suspend inline fun <T> safeCall(
        apiName: String,
        block: () -> DsmResult<T>,
    ): DsmResult<T> = try {
        block()
    } catch (t: Throwable) {
        DsmResult.Failure(DsmError.Network(t.message ?: "FileStation request failed: $apiName", t))
    }
}
