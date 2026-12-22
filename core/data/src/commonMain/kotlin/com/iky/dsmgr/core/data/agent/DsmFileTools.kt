package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.TextEditOperation
import com.iky.dsmgr.core.data.TextFileEditEngine
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.TextFileDocument
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.model.toLocalizedMessage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal fun createFileStationExtraTools(
    fileStationRepository: FileStationRepository,
    transferRepository: TransferRepository,
): List<DsmTool> = listOf(
    SearchFilesTool(fileStationRepository),
    ViewNasImageTool(fileStationRepository),
    EditTextFileTool(fileStationRepository, transferRepository),
    WriteTextFileTool(fileStationRepository, transferRepository),
    CreateFolderTool(fileStationRepository),
    RenameFileTool(fileStationRepository),
    CopyOrMoveFilesTool(fileStationRepository),
    ManageArchiveTool(fileStationRepository),
    DeleteFileTool(fileStationRepository),
    EmptyRecycleBinTool(fileStationRepository),
    ListSharingLinksTool(fileStationRepository),
    ManageSharingLinkTool(fileStationRepository),
)

private fun validateNasEntryName(
    name: String,
    forbidQuotes: Boolean = false,
): String? {
    if (name.isBlank()) return "Name cannot be blank."
    if (name == "." || name == "..") return "Name cannot be '.' or '..'."
    if (name.contains('/') || name.contains('\\')) return "Name cannot contain '/' or '\\'."
    if (name.any { it.code < 0x20 || it == '\u007F' }) return "Name cannot contain control characters."
    if (forbidQuotes && name.contains('"')) return "Filename cannot contain double quotes ('\"')."
    return null
}

private class EditTextFileTool(
    private val fileStationRepository: FileStationRepository,
    private val transferRepository: TransferRepository,
) : DsmTool {
    override val name = "edit_text_file"
    override val displayTitle = "局部编辑 NAS 文本文件"
    override val description = "Apply exact partial search-and-replace edits to an existing UTF-8 text/config file (up to 2 MB) in Synology File Station without rewriting the entire file. Preserves original line endings (LF/CRLF) and UTF-8 BOM. Always call read_text_file first so old_text matches verbatim. Prefer this over write_text_file when modifying existing files."
    override val inputSchema = jsonSchema(
        required = listOf("path"),
        properties = mapOf(
            "path" to stringProp("Absolute NAS file path to edit, e.g. /docker/app/docker-compose.yml"),
            "edits" to buildJsonObject {
                put("type", "array")
                put("description", "Ordered list of exact search-and-replace operations applied sequentially (1 to 50 items). Use this or the single-edit shorthand (old_text + new_text).")
                put(
                    "items",
                    jsonSchema(
                        required = listOf("old_text", "new_text"),
                        properties = mapOf(
                            "old_text" to stringProp("Exact verbatim text to find (preserve indentation and newlines; must match uniquely unless replace_all=true)"),
                            "new_text" to stringProp("Replacement text (may be empty string to delete old_text)"),
                            "replace_all" to boolProp("Replace all occurrences instead of requiring a unique match (default false)"),
                        ),
                    ),
                )
            },
            "old_text" to stringProp("Single-edit shorthand: exact verbatim text to find (used only when 'edits' is omitted)"),
            "new_text" to stringProp("Single-edit shorthand: replacement text (used only when 'edits' is omitted)"),
            "replace_all" to boolProp("Single-edit shorthand: replace all occurrences (default false)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String {
        val path = args.str("path")
        val count = parseEditOperations(args).getOrNull()?.size
        return if (count != null && count > 0) {
            "局部编辑文件：$path（$count 处修改）"
        } else {
            "局部编辑文件：$path"
        }
    }

    override fun previewFor(args: JsonObject): String {
        val path = args.str("path")
        val ops = parseEditOperations(args).getOrElse { err ->
            return "target: $path\nerror: ${err.message}"
        }
        return buildString {
            appendLine("target: $path (${ops.size} edit(s))")
            ops.take(6).forEachIndexed { idx, op ->
                val mode = if (op.replaceAll) " [replace_all]" else ""
                appendLine("--- edit #${idx + 1}$mode ---")
                appendLine("- ${previewSnippet(op.oldText)}")
                appendLine("+ ${previewSnippet(op.newText)}")
            }
            if (ops.size > 6) {
                appendLine("... (+${ops.size - 6} more edit(s))")
            }
        }.trim()
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val path = args.str("path")
        validateNasAbsolutePath(path, minSegments = 2)?.let {
            return DsmToolResult.error("Invalid 'path': $it")
        }
        val normalizedPath = path.trim().trimEnd('/')
        val parentDir = normalizedPath.substringBeforeLast('/')
        val fileName = normalizedPath.substringAfterLast('/')
        validateNasAbsolutePath(parentDir, minSegments = 1)?.let {
            return DsmToolResult.error("Invalid parent directory '$parentDir': $it")
        }
        validateNasEntryName(fileName, forbidQuotes = true)?.let {
            return DsmToolResult.error("Invalid filename '$fileName': $it")
        }

        val operations = parseEditOperations(args).getOrElse { err ->
            return DsmToolResult.error(err.message ?: "Invalid edit parameters.")
        }

        val document = when (val res = fileStationRepository.readTextFile(normalizedPath)) {
            is DsmResult.Success -> res.data
            is DsmResult.Failure -> {
                val err = res.error
                return when {
                    err is DsmError.ServerError && err.rawMessage == TextFileDocument.ERROR_FILE_TOO_LARGE ->
                        DsmToolResult.error("File '$normalizedPath' exceeds the 2 MB editable text limit.")
                    err is DsmError.ServerError && err.rawMessage == TextFileDocument.ERROR_BINARY_FILE ->
                        DsmToolResult.error("Refused: '$normalizedPath' appears to be a binary file.")
                    err is DsmError.ServerError && err.rawMessage == TextFileDocument.ERROR_UNSUPPORTED_ENCODING ->
                        DsmToolResult.error("Refused: '$normalizedPath' is not valid UTF-8 text.")
                    else -> DsmToolResult.error(err.toLocalizedMessage())
                }
            }
        }

        val outcome = TextFileEditEngine.applyEdits(document.content, operations).getOrElse { err ->
            return DsmToolResult.error(err.message ?: "Failed to apply text edits.")
        }

        val updatedDoc = document.copy(content = outcome.updatedContent)
        val encodedBytes = updatedDoc.toEncodedBytes()
        if (encodedBytes.size > TextFileDocument.DEFAULT_EDITABLE_TEXT_MAX_BYTES) {
            return DsmToolResult.error(
                "Edited file exceeds 2 MB limit (${encodedBytes.size} bytes).",
            )
        }

        val task = transferRepository.uploadFile(parentDir, fileName, encodedBytes)
        return if (task.status == TransferStatus.COMPLETED) {
            fileStationRepository.invalidateDirectory(parentDir)
            val encoding = if (updatedDoc.hasUtf8Bom) "UTF-8 BOM" else "UTF-8"
            val resultText = buildString {
                appendLine(
                    "Edited '$normalizedPath' successfully: ${outcome.replacementsCount} replacement(s) applied " +
                        "(${formatByteSize(document.originalSizeBytes.toLong())} -> ${formatByteSize(encodedBytes.size.toLong())}, " +
                        "${updatedDoc.lineEnding.label}, $encoding).",
                )
                appendLine("Diff:")
                append(outcome.unifiedDiff)
            }
            DsmToolResult.ok(resultText)
        } else {
            DsmToolResult.error(task.errorMessage ?: "Failed to upload edited '$normalizedPath'.")
        }
    }

    private fun parseEditOperations(args: JsonObject): Result<List<TextEditOperation>> {
        val rawEdits = args["edits"]
        val hasEdits = rawEdits != null && rawEdits !is JsonNull
        val hasShorthand = (args["old_text"] != null && args["old_text"] !is JsonNull) ||
            (args["new_text"] != null && args["new_text"] !is JsonNull) ||
            (args["replace_all"] != null && args["replace_all"] !is JsonNull)

        if (hasEdits && hasShorthand) {
            return Result.failure(
                IllegalArgumentException("Provide either 'edits' array OR top-level 'old_text'/'new_text'/'replace_all', not both."),
            )
        }
        if (!hasEdits) {
            val oldPrim = args["old_text"] as? JsonPrimitive
            val newPrim = args["new_text"] as? JsonPrimitive
            if (oldPrim == null || oldPrim is JsonNull || !oldPrim.isString) {
                return Result.failure(
                    IllegalArgumentException("Provide non-empty 'edits' array or string 'old_text' + 'new_text'."),
                )
            }
            if (newPrim == null || newPrim is JsonNull || !newPrim.isString) {
                return Result.failure(
                    IllegalArgumentException("Parameter 'new_text' (string) is required when using single-edit shorthand."),
                )
            }
            val replaceAll = args.strictBool("replace_all", false).getOrElse {
                return Result.failure(it)
            }
            return Result.success(
                listOf(
                    TextEditOperation(
                        oldText = oldPrim.content,
                        newText = newPrim.content,
                        replaceAll = replaceAll,
                    ),
                ),
            )
        }

        val arr = rawEdits as? JsonArray
            ?: return Result.failure(IllegalArgumentException("Parameter 'edits' must be an array of edit objects."))
        if (arr.isEmpty()) {
            return Result.failure(IllegalArgumentException("Parameter 'edits' must contain at least one edit."))
        }
        if (arr.size > MAX_EDITS_PER_CALL) {
            return Result.failure(IllegalArgumentException("Parameter 'edits' supports at most $MAX_EDITS_PER_CALL operations per call."))
        }

        val out = ArrayList<TextEditOperation>(arr.size)
        for ((idx, item) in arr.withIndex()) {
            val obj = item as? JsonObject
                ?: return Result.failure(IllegalArgumentException("Parameter 'edits[$idx]' must be an object."))
            val oldPrim = obj["old_text"] as? JsonPrimitive
            if (oldPrim == null || oldPrim is JsonNull || !oldPrim.isString) {
                return Result.failure(IllegalArgumentException("Parameter 'edits[$idx].old_text' must be a string."))
            }
            val newPrim = obj["new_text"] as? JsonPrimitive
            if (newPrim == null || newPrim is JsonNull || !newPrim.isString) {
                return Result.failure(IllegalArgumentException("Parameter 'edits[$idx].new_text' must be a string."))
            }
            val replaceAll = obj.strictBool("replace_all", false).getOrElse {
                return Result.failure(IllegalArgumentException("Parameter 'edits[$idx].replace_all': ${it.message}"))
            }
            out += TextEditOperation(
                oldText = oldPrim.content,
                newText = newPrim.content,
                replaceAll = replaceAll,
            )
        }
        return Result.success(out)
    }

    private fun previewSnippet(text: String): String {
        val single = text.replace("\r\n", "\n").replace("\n", "\\n")
        return if (single.length > 160) single.take(160) + "…" else single
    }

    companion object {
        private const val MAX_EDITS_PER_CALL = 50
    }
}

private class WriteTextFileTool(
    private val fileStationRepository: FileStationRepository,
    private val transferRepository: TransferRepository,
) : DsmTool {
    override val name = "write_text_file"
    override val displayTitle = "写入 NAS 文本文件"
    override val description = "Create or overwrite a UTF-8 text file (such as .env, nginx.conf, scripts, or YAML configs, up to 256 KB) in a Synology File Station directory."
    override val inputSchema = jsonSchema(
        required = listOf("dest_folder_path", "filename", "content"),
        properties = mapOf(
            "dest_folder_path" to stringProp("Existing destination folder path on NAS, e.g. /docker/myapp"),
            "filename" to stringProp("Target file name (basename only, no slashes), e.g. .env or nginx.conf"),
            "content" to stringProp("UTF-8 text content to write"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String {
        val dir = args.str("dest_folder_path").trimEnd('/')
        val file = args.str("filename")
        return "写入文本文件：$dir/$file"
    }

    override fun previewFor(args: JsonObject): String {
        val dir = args.str("dest_folder_path").trimEnd('/')
        val file = args.str("filename")
        val contentPrim = args["content"] as? JsonPrimitive
        val content = if (contentPrim != null && contentPrim !is JsonNull && contentPrim.isString) {
            contentPrim.content
        } else {
            "<invalid or missing string content>"
        }
        val preview = if (content.length > 600) content.take(600) + "\n... (${content.length} chars)" else content
        return "target: $dir/$file\n---\n$preview"
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val destDir = args.str("dest_folder_path")
        val filename = args.str("filename")
        val contentPrim = args["content"] as? JsonPrimitive
        if (contentPrim == null || contentPrim is JsonNull || !contentPrim.isString) {
            return DsmToolResult.error("Parameter 'content' (string) is required.")
        }
        val content = contentPrim.content
        validateNasAbsolutePath(destDir, minSegments = 1)?.let {
            return DsmToolResult.error("Invalid 'dest_folder_path': $it")
        }
        validateNasEntryName(filename, forbidQuotes = true)?.let {
            return DsmToolResult.error("Invalid 'filename': $it")
        }
        val sizeBytes = content.encodeToByteArray().size
        if (sizeBytes > MAX_WRITE_TEXT_BYTES) {
            return DsmToolResult.error("Text content exceeds 256 KB limit ($sizeBytes bytes).")
        }
        val normalizedDir = destDir.trim().trimEnd('/')
        val task = transferRepository.uploadTextFile(normalizedDir, filename, content)
        return if (task.status == TransferStatus.COMPLETED) {
            fileStationRepository.invalidateDirectory(normalizedDir)
            DsmToolResult.ok("Wrote ${formatByteSize(sizeBytes.toLong())} to '$normalizedDir/$filename'.")
        } else {
            DsmToolResult.error(task.errorMessage ?: "Failed to write '$normalizedDir/$filename'.")
        }
    }

    companion object {
        private const val MAX_WRITE_TEXT_BYTES = 256 * 1024
    }
}

private class CreateFolderTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "create_folder"
    override val displayTitle = "新建文件夹"
    override val description = "Create a new folder inside a parent directory in Synology File Station."
    override val inputSchema = jsonSchema(
        required = listOf("parent_path", "name"),
        properties = mapOf(
            "parent_path" to stringProp("Existing parent directory path, e.g. /docker or /homes/admin"),
            "name" to stringProp("Name of the new folder to create (no slashes)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.MUTATION
    override fun summaryFor(args: JsonObject) = "新建文件夹：${args.str("parent_path").trimEnd('/')}/${args.str("name")}"
    override fun previewFor(args: JsonObject) = "parent_path: ${args.str("parent_path")}\nname: ${args.str("name")}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val parentPath = args.str("parent_path")
        val name = args.str("name")
        validateNasAbsolutePath(parentPath, minSegments = 1)?.let {
            return DsmToolResult.error("Invalid 'parent_path': $it")
        }
        validateNasEntryName(name)?.let {
            return DsmToolResult.error("Invalid 'name': $it")
        }
        return when (val res = fileStationRepository.createFolder(parentPath, name)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Folder '$name' created under '$parentPath'.")
        }
    }
}

private class RenameFileTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "rename_file"
    override val displayTitle = "重命名文件/文件夹"
    override val description = "Rename a file or folder in Synology File Station."
    override val inputSchema = jsonSchema(
        required = listOf("path", "new_name"),
        properties = mapOf(
            "path" to stringProp("Full path of the file or folder to rename, e.g. /docker/app/config.old"),
            "new_name" to stringProp("New file or folder name (basename only, no slashes)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.MUTATION
    override fun summaryFor(args: JsonObject) = "重命名 ${args.str("path")} → ${args.str("new_name")}"
    override fun previewFor(args: JsonObject) = "path: ${args.str("path")}\nnew_name: ${args.str("new_name")}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val path = args.str("path")
        val newName = args.str("new_name")
        validateNasAbsolutePath(path, minSegments = 2)?.let {
            return DsmToolResult.error("Invalid 'path': $it")
        }
        validateNasEntryName(newName)?.let {
            return DsmToolResult.error("Invalid 'new_name': $it")
        }
        return when (val res = fileStationRepository.rename(path, newName)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Renamed '$path' to '$newName'.")
        }
    }
}

private class DeleteFileTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "delete_file"
    override val displayTitle = "删除文件/文件夹"
    override val description = "Permanently delete a file or folder in Synology File Station (destructive, requires confirmation)."
    override val inputSchema = jsonSchema(
        required = listOf("path"),
        properties = mapOf(
            "path" to stringProp("Full path of the file or folder to delete, e.g. /docker/tmp/old.log"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
    override fun summaryFor(args: JsonObject) = "删除文件/目录：${args.str("path")}"
    override fun previewFor(args: JsonObject) = "DELETE ${args.str("path")}"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val path = args.str("path")
        validateNasAbsolutePath(path, minSegments = 2)?.let {
            return DsmToolResult.error(it)
        }
        val normalized = path.trimEnd('/')
        return when (val res = fileStationRepository.delete(normalized)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Deleted '$normalized'.")
        }
    }
}

private class ListSharingLinksTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "list_sharing_links"
    override val displayTitle = "列出文件分享链接"
    override val description = "List all File Station sharing links with ID, path, URL, status, expiry date, and password protection."
    override val inputSchema = jsonSchema()

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "查询所有 File Station 分享链接"

    override suspend fun execute(args: JsonObject): DsmToolResult =
        when (val res = fileStationRepository.listSharingLinks()) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No File Station sharing links found.")
                } else {
                    val text = buildString {
                        appendLine("Total sharing links: ${res.data.size}")
                        res.data.forEach { link ->
                            val pwd = if (link.hasPassword) "password-protected" else "no-password"
                            val exp = link.expireDate.ifBlank { "never" }
                            appendLine("- id=${link.id} | ${link.name} | path=${link.path} | status=${link.status} | $pwd | expires=$exp | url=${link.url}")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
}

private class ManageSharingLinkTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "manage_sharing_link"
    override val displayTitle = "管理文件分享链接"
    override val description = "Create a new File Station sharing link for a path (optional password) or delete an existing sharing link by ID."
    override val inputSchema = jsonSchema(
        required = listOf("action"),
        properties = mapOf(
            "action" to stringProp("Action to perform", enumValues = listOf("create", "delete")),
            "path" to stringProp("File or folder path (required when action=create)"),
            "password" to stringProp("Optional access password (only used when action=create)"),
            "link_id" to stringProp("Sharing link ID (required when action=delete)"),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        if (args.str("action").lowercase() == "delete") AgentToolRisk.DANGEROUS else AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String = when (args.str("action").lowercase()) {
        "create" -> "为 ${args.str("path")} 创建分享链接"
        "delete" -> "删除分享链接 ${args.str("link_id")}"
        else -> "管理分享链接"
    }

    override fun previewFor(args: JsonObject): String = when (args.str("action").lowercase()) {
        "create" -> buildString {
            append("action: create\npath: ${args.str("path")}")
            if (args.str("password").isNotBlank()) append("\npassword: ********")
        }
        "delete" -> "action: delete\nlink_id: ${args.str("link_id")}"
        else -> args.toString()
    }

    override suspend fun execute(args: JsonObject): DsmToolResult = when (args.str("action").lowercase()) {
        "create" -> {
            val path = args.str("path")
            val err = validateNasAbsolutePath(path, minSegments = 1)
            if (err != null) {
                DsmToolResult.error("Invalid 'path' for action=create: $err")
            } else {
                val password = args.str("password").takeIf { it.isNotBlank() }
                when (val res = fileStationRepository.createSharingLink(path, password)) {
                    is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
                    is DsmResult.Success -> {
                        val link = res.data
                        DsmToolResult.ok("Sharing link created: id=${link.id}, url=${link.url}, path=${link.path}")
                    }
                }
            }
        }
        "delete" -> {
            val id = args.str("link_id")
            if (id.isBlank()) {
                DsmToolResult.error("Parameter 'link_id' is required for action=delete.")
            } else {
                when (val res = fileStationRepository.deleteSharingLink(id)) {
                    is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
                    is DsmResult.Success -> DsmToolResult.ok("Sharing link '$id' deleted.")
                }
            }
        }
        else -> DsmToolResult.error("Unsupported action. Use 'create' or 'delete'.")
    }
}

private class SearchFilesTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "search_files"
    override val displayTitle = "递归搜索 NAS 文件"
    override val description = "Recursively search for files and folders inside a Synology File Station directory using a filename pattern or keyword (supports wildcards like *.yml or *error*)."
    override val inputSchema = jsonSchema(
        required = listOf("folder_path", "pattern"),
        properties = mapOf(
            "folder_path" to stringProp("Absolute NAS directory path to search inside, e.g. /docker or /homes/admin"),
            "pattern" to stringProp("Filename search pattern or keyword, e.g. *.yml, .env, backup"),
            "limit" to intProp("Maximum number of results to return (default 100, max 200)"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "在 ${args.str("folder_path")} 搜索「${args.str("pattern")}」"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val folderPath = args.str("folder_path")
        val pattern = args.str("pattern")
        validateNasAbsolutePath(folderPath, minSegments = 1)?.let {
            return DsmToolResult.error("Invalid 'folder_path': $it")
        }
        if (pattern.isEmpty() || pattern.any { it.code < 0x20 || it == '\u007F' }) {
            return DsmToolResult.error("Parameter 'pattern' must be a non-empty search pattern without control characters.")
        }
        val rawLimit = args.strictInt("limit", 100)
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'limit'") }
        val limit = rawLimit.coerceIn(1, 200)
        val normalizedDir = folderPath.trim().trimEnd('/')

        return when (val res = fileStationRepository.searchRecursive(normalizedDir, pattern, limit)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> {
                if (res.data.isEmpty()) {
                    DsmToolResult.ok("No files matching '$pattern' found under '$normalizedDir'.")
                } else {
                    val text = buildString {
                        appendLine("Search results for '$pattern' under '$normalizedDir' (${res.data.size}):")
                        res.data.forEach { entry ->
                            val kind = if (entry.isDirectory) "DIR " else "FILE"
                            val size = if (entry.isDirectory) "-" else formatByteSize(entry.sizeBytes)
                            appendLine("- [$kind] ${entry.path} ($size)")
                        }
                    }
                    DsmToolResult.ok(truncateOutput(text.trim()))
                }
            }
        }
    }
}

private class ViewNasImageTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "view_nas_image"
    override val displayTitle = "查看 NAS 图片文件"
    override val description = "Read an image file (JPEG, PNG, WebP, GIF, up to 800 KB) from Synology File Station and attach it to the next model turn for visual inspection. Requires a vision-capable model."
    override val inputSchema = jsonSchema(
        required = listOf("path"),
        properties = mapOf(
            "path" to stringProp("Absolute NAS path to the image file, e.g. /docker/app/error.png"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.READ_ONLY
    override fun summaryFor(args: JsonObject) = "读取图片文件：${args.str("path")}"

    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun execute(args: JsonObject): DsmToolResult {
        val path = args.str("path")
        validateNasAbsolutePath(path, minSegments = 2)?.let {
            return DsmToolResult.error("Invalid 'path': $it")
        }
        val normalizedPath = path.trim().trimEnd('/')
        val bytes = when (val res = fileStationRepository.readImageBytes(normalizedPath, maxBytes = MAX_VIEW_IMAGE_BYTES)) {
            is DsmResult.Failure -> {
                val err = res.error
                return if (err is DsmError.Network && err.message == "IMAGE_TOO_LARGE") {
                    DsmToolResult.error("Image file '$normalizedPath' exceeds ${MAX_VIEW_IMAGE_BYTES / 1024} KB vision attachment limit.")
                } else {
                    DsmToolResult.error(err.toLocalizedMessage())
                }
            }
            is DsmResult.Success -> res.data
        }
        if (bytes.isEmpty()) {
            return DsmToolResult.error("Image file '$normalizedPath' is empty.")
        }
        if (bytes.size > MAX_VIEW_IMAGE_BYTES) {
            return DsmToolResult.error("Image file '$normalizedPath' exceeds ${MAX_VIEW_IMAGE_BYTES / 1024} KB vision attachment limit.")
        }
        val mime = detectAttachedImageMimeType(bytes)
            ?: return DsmToolResult.error("File '$normalizedPath' is not a supported image format (JPEG/PNG/WebP/GIF).")

        val fileName = normalizedPath.substringAfterLast('/')
        val attachment = AgentImageAttachment(
            label = "NAS Image: $fileName (${formatByteSize(bytes.size.toLong())})",
            mimeType = mime,
            base64Data = Base64.encode(bytes),
            detail = "auto",
        )
        val text = "Loaded NAS image '$normalizedPath' (${formatByteSize(bytes.size.toLong())}, $mime). The image is attached in the next user message for visual analysis."
        return DsmToolResult.okWithImages(text, listOf(attachment))
    }

    companion object {
        private const val MAX_VIEW_IMAGE_BYTES = 800 * 1024
    }
}

private class CopyOrMoveFilesTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "copy_or_move_files"
    override val displayTitle = "复制/移动 NAS 文件"
    override val description = "Copy or move one or more files/folders to a target directory in Synology File Station (overwrites existing files with the same name in destination)."
    override val inputSchema = jsonSchema(
        required = listOf("action", "paths", "dest_folder_path"),
        properties = mapOf(
            "action" to stringProp("Operation type", enumValues = listOf("copy", "move")),
            "paths" to stringArrayProp("List of source file/folder absolute NAS paths (inside shared folders), e.g. ['/docker/a.txt']"),
            "dest_folder_path" to stringProp("Destination directory absolute NAS path, e.g. /docker/backup"),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        if (args.str("action").lowercase() == "move") AgentToolRisk.DANGEROUS else AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String {
        val verb = if (args.str("action").lowercase() == "move") "移动" else "复制"
        val count = args.strList("paths").size
        return "${verb} $count 项到 ${args.str("dest_folder_path")}"
    }

    override fun previewFor(args: JsonObject) = buildString {
        appendLine("操作: ${args.str("action").lowercase()} (同名文件将被覆盖)")
        appendLine("目标目录: ${args.str("dest_folder_path")}")
        val list = args.strList("paths")
        appendLine("源文件 (${list.size}):")
        list.take(15).forEach { appendLine("  - $it") }
        if (list.size > 15) appendLine("  ... (+${list.size - 15} more)")
    }.trim()

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val action = args.str("action").lowercase()
        if (action != "copy" && action != "move") {
            return DsmToolResult.error("Unsupported action '$action'. Use 'copy' or 'move'.")
        }
        val rawPaths = args.strictStrList("paths")
            .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'paths'") }
        if (rawPaths.isEmpty()) {
            return DsmToolResult.error("Parameter 'paths' must contain at least one source path.")
        }
        val destFolder = args.str("dest_folder_path")
        validateNasAbsolutePath(destFolder, minSegments = 1)?.let {
            return DsmToolResult.error("Invalid 'dest_folder_path': $it")
        }
        val normalizedDest = destFolder.trim().trimEnd('/')
        val normalizedSources = mutableListOf<String>()
        for (src in rawPaths) {
            validateNasAbsolutePath(src, minSegments = 2)?.let { err ->
                return DsmToolResult.error("Invalid source path '$src': $err")
            }
            val cleanSrc = src.trim().trimEnd('/')
            if (normalizedDest == cleanSrc || normalizedDest.startsWith("$cleanSrc/")) {
                return DsmToolResult.error("Refused: cannot $action '$cleanSrc' into itself or its subfolder '$normalizedDest'.")
            }
            if (action == "move" && cleanSrc.substringBeforeLast('/') == normalizedDest) {
                return DsmToolResult.error("Refused: '$cleanSrc' is already inside '$normalizedDest' (no-op/in-place move blocked).")
            }
            normalizedSources += cleanSrc
        }
        val distinctSources = normalizedSources.distinct()
        return when (val res = fileStationRepository.copyOrMove(distinctSources, normalizedDest, removeSrc = action == "move")) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok(
                "${if (action == "move") "Moved" else "Copied"} ${distinctSources.size} item(s) to '$normalizedDest'.",
            )
        }
    }
}

private class ManageArchiveTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "manage_archive"
    override val displayTitle = "压缩/解压 NAS 文件"
    override val description = "Compress files/folders into a ZIP archive or extract an archive (zip/tar/gz/7z/rar) to a target directory in Synology File Station (overwrites existing files with the same name)."
    override val inputSchema = jsonSchema(
        required = listOf("action"),
        properties = mapOf(
            "action" to stringProp("Archive operation", enumValues = listOf("compress", "extract")),
            "paths" to stringArrayProp("Source file/folder paths to compress (required when action=compress)"),
            "dest_file_path" to stringProp("Output .zip absolute NAS file path (required when action=compress), e.g. /docker/backup/app.zip"),
            "archive_path" to stringProp("Source archive absolute NAS file path (required when action=extract), e.g. /docker/app.zip"),
            "dest_folder_path" to stringProp("Destination folder absolute NAS path (required when action=extract), e.g. /docker/extracted"),
        ),
    )

    override fun riskFor(args: JsonObject): AgentToolRisk =
        if (args.str("action").lowercase() == "extract") AgentToolRisk.DANGEROUS else AgentToolRisk.MUTATION

    override fun summaryFor(args: JsonObject): String = when (args.str("action").lowercase()) {
        "compress" -> "压缩 ${args.strList("paths").size} 项为 ${args.str("dest_file_path")}"
        "extract" -> "解压 ${args.str("archive_path")} 到 ${args.str("dest_folder_path")}"
        else -> "压缩/解压文件"
    }

    override fun previewFor(args: JsonObject): String = when (args.str("action").lowercase()) {
        "compress" -> buildString {
            appendLine("操作: compress (若目标压缩包已存在将被覆盖)")
            appendLine("目标压缩包: ${args.str("dest_file_path")}")
            val list = args.strList("paths")
            appendLine("源文件 (${list.size}):")
            list.take(15).forEach { appendLine("  - $it") }
            if (list.size > 15) appendLine("  ... (+${list.size - 15} more)")
        }.trim()
        "extract" -> "操作: extract (目标目录同名文件将被覆盖)\n压缩包: ${args.str("archive_path")}\n解压目录: ${args.str("dest_folder_path")}"
        else -> args.toString()
    }

    override suspend fun execute(args: JsonObject): DsmToolResult {
        return when (args.str("action").lowercase()) {
            "compress" -> {
                val rawPaths = args.strictStrList("paths")
                    .getOrElse { return DsmToolResult.error(it.message ?: "Invalid 'paths'") }
                if (rawPaths.isEmpty()) {
                    return DsmToolResult.error("Parameter 'paths' is required for action=compress.")
                }
                val destFile = args.str("dest_file_path")
                validateNasAbsolutePath(destFile, minSegments = 2)?.let {
                    return DsmToolResult.error("Invalid 'dest_file_path': $it")
                }
                val normalizedDest = destFile.trim().trimEnd('/')
                val destName = normalizedDest.substringAfterLast('/')
                if (!destName.endsWith(".zip", ignoreCase = true) || destName.length <= 4) {
                    return DsmToolResult.error("Parameter 'dest_file_path' must specify a valid filename ending with '.zip'.")
                }
                val normalizedSources = mutableListOf<String>()
                for (src in rawPaths) {
                    validateNasAbsolutePath(src, minSegments = 2)?.let { err ->
                        return DsmToolResult.error("Invalid source path '$src': $err")
                    }
                    val cleanSrc = src.trim().trimEnd('/')
                    if (normalizedDest == cleanSrc || normalizedDest.startsWith("$cleanSrc/")) {
                        return DsmToolResult.error("Refused: output archive '$normalizedDest' cannot be inside source path '$cleanSrc'.")
                    }
                    normalizedSources += cleanSrc
                }
                val distinctSources = normalizedSources.distinct()
                when (val res = fileStationRepository.compressToZip(distinctSources, normalizedDest)) {
                    is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
                    is DsmResult.Success -> DsmToolResult.ok("Compressed ${distinctSources.size} item(s) into '$normalizedDest'.")
                }
            }
            "extract" -> {
                val archivePath = args.str("archive_path")
                val destFolder = args.str("dest_folder_path")
                validateNasAbsolutePath(archivePath, minSegments = 2)?.let {
                    return DsmToolResult.error("Invalid 'archive_path': $it")
                }
                validateNasAbsolutePath(destFolder, minSegments = 1)?.let {
                    return DsmToolResult.error("Invalid 'dest_folder_path': $it")
                }
                val normalizedArchive = archivePath.trim().trimEnd('/')
                val normalizedDest = destFolder.trim().trimEnd('/')
                when (val res = fileStationRepository.extractArchive(normalizedArchive, normalizedDest)) {
                    is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
                    is DsmResult.Success -> DsmToolResult.ok("Extracted '$normalizedArchive' into '$normalizedDest'.")
                }
            }
            else -> DsmToolResult.error("Unsupported action. Use 'compress' or 'extract'.")
        }
    }
}

private class EmptyRecycleBinTool(
    private val fileStationRepository: FileStationRepository,
) : DsmTool {
    override val name = "empty_recycle_bin"
    override val displayTitle = "清空共享文件夹回收站"
    override val description = "Permanently empty the #recycle bin of a top-level Synology shared folder (destructive, requires confirmation)."
    override val inputSchema = jsonSchema(
        required = listOf("share_path"),
        properties = mapOf(
            "share_path" to stringProp("Top-level shared folder path, e.g. /docker or /video"),
        ),
    )

    override fun riskFor(args: JsonObject) = AgentToolRisk.DANGEROUS
    override fun summaryFor(args: JsonObject) = "清空回收站：${args.str("share_path").trimEnd('/')}"
    override fun previewFor(args: JsonObject) = "EMPTY RECYCLE BIN: ${args.str("share_path").trimEnd('/')}/#recycle"

    override suspend fun execute(args: JsonObject): DsmToolResult {
        val sharePath = args.str("share_path")
        validateNasAbsolutePath(sharePath, minSegments = 1)?.let {
            return DsmToolResult.error("Invalid 'share_path': $it")
        }
        val normalized = sharePath.trim().trimEnd('/')
        val segments = normalized.removePrefix("/").split('/')
        if (segments.size != 1 || segments[0].equals("#recycle", ignoreCase = true)) {
            return DsmToolResult.error("Parameter 'share_path' must be a top-level shared folder (e.g. '/docker'), not a subfolder.")
        }
        return when (val res = fileStationRepository.emptyRecycleBin(normalized)) {
            is DsmResult.Failure -> DsmToolResult.error(res.error.toLocalizedMessage())
            is DsmResult.Success -> DsmToolResult.ok("Emptied recycle bin for shared folder '$normalized'.")
        }
    }
}
