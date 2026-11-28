package com.raghu.croptriage.core.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.raghu.croptriage.core.ml.SlmSpec
import com.raghu.croptriage.core.model.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore("settings")

data class UserSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val wifiOnlyUploads: Boolean = false,
    val showDebugOverlay: Boolean = false,
    val onboarded: Boolean = false,
)

/** Device credentials issued by the backend on first upload. */
data class DeviceCredentials(val deviceId: String, val apiKey: String)

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val store get() = context.dataStore
    private val json = Json { ignoreUnknownKeys = true }

    val settings: Flow<UserSettings> = store.data.map { p ->
        UserSettings(
            language = AppLanguage.fromTag(p[LANGUAGE]),
            wifiOnlyUploads = p[WIFI_ONLY] ?: false,
            showDebugOverlay = p[DEBUG_OVERLAY] ?: false,
            onboarded = p[ONBOARDED] ?: false,
        )
    }

    suspend fun current(): UserSettings = settings.first()

    suspend fun setLanguage(language: AppLanguage) {
        store.edit { it[LANGUAGE] = language.tag }
    }
    suspend fun setWifiOnly(value: Boolean) {
        store.edit { it[WIFI_ONLY] = value }
    }
    suspend fun setDebugOverlay(value: Boolean) {
        store.edit { it[DEBUG_OVERLAY] = value }
    }
    suspend fun setOnboarded() {
        store.edit { it[ONBOARDED] = true }
    }

    // shortcut: the API key sits in app-private DataStore, not the Keystore; it only identifies an anonymous install. Move to Keystore if it ever guards user data.
    suspend fun credentials(): DeviceCredentials? = store.data.first().let { p ->
        val id = p[DEVICE_ID] ?: return null
        val key = p[API_KEY] ?: return null
        DeviceCredentials(id, key)
    }

    suspend fun saveCredentials(c: DeviceCredentials) {
        store.edit { it[DEVICE_ID] = c.deviceId; it[API_KEY] = c.apiKey }
    }

    /** Forgets rejected credentials so the next call registers again (e.g. after the server's database was reset). */
    suspend fun clearCredentials() {
        store.edit { it.remove(DEVICE_ID); it.remove(API_KEY) }
    }

    suspend fun lastVerdictSync(): String? = store.data.first()[LAST_VERDICT_SYNC]
    suspend fun setLastVerdictSync(serverTime: String) {
        store.edit { it[LAST_VERDICT_SYNC] = serverTime }
    }

    suspend fun kbVersion(): String? = store.data.first()[KB_VERSION]
    suspend fun setKbVersion(version: String) {
        store.edit { it[KB_VERSION] = version }
    }

    /** The language model to use: the backend's newer pick if it sent one, else the built-in default. */
    val slmSpec: Flow<SlmSpec> = store.data.map { p ->
        p[SLM_SPEC]?.let { runCatching { json.decodeFromString(SlmSpec.serializer(), it) }.getOrNull() } ?: SlmSpec.DEFAULT
    }
    suspend fun setSlmSpec(spec: SlmSpec) {
        store.edit { it[SLM_SPEC] = json.encodeToString(SlmSpec.serializer(), spec) }
    }

    suspend fun lastManifestCheck(): Long = store.data.first()[LAST_MANIFEST] ?: 0L
    suspend fun setLastManifestCheck(millis: Long) {
        store.edit { it[LAST_MANIFEST] = millis }
    }

    private companion object {
        val LANGUAGE = stringPreferencesKey("language")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val DEBUG_OVERLAY = booleanPreferencesKey("debug_overlay")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val API_KEY = stringPreferencesKey("api_key")
        val LAST_VERDICT_SYNC = stringPreferencesKey("last_verdict_sync")
        val KB_VERSION = stringPreferencesKey("kb_version")
        val SLM_SPEC = stringPreferencesKey("slm_spec")
        val LAST_MANIFEST = longPreferencesKey("last_manifest")
    }
}

