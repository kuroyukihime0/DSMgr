package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.resolvePreferredLanguageTags
import java.util.Locale

internal actual fun detectAgentSystemLanguage(): AppLanguage =
    resolvePreferredLanguageTags(listOf(Locale.getDefault().toLanguageTag()))
