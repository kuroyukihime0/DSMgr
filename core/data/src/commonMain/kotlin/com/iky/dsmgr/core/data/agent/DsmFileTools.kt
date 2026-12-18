package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.data.FileStationRepository
import com.iky.dsmgr.core.data.TransferRepository
import com.iky.dsmgr.core.model.AgentToolRisk
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.model.toLocalizedMessage
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun createFileStationExtraTools(
    fileStationRepository: FileStationRepository,
    transferRepository: TransferRepository,
): List<DsmTool> = listOf(
    WriteTextFileTool(fileStationRepository, transferRepository),
    CreateFolderTool(fileStationRepository),
    RenameFileTool(fileStationRepository),
    DeleteFileTool(fileStationRepository),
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
