package com.iky.dsmgr.core.ui.i18n

import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.resolveLanguageTag
import java.util.Locale

actual fun detectSystemLanguage(): AppLanguage {
    val locale = Locale.getDefault()
    return resolveLanguageTag(locale.toLanguageTag())
}
