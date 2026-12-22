package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.FileEntry
import com.iky.dsmgr.core.model.FileSortBy
import com.iky.dsmgr.core.model.SharedLink
import com.iky.dsmgr.core.model.SortDirection
import com.iky.dsmgr.core.model.TextFileDocument
import com.iky.dsmgr.core.model.TextLineEnding
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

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
                    if (containsBinaryNul(bytes, maxProbeBytes = 8192)) {
                        return@safeCall DsmResult.Failure(DsmError.ServerError(-1, ERROR_BINARY_FILE))
                    }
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

    suspend fun readTextFile(
        path: String,
        maxBytes: Int = DEFAULT_EDITABLE_TEXT_MAX_BYTES,
    ): DsmResult<TextFileDocument> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationDownload)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationDownload.apiName))

        val safeLimit = maxBytes.coerceIn(1024, DEFAULT_EDITABLE_TEXT_MAX_BYTES)
        return safeCall(CoreApiSpecs.FileStationDownload.apiName) {
            when (
                val result = client.downloadAuthenticatedPrefix(
                    endpoint = endpoint,
                    method = "download",
                    extraParams = mapOf(
                        "path" to path,
                        "mode" to "download",
                    ),
                    maxBytes = safeLimit,
                )
            ) {
                is DsmResult.Failure -> result
                is DsmResult.Success -> {
                    val (bytes, truncatedByBytes) = result.data
                    if (containsBinaryNul(bytes, maxProbeBytes = if (truncatedByBytes) 8192 else bytes.size)) {
                        return@safeCall DsmResult.Failure(DsmError.ServerError(-1, ERROR_BINARY_FILE))
                    }
                    if (truncatedByBytes) {
                        return@safeCall DsmResult.Failure(DsmError.ServerError(-1, ERROR_FILE_TOO_LARGE))
                    }
                    decodeEditableTextDocument(path, bytes)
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
        val normalizedDir = normalizeDsmFolderPath(destFolderPath)
            ?: return DsmResult.Failure(
                DsmError.ServerError(-1, "Destination folder path must be inside a shared folder"),
            )

        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationUpload)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationUpload.apiName))

        return safeCall(CoreApiSpecs.FileStationUpload.apiName) {
            val raw = client.uploadAuthenticatedMultipart(
                endpoint = endpoint,
                method = "upload",
                fields = mapOf(
                    "path" to normalizedDir,
                    "create_parents" to "true",
                    "overwrite" to overwrite.toString(),
                ),
                fileName = fileName,
                fileBytes = bytes,
            )
            decodeUnitResult(CoreApiSpecs.FileStationUpload.apiName, raw)
        }
    }

    suspend fun copyOrMove(
        paths: List<String>,
        destFolderPath: String,
        removeSrc: Boolean,
        overwrite: Boolean = true,
    ): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationCopyMove)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationCopyMove.apiName))

        return safeCall(CoreApiSpecs.FileStationCopyMove.apiName) {
            val startRaw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "start",
                extraParams = mapOf(
                    "path" to encodeStringList(paths),
                    "dest_folder_path" to destFolderPath,
                    "overwrite" to overwrite.toString(),
                    "remove_src" to removeSrc.toString(),
                ),
            )
            val taskId = extractTaskId(CoreApiSpecs.FileStationCopyMove.apiName, startRaw)
                ?: return@safeCall decodeUnitResult(CoreApiSpecs.FileStationCopyMove.apiName, startRaw)
            pollAsyncTask(endpoint, taskId)
        }
    }

    suspend fun compressToZip(
        paths: List<String>,
        destFilePath: String,
        overwrite: Boolean = true,
    ): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationCompress)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationCompress.apiName))

        return safeCall(CoreApiSpecs.FileStationCompress.apiName) {
            val startRaw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "start",
                extraParams = mapOf(
                    "path" to encodeStringList(paths),
                    "dest_file_path" to destFilePath,
                    "format" to "zip",
                    "mode" to if (overwrite) "replace" else "add",
                ),
            )
            val taskId = extractTaskId(CoreApiSpecs.FileStationCompress.apiName, startRaw)
                ?: return@safeCall decodeUnitResult(CoreApiSpecs.FileStationCompress.apiName, startRaw)
            pollAsyncTask(endpoint, taskId)
        }
    }

    suspend fun extractArchive(
        archivePath: String,
        destFolderPath: String,
        overwrite: Boolean = true,
    ): DsmResult<Unit> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationExtract)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationExtract.apiName))

        return safeCall(CoreApiSpecs.FileStationExtract.apiName) {
            val startRaw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "start",
                extraParams = mapOf(
                    "file_path" to archivePath,
                    "dest_folder_path" to destFolderPath,
                    "overwrite" to overwrite.toString(),
                    "keep_dir" to "true",
                    "create_subfolder" to "false",
                ),
            )
            val taskId = extractTaskId(CoreApiSpecs.FileStationExtract.apiName, startRaw)
                ?: return@safeCall decodeUnitResult(CoreApiSpecs.FileStationExtract.apiName, startRaw)
            pollAsyncTask(endpoint, taskId)
        }
    }

    suspend fun searchRecursive(
        folderPath: String,
        pattern: String,
        limit: Int = 200,
    ): DsmResult<List<FileEntry>> {
        val endpoint = client.registry.resolve(CoreApiSpecs.FileStationSearch)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.FileStationSearch.apiName))
        val cleanPattern = pattern.trim()
        if (cleanPattern.isEmpty()) return DsmResult.Success(emptyList())

        return safeCall(CoreApiSpecs.FileStationSearch.apiName) {
            val startRaw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "start",
                extraParams = mapOf(
                    "folder_path" to encodeStringList(listOf(folderPath)),
                    "pattern" to "*$cleanPattern*",
                    "recursive" to "true",
                ),
            )
            val startEnv = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), startRaw)
            if (!startEnv.success) {
                return@safeCall DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, startEnv.error))
            }
            val taskId = ((startEnv.data as? JsonObject)?.get("taskid") as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: return@safeCall DsmResult.Success(emptyList())

            try {
                var finished = false
                var attempts = 0
                var latestFiles: List<FileEntry> = emptyList()
                while (!finished && attempts < 40) {
                    attempts++
                    delay(400L)
                    val listRaw = client.postAuthenticatedForm(
                        endpoint = endpoint,
                        method = "list",
                        extraParams = mapOf(
                            "taskid" to taskId,
                            "offset" to "0",
                            "limit" to limit.toString(),
                            "additional" to """["size","time","owner"]""",
                        ),
                    )
                    val listEnv = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), listRaw)
                    if (!listEnv.success) {
                        return@safeCall DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, listEnv.error))
                    }
                    val dataObj = listEnv.data as? JsonObject ?: break
                    finished = (dataObj["finished"] as? JsonPrimitive)?.booleanOrNull == true
                    val filesArr = dataObj["files"] as? JsonArray
                    if (filesArr != null) {
                        latestFiles = filesArr.mapNotNull { el ->
                            runCatching { DsmJson.decodeFromJsonElement(FileItemDto.serializer(), el).toDomain() }.getOrNull()
                        }
                    }
                    if (latestFiles.size >= limit) break
                }
                DsmResult.Success(latestFiles)
            } finally {
                withContext(NonCancellable) {
                    runCatching {
                        client.postAuthenticatedForm(
                            endpoint = endpoint,
                            method = "stop",
                            extraParams = mapOf("taskid" to taskId),
                        )
                    }
                    runCatching {
                        client.postAuthenticatedForm(
                            endpoint = endpoint,
                            method = "clean",
                            extraParams = mapOf("taskid" to taskId),
                        )
                    }
                }
            }
        }
    }

    suspend fun emptyRecycleBin(sharePath: String): DsmResult<Unit> {
        val normalized = sharePath.trimEnd('/')
        val recyclePath = if (normalized.endsWith("/#recycle")) normalized else "$normalized/#recycle"
        var rounds = 0
        while (rounds < 20) {
            rounds++
            when (val listed = listFolder(recyclePath)) {
                is DsmResult.Failure -> return listed
                is DsmResult.Success -> {
                    val paths = listed.data.map { it.path }
                    if (paths.isEmpty()) return DsmResult.Success(Unit)
                    for (chunk in paths.chunked(200)) {
                        val delRes = delete(chunk)
                        if (delRes is DsmResult.Failure) return delRes
                    }
                    if (paths.size < 1000) return DsmResult.Success(Unit)
                }
            }
        }
        return DsmResult.Success(Unit)
    }

    private fun extractTaskId(apiName: String, raw: String): String? {
        val env = runCatching {
            DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
        }.getOrNull() ?: return null
        if (!env.success) return null
        return ((env.data as? JsonObject)?.get("taskid") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private suspend fun pollAsyncTask(endpoint: ResolvedEndpoint, taskId: String): DsmResult<Unit> {
        var attempts = 0
        while (attempts < 120) {
            attempts++
            delay(500L)
            val statusRaw = client.postAuthenticatedForm(
                endpoint = endpoint,
                method = "status",
                extraParams = mapOf("taskid" to taskId),
            )
            val env = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), statusRaw)
            if (!env.success) {
                return DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, env.error))
            }
            val finished = ((env.data as? JsonObject)?.get("finished") as? JsonPrimitive)?.booleanOrNull == true
            if (finished) return DsmResult.Success(Unit)
        }
        return DsmResult.Failure(DsmError.Network("Operation timed out while waiting for NAS background task"))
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

    companion object {
        const val DEFAULT_EDITABLE_TEXT_MAX_BYTES: Int = TextFileDocument.DEFAULT_EDITABLE_TEXT_MAX_BYTES
        const val ERROR_FILE_TOO_LARGE: String = TextFileDocument.ERROR_FILE_TOO_LARGE
        const val ERROR_BINARY_FILE: String = TextFileDocument.ERROR_BINARY_FILE
        const val ERROR_UNSUPPORTED_ENCODING: String = TextFileDocument.ERROR_UNSUPPORTED_ENCODING

        internal fun containsBinaryNul(bytes: ByteArray, maxProbeBytes: Int = bytes.size): Boolean {
            val probeLen = minOf(bytes.size, maxProbeBytes)
            for (i in 0 until probeLen) {
                if (bytes[i] == 0.toByte()) return true
            }
            return false
        }

        internal fun decodeEditableTextDocument(path: String, bytes: ByteArray): DsmResult<TextFileDocument> {
            if (containsBinaryNul(bytes, bytes.size)) {
                return DsmResult.Failure(DsmError.ServerError(-1, ERROR_BINARY_FILE))
            }
            val hasBom = bytes.size >= 3 &&
                bytes[0] == 0xEF.toByte() &&
                bytes[1] == 0xBB.toByte() &&
                bytes[2] == 0xBF.toByte()
            val startIndex = if (hasBom) 3 else 0
            val rawText = try {
                bytes.decodeToString(
                    startIndex = startIndex,
                    endIndex = bytes.size,
                    throwOnInvalidSequence = true,
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                return DsmResult.Failure(DsmError.ServerError(-1, ERROR_UNSUPPORTED_ENCODING))
            }
            var crlfCount = 0
            var lfOnlyCount = 0
            for (i in rawText.indices) {
                if (rawText[i] == '\n') {
                    if (i > 0 && rawText[i - 1] == '\r') crlfCount++ else lfOnlyCount++
                }
            }
            val lineEnding = if (crlfCount > 0 && crlfCount >= lfOnlyCount) TextLineEnding.CRLF else TextLineEnding.LF
            val normalizedContent = rawText.replace("\r\n", "\n").replace("\r", "\n")
            return DsmResult.Success(
                TextFileDocument(
                    path = path,
                    content = normalizedContent,
                    lineEnding = lineEnding,
                    hasUtf8Bom = hasBom,
                    originalSizeBytes = bytes.size,
                ),
            )
        }
    }
}

fun normalizeDsmFolderPath(rawPath: String): String? {
    val trimmed = rawPath.trim()
    if (trimmed.isEmpty()) return null
    val segments = trimmed.split('/').filter { it.isNotEmpty() }
    if (segments.isEmpty()) return null
    if (segments.any { it.isBlank() || it == "." || it == ".." }) return null
    return "/" + segments.joinToString("/")
}
