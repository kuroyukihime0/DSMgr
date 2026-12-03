package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.QuickConnectResolver
import com.iky.dsmgr.core.api.SynologyApiClient
import com.iky.dsmgr.core.model.AuthSession
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import com.iky.dsmgr.core.network.createPlatformHttpClient
import com.iky.dsmgr.core.security.NasProfileStore
import com.iky.dsmgr.core.security.SavedCredentials
import io.ktor.client.HttpClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

interface AuthRepository {
    val activeSession: StateFlow<AuthSession?>
    val savedProfiles: StateFlow<List<NasProfile>>
    val activeClient: SynologyApiClient?

    suspend fun login(request: LoginRequest): DsmResult<AuthSession>
    suspend fun loginWithSavedProfile(profileId: String, otpCode: String? = null): DsmResult<AuthSession>
    fun deleteSavedProfile(profileId: String)
    suspend fun logout()
}

class DefaultAuthRepository(
    private val profileStore: NasProfileStore,
) : AuthRepository {
    private val _activeSession = MutableStateFlow<AuthSession?>(null)
    override val activeSession: StateFlow<AuthSession?> = _activeSession.asStateFlow()

    private val _savedProfiles = MutableStateFlow(profileStore.loadProfiles())
    override val savedProfiles: StateFlow<List<NasProfile>> = _savedProfiles.asStateFlow()

    private val sessionMutex = Mutex()
    private var currentHttpClient: HttpClient? = null

    override var activeClient: SynologyApiClient? = null
        private set

    override suspend fun login(request: LoginRequest): DsmResult<AuthSession> {
        val cleanQuickConnectId = request.quickConnectId?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedBaseUrl = if (cleanQuickConnectId != null) {
            val probeClient = createPlatformHttpClient(sslPolicy = request.sslPolicy)
            try {
                when (val qcRes = QuickConnectResolver(probeClient).resolve(cleanQuickConnectId, request.useHttps)) {
                    is DsmResult.Failure -> return qcRes
                    is DsmResult.Success -> {
                        val candidates = qcRes.data.candidateBaseUrls
                        val reachable = coroutineScope {
                            candidates.map { candidate ->
                                async {
                                    val ok = withTimeoutOrNull(4_000L) {
                                        SynologyApiClient(candidate, probeClient).fetchApiInfo() is DsmResult.Success
                                    } == true
                                    candidate to ok
                                }
                            }.awaitAll()
                        }
                        reachable.firstOrNull { it.second }?.first ?: candidates.first()
                    }
                }
            } finally {
                probeClient.close()
            }
        } else {
            request.baseUrl
        }

        val profileHost = cleanQuickConnectId ?: request.host.trim()
        val profileId = if (cleanQuickConnectId != null) {
            buildProfileId("qc:$cleanQuickConnectId", request.port, request.username)
        } else {
            buildProfileId(profileHost, request.port, request.username)
        }
        val cachedCreds = profileStore.loadCredentials(profileId)
        val effectiveDeviceId = request.deviceId ?: cachedCreds?.deviceId

        val httpClient = createPlatformHttpClient(sslPolicy = request.sslPolicy)
        val client = SynologyApiClient(
            baseUrl = resolvedBaseUrl,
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
                existingDeviceId = effectiveDeviceId,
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

        val profile = NasProfile(
            id = profileId,
            name = systemInfo?.model ?: profileHost,
            host = profileHost,
            port = request.port,
            useHttps = request.useHttps,
            sslPolicy = request.sslPolicy,
            username = request.username.trim(),
            dsmVersion = systemInfo?.versionString,
            model = systemInfo?.model,
            quickConnectId = cleanQuickConnectId,
        )

        val session = AuthSession(
            profile = profile,
            sid = loginOutcome.sid,
            synoToken = loginOutcome.synoToken,
            deviceId = loginOutcome.deviceId ?: effectiveDeviceId,
            systemInfo = systemInfo,
            capabilities = client.capabilities,
        )

        sessionMutex.withLock {
            currentHttpClient?.close()
            currentHttpClient = httpClient
            activeClient = client
            _savedProfiles.value = profileStore.saveProfile(profile)
            profileStore.saveCredentials(
                profileId = profileId,
                credentials = SavedCredentials(
                    password = request.password,
                    deviceId = loginOutcome.deviceId ?: effectiveDeviceId,
                ),
            )
            _activeSession.value = session
        }
        return DsmResult.Success(session)
    }

    override suspend fun loginWithSavedProfile(
        profileId: String,
        otpCode: String?,
    ): DsmResult<AuthSession> {
        val profile = _savedProfiles.value.firstOrNull { it.id == profileId }
            ?: return DsmResult.Failure(DsmError.ServerError(-1, "Profile not found"))
        val creds = profileStore.loadCredentials(profileId)
            ?: return DsmResult.Failure(DsmError.PermissionDenied(400))

        return login(
            LoginRequest(
                host = profile.host,
                port = profile.port,
                useHttps = profile.useHttps,
                sslPolicy = profile.sslPolicy,
                username = profile.username,
                password = creds.password,
                otpCode = otpCode,
                deviceId = creds.deviceId,
                rememberDevice = true,
                quickConnectId = profile.quickConnectId,
            ),
        )
    }

    override fun deleteSavedProfile(profileId: String) {
        _savedProfiles.value = profileStore.deleteProfile(profileId)
    }

    override suspend fun logout() {
        sessionMutex.withLock {
            runCatching { activeClient?.logout() }
            currentHttpClient?.close()
            currentHttpClient = null
            activeClient = null
            _activeSession.value = null
        }
    }

    private fun buildProfileId(host: String, port: Int, username: String): String =
        "${host.trim()}:$port:${username.trim()}"
}
