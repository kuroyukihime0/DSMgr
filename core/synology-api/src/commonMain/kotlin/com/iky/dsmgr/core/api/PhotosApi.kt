package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

class PhotosApi(
    private val client: SynologyApiClient,
) {
    suspend fun listItems(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        albumId: Long? = null,
        folderId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
    ): DsmResult<List<PhotoItem>> {
        val spec = if (space == PhotoSpace.SHARED && albumId == null) {
            CoreApiSpecs.PhotosTeamBrowse
        } else {
            CoreApiSpecs.PhotosBrowse
        }
        val resolved = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))

        val candidates = listOf(resolved.version, 2, 1).distinct().map { ver ->
            resolved.copy(version = ver)
        }

        return safeCall(spec.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val params = buildMap {
                    put("offset", offset.toString())
                    put("limit", limit.toString())
                    put("additional", """["thumbnail","resolution"]""")
                    if (albumId != null) {
                        put("album_id", albumId.toString())
                    }
                    if (folderId != null) {
                        put("folder_id", folderId.toString())
                    }
                }
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "list",
                    extraParams = params,
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(JsonElement.serializer()),
                    raw,
                )
                if (envelope.success && envelope.data != null) {
                    val dataObj = envelope.data as? JsonObject
                    val list = (dataObj?.get("list") as? JsonArray) ?: JsonArray(emptyList())
                    val mapped = list.mapNotNull { el ->
                        val obj = el as? JsonObject ?: return@mapNotNull null
                        val id = obj.long("id") ?: return@mapNotNull null
                        val additional = obj["additional"] as? JsonObject
                        val thumb = additional?.get("thumbnail") as? JsonObject
                        val res = additional?.get("resolution") as? JsonObject
                        PhotoItem(
                            id = id,
                            filename = obj.str("filename").ifBlank { "photo_$id" },
                            type = obj.str("type").ifBlank { "photo" },
                            fileSizeBytes = obj.long("filesize") ?: 0L,
                            timeEpochSec = obj.long("time") ?: 0L,
                            width = res?.int("width") ?: 0,
                            height = res?.int("height") ?: 0,
                            unitId = thumb?.long("unit_id") ?: id,
                            cacheKey = thumb?.str("cache_key").orEmpty(),
                            space = if (albumId != null) PhotoSpace.PERSONAL else space,
                        )
                    }
                    return@safeCall DsmResult.Success(mapped)
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
    }

    suspend fun listAlbums(
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<List<PhotoAlbum>> {
        val resolved = client.registry.resolve(CoreApiSpecs.PhotosAlbum)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.PhotosAlbum.apiName))

        val candidates = listOf(resolved.version, 2, 1).distinct().map { ver ->
            resolved.copy(version = ver)
        }

        return safeCall(CoreApiSpecs.PhotosAlbum.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "list",
                    extraParams = mapOf(
                        "offset" to offset.toString(),
                        "limit" to limit.toString(),
                        "additional" to """["thumbnail"]""",
                    ),
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(JsonElement.serializer()),
                    raw,
                )
                if (envelope.success && envelope.data != null) {
                    val dataObj = envelope.data as? JsonObject
                    val list = (dataObj?.get("list") as? JsonArray) ?: JsonArray(emptyList())
                    val mapped = list.mapNotNull { el ->
                        val obj = el as? JsonObject ?: return@mapNotNull null
                        val id = obj.long("id") ?: return@mapNotNull null
                        val additional = obj["additional"] as? JsonObject
                        val thumb = additional?.get("thumbnail") as? JsonObject
                        PhotoAlbum(
                            id = id,
                            name = obj.str("name").ifBlank { "Album #$id" },
                            itemCount = obj.int("item_count") ?: 0,
                            shared = obj.bool("shared") ?: false,
                            coverUnitId = thumb?.long("unit_id"),
                            coverCacheKey = thumb?.str("cache_key").orEmpty(),
                        )
                    }
                    return@safeCall DsmResult.Success(mapped)
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(CoreApiSpecs.PhotosAlbum.apiName))
        }
    }

    suspend fun listFolders(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        parentId: Long? = null,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<List<PhotoFolder>> {
        val spec = if (space == PhotoSpace.SHARED) {
            CoreApiSpecs.PhotosTeamFolder
        } else {
            CoreApiSpecs.PhotosFolder
        }
        val resolved = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))

        val candidates = listOf(resolved.version, 2, 1).distinct().map { ver ->
            resolved.copy(version = ver)
        }

        return safeCall(spec.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val params = buildMap {
                    put("offset", offset.toString())
                    put("limit", limit.toString())
                    if (parentId != null) {
                        put("id", parentId.toString())
                    }
                }
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "list",
                    extraParams = params,
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(JsonElement.serializer()),
                    raw,
                )
                if (envelope.success && envelope.data != null) {
                    val dataObj = envelope.data as? JsonObject
                    val list = (dataObj?.get("list") as? JsonArray) ?: JsonArray(emptyList())
                    val mapped = list.mapNotNull { el ->
                        val obj = el as? JsonObject ?: return@mapNotNull null
                        val id = obj.long("id") ?: return@mapNotNull null
                        val rawName = obj.str("name")
                        val displayName = rawName.trimEnd('/').substringAfterLast('/')
                            .ifBlank { rawName.ifBlank { "Folder #$id" } }
                        val additional = obj["additional"] as? JsonObject
                        val thumb = additional?.get("thumbnail") as? JsonObject
                        PhotoFolder(
                            id = id,
                            name = displayName,
                            parentId = obj.long("parent") ?: parentId ?: 0L,
                            shared = obj.bool("shared") ?: (space == PhotoSpace.SHARED),
                            space = space,
                            coverUnitId = thumb?.long("unit_id"),
                            coverCacheKey = thumb?.str("cache_key").orEmpty(),
                        )
                    }
                    return@safeCall DsmResult.Success(mapped)
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
    }

    suspend fun fetchThumbnailBytes(
        space: PhotoSpace,
        unitId: Long,
        cacheKey: String,
        size: String = "m",
    ): DsmResult<ByteArray> {
        val spec = if (space == PhotoSpace.SHARED) {
            CoreApiSpecs.PhotosTeamThumbnail
        } else {
            CoreApiSpecs.PhotosThumbnail
        }
        val endpoint = client.registry.resolve(spec)
            ?: ResolvedEndpoint(spec.apiName, "entry.cgi", 1)

        return safeCall(spec.apiName) {
            val params = buildMap {
                put("id", unitId.toString())
                put("type", "unit")
                put("size", size)
                if (cacheKey.isNotBlank()) {
                    put("cache_key", cacheKey)
                }
            }
            client.getAuthenticatedBytes(
                endpoint = endpoint,
                method = "get",
                extraParams = params,
            )
        }
    }

    suspend fun downloadOriginalStream(
        space: PhotoSpace,
        unitId: Long,
        onChunk: suspend (ByteArray, Int) -> Unit,
    ): DsmResult<Long> {
        val spec = if (space == PhotoSpace.SHARED) {
            CoreApiSpecs.PhotosTeamDownload
        } else {
            CoreApiSpecs.PhotosDownload
        }
        val endpoint = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))

        return safeCall(spec.apiName) {
            client.downloadAuthenticatedStream(
                endpoint = endpoint,
                method = "download",
                extraParams = mapOf("unit_id" to "[$unitId]"),
                onChunk = onChunk,
            )
        }
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private suspend inline fun <T> safeCall(
        apiName: String,
        block: () -> DsmResult<T>,
    ): DsmResult<T> = try {
        block()
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        DsmResult.Failure(DsmError.Network(t.message ?: "Photos request failed: $apiName", t))
    }
}
