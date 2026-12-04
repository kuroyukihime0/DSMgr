package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.resolvePreferredLanguageTags
import platform.Foundation.NSLocale
import platform.Foundation.preferredLanguages

internal actual fun detectAgentSystemLanguage(): AppLanguage {
    val tags = NSLocale.preferredLanguages.mapNotNull { it?.toString() }
    return resolvePreferredLanguageTags(tags)
}
