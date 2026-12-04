package com.iky.dsmgr.core.ui.i18n

import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.resolveLanguageTag
import com.iky.dsmgr.core.model.resolvePreferredLanguageTags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class I18nTest {

    @Test
    fun resolvesSystemLanguageTagsAccurately() {
        assertEquals(AppLanguage.ZH_HANS, resolveLanguageTag("zh-CN"))
        assertEquals(AppLanguage.ZH_HANS, resolveLanguageTag("zh_Hans_SG"))
        assertEquals(AppLanguage.ZH_HANS, resolveLanguageTag("zh-Hans-HK"))
        assertEquals(AppLanguage.ZH_HANS, resolveLanguageTag("zh-Hans-TW"))
        assertEquals(AppLanguage.ZH_HANS, resolveLanguageTag("zh-Hans-MO"))
        assertEquals(AppLanguage.ZH_HANS, resolveLanguageTag("zh-Hans-HK@calendar=gregorian"))
        assertEquals(AppLanguage.ZH_HANT, resolveLanguageTag("zh-TW"))
        assertEquals(AppLanguage.ZH_HANT, resolveLanguageTag("zh-Hant-HK"))
        assertEquals(AppLanguage.ZH_HANT, resolveLanguageTag("zh-Hant-CN"))
        assertEquals(AppLanguage.ZH_HANT, resolveLanguageTag("zh_MO"))
        assertEquals(AppLanguage.EN, resolveLanguageTag("en-US"))
        assertEquals(AppLanguage.ES, resolveLanguageTag("es-ES"))
        assertEquals(AppLanguage.ES, resolveLanguageTag("es-419"))
        assertEquals(AppLanguage.DE, resolveLanguageTag("de-DE"))
        assertEquals(AppLanguage.DE, resolveLanguageTag("de-AT"))
        assertEquals(AppLanguage.EN, resolveLanguageTag("fr-FR"))
        assertEquals(AppLanguage.EN, resolveLanguageTag(null))
        assertEquals(AppLanguage.ZH_HANS, resolvePreferredLanguageTags(listOf("ja-JP", "zh-Hans-HK")))
        assertEquals(AppLanguage.EN, resolvePreferredLanguageTags(listOf("fr-FR", "ko-KR")))
    }

    @Test
    fun resolvesAllFiveSupportedStringPacks() {
        assertEquals("控制台", resolveStrings(AppLanguage.ZH_HANS).dashTitle)
        assertEquals("控制台設定", resolveStrings(AppLanguage.ZH_HANT).cpTitle)
        assertEquals("Dashboard", resolveStrings(AppLanguage.EN).dashTitle)
        assertEquals("Panel de control", resolveStrings(AppLanguage.ES).dashTitle)
        assertEquals("Übersicht", resolveStrings(AppLanguage.DE).dashTitle)

        listOf(
            AppLanguage.ZH_HANS,
            AppLanguage.ZH_HANT,
            AppLanguage.EN,
            AppLanguage.ES,
            AppLanguage.DE,
        ).forEach { lang ->
            val pack = resolveStrings(lang)
            assertTrue(pack.authConnectNas.isNotBlank())
            assertTrue(pack.settingsLogout.isNotBlank())
            assertTrue(pack.filesTitle.isNotBlank())
        }
    }
}
