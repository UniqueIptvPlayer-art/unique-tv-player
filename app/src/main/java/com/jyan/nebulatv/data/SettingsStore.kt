package com.jyan.nebulatv.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jyan.nebulatv.data.model.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore("iptv_ultra_settings")
private val SETTINGS_KEY = stringPreferencesKey("settings_json")

class SettingsStore(context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val flow: StateFlow<AppSettings> = dataStore.data.map { prefs ->
        try {
            prefs[SETTINGS_KEY]?.let { json.decodeFromString<AppSettings>(it) } ?: AppSettings()
        } catch (_: Exception) {
            AppSettings()
        }
    }.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    /** Último valor elegido en memoria: applySettings() debe leerlo sin esperar al disco. */
    @Volatile private var latest: AppSettings? = null
    val current: AppSettings get() = latest ?: flow.value

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(current)
        latest = next
        scope.launch {
            dataStore.edit { it[SETTINGS_KEY] = json.encodeToString(AppSettings.serializer(), next) }
        }
    }
}
