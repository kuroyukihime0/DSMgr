package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.security.KeyValueStore
import com.iky.dsmgr.core.security.createSecureKeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface PreferencesRepository {
    val themeMode: StateFlow<AppThemeMode>
    fun setThemeMode(mode: AppThemeMode)
}

class DefaultPreferencesRepository(
    private val store: KeyValueStore = createSecureKeyValueStore(),
) : PreferencesRepository {
    private val _themeMode = MutableStateFlow(loadThemeMode())
    override val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    override fun setThemeMode(mode: AppThemeMode) {
        store.putString(KEY_THEME_MODE, mode.name)
        _themeMode.value = mode
    }

    private fun loadThemeMode(): AppThemeMode {
        val raw = store.getString(KEY_THEME_MODE) ?: return AppThemeMode.SYSTEM
        return runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.SYSTEM)
    }

    companion object {
        private const val KEY_THEME_MODE = "app_theme_mode_v1"
    }
}
