package com.iky.dsmgr.core.security

import com.iky.dsmgr.core.model.NasProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NasProfileStoreTest {

    private class InMemoryStore : KeyValueStore {
        private val data = mutableMapOf<String, String>()
        override fun getString(key: String): String? = data[key]
        override fun putString(key: String, value: String) {
            data[key] = value
        }
        override fun remove(key: String) {
            data.remove(key)
        }
    }

    @Test
    fun savesLoadsAndDeletesProfilesAndCredentials() {
        val store = NasProfileStore(InMemoryStore())
        val p1 = NasProfile(id = "nas1", name = "DS923+", host = "192.168.1.10", username = "admin")
        val p2 = NasProfile(id = "nas2", name = "DS224+", host = "192.168.1.20", username = "backup")

        store.saveProfile(p1)
        store.saveProfile(p2)
        store.saveCredentials("nas1", SavedCredentials(password = "secret1", deviceId = "DID_01"))

        val loaded = store.loadProfiles()
        assertEquals(2, loaded.size)
        assertEquals("nas2", loaded[0].id)
        assertEquals("nas1", loaded[1].id)

        val cred = store.loadCredentials("nas1")
        assertEquals("secret1", cred?.password)
        assertEquals("DID_01", cred?.deviceId)

        store.deleteProfile("nas1")
        assertEquals(1, store.loadProfiles().size)
        assertNull(store.loadCredentials("nas1"))
    }
}
