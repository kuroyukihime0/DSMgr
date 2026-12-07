package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppPlatform
import com.iky.dsmgr.core.model.AppUpdateInfo
import com.iky.dsmgr.core.model.SemVer
import com.iky.dsmgr.core.model.SslPolicy
import com.iky.dsmgr.core.model.UpdateCheckResult
import com.iky.dsmgr.core.model.UpdateInstallState
import com.iky.dsmgr.core.network.DsmJson
import com.iky.dsmgr.core.network.createPlatformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class GithubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = "",
    val size: Long = 0L,
)

@Serializable
internal data class GithubReleaseDto(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GithubAssetDto> = emptyList(),
)

interface UpdateRepository {
    val currentVersion: String
    val supportsInAppInstall: Boolean
    val availableUpdate: StateFlow<AppUpdateInfo?>
    val installState: StateFlow<UpdateInstallState>

    suspend fun checkForUpdates(manual: Boolean): UpdateCheckResult
    suspend fun installOrOpenUpdate(info: AppUpdateInfo)
    fun ignoreVersion(versionTag: String)
    fun dismissUpdatePrompt()
    fun resetInstallState()
}

class DefaultUpdateRepository(
    private val preferencesRepository: PreferencesRepository,
    private val httpClientFactory: () -> HttpClient = { createPlatformHttpClient(sslPolicy = SslPolicy.STRICT_CA) },
    private val platformProvider: () -> AppPlatform = ::currentPlatform,
    private val versionProvider: () -> String = ::currentAppVersion,
    private val clockProvider: () -> Long = ::currentEpochMillis,
    private val latestReleaseUrl: String = GITHUB_LATEST_RELEASE_URL,
) : UpdateRepository {

    override val currentVersion: String
        get() = versionProvider()

    override val supportsInAppInstall: Boolean
        get() = supportsInAppUpdateInstall

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    override val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _installState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    override val installState: StateFlow<UpdateInstallState> = _installState.asStateFlow()
    private val installMutex = Mutex()

    override suspend fun checkForUpdates(manual: Boolean): UpdateCheckResult {
        val currentVerStr = versionProvider()
        val now = clockProvider()

        if (!manual) {
            if (!preferencesRepository.autoCheckUpdates.value) {
                return UpdateCheckResult.UpToDate(currentVerStr)
            }
            val lastChecked = preferencesRepository.getLastUpdateCheckEpochMs()
            if (lastChecked > 0L && (now - lastChecked) < AUTO_CHECK_INTERVAL_MS) {
                return UpdateCheckResult.UpToDate(currentVerStr)
            }
        }

        val client = httpClientFactory()
        return try {
            val response = client.get(latestReleaseUrl) {
                header(HttpHeaders.Accept, "application/vnd.github+json")
                header(HttpHeaders.UserAgent, "DSMgr/$currentVerStr")
                if (!manual) {
                    preferencesRepository.getUpdateEtag()?.let { etag ->
                        header(HttpHeaders.IfNoneMatch, etag)
                    }
                }
            }

            if (response.status == HttpStatusCode.NotModified) {
                preferencesRepository.setLastUpdateCheckEpochMs(now)
                return UpdateCheckResult.UpToDate(currentVerStr)
            }
            if (!response.status.isSuccess()) {
                return UpdateCheckResult.Error("HTTP ${response.status.value} ${response.status.description}")
            }

            preferencesRepository.setLastUpdateCheckEpochMs(now)

            response.headers[HttpHeaders.ETag]?.let { etag ->
                preferencesRepository.setUpdateEtag(etag)
            }

            val release = DsmJson.decodeFromString(GithubReleaseDto.serializer(), response.bodyAsText())
            if (release.draft) {
                return UpdateCheckResult.UpToDate(currentVerStr)
            }

            val currentSemVer = SemVer.parse(currentVerStr)
            val latestSemVer = SemVer.parse(release.tagName)
            if (currentSemVer == null || latestSemVer == null || latestSemVer <= currentSemVer) {
                return UpdateCheckResult.UpToDate(currentVerStr)
            }

            val matchedAsset = matchPlatformAsset(release.assets, platformProvider())
            val info = AppUpdateInfo(
                versionTag = release.tagName,
                versionName = release.name.ifBlank { release.tagName },
                releaseNotes = release.body.trim(),
                releaseUrl = release.htmlUrl.ifBlank { GITHUB_RELEASES_PAGE },
                downloadUrl = matchedAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() }
                    ?: release.htmlUrl.ifBlank { GITHUB_RELEASES_PAGE },
                assetName = matchedAsset?.name?.takeIf { it.isNotBlank() },
                assetSizeBytes = matchedAsset?.size ?: 0L,
            )

            if (!manual && preferencesRepository.getIgnoredUpdateVersion() == info.versionTag) {
                return UpdateCheckResult.UpToDate(currentVerStr)
            }

            _availableUpdate.value = info
            UpdateCheckResult.UpdateAvailable(currentVerStr, info)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            UpdateCheckResult.Error(t.message ?: "Update check failed")
        } finally {
            runCatching { client.close() }
        }
    }

    override suspend fun installOrOpenUpdate(info: AppUpdateInfo) {
        val assetName = info.assetName
        val platform = platformProvider()
        val canHandleInApp = supportsInAppInstall && assetName != null && (
            (platform == AppPlatform.ANDROID && assetName.endsWith(".apk", ignoreCase = true)) ||
                (platform == AppPlatform.IOS && assetName.endsWith(".ipa", ignoreCase = true))
            )
        if (!canHandleInApp) {
            val opened = openExternalUrl(info.downloadUrl)
            if (!opened) {
                _installState.value = UpdateInstallState.Error("Failed to open browser")
            }
            return
        }
        val fileName = assetName!!

        if (!installMutex.tryLock()) return
        var client: HttpClient? = null
        _installState.value = UpdateInstallState.Downloading(0L, info.assetSizeBytes)
        try {
            val activeClient = httpClientFactory().also { client = it }
            val result = downloadAndInstallUpdate(
                httpClient = activeClient,
                downloadUrl = info.downloadUrl,
                fileName = fileName,
                onProgress = { downloaded, total ->
                    val effectiveTotal = if (total > 0L) total else info.assetSizeBytes
                    _installState.value = UpdateInstallState.Downloading(downloaded, effectiveTotal)
                },
            )
            _installState.value = result.fold(
                onSuccess = { UpdateInstallState.ReadyToInstall },
                onFailure = { UpdateInstallState.Error(it.message ?: "Download failed") },
            )
        } catch (t: Throwable) {
            if (t is CancellationException) {
                _installState.value = UpdateInstallState.Idle
                throw t
            }
            _installState.value = UpdateInstallState.Error(t.message ?: "Download failed")
        } finally {
            runCatching { client?.close() }
            installMutex.unlock()
        }
    }

    override fun ignoreVersion(versionTag: String) {
        preferencesRepository.setIgnoredUpdateVersion(versionTag)
        _availableUpdate.value = null
        _installState.value = UpdateInstallState.Idle
    }

    override fun dismissUpdatePrompt() {
        // Clear ETag when user chooses "Remind later" (not ignore) so the next 24h auto-check
        // isn't silenced by HTTP 304 Not Modified.
        preferencesRepository.setUpdateEtag("")
        _availableUpdate.value = null
        if (_installState.value !is UpdateInstallState.Downloading) {
            _installState.value = UpdateInstallState.Idle
        }
    }

    override fun resetInstallState() {
        _installState.value = UpdateInstallState.Idle
    }

    companion object {
        private const val GITHUB_LATEST_RELEASE_URL =
            "https://api.github.com/repos/kuroyukihime0/DSMgr/releases/latest"
        private const val GITHUB_RELEASES_PAGE =
            "https://github.com/kuroyukihime0/DSMgr/releases"
        private const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

        internal fun matchPlatformAsset(
            assets: List<GithubAssetDto>,
            platform: AppPlatform,
        ): GithubAssetDto? {
            val suffix = when (platform) {
                AppPlatform.ANDROID -> ".apk"
                AppPlatform.IOS -> ".ipa"
                AppPlatform.MACOS -> ".dmg"
                AppPlatform.WINDOWS -> ".msi"
                AppPlatform.LINUX -> ".deb"
            }
            return assets.firstOrNull { it.name.endsWith(suffix, ignoreCase = true) }
        }
    }
}
