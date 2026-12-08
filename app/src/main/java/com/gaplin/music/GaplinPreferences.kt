package com.gaplin.music

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.gaplinDataStore: DataStore<Preferences> by preferencesDataStore(name = "gaplin_prefs")

/**
 * Preferências do app em DataStore (substitui o SharedPreferences "gaplin_music"
 * para as contagens de reprodução; favoritos e playlists foram para o Room).
 */
class GaplinPreferences(private val context: Context) {

    private val playCountsKey = stringPreferencesKey("play_counts_json")

    /** Mapa uri -> nº de reproduções, observado como Flow. */
    val playCounts: Flow<Map<String, Int>> = context.gaplinDataStore.data.map { prefs ->
        parsePlayCounts(prefs[playCountsKey] ?: "{}")
    }

    suspend fun savePlayCounts(counts: Map<String, Int>) {
        val json = JSONObject()
        counts.forEach { (uri, count) -> json.put(uri, count) }
        context.gaplinDataStore.edit { it[playCountsKey] = json.toString() }
    }

    companion object {
        fun parsePlayCounts(raw: String): Map<String, Int> =
            runCatching {
                val json = JSONObject(raw)
                buildMap {
                    val keys = json.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        put(key, json.optInt(key, 0).coerceAtLeast(0))
                    }
                }
            }.getOrDefault(emptyMap())
    }
}
