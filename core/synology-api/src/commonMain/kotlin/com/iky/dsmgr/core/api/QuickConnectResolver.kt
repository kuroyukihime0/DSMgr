package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.network.DsmJson
import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

data class QuickConnectResolution(
    val serverId: String,
    val candidateBaseUrls: List<String>,
)

class QuickConnectResolver(
    private val httpClient: HttpClient,
    private val endpointUrl: String = "https://global.quickconnect.to/Serv.php",
) {
    suspend fun resolve(
        quickConnectId: String,
        preferHttps: Boolean = true,
    ): DsmResult<QuickConnectResolution> {
        val cleanId = quickConnectId.trim()
        if (cleanId.isEmpty()) {
            return DsmResult.Failure(DsmError.Network("QuickConnect ID 不能为空"))
        }

        val payload = buildJsonObject {
            put("version", 1)
            put("command", "get_server_info")
            put("stop_when_error", false)
            put("stop_when_success", false)
            put("id", if (preferHttps) "dsm_portal_https" else "dsm_portal")
            put("serverID", cleanId)
            put("is_gofile", false)
        }

        return try {
            val raw = httpClient.post(endpointUrl) {
                contentType(ContentType.Application.Json)
                setBody(DsmJson.encodeToString(JsonObject.serializer(), payload))
            }.bodyAsText()

            val root = DsmJson.parseToJsonElement(raw).jsonObject
            val errno = (root["errno"] as? JsonPrimitive)?.intOrNull ?: 0
            if (errno != 0) {
                return DsmResult.Failure(DsmError.ServerError(errno, "QuickConnect 解析失败 (errno=$errno)"))
            }

            val candidates = extractCandidates(cleanId, root, preferHttps)
            if (candidates.isEmpty()) {
                DsmResult.Failure(DsmError.Network("未能从 QuickConnect 获取任何可用地址"))
            } else {
                DsmResult.Success(QuickConnectResolution(cleanId, candidates))
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            DsmResult.Failure(DsmError.Network(t.message ?: "QuickConnect 解析异常", t))
        }
    }

    private fun extractCandidates(
        serverId: String,
        root: JsonObject,
        preferHttps: Boolean,
    ): List<String> {
        val scheme = if (preferHttps) "https" else "http"
        val service = root["service"] as? JsonObject
        val localPort = service?.intValue("port") ?: if (preferHttps) 5001 else 5000
        val extPort = service?.intValue("ext_port")?.takeIf { it > 0 } ?: localPort
        val relayIp = service?.stringValue("relay_ip")?.takeIf { it.isNotBlank() }
        val relayPort = service?.intValue("relay_port")?.takeIf { it > 0 }
        val relayRegion = service?.stringValue("relay_region")?.takeIf { it.isNotBlank() }

        val server = root["server"] as? JsonObject
        val ddns = server?.stringValue("ddns")?.takeIf { it.isNotBlank() && it != "NULL" }
        val externalIp = (server?.get("external") as? JsonObject)?.stringValue("ip")?.takeIf { it.isNotBlank() }
        val lanIps = (server?.get("interface") as? JsonArray).orEmpty().mapNotNull { iface ->
            (iface as? JsonObject)?.stringValue("ip")?.takeIf { it.isNotBlank() }
        }

        fun formatHost(host: String): String =
            if (host.contains(':') && !host.startsWith('[')) "[$host]" else host

        val urls = linkedSetOf<String>()
        lanIps.forEach { ip -> urls.add("$scheme://${formatHost(ip)}:$localPort") }
        if (ddns != null) urls.add("$scheme://${formatHost(ddns)}:$extPort")
        if (externalIp != null) urls.add("$scheme://${formatHost(externalIp)}:$extPort")
        if (relayIp != null && relayPort != null) urls.add("$scheme://${formatHost(relayIp)}:$relayPort")
        if (relayRegion != null) urls.add("https://$serverId.$relayRegion.quickconnect.to")
        urls.add("https://$serverId.quickconnect.to")
        return urls.toList()
    }

    private fun JsonObject.stringValue(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.intValue(key: String): Int? =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
}
