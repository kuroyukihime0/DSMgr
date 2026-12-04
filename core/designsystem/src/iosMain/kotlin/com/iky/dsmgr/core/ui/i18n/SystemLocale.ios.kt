package com.iky.dsmgr.core.ui.i18n

import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.resolvePreferredLanguageTags
import platform.Foundation.NSLocale
import platform.Foundation.preferredLanguages

actual fun detectSystemLanguage(): AppLanguage {
    val tags = NSLocale.preferredLanguages.mapNotNull { it?.toString() }
    return resolvePreferredLanguageTags(tags)
}
