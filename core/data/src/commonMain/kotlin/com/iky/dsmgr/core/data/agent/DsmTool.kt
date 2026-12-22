package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.model.AgentToolRisk
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class AgentImageAttachment(
    val label: String,
    val mimeType: String,
    val base64Data: String,
    val detail: String = "auto",
)

data class DsmToolResult(
    val isError: Boolean,
    val content: String,
    val attachedImages: List<AgentImageAttachment> = emptyList(),
) {
    companion object {
        fun ok(content: String): DsmToolResult = DsmToolResult(isError = false, content = content)
        fun okWithImages(
            content: String,
            images: List<AgentImageAttachment>,
        ): DsmToolResult = DsmToolResult(isError = false, content = content, attachedImages = images)
        fun error(message: String): DsmToolResult = DsmToolResult(isError = true, content = message)
    }
}

/**
 * MCP-aligned in-process tool contract exposed to the DSMgr AI Agent.
 */
interface DsmTool {
    val name: String
    val displayTitle: String
    val description: String
    val inputSchema: JsonObject

    fun riskFor(args: JsonObject): AgentToolRisk
    fun summaryFor(args: JsonObject): String
    fun previewFor(args: JsonObject): String = args.toString()

    suspend fun execute(args: JsonObject): DsmToolResult
}

class DsmToolRegistry(
    tools: List<DsmTool>,
) {
    private val byName: Map<String, DsmTool> = tools.associateBy { it.name }

    init {
        require(byName.size == tools.size) {
            val duplicates = tools.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
            "Duplicate DSM tool names registered: $duplicates"
        }
    }

    val allTools: List<DsmTool> = tools

    fun find(name: String): DsmTool? = byName[name]

    /**
     * Exports all registered tools in OpenAI Function Calling / Tool Calling JSON schema format.
     */
    fun toOpenAiToolsJson(): JsonArray = buildJsonArray {
        allTools.forEach { tool ->
            add(
                buildJsonObject {
                    put("type", "function")
                    put(
                        "function",
                        buildJsonObject {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("parameters", tool.inputSchema)
                        },
                    )
                },
            )
        }
    }
}

internal fun jsonSchema(
    required: List<String> = emptyList(),
    properties: Map<String, JsonObject> = emptyMap(),
): JsonObject = buildJsonObject {
    put("type", "object")
    put(
        "properties",
        buildJsonObject {
            properties.forEach { (k, v) -> put(k, v) }
        },
    )
    if (required.isNotEmpty()) {
        put(
            "required",
            buildJsonArray {
                required.forEach { add(JsonPrimitive(it)) }
            },
        )
    }
}

internal fun stringProp(description: String, enumValues: List<String>? = null): JsonObject = buildJsonObject {
    put("type", "string")
    put("description", description)
    if (enumValues != null) {
        put(
            "enum",
            buildJsonArray {
                enumValues.forEach { add(JsonPrimitive(it)) }
            },
        )
    }
}

internal fun intProp(description: String): JsonObject = buildJsonObject {
    put("type", "integer")
    put("description", description)
}

internal fun boolProp(description: String): JsonObject = buildJsonObject {
    put("type", "boolean")
    put("description", description)
}

internal fun stringArrayProp(description: String): JsonObject = buildJsonObject {
    put("type", "array")
    put("description", description)
    put(
        "items",
        buildJsonObject {
            put("type", "string")
        },
    )
}

internal fun intArrayProp(description: String): JsonObject = buildJsonObject {
    put("type", "array")
    put("description", description)
    put(
        "items",
        buildJsonObject {
            put("type", "integer")
        },
    )
}

internal fun JsonObject.str(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

internal fun JsonObject.intOr(key: String, default: Int): Int =
    (this[key] as? JsonPrimitive)?.intOrNull ?: default

internal fun JsonObject.intOrNull(key: String): Int? {
    val prim = this[key] as? JsonPrimitive ?: return null
    prim.intOrNull?.let { return it }
    val dbl = prim.doubleOrNull ?: return null
    return if (dbl.isFinite() && dbl % 1.0 == 0.0 && dbl in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble()) {
        dbl.toInt()
    } else {
        null
    }
}

internal fun JsonObject.longOrNull(key: String): Long? {
    val prim = this[key] as? JsonPrimitive ?: return null
    prim.longOrNull?.let { return it }
    val dbl = prim.doubleOrNull ?: return null
    return if (dbl.isFinite() && dbl % 1.0 == 0.0 && dbl in Long.MIN_VALUE.toDouble()..Long.MAX_VALUE.toDouble()) {
        dbl.toLong()
    } else {
        null
    }
}

internal fun JsonObject.boolOrNull(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull

internal fun JsonObject.strList(key: String): List<String> =
    (this[key] as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
        .orEmpty()

internal fun JsonObject.strictStrList(key: String): Result<List<String>> {
    val raw = this[key] ?: return Result.success(emptyList())
    if (raw is JsonNull) return Result.success(emptyList())
    val arr = raw as? JsonArray
        ?: return Result.failure(IllegalArgumentException("Parameter '$key' must be an array of strings."))
    val out = ArrayList<String>(arr.size)
    for ((idx, item) in arr.withIndex()) {
        val prim = item as? JsonPrimitive
        if (prim == null || !prim.isString || prim.content.trim().isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Parameter '$key[$idx]' must be a non-empty string."),
            )
        }
        out += prim.content.trim()
    }
    return Result.success(out)
}

internal fun JsonObject.strictInt(key: String, default: Int): Result<Int> {
    val raw = this[key] ?: return Result.success(default)
    if (raw is JsonNull) return Result.success(default)
    val prim = raw as? JsonPrimitive
        ?: return Result.failure(IllegalArgumentException("Parameter '$key' must be an integer."))
    if (prim.isString) {
        return Result.failure(IllegalArgumentException("Parameter '$key' must be an integer, got string '${prim.content}'."))
    }
    prim.intOrNull?.let { return Result.success(it) }
    val dbl = prim.doubleOrNull
    if (dbl != null && dbl.isFinite() && dbl % 1.0 == 0.0 && dbl in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble()) {
        return Result.success(dbl.toInt())
    }
    return Result.failure(IllegalArgumentException("Parameter '$key' must be a valid 32-bit integer."))
}

internal fun JsonObject.strictBool(key: String, default: Boolean): Result<Boolean> {
    val raw = this[key] ?: return Result.success(default)
    if (raw is JsonNull) return Result.success(default)
    val prim = raw as? JsonPrimitive
        ?: return Result.failure(IllegalArgumentException("Parameter '$key' must be a boolean (true/false)."))
    if (prim.isString) {
        return Result.failure(IllegalArgumentException("Parameter '$key' must be a boolean, got string '${prim.content}'."))
    }
    val value = prim.booleanOrNull
        ?: return Result.failure(IllegalArgumentException("Parameter '$key' must be a boolean (true/false)."))
    return Result.success(value)
}

internal fun JsonObject.strictLongList(key: String): Result<List<Long>> {
    val raw = this[key] ?: return Result.success(emptyList())
    if (raw is JsonNull) return Result.success(emptyList())
    val arr = raw as? JsonArray
        ?: return Result.failure(IllegalArgumentException("Parameter '$key' must be an array of integers."))
    val out = ArrayList<Long>(arr.size)
    for ((idx, item) in arr.withIndex()) {
        val prim = item as? JsonPrimitive
        if (prim == null || prim.isString) {
            return Result.failure(IllegalArgumentException("Parameter '$key[$idx]' must be an integer."))
        }
        val parsed = prim.longOrNull ?: prim.doubleOrNull?.takeIf {
            it.isFinite() && it % 1.0 == 0.0 && it >= Long.MIN_VALUE.toDouble() && it < 9223372036854775808.0
        }?.toLong()
        if (parsed == null) {
            return Result.failure(IllegalArgumentException("Parameter '$key[$idx]' must be a valid integer."))
        }
        out += parsed
    }
    return Result.success(out)
}

internal fun detectAttachedImageMimeType(bytes: ByteArray): String? {
    if (bytes.size >= 3 &&
        bytes[0] == 0xFF.toByte() &&
        bytes[1] == 0xD8.toByte() &&
        bytes[2] == 0xFF.toByte()
    ) {
        return "image/jpeg"
    }
    if (bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte() &&
        bytes[4] == 0x0D.toByte() &&
        bytes[5] == 0x0A.toByte() &&
        bytes[6] == 0x1A.toByte() &&
        bytes[7] == 0x0A.toByte()
    ) {
        return "image/png"
    }
    if (bytes.size >= 12 &&
        bytes[0] == 0x52.toByte() &&
        bytes[1] == 0x49.toByte() &&
        bytes[2] == 0x46.toByte() &&
        bytes[3] == 0x46.toByte() &&
        bytes[8] == 0x57.toByte() &&
        bytes[9] == 0x45.toByte() &&
        bytes[10] == 0x42.toByte() &&
        bytes[11] == 0x50.toByte()
    ) {
        return "image/webp"
    }
    if (bytes.size >= 6 &&
        bytes[0] == 0x47.toByte() &&
        bytes[1] == 0x49.toByte() &&
        bytes[2] == 0x46.toByte() &&
        bytes[3] == 0x38.toByte() &&
        (bytes[4] == 0x37.toByte() || bytes[4] == 0x39.toByte()) &&
        bytes[5] == 0x61.toByte()
    ) {
        return "image/gif"
    }
    return null
}

internal fun truncateOutput(text: String, maxChars: Int = 600_000): String {
    if (text.length <= maxChars) return text
    return text.take(maxChars) + "\n... [output hard-capped at $maxChars chars, total ${text.length} chars]"
}

/**
 * Validates a Synology NAS absolute path:
 * - Must start with '/' and contain no NUL, '\\', or '//'
 * - Must not contain '.' or '..' path segments
 * - Must have at least [minSegments] non-empty path segments
 * Returns null if valid, or an error message if invalid.
 */
internal fun validateNasAbsolutePath(rawPath: String, minSegments: Int = 1): String? {
    val trimmed = rawPath.trim()
    if (trimmed.isEmpty() || !trimmed.startsWith("/")) {
        return "Path must be an absolute path starting with '/'."
    }
    if (trimmed.contains('\\') || trimmed.contains("//") || trimmed.any { it.code < 0x20 || it == '\u007F' }) {
        return "Path contains illegal characters or consecutive slashes: '$rawPath'."
    }
    val normalized = trimmed.trimEnd('/')
    if (normalized.isEmpty()) {
        return if (minSegments == 0) null else "Refused: path cannot target root '/'."
    }
    val segments = normalized.removePrefix("/").split('/')
    if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
        return "Path contains illegal traversal segment ('.' or '..'): '$rawPath'."
    }
    if (segments.size < minSegments) {
        return if (minSegments >= 2) {
            "Refused: path must target an item inside a shared folder (e.g. /share/item), not a top-level share."
        } else {
            "Path must specify at least $minSegments path segment(s)."
        }
    }
    return null
}

internal fun formatByteSize(bytes: Long): String {
    if (bytes < 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    val tb = gb * 1024.0
    return when {
        bytes >= tb -> "${((bytes / tb) * 100).toLong() / 100.0} TB"
        bytes >= gb -> "${((bytes / gb) * 100).toLong() / 100.0} GB"
        bytes >= mb -> "${((bytes / mb) * 10).toLong() / 10.0} MB"
        bytes >= kb -> "${((bytes / kb) * 10).toLong() / 10.0} KB"
        else -> "$bytes B"
    }
}
