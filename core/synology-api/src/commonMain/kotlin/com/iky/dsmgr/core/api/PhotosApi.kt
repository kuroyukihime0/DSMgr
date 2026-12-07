package com.iky.dsmgr.core.api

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
    ): DsmResult<List<PhotoItem>> = when (
        val res = listItemsPage(
            space = space,
            albumId = albumId,
            folderId = folderId,
            offset = offset,
            limit = limit,
            extraFilterParams = extraFilterParams,
            includeTotalCount = false,
        )
    ) {
        is DsmResult.Success -> DsmResult.Success(res.data.items)
        is DsmResult.Failure -> res
    }

    suspend fun listItemsPage(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        albumId: Long? = null,
        folderId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
        extraFilterParams: Map<String, String> = emptyMap(),
        includeTotalCount: Boolean = (offset == 0),
        endTimeSec: Long? = null,
    ): DsmResult<PhotoPage<PhotoItem>> {
        val spec = if (space == PhotoSpace.SHARED && albumId == null) {
            CoreApiSpecs.PhotosTeamBrowse
        } else {
            CoreApiSpecs.PhotosBrowse
        }
        return queryItemsPageBySpec(
            spec = spec,
            targetSpace = if (albumId != null) PhotoSpace.PERSONAL else space,
            offset = offset,
            limit = limit,
            extraFilterParams = buildMap {
                if (albumId != null) put("album_id", albumId.toString())
                if (folderId != null) put("folder_id", folderId.toString())
                if (endTimeSec != null && endTimeSec > 0L) {
                    put("start_time", "0")
                    put("end_time", endTimeSec.toString())
                }
                putAll(extraFilterParams)
            },
            includeTotalCount = includeTotalCount && endTimeSec == null,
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
        space: PhotoSpace = PhotoSpace.PERSONAL,
        memberItemIds: List<Long> = emptyList(),
    ): DsmResult<List<PhotoItem>> = when (
        val res = listSystemAlbumItemsPage(
            kind = kind,
            categoryId = categoryId,
            offset = offset,
            limit = limit,
            includeTotalCount = false,
            space = space,
            memberItemIds = memberItemIds,
        )
    ) {
        is DsmResult.Success -> DsmResult.Success(res.data.items)
        is DsmResult.Failure -> res
    }

    suspend fun listSystemAlbumItemsPage(
        kind: PhotoSystemAlbumKind,
        categoryId: Long? = null,
        offset: Int = 0,
        limit: Int = 60,
        includeTotalCount: Boolean = (offset == 0),
        space: PhotoSpace = PhotoSpace.PERSONAL,
        memberItemIds: List<Long> = emptyList(),
    ): DsmResult<PhotoPage<PhotoItem>> = when (kind) {
        PhotoSystemAlbumKind.RECENTLY_ADDED -> {
            if (client.registry.resolve(CoreApiSpecs.PhotosRecentlyAdded) != null) {
                queryItemsPageBySpec(
                    spec = CoreApiSpecs.PhotosRecentlyAdded,
                    targetSpace = PhotoSpace.PERSONAL,
                    offset = offset,
                    limit = limit,
                    includeTotalCount = includeTotalCount,
                )
            } else {
                listItemsPage(
                    space = PhotoSpace.PERSONAL,
                    offset = offset,
                    limit = limit,
                    extraFilterParams = mapOf("sort_by" to "takentime", "sort_direction" to "desc"),
                    includeTotalCount = includeTotalCount,
                )
            }
        }

        PhotoSystemAlbumKind.FAVORITES -> listFavoriteItemsPage(
            offset = offset,
            limit = limit,
            includeTotalCount = includeTotalCount,
        )

        PhotoSystemAlbumKind.VIDEOS -> listItemsPage(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = mapOf("type" to "video"),
            includeTotalCount = includeTotalCount,
        )

        PhotoSystemAlbumKind.SIMILAR -> listSimilarGroupItemsPage(
            groupId = categoryId,
            space = space,
            memberItemIds = memberItemIds,
            offset = offset,
            limit = limit,
        )

        PhotoSystemAlbumKind.PEOPLE -> listItemsPage(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = categoryId?.let { mapOf("person_id" to it.toString()) } ?: emptyMap(),
            includeTotalCount = includeTotalCount,
        )

        PhotoSystemAlbumKind.CONCEPTS -> listItemsPage(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = categoryId?.let { mapOf("concept_id" to it.toString()) } ?: emptyMap(),
            includeTotalCount = includeTotalCount,
        )

        PhotoSystemAlbumKind.PLACES -> listItemsPage(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = categoryId?.let { mapOf("geocoding_id" to it.toString()) } ?: emptyMap(),
            includeTotalCount = includeTotalCount,
        )

        PhotoSystemAlbumKind.TAGS -> listItemsPage(
            space = PhotoSpace.PERSONAL,
            offset = offset,
            limit = limit,
            extraFilterParams = categoryId?.let { mapOf("general_tag_id" to it.toString()) } ?: emptyMap(),
            includeTotalCount = includeTotalCount,
        )
    }

    private fun isFallbackEligible(error: DsmError): Boolean = when (error) {
        is DsmError.ApiUnsupported -> true
        is DsmError.ServerError -> error.code in setOf(101, 102, 103, 104, 120)
        else -> false
    }

    private suspend fun listFavoriteItemsPage(
        offset: Int,
        limit: Int,
        includeTotalCount: Boolean,
    ): DsmResult<PhotoPage<PhotoItem>> {
        var lastError: DsmError? = null
        // 1. Preferred: SYNO.Foto.Browse.Item method=list_with_filter (DSM 7.2+ official Favorites filter)
        if (client.registry.resolve(CoreApiSpecs.PhotosBrowse) != null) {
            val filterCandidates = listOf(
                mapOf("favorite" to "true"),
                mapOf("favorite" to """["true"]"""),
            )
            for (filterParams in filterCandidates) {
                val res = queryItemsPageBySpec(
                    spec = CoreApiSpecs.PhotosBrowse,
                    targetSpace = PhotoSpace.PERSONAL,
                    offset = offset,
                    limit = limit,
                    extraFilterParams = filterParams,
                    method = "list_with_filter",
                    countMethod = "count_with_filter",
                    includeTotalCount = includeTotalCount,
                )
                if (res is DsmResult.Success) return res
                val err = (res as DsmResult.Failure).error
                if (!isFallbackEligible(err)) return res
                lastError = err
            }
        }
        // 2. Fallback: dedicated SYNO.Foto.Favorite (v1) endpoint — never fall back to unfiltered Browse.Item list!
        if (client.registry.resolve(CoreApiSpecs.PhotosFavorite) != null) {
            val favWithAdd = queryItemsPageBySpec(
                spec = CoreApiSpecs.PhotosFavorite,
                targetSpace = PhotoSpace.PERSONAL,
                offset = offset,
                limit = limit,
                includeTotalCount = includeTotalCount,
            )
            if (favWithAdd is DsmResult.Success) return favWithAdd
            val firstErr = (favWithAdd as DsmResult.Failure).error
            if (!isFallbackEligible(firstErr)) return favWithAdd
            lastError = firstErr

            val favPlain = queryItemsPageBySpec(
                spec = CoreApiSpecs.PhotosFavorite,
                targetSpace = PhotoSpace.PERSONAL,
                offset = offset,
                limit = limit,
                includeAdditional = false,
                includeTotalCount = includeTotalCount,
            )
            if (favPlain is DsmResult.Success) return favPlain
            return favPlain
        }
        return DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(CoreApiSpecs.PhotosFavorite.apiName))
    }

    private suspend fun listSimilarGroupItemsPage(
        groupId: Long?,
        space: PhotoSpace,
        memberItemIds: List<Long>,
        offset: Int,
        limit: Int,
    ): DsmResult<PhotoPage<PhotoItem>> {
        var resolvedSpace = space
        val resolvedIds = if (memberItemIds.isNotEmpty()) {
            memberItemIds
        } else if (groupId != null) {
            when (val groupsRes = listSimilarGroupsPage(offset = 0, limit = 500)) {
                is DsmResult.Success -> {
                    val matched = groupsRes.data.items.firstOrNull { it.id == groupId }
                    if (matched != null) resolvedSpace = matched.space
                    matched?.memberItemIds.orEmpty()
                }
                is DsmResult.Failure -> return groupsRes
            }
        } else {
            emptyList()
        }
        if (resolvedIds.isEmpty()) {
            return DsmResult.Success(PhotoPage(emptyList(), 0))
        }
        val pageIds = resolvedIds.drop(offset).take(limit)
        if (pageIds.isEmpty()) {
            return DsmResult.Success(PhotoPage(emptyList(), resolvedIds.size))
        }
        return when (val fetched = getItemsByIds(space = resolvedSpace, itemIds = pageIds)) {
            is DsmResult.Success -> DsmResult.Success(PhotoPage(fetched.data, resolvedIds.size))
            is DsmResult.Failure -> fetched
        }
    }

    private suspend fun getItemsByIds(
        space: PhotoSpace,
        itemIds: List<Long>,
    ): DsmResult<List<PhotoItem>> {
        if (itemIds.isEmpty()) return DsmResult.Success(emptyList())
        val spec = if (space == PhotoSpace.SHARED) {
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
            val byId = LinkedHashMap<Long, PhotoItem>(itemIds.size)
            var activeEndpoint: ResolvedEndpoint? = null
            for (chunk in itemIds.chunked(100)) {
                val endpointsToTry = activeEndpoint?.let { listOf(it) } ?: candidates
                var chunkFetched = false
                var lastError: DsmError? = null
                for (endpoint in endpointsToTry) {
                    val raw = client.postAuthenticatedForm(
                        endpoint = endpoint,
                        method = "get",
                        extraParams = mapOf(
                            "id" to "[${chunk.joinToString(",")}]",
                            "additional" to """["thumbnail","resolution"]""",
                        ),
                    )
                    val envelope = DsmJson.decodeFromString(
                        SynoEnvelope.serializer(JsonElement.serializer()),
                        raw,
                    )
                    if (envelope.success && envelope.data != null) {
                        val dataObj = envelope.data as? JsonObject
                        val list = (dataObj?.get("list") as? JsonArray) ?: JsonArray(emptyList())
                        parsePhotoItems(list, space).forEach { item -> byId[item.id] = item }
                        activeEndpoint = endpoint
                        chunkFetched = true
                        break
                    }
                    lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                    val code = envelope.error?.code
                    if (code != 103 && code != 104) break
                }
                if (!chunkFetched) {
                    return@safeCall DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
                }
            }
            val ordered = itemIds.mapNotNull { byId[it] }
            DsmResult.Success(ordered)
        }
    }

    private suspend fun listSimilarGroupsPage(
        offset: Int,
        limit: Int,
    ): DsmResult<PhotoPage<PhotoCategoryItem>> {
        val spec = if (client.registry.resolve(CoreApiSpecs.PhotosSimilarItem) != null) {
            CoreApiSpecs.PhotosSimilarItem
        } else {
            CoreApiSpecs.PhotosTeamSimilarItem
        }
        val targetSpace = if (spec == CoreApiSpecs.PhotosTeamSimilarItem) PhotoSpace.SHARED else PhotoSpace.PERSONAL
        val resolved = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))
        val candidates = listOf(resolved.version, 2, 1).distinct().map { ver ->
            resolved.copy(version = ver)
        }

        // SYNO.Foto.Browse.SimilarItem.list returns the stacked timeline where only top-pick rows
        // carry a nested `similar` object (`id`, `count`, `top_pick`, `item_id`). Ungrouped photos
        // have no `similar` key and must be skipped.
        val scanBatchSize = 500
        val maxScanPages = 20
        return safeCall(spec.apiName) {
            val groups = mutableListOf<PhotoCategoryItem>()
            val seenGroupIds = mutableSetOf<Long>()
            var activeEndpoint: ResolvedEndpoint? = null
            var scanOffset = 0

            for (pageIndex in 0 until maxScanPages) {
                val endpointsToTry = activeEndpoint?.let { listOf(it) } ?: candidates
                var pageRows: JsonArray? = null
                var lastError: DsmError? = null
                for (endpoint in endpointsToTry) {
                    val raw = client.postAuthenticatedForm(
                        endpoint = endpoint,
                        method = "list",
                        extraParams = mapOf(
                            "offset" to scanOffset.toString(),
                            "limit" to scanBatchSize.toString(),
                            "additional" to """["thumbnail"]""",
                        ),
                    )
                    val envelope = DsmJson.decodeFromString(
                        SynoEnvelope.serializer(JsonElement.serializer()),
                        raw,
                    )
                    if (envelope.success && envelope.data != null) {
                        val dataObj = envelope.data as? JsonObject
                        pageRows = (dataObj?.get("list") as? JsonArray) ?: JsonArray(emptyList())
                        activeEndpoint = endpoint
                        break
                    }
                    lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                    val code = envelope.error?.code
                    if (code != 103 && code != 104) break
                }
                val rows = pageRows
                    ?: return@safeCall DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))

                for (el in rows) {
                    val obj = el as? JsonObject ?: continue
                    val additional = obj["additional"] as? JsonObject
                    val thumb = additional?.get("thumbnail") as? JsonObject
                    val similarObj = (obj["similar"] as? JsonObject) ?: (additional?.get("similar") as? JsonObject)

                    if (similarObj != null) {
                        val groupId = similarObj.long("id") ?: obj.long("id") ?: continue
                        if (!seenGroupIds.add(groupId)) continue
                        val memberIds = parseLongArray(similarObj["item_id"]).ifEmpty {
                            parseLongArray(similarObj["item_ids"])
                        }
                        val count = maxOf(similarObj.int("count") ?: 0, memberIds.size)
                        if (count <= 1) continue
                        val coverId = thumb?.long("unit_id")
                            ?: similarObj.long("top_pick")
                            ?: obj.long("id")
                        val name = obj.str("filename").ifBlank { "#${groups.size + 1}" }
                        groups += PhotoCategoryItem(
                            id = groupId,
                            name = name,
                            itemCount = count,
                            coverUnitId = coverId,
                            coverCacheKey = thumb?.str("cache_key").orEmpty(),
                            coverThumbnailType = "unit",
                            kind = PhotoSystemAlbumKind.SIMILAR,
                            space = targetSpace,
                            memberItemIds = memberIds,
                        )
                    } else {
                        val explicitGroupId = obj.long("group_id") ?: obj.long("similar_group_id") ?: continue
                        if (!seenGroupIds.add(explicitGroupId)) continue
                        val memberIds = parseLongArray(obj["item_id"]).ifEmpty {
                            (obj["items"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.long("id") }.orEmpty()
                        }
                        val count = maxOf(obj.int("item_count") ?: obj.int("count") ?: 0, memberIds.size)
                        if (count <= 1) continue
                        val coverId = thumb?.long("unit_id") ?: obj.long("cover_unit_id") ?: obj.long("id")
                        val name = obj.str("name").ifBlank { obj.str("filename") }.ifBlank { "#${groups.size + 1}" }
                        groups += PhotoCategoryItem(
                            id = explicitGroupId,
                            name = name,
                            itemCount = count,
                            coverUnitId = coverId,
                            coverCacheKey = thumb?.str("cache_key").orEmpty(),
                            coverThumbnailType = "unit",
                            kind = PhotoSystemAlbumKind.SIMILAR,
                            space = targetSpace,
                            memberItemIds = memberIds,
                        )
                    }
                }

                if (rows.size < scanBatchSize) break
                scanOffset += rows.size
            }

            val sliced = groups.drop(offset).take(limit)
            DsmResult.Success(PhotoPage(sliced, groups.size))
        }
    }

    private fun parseLongArray(element: JsonElement?): List<Long> =
        (element as? JsonArray)?.mapNotNull { el ->
            (el as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
        }.orEmpty()

    suspend fun listSystemCategories(
        kind: PhotoSystemAlbumKind,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<List<PhotoCategoryItem>> = when (
        val res = listSystemCategoriesPage(kind, offset, limit, includeTotalCount = false)
    ) {
        is DsmResult.Success -> DsmResult.Success(res.data.items)
        is DsmResult.Failure -> res
    }

    suspend fun listSystemCategoriesPage(
        kind: PhotoSystemAlbumKind,
        offset: Int = 0,
        limit: Int = 100,
        includeTotalCount: Boolean = (offset == 0),
    ): DsmResult<PhotoPage<PhotoCategoryItem>> {
        if (kind == PhotoSystemAlbumKind.SIMILAR) {
            return listSimilarGroupsPage(offset = offset, limit = limit)
        }
        val spec = when (kind) {
            PhotoSystemAlbumKind.PEOPLE -> CoreApiSpecs.PhotosPerson
            PhotoSystemAlbumKind.CONCEPTS -> CoreApiSpecs.PhotosConcept
            PhotoSystemAlbumKind.PLACES -> CoreApiSpecs.PhotosGeocoding
            PhotoSystemAlbumKind.TAGS -> CoreApiSpecs.PhotosGeneralTag
            else -> return DsmResult.Success(PhotoPage(emptyList(), 0))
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
                    val mapped = list.mapIndexedNotNull { idx, el ->
                        val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                        val id = if (kind == PhotoSystemAlbumKind.SIMILAR) {
                            obj.long("group_id") ?: obj.long("similar_group_id") ?: obj.long("id")
                        } else {
                            obj.long("id")
                        } ?: return@mapIndexedNotNull null
                        val name = if (kind == PhotoSystemAlbumKind.SIMILAR) {
                            obj.str("name")
                                .ifBlank { obj.str("filename") }
                                .ifBlank { "#${offset + idx + 1}" }
                        } else {
                            obj.str("name")
                                .ifBlank { obj.str("second_level") }
                                .ifBlank { obj.str("first_level") }
                                .ifBlank { obj.str("country") }
                                .ifBlank { "#$id" }
                        }
                        val additional = obj["additional"] as? JsonObject
                        val thumb = additional?.get("thumbnail") as? JsonObject
                        val isPersonThumb = kind == PhotoSystemAlbumKind.PEOPLE && thumb != null
                        val coverId = if (isPersonThumb) {
                            thumb.long("person_id") ?: id
                        } else {
                            thumb?.long("unit_id")
                                ?: obj.long("cover_unit_id")
                                ?: if (kind == PhotoSystemAlbumKind.SIMILAR) obj.long("id") else null
                        }
                        val thumbType = if (isPersonThumb) "person" else "unit"
                        val count = obj.int("item_count")
                            ?: obj.int("count")
                            ?: (obj["items"] as? JsonArray)?.size
                            ?: 0
                        PhotoCategoryItem(
                            id = id,
                            name = name,
                            itemCount = count,
                            coverUnitId = coverId,
                            coverCacheKey = thumb?.str("cache_key").orEmpty(),
                            coverThumbnailType = thumbType,
                            kind = kind,
                            space = if (spec == CoreApiSpecs.PhotosTeamSimilarItem) PhotoSpace.SHARED else PhotoSpace.PERSONAL,
                        )
                    }
                    val total = dataObj?.int("total")
                        ?: dataObj?.int("count")
                        ?: if (includeTotalCount) fetchCount(endpoint, "count") else null
                    return@safeCall DsmResult.Success(PhotoPage(mapped, total))
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
    }

    private suspend fun queryItemsPageBySpec(
        spec: SynoApiSpec,
        targetSpace: PhotoSpace,
        offset: Int,
        limit: Int,
        extraFilterParams: Map<String, String> = emptyMap(),
        method: String = "list",
        countMethod: String = "count",
        includeAdditional: Boolean = true,
        includeTotalCount: Boolean = (offset == 0),
    ): DsmResult<PhotoPage<PhotoItem>> {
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
                    if (includeAdditional) {
                        put("additional", """["thumbnail","resolution"]""")
                    }
                    putAll(extraFilterParams)
                }
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = method,
                    extraParams = params,
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(JsonElement.serializer()),
                    raw,
                )
                if (envelope.success && envelope.data != null) {
                    val dataObj = envelope.data as? JsonObject
                    val list = (dataObj?.get("list") as? JsonArray) ?: JsonArray(emptyList())
                    val items = parsePhotoItems(list, targetSpace)
                    val total = dataObj?.int("total")
                        ?: dataObj?.int("count")
                        ?: if (includeTotalCount) {
                            fetchCount(endpoint, countMethod, extraFilterParams)
                        } else {
                            null
                        }
                    return@safeCall DsmResult.Success(PhotoPage(items, total))
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
    }

    private suspend fun fetchCount(
        endpoint: ResolvedEndpoint,
        countMethod: String,
        extraParams: Map<String, String> = emptyMap(),
    ): Int? = try {
        val raw = client.postAuthenticatedForm(
            endpoint = endpoint,
            method = countMethod,
            extraParams = extraParams,
            requestTimeoutMillis = 5_000L,
        )
        val envelope = DsmJson.decodeFromString(
            SynoEnvelope.serializer(JsonElement.serializer()),
            raw,
        )
        if (envelope.success && envelope.data != null) {
            val dataObj = envelope.data as? JsonObject
            dataObj?.int("count") ?: dataObj?.int("total")
        } else {
            null
        }
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        null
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
    ): DsmResult<List<PhotoFolder>> = when (
        val res = listFoldersPage(space, parentId, offset, limit, includeTotalCount = false)
    ) {
        is DsmResult.Success -> DsmResult.Success(res.data.items)
        is DsmResult.Failure -> res
    }

    suspend fun listFoldersPage(
        space: PhotoSpace = PhotoSpace.PERSONAL,
        parentId: Long? = null,
        offset: Int = 0,
        limit: Int = 100,
        includeTotalCount: Boolean = (offset == 0),
    ): DsmResult<PhotoPage<PhotoFolder>> {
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
                    val countParams = parentId?.let { mapOf("id" to it.toString()) } ?: emptyMap()
                    val total = dataObj?.int("total")
                        ?: dataObj?.int("count")
                        ?: if (includeTotalCount) fetchCount(endpoint, "count", countParams) else null
                    return@safeCall DsmResult.Success(PhotoPage(mapped, total))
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
                            val folderId = obj.long("folder_id")
                            val folderPath = folderId?.let { resolveFolderPath(item.space, it) }
                            val detail = parsePhotoDetail(obj, item)
                            val fullPath = buildPhotoFullPath(item.space, folderPath, detail.filename)
                            return@safeCall DsmResult.Success(detail.copy(filePath = fullPath))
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

    private suspend fun resolveFolderPath(space: PhotoSpace, folderId: Long): String? {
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
                    extraParams = mapOf("id" to folderId.toString()),
                )
                val envelope = DsmJson.decodeFromString(
                    SynoEnvelope.serializer(JsonElement.serializer()),
                    raw,
                )
                if (envelope.success && envelope.data != null) {
                    val dataObj = envelope.data as? JsonObject
                    val folderObj = dataObj?.get("folder") as? JsonObject
                    val path = folderObj?.str("name")?.takeIf { it.isNotBlank() }
                        ?: dataObj?.str("name")?.takeIf { it.isNotBlank() }
                    if (path != null) return path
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

    private fun buildPhotoFullPath(space: PhotoSpace, folderPath: String?, filename: String): String {
        val rootPrefix = if (space == PhotoSpace.SHARED) "/photo" else "/Photos"
        val cleanName = filename.trimStart('/')
        val cleanFolder = folderPath?.trim()?.trimEnd('/')
        return when {
            cleanFolder.isNullOrEmpty() || cleanFolder == "/" -> "$rootPrefix/$cleanName"
            cleanFolder.equals(rootPrefix, ignoreCase = true) -> "$rootPrefix/$cleanName"
            cleanFolder.startsWith("$rootPrefix/", ignoreCase = true) -> "$cleanFolder/$cleanName"
            cleanFolder.startsWith("/") -> "$rootPrefix$cleanFolder/$cleanName"
            else -> "$rootPrefix/$cleanFolder/$cleanName"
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

    suspend fun createAlbum(
        name: String,
        itemIds: List<Long> = emptyList(),
    ): DsmResult<PhotoAlbum> {
        val resolved = client.registry.resolve(CoreApiSpecs.PhotosNormalAlbum)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.PhotosNormalAlbum.apiName))
        val candidates = listOf(resolved.version, 2, 1)
            .filter { it <= resolved.version }
            .distinct()
            .map { resolved.copy(version = it) }

        return safeCall(CoreApiSpecs.PhotosNormalAlbum.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val params = buildMap {
                    put("name", name.trim())
                    put("item", itemIds.joinToString(separator = ",", prefix = "[", postfix = "]"))
                }
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "create",
                    extraParams = params,
                )
                val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
                if (envelope.success) {
                    val dataObj = envelope.data as? JsonObject
                    val albumObj = (dataObj?.get("album") as? JsonObject) ?: dataObj
                    val id = albumObj?.long("id") ?: 0L
                    return@safeCall DsmResult.Success(
                        PhotoAlbum(
                            id = id,
                            name = albumObj?.str("name")?.ifBlank { name.trim() } ?: name.trim(),
                            itemCount = albumObj?.int("item_count") ?: itemIds.size,
                            shared = albumObj?.bool("shared") ?: false,
                        ),
                    )
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(CoreApiSpecs.PhotosNormalAlbum.apiName))
        }
    }

    suspend fun addItemsToAlbum(
        albumId: Long,
        itemIds: List<Long>,
    ): DsmResult<Unit> {
        if (itemIds.isEmpty()) return DsmResult.Success(Unit)
        val resolved = client.registry.resolve(CoreApiSpecs.PhotosNormalAlbum)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.PhotosNormalAlbum.apiName))
        val candidates = listOf(resolved.version, 2, 1)
            .filter { it <= resolved.version }
            .distinct()
            .map { resolved.copy(version = it) }

        return safeCall(CoreApiSpecs.PhotosNormalAlbum.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "add_item",
                    extraParams = mapOf(
                        "id" to albumId.toString(),
                        "item" to itemIds.joinToString(separator = ",", prefix = "[", postfix = "]"),
                    ),
                )
                val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
                if (envelope.success) {
                    return@safeCall DsmResult.Success(Unit)
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(CoreApiSpecs.PhotosNormalAlbum.apiName))
        }
    }

    suspend fun searchItems(
        keyword: String,
        space: PhotoSpace = PhotoSpace.PERSONAL,
        offset: Int = 0,
        limit: Int = 100,
    ): DsmResult<List<PhotoItem>> {
        val clean = keyword.trim()
        if (clean.isEmpty()) return DsmResult.Success(emptyList())
        val spec = if (space == PhotoSpace.SHARED) CoreApiSpecs.PhotosTeamSearch else CoreApiSpecs.PhotosSearch
        val resolved = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))
        val candidates = listOf(resolved.version, 2, 1)
            .filter { it <= resolved.version }
            .distinct()
            .map { resolved.copy(version = it) }

        return safeCall(spec.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "list_item",
                    extraParams = mapOf(
                        "keyword" to clean,
                        "offset" to offset.toString(),
                        "limit" to limit.toString(),
                        "additional" to """["thumbnail","resolution","orientation"]""",
                    ),
                )
                val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
                if (envelope.success && envelope.data != null) {
                    val dataObj = envelope.data as? JsonObject
                    val list = (dataObj?.get("list") as? JsonArray) ?: JsonArray(emptyList())
                    return@safeCall DsmResult.Success(parsePhotoItems(list, space))
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
    }

    suspend fun uploadPhoto(
        space: PhotoSpace,
        fileName: String,
        bytes: ByteArray,
        folderId: Long? = null,
    ): DsmResult<Unit> {
        val spec = if (space == PhotoSpace.SHARED) {
            CoreApiSpecs.PhotosTeamUploadItem
        } else {
            CoreApiSpecs.PhotosUploadItem
        }
        val resolved = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))

        val candidates = listOf(resolved.version, 2, 1)
            .filter { it <= resolved.version }
            .distinct()
            .map { resolved.copy(version = it) }

        return safeCall(spec.apiName) {
            val fields = buildMap {
                put("name", fileName)
                put("filename", fileName)
                put("duplicate", "rename")
                if (folderId != null && folderId > 0L) {
                    put("target_folder_id", folderId.toString())
                }
            }
            val primaryMethod = if (folderId != null && folderId > 0L) "upload_to_folder" else "upload"
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val raw = client.uploadAuthenticatedMultipart(
                    endpoint = endpoint,
                    method = primaryMethod,
                    fields = fields,
                    fileName = fileName,
                    fileBytes = bytes,
                )
                val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
                if (envelope.success) {
                    return@safeCall DsmResult.Success(Unit)
                }
                if (envelope.error?.code == 103 && primaryMethod == "upload_to_folder") {
                    val fallbackRaw = client.uploadAuthenticatedMultipart(
                        endpoint = endpoint,
                        method = "upload",
                        fields = fields,
                        fileName = fileName,
                        fileBytes = bytes,
                    )
                    val fallbackEnv = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), fallbackRaw)
                    if (fallbackEnv.success) {
                        return@safeCall DsmResult.Success(Unit)
                    }
                    lastError = SynoErrorMapper.map(endpoint.apiName, fallbackEnv.error)
                    if (fallbackEnv.error?.code != 104) break
                    continue
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                if (envelope.error?.code != 104) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
    }

    suspend fun listTimelineMonths(
        space: PhotoSpace = PhotoSpace.PERSONAL,
    ): DsmResult<List<PhotoTimelineMonth>> {
        val spec = if (space == PhotoSpace.SHARED) {
            CoreApiSpecs.PhotosTeamTimeline
        } else {
            CoreApiSpecs.PhotosTimeline
        }
        val resolved = client.registry.resolve(spec)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(spec.apiName))
        val candidates = listOf(resolved.version, 2, 1)
            .filter { it <= resolved.version }
            .distinct()
            .map { resolved.copy(version = it) }

        return safeCall(spec.apiName) {
            var lastError: DsmError? = null
            for (endpoint in candidates) {
                val raw = client.postAuthenticatedForm(
                    endpoint = endpoint,
                    method = "get",
                    extraParams = mapOf(
                        "timeline_group_unit" to "month",
                    ),
                )
                val envelope = DsmJson.decodeFromString(SynoEnvelope.serializer(JsonElement.serializer()), raw)
                if (envelope.success && envelope.data != null) {
                    val dataObj = envelope.data as? JsonObject
                    val countsByYm = LinkedHashMap<Pair<Int, Int>, Int>()
                    val sections = (dataObj?.get("section") as? JsonArray)
                        ?: (dataObj?.get("sections") as? JsonArray)
                    if (sections != null) {
                        sections.forEach { secEl ->
                            val secObj = secEl as? JsonObject ?: return@forEach
                            val list = (secObj["list"] as? JsonArray) ?: return@forEach
                            list.forEach { entryEl ->
                                val entry = entryEl as? JsonObject ?: return@forEach
                                val y = entry.int("year") ?: return@forEach
                                val m = entry.int("month") ?: return@forEach
                                val cnt = entry.int("item_count") ?: entry.int("count") ?: 0
                                if (y > 0 && m in 1..12 && cnt > 0) {
                                    val key = y to m
                                    countsByYm[key] = (countsByYm[key] ?: 0) + cnt
                                }
                            }
                        }
                    } else {
                        val directList = (dataObj?.get("list") as? JsonArray) ?: JsonArray(emptyList())
                        directList.forEach { entryEl ->
                            val entry = entryEl as? JsonObject ?: return@forEach
                            val y = entry.int("year") ?: return@forEach
                            val m = entry.int("month") ?: return@forEach
                            val cnt = entry.int("item_count") ?: entry.int("count") ?: 0
                            if (y > 0 && m in 1..12 && cnt > 0) {
                                val key = y to m
                                countsByYm[key] = (countsByYm[key] ?: 0) + cnt
                            }
                        }
                    }
                    var runningOffset = 0
                    val months = countsByYm.entries
                        .sortedWith(compareByDescending<Map.Entry<Pair<Int, Int>, Int>> { it.key.first }.thenByDescending { it.key.second })
                        .map { (ym, cnt) ->
                            val entry = PhotoTimelineMonth(
                                year = ym.first,
                                month = ym.second,
                                itemCount = cnt,
                                cumulativeOffset = runningOffset,
                            )
                            runningOffset += cnt
                            entry
                        }
                    return@safeCall DsmResult.Success(months)
                }
                lastError = SynoErrorMapper.map(endpoint.apiName, envelope.error)
                val code = envelope.error?.code
                if (code != 103 && code != 104 && code != 120) break
            }
            DsmResult.Failure(lastError ?: DsmError.ApiUnsupported(spec.apiName))
        }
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
