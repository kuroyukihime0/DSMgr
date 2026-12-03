package com.iky.dsmgr.core.security

import com.iky.dsmgr.core.model.NasProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class SavedCredentials(
    val password: String,
    val deviceId: String? = null,
)

interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

expect fun createSecureKeyValueStore(): KeyValueStore

class NasProfileStore(
    private val store: KeyValueStore = createSecureKeyValueStore(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadProfiles(): List<NasProfile> {
        val raw = store.getString(KEY_PROFILES) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(NasProfile.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    fun saveProfile(profile: NasProfile): List<NasProfile> {
        val updated = loadProfiles()
            .filterNot { it.id == profile.id }
            .let { listOf(profile) + it }
        store.putString(
            KEY_PROFILES,
            json.encodeToString(ListSerializer(NasProfile.serializer()), updated),
        )
        return updated
    }

    fun deleteProfile(profileId: String): List<NasProfile> {
        val updated = loadProfiles().filterNot { it.id == profileId }
        store.putString(
            KEY_PROFILES,
            json.encodeToString(ListSerializer(NasProfile.serializer()), updated),
        )
        deleteCredentials(profileId)
        return updated
    }

    fun saveCredentials(profileId: String, credentials: SavedCredentials) {
        store.putString(
            credKey(profileId),
            json.encodeToString(SavedCredentials.serializer(), credentials),
        )
    }

    fun loadCredentials(profileId: String): SavedCredentials? {
        val raw = store.getString(credKey(profileId)) ?: return null
        return runCatching {
            json.decodeFromString(SavedCredentials.serializer(), raw)
        }.getOrNull()
    }

    fun deleteCredentials(profileId: String) {
        store.remove(credKey(profileId))
    }

    private fun credKey(profileId: String): String = "cred_$profileId"

    companion object {
        private const val KEY_PROFILES = "nas_profiles_v1"
    }
}
