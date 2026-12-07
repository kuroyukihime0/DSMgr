package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.QuickConnectResolver
import com.iky.dsmgr.core.api.SynologyApiClient
import com.iky.dsmgr.core.model.AuthSession
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.network.createPlatformHttpClient
import com.iky.dsmgr.core.security.NasProfileStore
import com.iky.dsmgr.core.security.SavedCredentials
import io.ktor.client.HttpClient
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

interface AuthRepository {
    val activeSession: StateFlow<AuthSession?>
    val savedProfiles: StateFlow<List<NasProfile>>
    val sessionExpiredMessage: StateFlow<String?>
    val activeClient: SynologyApiClient?

    suspend fun login(request: LoginRequest): DsmResult<AuthSession>
    suspend fun loginWithSavedProfile(profileId: String, otpCode: String? = null): DsmResult<AuthSession>
    fun deleteSavedProfile(profileId: String)
    suspend fun handleSessionExpired(message: String = "登录会话已过期，请重新连接")
    fun clearSessionExpiredMessage()
    suspend fun logout()
    fun addSessionChangeListener(listener: () -> Unit) {}
}

class DefaultAuthRepository(
    private val profileStore: NasProfileStore,
) : AuthRepository {
    private val _activeSession = MutableStateFlow<AuthSession?>(null)
    override val activeSession: StateFlow<AuthSession?> = _activeSession.asStateFlow()

    private val _savedProfiles = MutableStateFlow(profileStore.loadProfiles())
    override val savedProfiles: StateFlow<List<NasProfile>> = _savedProfiles.asStateFlow()

    private val _sessionExpiredMessage = MutableStateFlow<String?>(null)
    override val sessionExpiredMessage: StateFlow<String?> = _sessionExpiredMessage.asStateFlow()

    private val sessionMutex = Mutex()
    private val sessionChangeListeners = kotlinx.coroutines.flow.MutableStateFlow<List<() -> Unit>>(emptyList())
    private var sessionEpoch: Long = 0L
    private var currentHttpClient: HttpClient? = null

    override fun addSessionChangeListener(listener: () -> Unit) {
        sessionChangeListeners.value = sessionChangeListeners.value + listener
    }

    private fun notifySessionChanged() {
        sessionChangeListeners.value.forEach { listener ->
            runCatching { listener() }
        }
    }

    @Volatile
    override var activeClient: SynologyApiClient? = null
        private set

    override suspend fun login(request: LoginRequest): DsmResult<AuthSession> {
        val attemptEpoch = sessionMutex.withLock {
            _sessionExpiredMessage.value = null
            ++sessionEpoch
        }

        val cleanQuickConnectId = request.quickConnectId?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedBaseUrl = if (cleanQuickConnectId != null) {
            val resolverClient = createPlatformHttpClient(sslPolicy = SslPolicy.STRICT_CA)
            val probeClient = createPlatformHttpClient(
                sslPolicy = request.sslPolicy,
                pinnedCertSha256 = request.pinnedCertSha256,
            )
            try {
                when (val qcRes = QuickConnectResolver(resolverClient).resolve(cleanQuickConnectId, request.useHttps)) {
                    is DsmResult.Failure -> return qcRes
                    is DsmResult.Success -> {
                        probeFastestCandidate(qcRes.data.candidateBaseUrls, probeClient)
                            ?: return DsmResult.Failure(DsmError.Network("QuickConnect 未返回可用连接地址"))
                    }
                }
            } finally {
                runCatching { resolverClient.close() }
                runCatching { probeClient.close() }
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
        val legacyQcProfileId = if (cleanQuickConnectId != null) {
            buildProfileId(cleanQuickConnectId, request.port, request.username)
        } else {
            null
        }
        val cachedCreds = sessionMutex.withLock {
            profileStore.loadCredentials(profileId)
                ?: legacyQcProfileId?.let { profileStore.loadCredentials(it) }
        }
        val effectiveDeviceId = request.deviceId ?: cachedCreds?.deviceId

        val httpClient = createPlatformHttpClient(
            sslPolicy = request.sslPolicy,
            pinnedCertSha256 = request.pinnedCertSha256,
        )
        var committed = false
        try {
            val client = SynologyApiClient(
                baseUrl = resolvedBaseUrl,
                httpClient = httpClient,
            )

            when (val infoResult = client.fetchApiInfo()) {
                is DsmResult.Failure -> return infoResult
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
                is DsmResult.Failure -> return loginResult
                is DsmResult.Success -> loginResult.data
            }

            val rawSystemInfo = when (val dsmInfoResult = client.fetchDsmInfo()) {
                is DsmResult.Success -> dsmInfoResult.data
                is DsmResult.Failure -> null
            }
            val serverHostname = rawSystemInfo?.hostname?.takeIf { it.isNotBlank() }
                ?: client.fetchServerHostname()
            val systemInfo = rawSystemInfo?.copy(hostname = serverHostname ?: rawSystemInfo.hostname)

            val profile = NasProfile(
                id = profileId,
                name = serverHostname ?: systemInfo?.model ?: profileHost,
                host = profileHost,
                port = request.port,
                useHttps = request.useHttps,
                sslPolicy = request.sslPolicy,
                pinnedCertSha256 = request.pinnedCertSha256,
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

            val accepted = sessionMutex.withLock {
                if (sessionEpoch != attemptEpoch) {
                    false
                } else {
                    runCatching { currentHttpClient?.close() }
                    currentHttpClient = httpClient
                    activeClient = client
                    if (legacyQcProfileId != null && legacyQcProfileId != profileId) {
                        profileStore.deleteProfile(legacyQcProfileId)
                    }
                    _savedProfiles.value = profileStore.saveProfile(profile)
                    profileStore.saveCredentials(
                        profileId = profileId,
                        credentials = SavedCredentials(
                            password = request.password,
                            deviceId = loginOutcome.deviceId ?: effectiveDeviceId,
                        ),
                    )
                    _activeSession.value = session
                    notifySessionChanged()
                    committed = true
                    true
                }
            }
            return if (accepted) {
                DsmResult.Success(session)
            } else {
                DsmResult.Failure(DsmError.Network("登录已被较新的操作取代"))
            }
        } finally {
            if (!committed) {
                runCatching { httpClient.close() }
            }
        }
    }

    override suspend fun loginWithSavedProfile(
        profileId: String,
        otpCode: String?,
    ): DsmResult<AuthSession> {
        val (profile, creds) = sessionMutex.withLock {
            val found = _savedProfiles.value.firstOrNull { it.id == profileId }
            val loadedCreds = found?.let { profileStore.loadCredentials(profileId) }
            found to loadedCreds
        }
        if (profile == null) {
            return DsmResult.Failure(DsmError.ServerError(-1, "未找到已保存的节点"))
        }
        if (creds == null) {
            return DsmResult.Failure(DsmError.PermissionDenied(400))
        }

        return login(
            LoginRequest(
                host = profile.host,
                port = profile.port,
                useHttps = profile.useHttps,
                sslPolicy = profile.sslPolicy,
                pinnedCertSha256 = profile.pinnedCertSha256,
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

    override suspend fun handleSessionExpired(message: String) {
        sessionMutex.withLock {
            if (_activeSession.value == null) return
            ++sessionEpoch
            runCatching { currentHttpClient?.close() }
            currentHttpClient = null
            activeClient = null
            _activeSession.value = null
            _sessionExpiredMessage.value = message
            notifySessionChanged()
        }
    }

    override fun clearSessionExpiredMessage() {
        _sessionExpiredMessage.value = null
    }

    override suspend fun logout() {
        val (clientToLogout, httpClientToClose) = sessionMutex.withLock {
            ++sessionEpoch
            val client = activeClient
            val httpClient = currentHttpClient
            activeClient = null
            currentHttpClient = null
            _activeSession.value = null
            notifySessionChanged()
            client to httpClient
        }
        try {
            clientToLogout?.logout()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
        } finally {
            runCatching { httpClientToClose?.close() }
        }
    }

    private suspend fun probeFastestCandidate(
        candidates: List<String>,
        probeClient: HttpClient,
    ): String? {
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.first()
        return coroutineScope {
            val channel = Channel<String?>(candidates.size)
            candidates.forEach { candidate ->
                launch {
                    val reachable = try {
                        withTimeoutOrNull(4_000L) {
                            SynologyApiClient(candidate, probeClient).fetchApiInfo() is DsmResult.Success
                        } == true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        false
                    }
                    channel.send(if (reachable) candidate else null)
                }
            }
            var winner: String? = null
            repeat(candidates.size) {
                val res = channel.receive()
                if (res != null && winner == null) {
                    winner = res
                    coroutineContext.cancelChildren()
                    return@coroutineScope res
                }
            }
            winner ?: candidates.first()
        }
    }

    private fun buildProfileId(host: String, port: Int, username: String): String =
        "${host.trim()}:$port:${username.trim()}"
}

internal suspend inline fun <T> AuthRepository.withActiveClient(
    block: (SynologyApiClient) -> DsmResult<T>,
): DsmResult<T> {
    val client = activeClient ?: return DsmResult.Failure(DsmError.SessionExpired(119))
    val result = block(client)
    if (result is DsmResult.Failure && result.error is DsmError.SessionExpired && activeClient === client) {
        handleSessionExpired()
    }
    return result
}
