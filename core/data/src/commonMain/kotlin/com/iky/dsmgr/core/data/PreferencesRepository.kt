package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AiProviderConfig
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.network.DsmJson
import com.iky.dsmgr.core.security.KeyValueStore
import com.iky.dsmgr.core.security.createSecureKeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface PreferencesRepository {
    val themeMode: StateFlow<AppThemeMode>
    val language: StateFlow<AppLanguage>
    val autoCheckUpdates: StateFlow<Boolean>
    val defaultProfileId: StateFlow<String?>
    val photosViewMode: StateFlow<String>
    val hostShellAutoStopOnExit: StateFlow<Boolean>
        get() = DefaultHostShellAutoStopFlow
    val hostShellAllowAiExec: StateFlow<Boolean>
        get() = DefaultHostShellAllowAiFlow
    val aiConfig: StateFlow<AiProviderConfig>
        get() = DefaultAiConfigFlow
    fun setThemeMode(mode: AppThemeMode)
    fun setLanguage(language: AppLanguage)
    fun setAutoCheckUpdates(enabled: Boolean)
    fun setDefaultProfileId(profileId: String?)
    fun setPhotosViewMode(mode: String)
    fun setHostShellAutoStopOnExit(enabled: Boolean) {}
    fun setHostShellAllowAiExec(enabled: Boolean) {}
    fun setAiConfig(config: AiProviderConfig) {}
    fun getLastUpdateCheckEpochMs(): Long
    fun setLastUpdateCheckEpochMs(epochMs: Long)
    fun getIgnoredUpdateVersion(): String?
    fun setIgnoredUpdateVersion(versionTag: String?)
    fun getUpdateEtag(): String?
    fun setUpdateEtag(etag: String?)
}

private val DefaultAiConfigFlow: StateFlow<AiProviderConfig> = MutableStateFlow(AiProviderConfig())
private val DefaultHostShellAutoStopFlow: StateFlow<Boolean> = MutableStateFlow(true)
private val DefaultHostShellAllowAiFlow: StateFlow<Boolean> = MutableStateFlow(true)

class DefaultPreferencesRepository(
    private val store: KeyValueStore = createSecureKeyValueStore(),
) : PreferencesRepository {
    private val _themeMode = MutableStateFlow(loadThemeMode())
    override val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _language = MutableStateFlow(loadLanguage())
    override val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _autoCheckUpdates = MutableStateFlow(loadAutoCheckUpdates())
    override val autoCheckUpdates: StateFlow<Boolean> = _autoCheckUpdates.asStateFlow()

    private val _defaultProfileId = MutableStateFlow(loadDefaultProfileId())
    override val defaultProfileId: StateFlow<String?> = _defaultProfileId.asStateFlow()

    private val _photosViewMode = MutableStateFlow(loadPhotosViewMode())
    override val photosViewMode: StateFlow<String> = _photosViewMode.asStateFlow()

    private val _hostShellAutoStopOnExit = MutableStateFlow(loadHostShellAutoStopOnExit())
    override val hostShellAutoStopOnExit: StateFlow<Boolean> = _hostShellAutoStopOnExit.asStateFlow()

    private val _hostShellAllowAiExec = MutableStateFlow(loadHostShellAllowAiExec())
    override val hostShellAllowAiExec: StateFlow<Boolean> = _hostShellAllowAiExec.asStateFlow()

    private val _aiConfig = MutableStateFlow(loadAiConfig())
    override val aiConfig: StateFlow<AiProviderConfig> = _aiConfig.asStateFlow()

    override fun setThemeMode(mode: AppThemeMode) {
        store.putString(KEY_THEME_MODE, mode.name)
        _themeMode.value = mode
    }

    override fun setLanguage(language: AppLanguage) {
        store.putString(KEY_LANGUAGE, language.name)
        _language.value = language
    }

    override fun setAutoCheckUpdates(enabled: Boolean) {
        store.putString(KEY_AUTO_CHECK_UPDATES, enabled.toString())
        _autoCheckUpdates.value = enabled
    }

    override fun setDefaultProfileId(profileId: String?) {
        if (profileId.isNullOrBlank()) {
            store.remove(KEY_DEFAULT_PROFILE_ID)
            _defaultProfileId.value = null
        } else {
            store.putString(KEY_DEFAULT_PROFILE_ID, profileId)
            _defaultProfileId.value = profileId
        }
    }

    override fun setPhotosViewMode(mode: String) {
        val clean = mode.ifBlank { "ALL" }
        store.putString(KEY_PHOTOS_VIEW_MODE, clean)
        _photosViewMode.value = clean
    }

    override fun setHostShellAutoStopOnExit(enabled: Boolean) {
        store.putString(KEY_HOST_SHELL_AUTO_STOP, enabled.toString())
        _hostShellAutoStopOnExit.value = enabled
    }

    override fun setHostShellAllowAiExec(enabled: Boolean) {
        store.putString(KEY_HOST_SHELL_ALLOW_AI, enabled.toString())
        _hostShellAllowAiExec.value = enabled
    }

    override fun setAiConfig(config: AiProviderConfig) {
        val encoded = DsmJson.encodeToString(AiProviderConfig.serializer(), config)
        store.putString(KEY_AI_CONFIG, encoded)
        _aiConfig.value = config
    }

    override fun getLastUpdateCheckEpochMs(): Long =
        store.getString(KEY_LAST_UPDATE_CHECK_MS)?.toLongOrNull() ?: 0L

    override fun setLastUpdateCheckEpochMs(epochMs: Long) {
        store.putString(KEY_LAST_UPDATE_CHECK_MS, epochMs.toString())
    }

    override fun getIgnoredUpdateVersion(): String? =
        store.getString(KEY_IGNORED_UPDATE_VERSION)?.takeIf { it.isNotBlank() }

    override fun setIgnoredUpdateVersion(versionTag: String?) {
        if (versionTag.isNullOrBlank()) {
            store.remove(KEY_IGNORED_UPDATE_VERSION)
        } else {
            store.putString(KEY_IGNORED_UPDATE_VERSION, versionTag)
        }
    }

    override fun getUpdateEtag(): String? =
        store.getString(KEY_UPDATE_ETAG)?.takeIf { it.isNotBlank() }

    override fun setUpdateEtag(etag: String?) {
        if (etag.isNullOrBlank()) {
            store.remove(KEY_UPDATE_ETAG)
        } else {
            store.putString(KEY_UPDATE_ETAG, etag)
        }
    }

    private fun loadThemeMode(): AppThemeMode {
        val raw = store.getString(KEY_THEME_MODE) ?: return AppThemeMode.SYSTEM
        return runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.SYSTEM)
    }

    private fun loadLanguage(): AppLanguage {
        val raw = store.getString(KEY_LANGUAGE) ?: return AppLanguage.SYSTEM
        return runCatching { AppLanguage.valueOf(raw) }.getOrDefault(AppLanguage.SYSTEM)
    }

    private fun loadAutoCheckUpdates(): Boolean =
        store.getString(KEY_AUTO_CHECK_UPDATES)?.toBooleanStrictOrNull() ?: true

    private fun loadDefaultProfileId(): String? =
        store.getString(KEY_DEFAULT_PROFILE_ID)?.takeIf { it.isNotBlank() }

    private fun loadPhotosViewMode(): String =
        store.getString(KEY_PHOTOS_VIEW_MODE)?.takeIf { it.isNotBlank() } ?: "ALL"

    private fun loadHostShellAutoStopOnExit(): Boolean =
        store.getString(KEY_HOST_SHELL_AUTO_STOP)?.toBooleanStrictOrNull() ?: true

    private fun loadHostShellAllowAiExec(): Boolean =
        store.getString(KEY_HOST_SHELL_ALLOW_AI)?.toBooleanStrictOrNull() ?: true

    private fun loadAiConfig(): AiProviderConfig {
        val raw = store.getString(KEY_AI_CONFIG) ?: return AiProviderConfig()
        return runCatching { DsmJson.decodeFromString(AiProviderConfig.serializer(), raw) }
            .getOrDefault(AiProviderConfig())
    }

    companion object {
        private const val KEY_THEME_MODE = "app_theme_mode_v1"
        private const val KEY_LANGUAGE = "app_language_v1"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates_v1"
        private const val KEY_DEFAULT_PROFILE_ID = "default_profile_id_v1"
        private const val KEY_PHOTOS_VIEW_MODE = "photos_view_mode_v1"
        private const val KEY_HOST_SHELL_AUTO_STOP = "host_shell_auto_stop_v1"
        private const val KEY_HOST_SHELL_ALLOW_AI = "host_shell_allow_ai_v1"
        private const val KEY_AI_CONFIG = "ai_provider_config_v1"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms_v1"
        private const val KEY_IGNORED_UPDATE_VERSION = "ignored_update_version_v1"
        private const val KEY_UPDATE_ETAG = "update_etag_v1"
    }
}
