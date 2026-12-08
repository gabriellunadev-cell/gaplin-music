package com.gaplin.music

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Estado da biblioteca que antes vivia em `remember` dentro da MainActivity
 * (favoritos, playlists e contagens de reprodução), agora em ViewModel com
 * persistência em Room (favoritos/playlists) e DataStore (contagens).
 *
 * Migração única (primeira abertura após a 1.4.43): lê o SharedPreferences
 * antigo ("gaplin_music": favorites / playlists / play_counts), grava no
 * Room/DataStore e apaga as chaves antigas. Se não houver nada no antigo,
 * não faz nada.
 *
 * O catálogo (scan da biblioteca) e o estado do player continuam na
 * MainActivity nesta versão — a extração completa é o próximo passo.
 */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val database = LibraryDatabase.get(application)
    private val preferences = GaplinPreferences(application)

    private val _favoriteUris = MutableStateFlow<Set<String>>(emptySet())
    val favoriteUris: StateFlow<Set<String>> = _favoriteUris.asStateFlow()

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists: StateFlow<List<LocalPlaylist>> = _playlists.asStateFlow()

    val playCounts: StateFlow<Map<String, Int>> = preferences.playCounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            migrateLegacyIfNeeded()
            refreshFromDatabase()
        }
    }

    fun toggleFavorite(uri: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (database.favoriteDao().exists(uri) > 0) {
                database.favoriteDao().deleteByUri(uri)
            } else {
                database.favoriteDao().insert(FavoriteEntity(uri))
            }
            refreshFavorites()
        }
    }

    fun updatePlaylists(updated: List<LocalPlaylist>) {
        viewModelScope.launch(Dispatchers.IO) {
            database.playlistDao().deleteAll()
            database.playlistDao().upsertAll(updated.map { playlist ->
                PlaylistEntity(playlist.id, playlist.name, JSONArray(playlist.trackUris).toString())
            })
            _playlists.value = updated
        }
    }

    fun recordPlay(uri: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = playCounts.value
            val updated = (current + (uri to ((current[uri] ?: 0) + 1)))
                .toList().takeLast(500).toMap()
            preferences.savePlayCounts(updated)
        }
    }

    /** Recarrega os favoritos do banco (ex.: após a varredura da biblioteca). */
    fun refreshFavorites() {
        viewModelScope.launch(Dispatchers.IO) {
            _favoriteUris.value = database.favoriteDao().getAllUris().toSet()
        }
    }

    private suspend fun refreshFromDatabase() {
        refreshFavorites()
        _playlists.value = database.playlistDao().getAll().map { entity ->
            LocalPlaylist(entity.id, entity.name, parseTrackUris(entity.trackUrisJson))
        }
    }

    private suspend fun migrateLegacyIfNeeded() {
        val legacy = getApplication<Application>()
            .getSharedPreferences("gaplin_music", Context.MODE_PRIVATE)
        if (!legacy.contains("favorites") && !legacy.contains("playlists") && !legacy.contains("play_counts")) return

        val favorites = legacy.getStringSet("favorites", emptySet()) ?: emptySet()
        favorites.forEach { database.favoriteDao().insert(FavoriteEntity(it)) }

        val playlistsRaw = legacy.getString("playlists", "[]") ?: "[]"
        val playlists = parseLegacyPlaylists(playlistsRaw)
        if (playlists.isNotEmpty()) {
            database.playlistDao().upsertAll(playlists.map { playlist ->
                PlaylistEntity(playlist.id, playlist.name, JSONArray(playlist.trackUris).toString())
            })
        }

        val countsRaw = legacy.getString("play_counts", "{}") ?: "{}"
        preferences.savePlayCounts(GaplinPreferences.parsePlayCounts(countsRaw))

        legacy.edit().remove("favorites").remove("playlists").remove("play_counts").apply()
    }

    private fun parseTrackUris(json: String): List<String> =
        runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())

    private fun parseLegacyPlaylists(raw: String): List<LocalPlaylist> =
        runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val tracks = item.optJSONArray("tracks") ?: JSONArray()
                    val uris = (0 until tracks.length())
                        .map { tracks.optString(it) }
                        .filter { it.isNotBlank() }
                    val id = item.optString("id")
                    val name = item.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) add(LocalPlaylist(id, name, uris))
                }
            }
        }.getOrDefault(emptyList())
}
