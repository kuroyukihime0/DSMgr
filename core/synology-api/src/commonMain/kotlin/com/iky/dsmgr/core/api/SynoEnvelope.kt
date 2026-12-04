package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.TwoFactorType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
data class SynoErrorPayload(
    val code: Int,
    val errors: JsonElement? = null,
)

@Serializable
data class SynoEnvelope<T>(
    val success: Boolean,
    val data: T? = null,
    val error: SynoErrorPayload? = null,
)

@Serializable
data class ApiInfoEntryDto(
    val path: String,
    val minVersion: Int,
    val maxVersion: Int,
    val requestFormat: String? = null,
)

@Serializable
data class AuthLoginDataDto(
    val sid: String = "",
    @SerialName("synotoken")
    val synoToken: String = "",
    val did: String? = null,
    @SerialName("is_portal_port")
    val isPortalPort: Boolean? = null,
)

@Serializable
data class DsmInfoDataDto(
    val model: String = "Unknown",
    @SerialName("version_string")
    val versionString: String = "",
    val ram: Long = 0,
    val temperature: Int? = null,
    @SerialName("temperature_warn")
    val temperatureWarn: Boolean = false,
    val uptime: Long = 0,
    val hostname: String? = null,
)

@Serializable
data class CompoundResponseDataDto(
    @SerialName("has_fail")
    val hasFail: Boolean = false,
    val result: List<CompoundItemResultDto> = emptyList(),
)

@Serializable
data class CompoundItemResultDto(
    val api: String = "",
    val method: String = "",
    val version: Int = 1,
    val success: Boolean = false,
    val data: JsonElement? = null,
    val error: SynoErrorPayload? = null,
)

data class CompoundSubRequest(
    val api: String,
    val method: String,
    val version: Int,
    val params: Map<String, JsonElement> = emptyMap(),
) {
    fun toJsonObject(): JsonObject = buildJsonObject {
        put("api", api)
        put("method", method)
        put("version", version)
        params.forEach { (key, value) -> put(key, value) }
    }
}

object SynoErrorMapper {
    fun map(apiName: String, payload: SynoErrorPayload?): DsmError {
        val code = payload?.code ?: return DsmError.ServerError(-1, "Unknown server error")
        return when (code) {
            102, 103, 104 -> DsmError.ApiUnsupported(apiName)
            105, 106, 107, 119 -> DsmError.SessionExpired(code)
            403 -> if (apiName == CoreApiSpecs.Auth.apiName) {
                DsmError.TwoFactorRequired(parseTwoFactorType(payload.errors))
            } else {
                DsmError.PermissionDenied(code)
            }
            400, 401, 402, 404, 407, 408, 409, 410 -> DsmError.PermissionDenied(code)
            else -> DsmError.ServerError(code, payload.errors?.toString())
        }
    }

    private fun parseTwoFactorType(errors: JsonElement?): TwoFactorType {
        val types = runCatching {
            errors?.jsonObject?.get("types")?.jsonArray?.mapNotNull {
                it.jsonObject["type"]?.jsonPrimitive?.contentOrNull
            }.orEmpty()
        }.getOrDefault(emptyList())

        return when {
            types.any { it.equals("otp", ignoreCase = true) } -> TwoFactorType.OTP
            types.any { it.contains("approve", ignoreCase = true) } -> TwoFactorType.APPROVE_SIGN_IN
            else -> TwoFactorType.OTP
        }
    }
}

fun String.toJsonPrimitive(): JsonElement = JsonPrimitive(this)
