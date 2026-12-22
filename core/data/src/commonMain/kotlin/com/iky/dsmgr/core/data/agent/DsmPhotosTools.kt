package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.data.PhotosRepository
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.PhotoItem
import com.iky.dsmgr.core.model.PhotoSpace
import com.iky.dsmgr.core.model.PhotoSystemAlbumKind
import com.iky.dsmgr.core.model.toLocalizedMessage
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal fun createPhotosTools(
    photosRepository: PhotosRepository,
): List<DsmTool> = listOf(
    ListPhotoAlbumsTool(photosRepository),
    ListPhotoFoldersTool(photosRepository),
    ListPhotosTool(photosRepository),
    SearchPhotosTool(photosRepository),
    ManagePhotoAlbumTool(photosRepository),
    GetPhotoDetailTool(photosRepository),
    ViewPhotoTool(photosRepository),
    DeletePhotoTool(photosRepository),
)

private sealed interface OptionalIdResult {
    data object Absent : OptionalIdResult
    data class Valid(val value: Long) : OptionalIdResult
    data class Invalid(val message: String) : OptionalIdResult
}

private fun parseOptionalPositiveId(args: JsonObject, key: String): OptionalIdResult {
    val raw = args[key] ?: return OptionalIdResult.Absent
    if (raw is JsonNull) return OptionalIdResult.Absent
    val parsed = args.longOrNull(key)
    return if (parsed != null && parsed > 0L) {
        OptionalIdResult.Valid(parsed)
    } else {
        OptionalIdResult.Invalid("Parameter '$key' must be a positive integer.")
    }
}

private fun parsePhotoSpace(raw: String): PhotoSpace? = when (raw.lowercase()) {
    "", "personal" -> PhotoSpace.PERSONAL
    "shared", "team" -> PhotoSpace.SHARED
    else -> null
}

private fun parseSystemAlbumKind(raw: String): PhotoSystemAlbumKind? = when (raw.lowercase()) {
    "recently_added", "recent" -> PhotoSystemAlbumKind.RECENTLY_ADDED
    "favorites", "favorite" -> PhotoSystemAlbumKind.FAVORITES
    "people", "person" -> PhotoSystemAlbumKind.PEOPLE
    "concepts", "concept", "subjects" -> PhotoSystemAlbumKind.CONCEPTS
    "similar", "similar_items" -> PhotoSystemAlbumKind.SIMILAR
    "places", "location", "locations" -> PhotoSystemAlbumKind.PLACES
    "tags", "tag" -> PhotoSystemAlbumKind.TAGS
    "videos", "video" -> PhotoSystemAlbumKind.VIDEOS
    else -> null
}

private class ListPhotoAlbumsTool(
    private val photosRepository: PhotosRepository,
) : DsmTool {
    override val name = "list_photo_albums"
    override val displayTitle = "列出相册与分类"
    override val description = "List user-created Synology Photos albums, or list categories/groups inside a built-in system album (people, concepts, similar, places, tags)."
    override val inputSchema = jsonSchema(
        properties = mapOf(
            "system_category" to stringProp(
                "Optional built-in category/group album to browse instead of custom albums",
                enumValues = listOf("people", "concepts", "similar", "places", "tags"),
            ),
            "offset" to intProp("Pagination offset (default 0)"),
            "limit" to intProp("Max items to return (default 50, max 100)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY

    override fun summaryFor(args: JsonObject): String {
        val cat = args.str("system_category").lowercase()
        return if (cat.isNotBlank()) "列出相册系统分类：$cat" else "列出 Synology Photos 相册"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val offset = args.intOr("offset", 0).coerceAtLeast(0)
        val limit = args.intOr("limit", 50).coerceIn(1, 100)
        val rawCat = args.str("system_category")
        if (rawCat.isNotBlank()) {
            val kind = parseSystemAlbumKind(rawCat)
                ?.takeIf { it.isCategoryList }
                ?: return DsmToolResult.error("Invalid 'system_category'. Use one of: people, concepts, similar, places, tags.")
            return when (val res = photosRepository.listSystemCategories(kind, offset = offset, limit = limit)) {
                is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
                is DsmResult.Success -> {
                    if (res.data.isEmpty()) {
                        DsmToolResult.ok("No categories found in system album '${kind.name.lowercase()}' (offset=$offset).")
                    } else {
                        val text = buildString {
                            appendLine("System album '${kind.name.lowercase()}' categories (offset=$offset, returned=${res.data.size}):")
                            res.data.forEach { c ->
                                appendLine("- category_id=${c.id} | ${c.name} | items=${c.itemCount}")
                            }
                        }
                        DsmToolResult.ok(truncateOutput(text.trim()))
                    }
                }
            }
        }
        return when (val res = photosRepository.listAlbums(offset = offset, limit = limit)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                val text = buildString {
                    appendLine("Built-in system albums available for list_photos(system_album=...): recently_added, favorites, people, concepts, similar, places, tags, videos")
                    if (res.data.isEmpty()) {
                        appendLine("Custom albums: none (offset=$offset).")
                    } else {
                        appendLine("Custom albums (offset=$offset, returned=${res.data.size}):")
                        res.data.forEach { a ->
                            val shared = if (a.shared) "shared" else "private"
                            appendLine("- album_id=${a.id} | ${a.name} | items=${a.itemCount} | $shared")
                        }
                    }
                }
                DsmToolResult.ok(truncateOutput(text.trim()))
            }
        }
    }
}

private class ListPhotoFoldersTool(
    private val photosRepository: PhotosRepository,
) : DsmTool {
    override val name = "list_photo_folders"
    override val displayTitle = "列出相册文件夹"
    override val description = "List folders in Synology Photos Personal Space or Shared Space. Omit parent_id to browse the root level."
    override val inputSchema = jsonSchema(
        properties = mapOf(
            "space" to stringProp("Photo space (default: personal)", enumValues = listOf("personal", "shared")),
            "parent_id" to intProp("Optional parent folder ID (omit for root folder)"),
            "offset" to intProp("Pagination offset (default 0)"),
            "limit" to intProp("Max folders to return (default 50, max 100)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY

    override fun summaryFor(args: JsonObject): String {
        val space = args.str("space").ifBlank { "personal" }
        val parentId = args.longOrNull("parent_id")
        return if (parentId != null) "列出相册文件夹 ($space, parent=$parentId)" else "列出相册根目录文件夹 ($space)"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val space = parsePhotoSpace(args.str("space"))
            ?: return DsmToolResult.error("Invalid 'space'. Use 'personal' or 'shared'.")
        val offset = args.intOr("offset", 0).coerceAtLeast(0)
        val limit = args.intOr("limit", 50).coerceIn(1, 100)
        val parentId = when (val p = parseOptionalPositiveId(args, "parent_id")) {
            is OptionalIdResult.Invalid -> return DsmToolResult.error(p.message)
            is OptionalIdResult.Valid -> p.value
            OptionalIdResult.Absent -> photosRepository.resolveRootFolderId(space)
        }

        return when (val res = photosRepository.listFolders(space = space, parentId = parentId, offset = offset, limit = limit)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No folders found in ${space.name.lowercase()} space (parent_id=${parentId ?: "root"}, offset=$offset).")
                } else {
                    val text = buildString {
                        appendLine("Photo folders (${space.name.lowercase()}, parent_id=${parentId ?: "root"}, returned=${res.data.size}):")
                        res.data.forEach { f ->
                            val shared = if (f.shared) "shared" else "private"
                            appendLine("- folder_id=${f.id} | ${f.name} | parent_id=${f.parentId} | $shared")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
    }
}

private class ListPhotosTool(
    private val photosRepository: PhotosRepository,
) : DsmTool {
    override val name = "list_photos"
    override val displayTitle = "列出照片与视频"
    override val description = "List photos and videos in Synology Photos by space (personal/shared), custom album_id, folder_id, or built-in system_album (with optional category_id)."
    override val inputSchema = jsonSchema(
        properties = mapOf(
            "space" to stringProp("Photo space (default: personal)", enumValues = listOf("personal", "shared")),
            "album_id" to intProp("Optional custom album ID from list_photo_albums"),
            "folder_id" to intProp("Optional folder ID from list_photo_folders"),
            "system_album" to stringProp(
                "Optional built-in system album",
                enumValues = listOf("recently_added", "favorites", "people", "concepts", "similar", "places", "tags", "videos"),
            ),
            "category_id" to intProp("Optional category ID when system_album is people, concepts, similar, places, or tags"),
            "offset" to intProp("Pagination offset (default 0)"),
            "limit" to intProp("Max items to return (default 30, max 100)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY

    override fun summaryFor(args: JsonObject): String {
        val sys = args.str("system_album")
        val albumId = args.longOrNull("album_id")
        val folderId = args.longOrNull("folder_id")
        val space = args.str("space").ifBlank { "personal" }
        return when {
            sys.isNotBlank() -> "列出系统相册照片：$sys"
            albumId != null -> "列出相册 #$albumId 中的照片"
            folderId != null -> "列出文件夹 #$folderId 中的照片 ($space)"
            else -> "列出照片与视频 ($space)"
        }
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val offset = args.intOr("offset", 0).coerceAtLeast(0)
        val limit = args.intOr("limit", 30).coerceIn(1, 100)
        val rawSys = args.str("system_album")
        val rawSpace = args.str("space")
        val albumId = when (val r = parseOptionalPositiveId(args, "album_id")) {
            is OptionalIdResult.Invalid -> return DsmToolResult.error(r.message)
            is OptionalIdResult.Valid -> r.value
            OptionalIdResult.Absent -> null
        }
        val folderId = when (val r = parseOptionalPositiveId(args, "folder_id")) {
            is OptionalIdResult.Invalid -> return DsmToolResult.error(r.message)
            is OptionalIdResult.Valid -> r.value
            OptionalIdResult.Absent -> null
        }
        val categoryId = when (val r = parseOptionalPositiveId(args, "category_id")) {
            is OptionalIdResult.Invalid -> return DsmToolResult.error(r.message)
            is OptionalIdResult.Valid -> r.value
            OptionalIdResult.Absent -> null
        }

        val result = if (rawSys.isNotBlank()) {
            if (albumId != null || folderId != null) {
                return DsmToolResult.error("'system_album' cannot be combined with 'album_id' or 'folder_id'.")
            }
            if (rawSpace.isNotBlank() && parsePhotoSpace(rawSpace) != PhotoSpace.PERSONAL) {
                return DsmToolResult.error("Built-in 'system_album' only supports personal space; omit 'space' or set space='personal'.")
            }
            val kind = parseSystemAlbumKind(rawSys)
                ?: return DsmToolResult.error("Invalid 'system_album'. Use one of: recently_added, favorites, people, concepts, similar, places, tags, videos.")
            if (kind.isCategoryList && categoryId == null) {
                return DsmToolResult.error("System album '${kind.name.lowercase()}' requires 'category_id'. Call list_photo_albums(system_category='${kind.name.lowercase()}') first.")
            }
            if (!kind.isCategoryList && categoryId != null) {
                return DsmToolResult.error("System album '${kind.name.lowercase()}' does not accept 'category_id'.")
            }
            photosRepository.listSystemAlbumItems(kind = kind, categoryId = categoryId, offset = offset, limit = limit)
        } else {
            if (categoryId != null) {
                return DsmToolResult.error("'category_id' can only be used with a category 'system_album' (people, concepts, similar, places, tags).")
            }
            if (albumId != null && folderId != null) {
                return DsmToolResult.error("'album_id' and 'folder_id' cannot be specified together.")
            }
            val space = parsePhotoSpace(rawSpace)
                ?: return DsmToolResult.error("Invalid 'space'. Use 'personal' or 'shared'.")
            photosRepository.listItems(
                space = space,
                albumId = albumId,
                folderId = folderId,
                offset = offset,
                limit = limit,
            )
        }

        return when (result) {
            is DsmResult.Failure -> DsmToolResult.error(result.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (result.data.isEmpty()) {
                    DsmToolResult.ok("No photos or videos found (offset=$offset).")
                } else {
                    val text = buildString {
                        appendLine("Photos/Videos (offset=$offset, returned=${result.data.size}):")
                        result.data.forEach { item ->
                            val dims = if (item.width > 0 && item.height > 0) "${item.width}x${item.height}" else "unknown"
                            val size = formatByteSize(item.fileSizeBytes)
                            val spaceTag = item.space.name.lowercase()
                            appendLine("- id=${item.id} | ${item.filename} | type=${item.type} | $dims | $size | epoch=${item.timeEpochSec} | space=$spaceTag")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
    }
}

private class GetPhotoDetailTool(
    private val photosRepository: PhotosRepository,
) : DsmTool {
    override val name = "get_photo_detail"
    override val displayTitle = "查询照片详细信息"
    override val description = "Fetch detailed metadata and EXIF info for a photo or video (camera, lens, exposure, GPS, address, tags, description, video duration/codec)."
    override val inputSchema = jsonSchema(
        required = listOf("photo_id"),
        properties = mapOf(
            "photo_id" to intProp("Photo or video ID from list_photos"),
            "space" to stringProp("Photo space (default: personal)", enumValues = listOf("personal", "shared")),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY

    override fun summaryFor(args: JsonObject): String {
        val id = args.longOrNull("photo_id")?.toString() ?: "?"
        val space = args.str("space").ifBlank { "personal" }
        return "查询照片 #$id 详细信息 ($space)"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val id = args.longOrNull("photo_id")?.takeIf { it > 0L }
            ?: return DsmToolResult.error("Parameter 'photo_id' (positive integer) is required.")
        val space = parsePhotoSpace(args.str("space"))
            ?: return DsmToolResult.error("Invalid 'space'. Use 'personal' or 'shared'.")
        val stubFilename = "__dsmgr_missing_probe_$id"
        val stub = PhotoItem(id = id, filename = stubFilename, type = "photo", space = space)
        return when (val res = photosRepository.getItemDetail(stub)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                val d = res.data
                val isEmptyFallback = d.filename == stubFilename &&
                    d.fileSizeBytes == 0L &&
                    d.width == 0 &&
                    d.height == 0 &&
                    d.timeEpochSec == 0L &&
                    d.camera.isBlank()
                if (isEmptyFallback) {
                    return DsmToolResult.error("Photo #$id not found in ${space.name.lowercase()} space. Verify photo_id or try the other space.")
                }
                val text = buildString {
                    appendLine("ID: ${d.id}")
                    appendLine("Filename: ${d.filename}")
                    if (d.filePath.isNotBlank()) appendLine("Path: ${d.filePath}")
                    appendLine("Type: ${d.type}")
                    appendLine("Space: ${d.space.name.lowercase()}")
                    if (d.width > 0 && d.height > 0) appendLine("Resolution: ${d.width}x${d.height}")
                    if (d.fileSizeBytes > 0L) appendLine("Size: ${formatByteSize(d.fileSizeBytes)}")
                    if (d.timeEpochSec > 0L) appendLine("Taken Epoch (sec): ${d.timeEpochSec}")
                    if (d.camera.isNotBlank()) appendLine("Camera: ${d.camera}")
                    if (d.lens.isNotBlank()) appendLine("Lens: ${d.lens}")
                    val exposure = listOfNotNull(
                        d.focalLength.takeIf { it.isNotBlank() },
                        d.aperture.takeIf { it.isNotBlank() },
                        d.exposureTime.takeIf { it.isNotBlank() },
                        d.iso.takeIf { it.isNotBlank() }?.let { "ISO $it" },
                    )
                    if (exposure.isNotEmpty()) appendLine("Exposure: ${exposure.joinToString(", ")}")
                    if (d.address.isNotBlank()) appendLine("Address: ${d.address}")
                    if (d.latitude != null && d.longitude != null && (d.latitude != 0.0 || d.longitude != 0.0)) {
                        appendLine("GPS: ${d.latitude}, ${d.longitude}")
                    }
                    if (d.tags.isNotEmpty()) appendLine("Tags: ${d.tags.joinToString(", ")}")
                    if (d.description.isNotBlank()) appendLine("Description: ${d.description}")
                    val durationMs = d.durationMs
                    if (durationMs != null && durationMs > 0L) appendLine("Duration: ${durationMs / 1000L}s")
                    val codecs = listOf(d.videoCodec, d.audioCodec).filter { it.isNotBlank() }
                    if (codecs.isNotEmpty()) appendLine("Codecs: ${codecs.joinToString("/")}")
                }
                DsmToolResult.ok(text.trim())
            }
        }
    }
}

private class ViewPhotoTool(
    private val photosRepository: PhotosRepository,
) : DsmTool {
    override val name = "view_photo"
    override val displayTitle = "查看照片内容"
    override val description = "Fetch a compressed preview image of a Synology Photos item (or video cover thumbnail) and attach it to the next model turn for visual inspection. Requires a vision-capable model."
    override val inputSchema = jsonSchema(
        required = listOf("photo_id"),
        properties = mapOf(
            "photo_id" to intProp("Photo or video ID from list_photos"),
            "space" to stringProp("Photo space (default: personal)", enumValues = listOf("personal", "shared")),
            "quality" to stringProp(
                "Preview resolution: 'standard' (~480px, faster & fewer tokens) or 'high' (~1280px, better for reading text/details)",
                enumValues = listOf("standard", "high"),
            ),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY

    override fun summaryFor(args: JsonObject): String {
        val id = args.longOrNull("photo_id")?.toString() ?: "?"
        val space = args.str("space").ifBlank { "personal" }
        val quality = args.str("quality").ifBlank { "standard" }
        return "读取照片 #$id 画面 ($space, $quality)"
    }

    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun execute(args: JsonObject): DsmToolResult {
        val id = args.longOrNull("photo_id")?.takeIf { it > 0L }
            ?: return DsmToolResult.error("Parameter 'photo_id' (positive integer) is required.")
        val space = parsePhotoSpace(args.str("space"))
            ?: return DsmToolResult.error("Invalid 'space'. Use 'personal' or 'shared'.")
        val quality = args.str("quality").lowercase().ifBlank { "standard" }
        if (quality != "standard" && quality != "high") {
            return DsmToolResult.error("Invalid 'quality'. Use 'standard' or 'high'.")
        }

        val stubFilename = "__dsmgr_missing_probe_$id"
        val stub = PhotoItem(id = id, filename = stubFilename, type = "photo", space = space)
        val detail = when (val res = photosRepository.getItemDetail(stub)) {
            is DsmResult.Failure -> return DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> res.data
        }
        val isEmptyFallback = detail.filename == stubFilename &&
            detail.fileSizeBytes == 0L &&
            detail.width == 0 &&
            detail.height == 0 &&
            detail.timeEpochSec == 0L &&
            detail.camera.isBlank()
        if (isEmptyFallback) {
            return DsmToolResult.error("Photo #$id not found in ${space.name.lowercase()} space. Verify photo_id or try the other space.")
        }

        val candidateSizes = if (quality == "high") listOf("xl", "m", "sm") else listOf("m", "sm")
        var imageBytes: ByteArray? = null
        var detectedMime: String? = null
        var chosenSize = ""
        var lastErr: String? = null
        for (size in candidateSizes) {
            when (
                val res = photosRepository.fetchThumbnailBytes(
                    space = space,
                    unitId = detail.unitId,
                    cacheKey = detail.cacheKey,
                    size = size,
                )
            ) {
                is DsmResult.Success -> {
                    val bytes = res.data
                    if (bytes.isEmpty()) {
                        lastErr = "Empty thumbnail ($size)"
                        continue
                    }
                    val mime = detectAttachedImageMimeType(bytes)
                    if (mime == null) {
                        lastErr = "Non-image or unsupported thumbnail response ($size)"
                        continue
                    }
                    // If 'xl' exceeds soft budget and smaller sizes remain, fall back to a smaller size
                    if (size == "xl" && bytes.size > SOFT_HIGH_IMAGE_BYTES) {
                        lastErr = "High-res thumbnail too large (${bytes.size} bytes), trying smaller size"
                        continue
                    }
                    if (bytes.size > MAX_ATTACHED_IMAGE_BYTES) {
                        lastErr = "Thumbnail ($size) exceeds ${MAX_ATTACHED_IMAGE_BYTES / 1024} KB limit"
                        continue
                    }
                    imageBytes = bytes
                    detectedMime = mime
                    chosenSize = size
                    break
                }
                is DsmResult.Failure -> {
                    lastErr = res.error.toLocalizedMessage()
                }
            }
        }

        val bytes = imageBytes
        val mimeType = detectedMime
        if (bytes == null || mimeType == null) {
            return DsmToolResult.error("Failed to fetch preview image for photo #$id: ${lastErr ?: "unknown error"}")
        }

        val base64 = Base64.encode(bytes)
        val isVideo = detail.type.equals("video", ignoreCase = true)
        val dims = if (detail.width > 0 && detail.height > 0) "${detail.width}x${detail.height}" else "unknown"
        val label = buildString {
            append("Photo #$id: ${detail.filename}")
            if (isVideo) append(" (video cover thumbnail)")
            append(" | $dims | preview=$chosenSize (${formatByteSize(bytes.size.toLong())})")
        }
        val attachment = AgentImageAttachment(
            label = label,
            mimeType = mimeType,
            base64Data = base64,
            detail = if (chosenSize == "xl") "high" else "auto",
        )
        val text = buildString {
            appendLine("Loaded preview image for ${if (isVideo) "video" else "photo"} #$id (${detail.filename}).")
            appendLine("Space: ${space.name.lowercase()} | Original resolution: $dims | Preview tier: $chosenSize (${formatByteSize(bytes.size.toLong())}, $mimeType)")
            append("The image is attached in the next user message for visual analysis.")
        }
        return DsmToolResult.okWithImages(text, listOf(attachment))
    }

    companion object {
        private const val SOFT_HIGH_IMAGE_BYTES = 600 * 1024
        private const val MAX_ATTACHED_IMAGE_BYTES = 800 * 1024
    }
}

private class DeletePhotoTool(
    private val photosRepository: PhotosRepository,
) : DsmTool {
    override val name = "delete_photo"
    override val displayTitle = "删除照片/视频"
    override val description = "Delete a photo or video from Synology Photos Personal Space or Shared Space (destructive, requires confirmation)."
    override val inputSchema = jsonSchema(
        required = listOf("photo_id"),
        properties = mapOf(
            "photo_id" to intProp("Photo or video ID from list_photos"),
            "space" to stringProp("Photo space (default: personal)", enumValues = listOf("personal", "shared")),
            "filename" to stringProp("Optional filename for confirmation display"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS

    override fun summaryFor(args: JsonObject): String {
        val id = args.longOrNull("photo_id")?.toString() ?: "?"
        val name = args.str("filename")
        val space = args.str("space").ifBlank { "personal" }
        return if (name.isNotBlank()) "删除照片：$name (#$id, $space)" else "删除照片 #$id ($space)"
    }

    override fun previewFor(args: JsonObject): String = buildString {
        appendLine("DELETE PHOTO")
        appendLine("photo_id: ${args.longOrNull("photo_id") ?: "?"}")
        appendLine("space: ${args.str("space").ifBlank { "personal" }}")
        val name = args.str("filename")
        if (name.isNotBlank()) append("filename: $name")
    }.trim()

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val id = args.longOrNull("photo_id")?.takeIf { it > 0L }
            ?: return DsmToolResult.error("Parameter 'photo_id' (positive integer) is required.")
        val space = parsePhotoSpace(args.str("space"))
            ?: return DsmToolResult.error("Invalid 'space'. Use 'personal' or 'shared'.")
        val name = args.str("filename").ifBlank { "photo_$id" }
        val stub = PhotoItem(id = id, filename = name, type = "photo", space = space)
        return when (val res = photosRepository.deleteItem(stub)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Deleted photo '$name' (id=$id, space=${space.name.lowercase()}).")
        }
    }
}

private class SearchPhotosTool(
    private val photosRepository: PhotosRepository,
) : DsmTool {
    override val name = "search_photos"
    override val displayTitle = "搜索相册照片/视频"
    override val description = "Search Synology Photos items by keyword (filename, person, location, tag, or subject) in Personal Space or Shared Space."
    override val inputSchema = jsonSchema(
        required = listOf("keyword"),
        properties = mapOf(
            "keyword" to stringProp("Search keyword, e.g. Tokyo, cat, IMG_2026"),
            "space" to stringProp("Photo space (default: personal)", enumValues = listOf("personal", "shared")),
            "limit" to intProp("Maximum items to return (default 30, max 100)"),
            "offset" to intProp("Pagination offset (default 0)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject): String {
        val sp = args.str("space").ifBlank { "personal" }
        return "在相册($sp)搜索「${args.str("keyword")}」"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val keyword = args.str("keyword")
        if (keyword.isEmpty() || keyword.any { it.code < 0x20 || it == '\u007F' }) {
            return DsmToolResult.error("Parameter 'keyword' must be a non-empty string without control characters.")
        }
        val space = parsePhotoSpace(args.str("space"))
            ?: return DsmToolResult.error("Invalid 'space'. Use 'personal' or 'shared'.")
        val limit = args.strictInt("limit", 30)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'limit'") }
            .coerceIn(1, 100)
        val offset = args.strictInt("offset", 0)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'offset'") }
            .coerceAtLeast(0)

        return when (val res = photosRepository.searchItems(keyword, space, offset, limit)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No photos/videos matching '$keyword' found in ${space.name.lowercase()} space.")
                } else {
                    val text = buildString {
                        appendLine("Photo search results for '$keyword' (${space.name.lowercase()}, count=${res.data.size}, offset=$offset):")
                        res.data.forEach { item ->
                            val dims = if (item.width > 0 && item.height > 0) "${item.width}x${item.height}" else "-"
                            appendLine("- id=${item.id} | ${item.type} | ${item.filename} | $dims | ${formatByteSize(item.fileSizeBytes)}")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
    }
}

private class ManagePhotoAlbumTool(
    private val photosRepository: PhotosRepository,
) : DsmTool {
    override val name = "manage_photo_album"
    override val displayTitle = "管理相册（新建/添加照片）"
    override val description = "Create a new Synology Photos album (optionally with initial photo IDs) or add existing photos/videos to an album."
    override val inputSchema = jsonSchema(
        required = listOf("action"),
        properties = mapOf(
            "action" to stringProp("Operation to perform", enumValues = listOf("create", "add_items")),
            "name" to stringProp("New album name (required when action=create)"),
            "album_id" to intProp("Target album ID from list_photo_albums (required when action=add_items)"),
            "photo_ids" to intArrayProp("List of positive integer photo/video IDs (optional for create, required for add_items)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String = when (args.str("action").lowercase()) {
        "create" -> "新建相册「${args.str("name")}」"
        "add_items" -> "向相册 #${args.longOrNull("album_id") ?: "?"} 添加照片"
        else -> "管理相册"
    }

    override fun previewFor(args: JsonObject): String = when (args.str("action").lowercase()) {
        "create" -> buildString {
            appendLine("action: create")
            appendLine("name: ${args.str("name")}")
            val ids = args.strictLongList("photo_ids").getOrDefault(emptyList())
            if (ids.isNotEmpty()) append("photo_ids (${ids.size}): ${ids.take(20).joinToString(", ")}")
        }.trim()
        "add_items" -> buildString {
            appendLine("action: add_items")
            appendLine("album_id: ${args.longOrNull("album_id") ?: "?"}")
            val ids = args.strictLongList("photo_ids").getOrDefault(emptyList())
            append("photo_ids (${ids.size}): ${ids.take(20).joinToString(", ")}")
        }.trim()
        else -> args.toString()
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val action = args.str("action").lowercase()
        val photoIds = args.strictLongList("photo_ids")
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'photo_ids'") }
        if (photoIds.any { it <= 0L }) {
            return DsmToolResult.error("All entries in 'photo_ids' must be positive integers.")
        }
        val uniqueIds = photoIds.distinct()

        return when (action) {
            "create" -> {
                val albumName = args.str("name")
                if (albumName.isEmpty() || albumName.any { it.code < 0x20 || it == '\u007F' }) {
                    return DsmToolResult.error("Parameter 'name' (non-empty string without control characters) is required for action=create.")
                }
                when (val res = photosRepository.createAlbum(albumName, uniqueIds)) {
                    is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
                    is DsmResult.Success -> {
                        val album = res.data
                        DsmToolResult.ok("Created photo album '${album.name}' (id=${album.id}, items=${album.itemCount}).")
                    }
                }
            }
            "add_items" -> {
                val albumId = when (val parsed = parseOptionalPositiveId(args, "album_id")) {
                    is OptionalIdResult.Valid -> parsed.value
                    is OptionalIdResult.Absent -> return DsmToolResult.error("Parameter 'album_id' (positive integer) is required for action=add_items.")
                    is OptionalIdResult.Invalid -> return DsmToolResult.error(parsed.message)
                }
                if (uniqueIds.isEmpty()) {
                    return DsmToolResult.error("Parameter 'photo_ids' must contain at least one positive integer for action=add_items.")
                }
                when (val res = photosRepository.addItemsToAlbum(albumId, uniqueIds)) {
                    is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
                    is DsmResult.Success -> DsmToolResult.ok("Added ${uniqueIds.size} item(s) to photo album #$albumId.")
                }
            }
            else -> DsmToolResult.error("Unsupported action '$action'. Use 'create' or 'add_items'.")
        }
    }
}
