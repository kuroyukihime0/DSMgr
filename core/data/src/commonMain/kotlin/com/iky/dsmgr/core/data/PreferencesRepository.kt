package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.security.KeyValueStore
import com.iky.dsmgr.core.security.createSecureKeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface PreferencesRepository {
    val themeMode: StateFlow<AppThemeMode>
    val language: StateFlow<AppLanguage>
    fun setThemeMode(mode: AppThemeMode)
    fun setLanguage(language: AppLanguage)
}

class DefaultPreferencesRepository(
    private val store: KeyValueStore = createSecureKeyValueStore(),
) : PreferencesRepository {
    private val _themeMode = MutableStateFlow(loadThemeMode())
    override val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _language = MutableStateFlow(loadLanguage())
    override val language: StateFlow<AppLanguage> = _language.asStateFlow()

    override fun setThemeMode(mode: AppThemeMode) {
        store.putString(KEY_THEME_MODE, mode.name)
        _themeMode.value = mode
    }

    override fun setLanguage(language: AppLanguage) {
        store.putString(KEY_LANGUAGE, language.name)
        _language.value = language
    }

    private fun loadThemeMode(): AppThemeMode {
        val raw = store.getString(KEY_THEME_MODE) ?: return AppThemeMode.SYSTEM
        return runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.SYSTEM)
    }

    private fun loadLanguage(): AppLanguage {
        val raw = store.getString(KEY_LANGUAGE) ?: return AppLanguage.SYSTEM
        return runCatching { AppLanguage.valueOf(raw) }.getOrDefault(AppLanguage.SYSTEM)
    }

    companion object {
        private const val KEY_THEME_MODE = "app_theme_mode_v1"
        private const val KEY_LANGUAGE = "app_language_v1"
    }
}
