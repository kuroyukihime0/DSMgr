package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.model.AppLanguage

internal expect fun detectAgentSystemLanguage(): AppLanguage

internal fun resolveAgentLanguage(configured: AppLanguage): AppLanguage =
    if (configured == AppLanguage.SYSTEM) detectAgentSystemLanguage() else configured
