package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.SynologyApiClient
import com.iky.dsmgr.core.model.AuthSession
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import com.iky.dsmgr.core.network.createPlatformHttpClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface AuthRepository {
    val activeSession: StateFlow<AuthSession?>
    val activeClient: SynologyApiClient?

    suspend fun login(request: LoginRequest): DsmResult<AuthSession>
    suspend fun logout()
}

class DefaultAuthRepository : AuthRepository {
    private val _activeSession = MutableStateFlow<AuthSession?>(null)
    override val activeSession: StateFlow<AuthSession?> = _activeSession.asStateFlow()

    private var currentHttpClient: HttpClient? = null

    override var activeClient: SynologyApiClient? = null
        private set

    override suspend fun login(request: LoginRequest): DsmResult<AuthSession> {
        val httpClient = createPlatformHttpClient(sslPolicy = request.sslPolicy)
        val client = SynologyApiClient(
            baseUrl = request.baseUrl,
            httpClient = httpClient,
        )

        when (val infoResult = client.fetchApiInfo()) {
            is DsmResult.Failure -> {
                httpClient.close()
                return infoResult
            }
            is DsmResult.Success -> Unit
        }

        val loginOutcome = when (
            val loginResult = client.login(
                account = request.username.trim(),
                password = request.password,
                otpCode = request.otpCode,
                existingDeviceId = request.deviceId,
                rememberDevice = request.rememberDevice,
            )
        ) {
            is DsmResult.Failure -> {
                httpClient.close()
                return loginResult
            }
            is DsmResult.Success -> loginResult.data
        }

        val systemInfo = when (val dsmInfoResult = client.fetchDsmInfo()) {
            is DsmResult.Success -> dsmInfoResult.data
            is DsmResult.Failure -> null
        }

        currentHttpClient?.close()
        currentHttpClient = httpClient
        activeClient = client

        val profile = NasProfile(
            id = "${request.host.trim()}:${request.port}:${request.username.trim()}",
            name = systemInfo?.model ?: request.host.trim(),
            host = request.host.trim(),
            port = request.port,
            useHttps = request.useHttps,
            sslPolicy = request.sslPolicy,
            username = request.username.trim(),
            dsmVersion = systemInfo?.versionString,
            model = systemInfo?.model,
        )

        val session = AuthSession(
            profile = profile,
            sid = loginOutcome.sid,
            synoToken = loginOutcome.synoToken,
            deviceId = loginOutcome.deviceId,
            systemInfo = systemInfo,
            capabilities = client.capabilities,
        )
        _activeSession.value = session
        return DsmResult.Success(session)
    }

    override suspend fun logout() {
        runCatching { activeClient?.logout() }
        currentHttpClient?.close()
        currentHttpClient = null
        activeClient = null
        _activeSession.value = null
    }
}
