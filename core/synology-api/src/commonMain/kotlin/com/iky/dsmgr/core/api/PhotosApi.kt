package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoAlbum
import com.iky.dsmgr.core.model.PhotoCategoryItem
import com.iky.dsmgr.core.model.PhotoDetailInfo
import com.iky.dsmgr.core.model.PhotoFolder
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.model.PhotoSystemAlbumKind
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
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
        extraFilterParams: Map<String, String> = emptyMap(),
    ): DsmResult<List<PhotoItem>> {
        val spec = if (space == PhotoSpace.SHARED && albumId == null) {
            CoreApiSpecs.PhotosTeamBrowse
        } else {
            CoreApiSpecs.PhotosBrowse
        }
        return queryItemsBySpec(
            spec = spec,
            targetSpace = if (albumId != null) PhotoSpace.PERSONAL else space,
            offset = offset,
            limit = limit,
            extraFilterParams = buildMap {
                if (albumId != null) put("album_id", albumId.toString())
                if (folderId != null) put("folder_id", folderId.toString())
                putAll(extraFilterParams)
            },
        )
    }

    suspend fun resolveRootFolderId(space: PhotoSpace): Long? {
        val spec = if (space == PhotoSpace.SHARED) {
            CoreApiSpecs.PhotosTeamFolder
        } else {
            CoreApiSpecs.PhotosFolder
        }
        val resolved = client.registry.resolve(spec) ?: return null
        val candidates = listOf(resolved.version, 2, 1).distinct().map { ver ->
            resolved.copy(version = ver)
        }
        return try {
            for (endpoint in candidates) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "get",
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(JsonElement.serializer()),
                    raw,
                )
                if (envelope.success && envelope.data != null) {
                    val dataObj = envelope.data as? JsonObject
                    val folderObj = dataObj?.get("folder") as? JsonObject
                    val rootId = folderObj?.long("id") ?: dataObj?.long("id")
                    if (rootId != null) return rootId
                }
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    suspend fun listSystemAlbumItems(
        kind: PhotoSystemAlbumKind,
        categoryId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
    ): DsmResult<List<PhotoItem>> = when (kind) {
        PhotoSystemAlbumKind.RECENTLY_ADDED -> {
            if (client.registry.resolve(CoreApiSpecs.PhotosRecentlyAdded) != null) {
                queryItemsBySpec(
                    spec = CoreApiSpecs.PhotosRecentlyAdded,
                    targetSpace = PhotoSpace.PERSONAL,
                    offset = offset,
                    limit = limit,
                )
            } else {
                listItems(
                    space = PhotoSpace.PERSONAL,
                    offset = offset,
                    limit = limit,
                    extraFilterParams = mapOf("sort_by" to "takentime", "sort_direction" to "desc"),
                )
            }
        }

        PhotoSystemAlbumKind.FAVORITES -> {
            if (client.registry.resolve(CoreApiSpecs.PhotosFavorite) != null) {
                val favRes = queryItemsBySpec(
                    spec = CoreApiSpecs.PhotosFavorite,
                    targetSpace = PhotoSpace.PERSONAL,
                    offset = offset,
                    limit = limit,
                )
                if (favRes is DsmResult.Success) {
                    favRes
                } else {
                    listItems(
                        space = PhotoSpace.PERSONAL,
                        offset = offset,
                        limit = limit,
                        extraFilterParams = mapOf("is_favorite" to "true"),
                    )
                }
            } else {
                listItems(
                    space = PhotoSpace.PERSONAL,
                    offset = offset,
                    limit = limit,
                    extraFilterParams = mapOf("is_favorite" to "true"),
                )
            }
        }

        PhotoSystemAlbumKind.VIDEOS -> listItems(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = mapOf("type" to "video"),
        )

        PhotoSystemAlbumKind.SIMILAR -> {
            if (client.registry.resolve(CoreApiSpecs.PhotosSimilarItem) != null) {
                queryItemsBySpec(
                    spec = CoreApiSpecs.PhotosSimilarItem,
                    targetSpace = PhotoSpace.PERSONAL,
                    offset = offset,
                    limit = limit,
                )
            } else if (client.registry.resolve(CoreApiSpecs.PhotosTeamSimilarItem) != null) {
                queryItemsBySpec(
                    spec = CoreApiSpecs.PhotosTeamSimilarItem,
                    targetSpace = PhotoSpace.SHARED,
                    offset = offset,
                    limit = limit,
                )
            } else {
                DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.PhotosSimilarItem.apiName))
            }
        }

        PhotoSystemAlbumKind.PEOPLE -> listItems(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = categoryId?.let { mapOf("person_id" to it.toString()) } ?: emptyMap(),
        )

        PhotoSystemAlbumKind.CONCEPTS -> listItems(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = categoryId?.let { mapOf("concept_id" to it.toString()) } ?: emptyMap(),
        )

        PhotoSystemAlbumKind.PLACES -> listItems(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = categoryId?.let { mapOf("geocoding_id" to it.toString()) } ?: emptyMap(),
        )

        PhotoSystemAlbumKind.TAGS -> listItems(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = categoryId?.let { mapOf("general_tag_id" to it.toString()) } ?: emptyMap(),
        )
    }

    suspend fun listSystemCategories(
        kind: PhotoSystemAlbumKind,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<List<PhotoCategoryItem>> {
        val spec = when (kind) {
            PhotoSystemAlbumKind.PEOPLE -> CoreApiSpecs.PhotosPerson
            PhotoSystemAlbumKind.CONCEPTS -> CoreApiSpecs.PhotosConcept
            PhotoSystemAlbumKind.PLACES -> CoreApiSpecs.PhotosGeocoding
            PhotoSystemAlbumKind.TAGS -> CoreApiSpecs.PhotosGeneralTag
            else -> return DsmResult.Success(emptyList())
        }
        val resolved = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))
        val candidates = listOf(resolved.version, 2, 1).distinct().map { ver ->
            resolved.copy(version = ver)
        }
        return safeCall(spec.apiName) {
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
                        val name = obj.str("name")
                            .ifBlank { obj.str("second_level") }
                            .ifBlank { obj.str("first_level") }
                            .ifBlank { obj.str("country") }
                            .ifBlank { "#$id" }
                        val additional = obj["additional"] as? JsonObject
                        val thumb = additional?.get("thumbnail") as? JsonObject
                        val isPersonThumb = kind == PhotoSystemAlbumKind.PEOPLE && thumb != null
                        val coverId = if (isPersonThumb) {
                            thumb.long("person_id") ?: id
                        } else {
                            thumb?.long("unit_id") ?: obj.long("cover_unit_id")
                        }
                        val thumbType = if (isPersonThumb) "person" else "unit"
                        PhotoCategoryItem(
                            id = id,
                            name = name,
                            itemCount = obj.int("item_count") ?: 0,
                            coverUnitId = coverId,
                            coverCacheKey = thumb?.str("cache_key").orEmpty(),
                            coverThumbnailType = thumbType,
                            kind = kind,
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

    private suspend fun queryItemsBySpec(
        spec: SynoApiSpec,
        targetSpace: PhotoSpace,
        offset: Int,
        limit: Int,
        extraFilterParams: Map<String, String> = emptyMap(),
    ): DsmResult<List<PhotoItem>> {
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
                    putAll(extraFilterParams)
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
                    return@safeCall DsmResult.Success(parsePhotoItems(list, targetSpace))
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
    }

    private fun parsePhotoItems(list: JsonArray, targetSpace: PhotoSpace): List<PhotoItem> =
        list.mapNotNull { el ->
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
                space = targetSpace,
            )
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
        thumbnailType: String = "unit",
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
                put("type", thumbnailType)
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

    suspend fun getItemDetail(item: PhotoItem): DsmResult<PhotoDetailInfo> {
        val spec = if (item.space == PhotoSpace.SHARED) {
            CoreApiSpecs.PhotosTeamBrowse
        } else {
            CoreApiSpecs.PhotosBrowse
        }
        val resolved = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))
        val candidates = listOf(resolved.version, 2, 1).distinct().map { ver ->
            resolved.copy(version = ver)
        }
        val additionalSets = listOf(
            """["thumbnail","resolution","orientation","exif","tag","description","gps","address","video_meta","rating"]""",
            """["thumbnail","resolution","exif","description","address"]""",
        )

        return safeCall(spec.apiName) {
            var lastError: DsmError? = null
            for (additionalParam in additionalSets) {
                var paramRejected = false
                for (endpoint in candidates) {
                    val raw = client.postAuthenticatedForm(
                        endpoint = endpoint,
                        method = "get",
                        extraParams = mapOf(
                            "id" to "[${item.id}]",
                            "additional" to additionalParam,
                        ),
                    )
                    val envelope = DsmJson.decodeFromString(
                        SynoEnvelope.serializer(JsonElement.serializer()),
                        raw,
                    )
                    if (envelope.success && envelope.data != null) {
                        val dataObj = envelope.data as? JsonObject
                        val list = dataObj?.get("list") as? JsonArray
                        val obj = list?.firstOrNull() as? JsonObject
                        if (obj != null) {
                            return@safeCall DsmResult.Success(parsePhotoDetail(obj, item))
                        }
                        return@safeCall DsmResult.Success(fallbackPhotoDetail(item))
                    }
                    lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                    val code = envelope.error?.code
                    if (code == 120 || code == 101) {
                        paramRejected = true
                        break
                    }
                    if (code != 103 && code != 104) break
                }
                if (!paramRejected) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
    }

    suspend fun deleteItem(item: PhotoItem): DsmResult<Unit> {
        val spec = if (item.space == PhotoSpace.SHARED) {
            CoreApiSpecs.PhotosTeamBrowse
        } else {
            CoreApiSpecs.PhotosBrowse
        }
        val resolved = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))
        val candidates = listOf(1, resolved.version, 2).distinct().map { ver ->
            resolved.copy(version = ver)
        }

        return safeCall(spec.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "delete",
                    extraParams = mapOf("id" to "[${item.id}]"),
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(JsonElement.serializer()),
                    raw,
                )
                if (envelope.success) {
                    return@safeCall DsmResult.Success(Unit)
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
    }

    private fun fallbackPhotoDetail(item: PhotoItem): PhotoDetailInfo = PhotoDetailInfo(
        id = item.id,
        filename = item.filename,
        type = item.type,
        space = item.space,
        fileSizeBytes = item.fileSizeBytes,
        timeEpochSec = item.timeEpochSec,
        width = item.width,
        height = item.height,
        unitId = item.unitId,
        cacheKey = item.cacheKey,
    )

    private fun parsePhotoDetail(obj: JsonObject, fallback: PhotoItem): PhotoDetailInfo {
        val additional = obj["additional"] as? JsonObject
        val thumb = additional?.get("thumbnail") as? JsonObject
        val res = additional?.get("resolution") as? JsonObject
        val exif = additional?.get("exif") as? JsonObject
        val addressObj = additional?.get("address") as? JsonObject
        val gpsObj = additional?.get("gps") as? JsonObject
        val videoMeta = additional?.get("video_meta") as? JsonObject
        val tagsArray = additional?.get("tag") as? JsonArray

        val addressParts = if (addressObj != null) {
            listOf(
                addressObj.str("country"),
                addressObj.str("state"),
                addressObj.str("county"),
                addressObj.str("city"),
                addressObj.str("town"),
                addressObj.str("district"),
                addressObj.str("village"),
                addressObj.str("route"),
                addressObj.str("landmark"),
            ).filter { it.isNotBlank() }.distinct()
        } else {
            emptyList()
        }

        val tags = tagsArray?.mapNotNull { el ->
            (el as? JsonObject)?.str("name")?.takeIf { it.isNotBlank() }
        }?.distinct().orEmpty()

        return PhotoDetailInfo(
            id = obj.long("id") ?: fallback.id,
            filename = obj.str("filename").ifBlank { fallback.filename },
            type = obj.str("type").ifBlank { fallback.type },
            space = fallback.space,
            fileSizeBytes = obj.long("filesize") ?: fallback.fileSizeBytes,
            timeEpochSec = obj.long("time") ?: fallback.timeEpochSec,
            width = res?.int("width") ?: fallback.width,
            height = res?.int("height") ?: fallback.height,
            unitId = thumb?.long("unit_id") ?: fallback.unitId,
            cacheKey = thumb?.str("cache_key").orEmpty().ifBlank { fallback.cacheKey },
            orientation = additional?.int("orientation"),
            description = additional?.str("description").orEmpty(),
            rating = additional?.int("rating") ?: 0,
            camera = exif?.str("camera").orEmpty(),
            lens = exif?.str("lens").orEmpty(),
            aperture = exif?.str("aperture").orEmpty(),
            exposureTime = exif?.str("exposure_time").orEmpty(),
            iso = exif?.str("iso").orEmpty(),
            focalLength = exif?.str("focal_length").orEmpty(),
            address = addressParts.joinToString(" · "),
            latitude = gpsObj?.double("latitude"),
            longitude = gpsObj?.double("longitude"),
            tags = tags,
            durationMs = videoMeta?.long("duration"),
            videoCodec = videoMeta?.str("video_codec").orEmpty(),
            audioCodec = videoMeta?.str("audio_codec").orEmpty(),
        )
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.double(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull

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
