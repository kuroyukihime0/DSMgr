package com.iky.dsmgr.core.ui.i18n

import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.resolveLanguageTag
import platform.Foundation.NSLocale
import platform.Foundation.preferredLanguages

actual fun detectSystemLanguage(): AppLanguage {
    val first = NSLocale.preferredLanguages.firstOrNull()?.toString()
    return resolveLanguageTag(first)
}
