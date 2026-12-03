package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.SynologyApiClient
import com.iky.dsmgr.core.model.AuthSession
import com.iky.dsmgr.core.model.DsmError
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.LoginRequest
import com.iky.dsmgr.core.model.NasProfile
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class CoreDataBehaviorTest {

    @Test
    fun sanitizesUnsafeDownloadFileNames() {
        assertEquals("download.bin", sanitizeDownloadFileName(""))
        assertEquals("download.bin", sanitizeDownloadFileName(".."))
        assertEquals("download.bin", sanitizeDownloadFileName("."))
        assertEquals("a_b_c.txt", sanitizeDownloadFileName("a/b:c.txt"))
    }

    @Test
    fun withActiveClientTriggersSessionExpiredHandler() = runTest {
        var expiredCalls = 0
        val fakeAuth = object : AuthRepository {
            override val activeSession: StateFlow<AuthSession?> = MutableStateFlow(null)
            override val savedProfiles: StateFlow<List<NasProfile>> = MutableStateFlow(emptyList())
            override val sessionExpiredMessage: StateFlow<String?> = MutableStateFlow(null)
            override val activeClient: SynologyApiClient = SynologyApiClient("https://nas.local:5001", HttpClient())

            override suspend fun login(request: LoginRequest): DsmResult<AuthSession> =
                DsmResult.Failure(DsmError.Network("not implemented"))

            override suspend fun loginWithSavedProfile(profileId: String, otpCode: String?): DsmResult<AuthSession> =
                DsmResult.Failure(DsmError.Network("not implemented"))

            override fun deleteSavedProfile(profileId: String) = Unit

            override suspend fun handleSessionExpired(message: String) {
                expiredCalls++
            }

            override fun clearSessionExpiredMessage() = Unit

            override suspend fun logout() = Unit
        }

        val result = fakeAuth.withActiveClient<Unit> {
            DsmResult.Failure(DsmError.SessionExpired(119))
        }
        assertIs<DsmResult.Failure>(result)
        assertEquals(1, expiredCalls)
    }
}
