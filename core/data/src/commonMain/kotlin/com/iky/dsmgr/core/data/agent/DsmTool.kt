package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.model.AgentToolRisk
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class DsmToolResult(
    val isError: Boolean,
    val content: String,
) {
    companion object {
        fun ok(content: String): DsmToolResult = DsmToolResult(isError = false, content = content)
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
