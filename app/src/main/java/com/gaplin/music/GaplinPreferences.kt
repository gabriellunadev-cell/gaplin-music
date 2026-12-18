package com.gaplin.music

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.gaplinDataStore: DataStore<Preferences> by preferencesDataStore(name = "gaplin_prefs")

/**
 * Preferências do app em DataStore (substitui o SharedPreferences "gaplin_music"
 * para as contagens de reprodução; favoritos e playlists foram para o Room).
 */
class GaplinPreferences(private val context: Context) {

    private val playCountsKey = stringPreferencesKey("play_counts_json")
    private val radioFavoritesKey = stringPreferencesKey("radio_favorites_json")
    private val xtreamCredentialsKey = stringPreferencesKey("xtream_credentials_json")

    /** Mapa uri -> nº de reproduções, observado como Flow. */
    val playCounts: Flow<Map<String, Int>> = context.gaplinDataStore.data.map { prefs ->
        parsePlayCounts(prefs[playCountsKey] ?: "{}")
    }

    suspend fun savePlayCounts(counts: Map<String, Int>) {
        val json = JSONObject()
        counts.forEach { (uri, count) -> json.put(uri, count) }
        context.gaplinDataStore.edit { it[playCountsKey] = json.toString() }
    }

    /**
     * Rádios favoritas (1.4.45, bloco 3): a estação inteira é salva em JSON
     * (nome, URL do stream, estado, tags…), então a seção Favoritas da tela
     * de Rádio funciona mesmo sem conexão com o diretório. A chave de cada
     * favorita é a URL do stream (estável entre API e lista curada).
     */
    val radioFavorites: Flow<List<RadioStation>> =
        context.gaplinDataStore.data.map { prefs ->
            parseRadioFavorites(prefs[radioFavoritesKey] ?: "[]")
        }

    suspend fun saveRadioFavorites(stations: List<RadioStation>) {
        val json = JSONArray()
        stations.forEach { json.put(it.toJson()) }
        context.gaplinDataStore.edit { it[radioFavoritesKey] = json.toString() }
    }

    /**
     * Credenciais do painel Xtream Codes do usuário (1.4.45, bloco 4):
     * ficam SÓ no aparelho, em DataStore, e nunca vão para o código nem
     * para logs. `null` = desconectado (a chave é removida).
     */
    val xtreamCredentials: Flow<XtreamCredentials?> =
        context.gaplinDataStore.data.map { prefs ->
            parseXtreamCredentials(prefs[xtreamCredentialsKey] ?: "")
        }

    suspend fun saveXtreamCredentials(credentials: XtreamCredentials?) {
        context.gaplinDataStore.edit { prefs ->
            if (credentials == null) {
                prefs.remove(xtreamCredentialsKey)
            } else {
                prefs[xtreamCredentialsKey] = credentials.toJson().toString()
            }
        }
    }

    companion object {
        fun parseXtreamCredentials(raw: String): XtreamCredentials? =
            runCatching {
                if (raw.isBlank()) return null
                XtreamCredentials.fromJson(JSONObject(raw))
            }.getOrNull()

        fun parseRadioFavorites(raw: String): List<RadioStation> =
            runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (i in 0 until array.length()) {
                        RadioStation.fromJson(array.optJSONObject(i) ?: continue)
                            ?.let { add(it) }
                    }
                }.distinctBy { it.streamUrl }
            }.getOrDefault(emptyList())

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
