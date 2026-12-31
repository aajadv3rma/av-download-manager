package com.agon.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {
    private val connections = intPreferencesKey("connections")
    private val maxParallel = intPreferencesKey("max_parallel")
    private val speedLimit = intPreferencesKey("speed_limit_kb")
    private val wifiOnly = booleanPreferencesKey("wifi_only")
    private val autoResume = booleanPreferencesKey("auto_resume")
    private val retries = intPreferencesKey("retries")
    private val notify = booleanPreferencesKey("notify")
    private val theme = stringPreferencesKey("theme")
    private val searchEngine = stringPreferencesKey("search_engine")

    val flow: Flow<AppSettings> = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p ->
            val d = AppSettings()
            AppSettings(
                connections = p[connections] ?: d.connections,
                maxParallel = p[maxParallel] ?: d.maxParallel,
                speedLimitKb = p[speedLimit] ?: d.speedLimitKb,
                wifiOnly = p[wifiOnly] ?: d.wifiOnly,
                autoResume = p[autoResume] ?: d.autoResume,
                retries = p[retries] ?: d.retries,
                notifyOnComplete = p[notify] ?: d.notifyOnComplete,
                theme = ThemeMode.entries.firstOrNull { it.name == p[theme] } ?: d.theme,
                searchEngine = SearchEngine.entries.firstOrNull { it.name == p[searchEngine] } ?: d.searchEngine,
            )
        }

    suspend fun save(s: AppSettings) {
        context.dataStore.edit { p ->
            p[connections] = s.connections
            p[maxParallel] = s.maxParallel
            p[speedLimit] = s.speedLimitKb
            p[wifiOnly] = s.wifiOnly
            p[autoResume] = s.autoResume
            p[retries] = s.retries
            p[notify] = s.notifyOnComplete
            p[theme] = s.theme.name
            p[searchEngine] = s.searchEngine.name
        }
    }
}
