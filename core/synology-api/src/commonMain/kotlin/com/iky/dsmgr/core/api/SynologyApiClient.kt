package com.iky.dsmgr.core.api

import com.iky.dsmgr.core.model.ApiDescriptor
import com.iky.dsmgr.core.model.DsmCapabilities
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.DsmSystemInfo
import com.iky.dsmgr.core.network.DsmJson
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HeaderValueParam
import io.ktor.http.HttpHeaders
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlin.concurrent.Volatile
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class LoginOutcome(
    val sid: String,
    val synoToken: String,
    val deviceId: String?,
)

class SynologyApiClient(
    private val baseUrl: String,
    private val httpClient: HttpClient,
    initialRegistry: ApiRegistry = ApiRegistry(),
) {
    private val normalizedBaseUrl: String = baseUrl.trimEnd('/')
    val originUrl: String get() = normalizedBaseUrl
    internal val rawHttpClient: HttpClient get() = httpClient

    @Volatile
    var registry: ApiRegistry = initialRegistry
        private set

    @Volatile
    var sid: String? = null
        private set

    @Volatile
    var synoToken: String? = null
        private set

    @Volatile
    var deviceId: String? = null
        private set

    val capabilities: DsmCapabilities
        get() = registry.detectCapabilities()

    suspend fun fetchApiInfo(): DsmResult<ApiRegistry> {
        return safeRequest(CoreApiSpecs.ApiInfo.apiName) {
            val response = httpClient.get("$normalizedBaseUrl/webapi/entry.cgi") {
                parameter("api", CoreApiSpecs.ApiInfo.apiName)
                parameter("version", "1")
                parameter("method", "query")
                parameter("query", "all")
            }
            ensureHttpSuccess(response, CoreApiSpecs.ApiInfo.apiName)
            val responseText = response.bodyAsText()

            val envelope = decodeEnvelope(
                responseText,
                MapSerializer(String.serializer(), ApiInfoEntryDto.serializer()),
            )
            if (envelope.success && envelope.data != null) {
                val descriptors = envelope.data.mapValues { (name, dto) ->
                    ApiDescriptor(
                        name = name,
                        path = dto.path,
                        minVersion = dto.minVersion,
                        maxVersion = dto.maxVersion,
                        requestFormat = dto.requestFormat,
                    )
                }
                registry = ApiRegistry(descriptors)
                DsmResult.Success(registry)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.ApiInfo.apiName, envelope.error))
            }
        }
    }

    suspend fun login(
        account: String,
        password: String,
        otpCode: String? = null,
        existingDeviceId: String? = null,
        rememberDevice: Boolean = true,
        deviceName: String = "DSMgr",
    ): DsmResult<LoginOutcome> {
        val endpoint = registry.resolve(CoreApiSpecs.Auth)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.Auth.apiName))

        return safeRequest(CoreApiSpecs.Auth.apiName) {
            val formParams = parameters {
                append("api", endpoint.apiName)
                append("version", endpoint.version.toString())
                append("method", "login")
                append("account", account)
                append("passwd", password)
                append("format", "cookie")
                append("enable_syno_token", "yes")
                if (rememberDevice) {
                    append("enable_device_token", "yes")
                    append("device_name", deviceName)
                }
                if (!otpCode.isNullOrBlank()) {
                    append("otp_code", otpCode.trim())
                }
                val did = existingDeviceId ?: deviceId
                if (!did.isNullOrBlank()) {
                    append("device_id", did)
                }
            }

            val response = httpClient.submitForm(
                url = "$normalizedBaseUrl/webapi/${endpoint.path}",
                formParameters = formParams,
            )
            ensureHttpSuccess(response, CoreApiSpecs.Auth.apiName)
            val responseText = response.bodyAsText()

            val envelope = decodeEnvelope(responseText, AuthLoginDataDto.serializer())
            if (envelope.success && envelope.data != null) {
                sid = envelope.data.sid
                synoToken = envelope.data.synoToken
                if (!envelope.data.did.isNullOrBlank()) {
                    deviceId = envelope.data.did
                }
                DsmResult.Success(
                    LoginOutcome(
                        sid = envelope.data.sid,
                        synoToken = envelope.data.synoToken,
                        deviceId = deviceId,
                    ),
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.Auth.apiName, envelope.error))
            }
        }
    }

    suspend fun logout(): DsmResult<Unit> {
        val endpoint = registry.resolve(CoreApiSpecs.Auth)
            ?: return DsmResult.Success(Unit)

        val result = safeRequest(CoreApiSpecs.Auth.apiName) {
            postAuthenticatedForm(
                endpoint = endpoint,
                method = "logout",
            )
            DsmResult.Success(Unit)
        }
        sid = null
        synoToken = null
        return result
    }

    suspend fun fetchDsmInfo(): DsmResult<DsmSystemInfo> {
        val endpoint = registry.resolve(CoreApiSpecs.DsmInfo)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.DsmInfo.apiName))

        return safeRequest(CoreApiSpecs.DsmInfo.apiName) {
            val responseText = postAuthenticatedForm(
                endpoint = endpoint,
                method = "getinfo",
            )
            val envelope = decodeEnvelope(responseText, DsmInfoDataDto.serializer())
            if (envelope.success && envelope.data != null) {
                val dto = envelope.data
                DsmResult.Success(
                    DsmSystemInfo(
                        model = dto.model,
                        versionString = dto.versionString,
                        ramMb = dto.ram,
                        temperature = dto.temperature,
                        temperatureWarn = dto.temperatureWarn,
                        uptimeSeconds = dto.uptime,
                        hostname = dto.hostname?.takeIf { it.isNotBlank() },
                    ),
                )
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.DsmInfo.apiName, envelope.error))
            }
        }
    }

    suspend fun fetchServerHostname(): String? {
        val candidates = listOf(
            CoreApiSpecs.DsmNetwork to "list",
            CoreApiSpecs.CoreNetwork to "get",
        )
        for ((spec, method) in candidates) {
            val endpoint = registry.resolve(spec) ?: continue
            val name = try {
                val raw = postAuthenticatedForm(endpoint = endpoint, method = method)
                val envelope = decodeEnvelope(raw, JsonElement.serializer())
                if (envelope.success && envelope.data is JsonObject) {
                    val dataObj = envelope.data
                    val hostname = (dataObj["hostname"] as? JsonPrimitive)?.contentOrNull
                        ?: (dataObj["server_name"] as? JsonPrimitive)?.contentOrNull
                    hostname?.trim()?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (!name.isNullOrBlank()) return name
        }
        return null
    }

    suspend fun executeCompound(
        requests: List<CompoundSubRequest>,
        mode: String = "parallel",
        stopWhenError: Boolean = false,
    ): DsmResult<List<CompoundItemResultDto>> {
        val endpoint = registry.resolve(CoreApiSpecs.EntryRequest)
            ?: return DsmResult.Failure(DsmError.ApiUnsupported(CoreApiSpecs.EntryRequest.apiName))

        val compoundPayload = DsmJson.encodeToString(
            JsonArray.serializer(),
            JsonArray(requests.map { it.toJsonObject() }),
        )

        return safeRequest(CoreApiSpecs.EntryRequest.apiName) {
            val responseText = postAuthenticatedForm(
                endpoint = endpoint,
                method = "request",
                extraParams = mapOf(
                    "compound" to compoundPayload,
                    "mode" to mode,
                    "stop_when_error" to stopWhenError.toString(),
                ),
            )
            val envelope = decodeEnvelope(responseText, CompoundResponseDataDto.serializer())
            if (envelope.success && envelope.data != null) {
                DsmResult.Success(envelope.data.result)
            } else {
                DsmResult.Failure(SynoErrorMapper.map(CoreApiSpecs.EntryRequest.apiName, envelope.error))
            }
        }
    }

    suspend fun postAuthenticatedForm(
        endpoint: ResolvedEndpoint,
        method: String,
        extraParams: Map<String, String> = emptyMap(),
        requestTimeoutMillis: Long? = null,
    ): String {
        val formParams = parameters {
            append("api", endpoint.apiName)
            append("version", endpoint.version.toString())
            append("method", method)
            extraParams.forEach { (key, value) -> append(key, value) }
        }
        val response = httpClient.submitForm(
            url = "$normalizedBaseUrl/webapi/${endpoint.path}",
            formParameters = formParams,
        ) {
            if (requestTimeoutMillis != null) {
                timeout {
                    this.requestTimeoutMillis = requestTimeoutMillis
                    this.socketTimeoutMillis = requestTimeoutMillis
                }
            }
            synoToken?.takeIf { it.isNotBlank() }?.let { token ->
                header("X-SYNO-TOKEN", token)
            }
            buildCookieHeader()?.let { cookie ->
                header(HttpHeaders.Cookie, cookie)
            }
        }
        ensureHttpSuccess(response, endpoint.apiName)
        return response.bodyAsText()
    }

    suspend fun getAuthenticatedBytes(
        endpoint: ResolvedEndpoint,
        method: String,
        extraParams: Map<String, String> = emptyMap(),
    ): DsmResult<ByteArray> = safeRequest(endpoint.apiName) {
        val response = httpClient.get("$normalizedBaseUrl/webapi/${endpoint.path}") {
            parameter("api", endpoint.apiName)
            parameter("version", endpoint.version.toString())
            parameter("method", method)
            extraParams.forEach { (key, value) -> parameter(key, value) }
            synoToken?.takeIf { it.isNotBlank() }?.let { token ->
                header("X-SYNO-TOKEN", token)
            }
            buildCookieHeader()?.let { cookie ->
                header(HttpHeaders.Cookie, cookie)
            }
        }
        if (!response.status.isSuccess()) {
            return@safeRequest DsmResult.Failure(
                DsmError.Network("HTTP ${response.status.value} ${response.status.description} (${endpoint.apiName})"),
            )
        }
        val contentType = response.contentType()
        val disposition = response.headers[HttpHeaders.ContentDisposition]
        val isAttachment = disposition?.contains("attachment", ignoreCase = true) == true
        if (!isAttachment && contentType?.match(ContentType.Application.Json) == true) {
            val rawText = response.bodyAsText()
            val parsedError = runCatching {
                decodeEnvelope(rawText, JsonElement.serializer())
            }.getOrNull()
            if (parsedError != null && !parsedError.success) {
                return@safeRequest DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, parsedError.error))
            }
            return@safeRequest DsmResult.Success(rawText.encodeToByteArray())
        }
        DsmResult.Success(response.bodyAsBytes())
    }

    suspend fun downloadAuthenticatedStream(
        endpoint: ResolvedEndpoint,
        method: String,
        extraParams: Map<String, String> = emptyMap(),
        onChunk: suspend (ByteArray, Int) -> Unit,
    ): DsmResult<Long> = safeRequest(endpoint.apiName) {
        httpClient.prepareGet("$normalizedBaseUrl/webapi/${endpoint.path}") {
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = 300_000L
            }
            parameter("api", endpoint.apiName)
            parameter("version", endpoint.version.toString())
            parameter("method", method)
            extraParams.forEach { (key, value) -> parameter(key, value) }
            synoToken?.takeIf { it.isNotBlank() }?.let { token ->
                header("X-SYNO-TOKEN", token)
            }
            buildCookieHeader()?.let { cookie ->
                header(HttpHeaders.Cookie, cookie)
            }
        }.execute { response ->
            if (!response.status.isSuccess()) {
                return@execute DsmResult.Failure(
                    DsmError.Network("HTTP ${response.status.value} ${response.status.description} (${endpoint.apiName})"),
                )
            }
            val contentType = response.contentType()
            val disposition = response.headers[HttpHeaders.ContentDisposition]
            val isAttachment = disposition?.contains("attachment", ignoreCase = true) == true
            if (!isAttachment && contentType?.match(ContentType.Application.Json) == true) {
                val rawText = response.bodyAsText()
                val parsedError = runCatching {
                    decodeEnvelope(rawText, JsonElement.serializer())
                }.getOrNull()
                if (parsedError != null && !parsedError.success) {
                    return@execute DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, parsedError.error))
                }
                val bytes = rawText.encodeToByteArray()
                if (bytes.isNotEmpty()) {
                    onChunk(bytes, bytes.size)
                }
                return@execute DsmResult.Success(bytes.size.toLong())
            }

            val channel = response.bodyAsChannel()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = channel.readAvailable(buffer, 0, buffer.size)
                if (read < 0) break
                if (read > 0) {
                    onChunk(buffer, read)
                    total += read
                }
            }
            DsmResult.Success(total)
        }
    }

    suspend fun downloadAuthenticatedPrefix(
        endpoint: ResolvedEndpoint,
        method: String,
        extraParams: Map<String, String> = emptyMap(),
        maxBytes: Int = 65_536,
    ): DsmResult<Pair<ByteArray, Boolean>> = safeRequest(endpoint.apiName) {
        val safeMaxBytes = maxBytes.coerceAtLeast(1)
        httpClient.prepareGet("$normalizedBaseUrl/webapi/${endpoint.path}") {
            parameter("api", endpoint.apiName)
            parameter("version", endpoint.version.toString())
            parameter("method", method)
            extraParams.forEach { (key, value) -> parameter(key, value) }
            synoToken?.takeIf { it.isNotBlank() }?.let { token ->
                header("X-SYNO-TOKEN", token)
            }
            buildCookieHeader()?.let { cookie ->
                header(HttpHeaders.Cookie, cookie)
            }
        }.execute { response ->
            if (!response.status.isSuccess()) {
                return@execute DsmResult.Failure(
                    DsmError.Network("HTTP ${response.status.value} ${response.status.description} (${endpoint.apiName})"),
                )
            }
            val contentType = response.contentType()
            val disposition = response.headers[HttpHeaders.ContentDisposition]
            val isAttachment = disposition?.contains("attachment", ignoreCase = true) == true
            val channel = response.bodyAsChannel()
            val out = ByteArray(safeMaxBytes)
            val temp = ByteArray(8 * 1024)
            var collected = 0
            var truncated = false
            while (true) {
                val read = channel.readAvailable(temp, 0, temp.size)
                if (read < 0) break
                if (read == 0) continue
                val remaining = safeMaxBytes - collected
                if (read > remaining) {
                    if (remaining > 0) {
                        temp.copyInto(out, destinationOffset = collected, startIndex = 0, endIndex = remaining)
                        collected += remaining
                    }
                    truncated = true
                    channel.cancel()
                    break
                } else {
                    temp.copyInto(out, destinationOffset = collected, startIndex = 0, endIndex = read)
                    collected += read
                }
            }
            val resultBytes = out.copyOf(collected)
            if (!isAttachment && !truncated && contentType?.match(ContentType.Application.Json) == true) {
                val rawText = resultBytes.decodeToString()
                val parsedError = runCatching {
                    decodeEnvelope(rawText, JsonElement.serializer())
                }.getOrNull()
                if (parsedError != null && !parsedError.success) {
                    return@execute DsmResult.Failure(SynoErrorMapper.map(endpoint.apiName, parsedError.error))
                }
            }
            DsmResult.Success(resultBytes to truncated)
        }
    }

    suspend fun uploadAuthenticatedMultipart(
        endpoint: ResolvedEndpoint,
        method: String,
        fields: Map<String, String>,
        fileName: String,
        fileBytes: ByteArray,
    ): String {
        val multipartBody = buildMultipartFormBody(
            apiName = endpoint.apiName,
            version = endpoint.version,
            method = method,
            fields = fields,
            fileName = fileName,
            fileBytes = fileBytes,
        )
        val response = httpClient.post("$normalizedBaseUrl/webapi/${endpoint.path}") {
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = 300_000L
            }
            parameter("api", endpoint.apiName)
            parameter("version", endpoint.version.toString())
            parameter("method", method)
            synoToken?.takeIf { it.isNotBlank() }?.let { token ->
                header("X-SYNO-TOKEN", token)
            }
            buildCookieHeader()?.let { cookie ->
                header(HttpHeaders.Cookie, cookie)
            }
            setBody(multipartBody)
        }
        ensureHttpSuccess(response, endpoint.apiName)
        return response.bodyAsText()
    }

    private fun ensureHttpSuccess(response: HttpResponse, apiName: String) {
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value} ${response.status.description} ($apiName)")
        }
    }

    private fun buildCookieHeader(): String? {
        val parts = buildList {
            sid?.takeIf { it.isNotBlank() }?.let { add("id=$it") }
            deviceId?.takeIf { it.isNotBlank() }?.let { add("did=$it") }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    private fun <T> decodeEnvelope(
        rawJson: String,
        dataSerializer: KSerializer<T>,
    ): SynoEnvelope<T> = DsmJson.decodeFromString(SynoEnvelope.serializer(dataSerializer), rawJson)

    private suspend inline fun <T> safeRequest(
        apiName: String,
        block: () -> DsmResult<T>,
    ): DsmResult<T> = try {
        block()
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        DsmResult.Failure(DsmError.Network(message = t.message ?: "Request failed: $apiName", cause = t))
    }
}

private const val MULTIPART_BOUNDARY_PREFIX = "DSMgrBoundary"
private const val HEX_DIGITS = "0123456789abcdef"

private fun generateMultipartBoundary(): String {
    val randomBytes = Random.nextBytes(12)
    return buildString(MULTIPART_BOUNDARY_PREFIX.length + randomBytes.size * 2) {
        append(MULTIPART_BOUNDARY_PREFIX)
        for (byte in randomBytes) {
            val value = byte.toInt() and 0xFF
            append(HEX_DIGITS[value ushr 4])
            append(HEX_DIGITS[value and 0x0F])
        }
    }
}

private fun sanitizeMultipartHeaderValue(
    raw: String,
    replaceSlash: Boolean = false,
): String = buildString(raw.length) {
    for (ch in raw) {
        when {
            ch.code < 0x20 || ch == '\u007F' -> Unit
            ch == '"' || ch == '\\' || (replaceSlash && ch == '/') -> append('_')
            else -> append(ch)
        }
    }
}

internal fun buildMultipartFormBody(
    apiName: String,
    version: Int,
    method: String,
    fields: Map<String, String>,
    fileName: String,
    fileBytes: ByteArray,
    boundary: String = generateMultipartBoundary(),
): OutgoingContent.ByteArrayContent {
    val safeHeaderName = sanitizeMultipartHeaderValue(fileName, replaceSlash = true)
        .trim()
        .takeIf { it.isNotEmpty() && it != "." && it != ".." }
        ?: "file"
    val seenKeys = mutableSetOf("api", "version", "method", "file")
    val orderedFields = buildList {
        add("api" to apiName)
        add("version" to version.toString())
        add("method" to method)
        fields.forEach { (key, value) ->
            val safeKey = sanitizeMultipartHeaderValue(key)
            if (safeKey.isNotEmpty() && seenKeys.add(safeKey)) {
                add(safeKey to value)
            }
        }
    }

    val prefixBytes = buildString {
        for ((key, value) in orderedFields) {
            append("--").append(boundary).append("\r\n")
            append("Content-Disposition: form-data; name=\"").append(key).append("\"\r\n\r\n")
            append(value).append("\r\n")
        }
        append("--").append(boundary).append("\r\n")
        append("Content-Disposition: form-data; name=\"file\"; filename=\"").append(safeHeaderName).append("\"\r\n")
        append("Content-Type: application/octet-stream\r\n\r\n")
    }.encodeToByteArray()

    val suffixBytes = "\r\n--$boundary--\r\n".encodeToByteArray()
    val payload = ByteArray(prefixBytes.size + fileBytes.size + suffixBytes.size)
    prefixBytes.copyInto(payload, destinationOffset = 0)
    fileBytes.copyInto(payload, destinationOffset = prefixBytes.size)
    suffixBytes.copyInto(payload, destinationOffset = prefixBytes.size + fileBytes.size)

    return ByteArrayContent(
        bytes = payload,
        contentType = ContentType(
            contentType = "multipart",
            contentSubtype = "form-data",
            parameters = listOf(HeaderValueParam("boundary", boundary)),
        ),
    )
}
