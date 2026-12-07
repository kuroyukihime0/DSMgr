package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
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

@Serializable
private data class SharedLinkDto(
    val id: String = "",
    val name: String = "",
    val path: String = "",
    val url: String = "",
    val status: String = "valid",
    @SerialName("date_expired")
    val dateExpired: String = "",
    @SerialName("has_password")
    val hasPassword: Boolean = false,
)

@Serializable
private data class SharingListDataDto(
    val links: List<SharedLinkDto> = emptyList(),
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

    suspend fun listSharingLinks(): DsmResult<List<SharedLink>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationSharing)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationSharing.apiName))

        return safeCall(CoreApiSpecs.FileStationSharing.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "list",
                extraParams = mapOf("offset" to "0", "limit" to "200"),
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(SharingListDataDto.serializer()),
                raw,
            )
            if (envelope.success && envelope.data != null) {
                DsmResult.Success(
                    envelope.data.links.map {
                        SharedLink(
                            id = it.id,
                            name = it.name,
                            path = it.path,
                            url = it.url,
                            status = it.status,
                            expireDate = it.dateExpired,
                            hasPassword = it.hasPassword,
                        )
                    },
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.FileStationSharing.apiName, envelope.error))
            }
        }
    }

    suspend fun createSharingLink(path: String, password: String? = null): DsmResult<SharedLink> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationSharing)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationSharing.apiName))

        return safeCall(CoreApiSpecs.FileStationSharing.apiName) {
            val params = buildMap {
                put("path", path)
                if (!password.isNullOrBlank()) {
                    put("password", password)
                }
            }
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "create",
                extraParams = params,
            )
            val envelope = DsmJson.decodeFromString(
                SynoEnvelope.serializer(SharingListDataDto.serializer()),
                raw,
            )
            val link = envelope.data?.links?.firstOrNull()
            if (envelope.success && link != null) {
                DsmResult.Success(
                    SharedLink(
                        id = link.id,
                        name = link.name,
                        path = link.path,
                        url = link.url,
                        status = link.status,
                        expireDate = link.dateExpired,
                        hasPassword = link.hasPassword,
                    ),
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.FileStationSharing.apiName, envelope.error))
            }
        }
    }

    suspend fun deleteSharingLink(linkId: String): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationSharing)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationSharing.apiName))

        return safeCall(CoreApiSpecs.FileStationSharing.apiName) {
            val raw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "delete",
                extraParams = mapOf("id" to linkId),
            )
            decodeUnitResult(CoreApiSpecs.FileStationSharing.apiName, raw)
        }
    }

    suspend fun downloadBytes(path: String): DsmResult<ByteArray> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationDownload)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationDownload.apiName))

        return safeCall(CoreApiSpecs.FileStationDownload.apiName) {
            client.getAuthenticatedBytes(
                endpoint = endpoint,
                method = "download",
                extraParams = mapOf(
                    "path" to path,
                    "mode" to "download",
                ),
            )
        }
    }

    suspend fun downloadToStream(
        path: String,
        onChunk: suspend (ByteArray, Int) -> Unit,
    ): DsmResult<Long> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationDownload)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationDownload.apiName))

        return safeCall(CoreApiSpecs.FileStationDownload.apiName) {
            client.downloadAuthenticatedStream(
                endpoint = endpoint,
                method = "download",
                extraParams = mapOf(
                    "path" to path,
                    "mode" to "download",
                ),
                onChunk = onChunk,
            )
        }
    }

    suspend fun readTextPreview(path: String, maxChars: Int = 32_768): DsmResult<String> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationDownload)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationDownload.apiName))

        val maxBytes = (maxChars.coerceAtLeast(1024) * 3).coerceAtMost(128 * 1024)
        return safeCall(CoreApiSpecs.FileStationDownload.apiName) {
            when (
                val result = client.downloadAuthenticatedPrefix(
                    endpoint = endpoint,
                    method = "download",
                    extraParams = mapOf(
                        "path" to path,
                        "mode" to "download",
                    ),
                    maxBytes = maxBytes,
                )
            ) {
                is DsmResult.Failure -> result
                is DsmResult.Success -> {
                    val (bytes, truncatedByBytes) = result.data
                    val text = bytes.decodeToString()
                    val trimmed = if (truncatedByBytes || text.length > maxChars) {
                        text.take(maxChars) + "\n\n...（内容过长，已截断预览）"
                    } else {
                        text
                    }
                    DsmResult.Success(trimmed)
                }
            }
        }
    }

    suspend fun readImageBytes(path: String, maxBytes: Int = 15 * 1024 * 1024): DsmResult<ByteArray> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationDownload)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationDownload.apiName))

        return safeCall(CoreApiSpecs.FileStationDownload.apiName) {
            when (
                val result = client.downloadAuthenticatedPrefix(
                    endpoint = endpoint,
                    method = "download",
                    extraParams = mapOf(
                        "path" to path,
                        "mode" to "download",
                    ),
                    maxBytes = maxBytes,
                )
            ) {
                is DsmResult.Failure -> result
                is DsmResult.Success -> {
                    val (bytes, truncated) = result.data
                    if (truncated) {
                        DsmResult.Failure(DsmError.Network("IMAGE_TOO_LARGE"))
                    } else {
                        DsmResult.Success(bytes)
                    }
                }
            }
        }
    }

    suspend fun uploadBytes(
        destFolderPath: String,
        fileName: String,
        bytes: ByteArray,
        overwrite: Boolean = true,
    ): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationUpload)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationUpload.apiName))

        return safeCall(CoreApiSpecs.FileStationUpload.apiName) {
            val raw = client.uploadAuthenticatedMultipart(
                endpoint = endpoint,
                method = "upload",
                fields = mapOf(
                    "path" to destFolderPath,
                    "create_parents" to "true",
                    "overwrite" to overwrite.toString(),
                ),
                fileName = fileName,
                fileBytes = bytes,
            )
            decodeUnitResult(CoreApiSpecs.FileStationUpload.apiName, raw)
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
        if (t is CancellationException) throw t
        DsmResult.Failure(DsmError.Network(t.message ?: "FileStation request failed: $apiName", t))
    }
}
