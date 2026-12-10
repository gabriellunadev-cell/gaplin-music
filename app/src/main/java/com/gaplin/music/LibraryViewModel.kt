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
import kotlinx.coroutines.withContext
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

    /** Rádios favoritas (1.4.45, bloco 3), persistidas em DataStore. */
    val radioFavorites: StateFlow<List<RadioStation>> = preferences.radioFavorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Credenciais Xtream Codes (1.4.45, bloco 4), só no aparelho (DataStore). */
    val xtreamCredentials: StateFlow<XtreamCredentials?> = preferences.xtreamCredentials
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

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

    /** Guarda as credenciais Xtream após a autenticação dar certo. */
    fun saveXtreamCredentials(credentials: XtreamCredentials) {
        viewModelScope.launch(Dispatchers.IO) {
            preferences.saveXtreamCredentials(credentials)
        }
    }

    /** Desconecta e esquece as credenciais Xtream guardadas no aparelho. */
    fun clearXtreamCredentials() {
        viewModelScope.launch(Dispatchers.IO) {
            preferences.saveXtreamCredentials(null)
        }
    }

    /** Liga/desliga o favorito de uma estação (chave: URL do stream). */
    fun toggleRadioFavorite(station: RadioStation) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = radioFavorites.value
            val updated = if (current.any { it.streamUrl == station.streamUrl }) {
                current.filterNot { it.streamUrl == station.streamUrl }
            } else {
                current + station
            }
            preferences.saveRadioFavorites(updated)
        }
    }

    fun updatePlaylists(updated: List<LocalPlaylist>) {
        viewModelScope.launch(Dispatchers.IO) {
            database.playlistDao().deleteAll()
            database.playlistDao().upsertAll(updated.map { playlist ->
                PlaylistEntity(
                    playlist.id,
                    playlist.name,
                    JSONArray(playlist.trackUris).toString(),
                    playlist.tracks.toJsonString()
                )
            })
            _playlists.value = updated
        }
    }

    /**
     * Importa uma playlist compartilhada (1.4.45, bloco 2): cria a playlist
     * local com os metadados de cada item (incluindo o link de download) e
     * devolve a playlist criada. Os `trackUris` começam vazios — o arquivo
     * local só existe depois do download — e os itens aparecem na tela da
     * playlist como "a baixar" até lá. O download em si é enfileirado por
     * quem chama (`enqueueSharedPlaylistItems`, em `PlaylistShare.kt`).
     */
    suspend fun importSharedPlaylist(shared: SharedPlaylist): LocalPlaylist {
        val playlist = LocalPlaylist(
            id = shared.id.ifBlank { java.util.UUID.randomUUID().toString() },
            name = shared.name,
            trackUris = emptyList(),
            tracks = shared.items.map { item ->
                PlaylistTrack(
                    uri = "",
                    title = item.title,
                    artist = item.artist,
                    type = item.type,
                    downloadUrl = item.downloadUrl,
                    coverUrl = item.coverUrl,
                    durationMs = item.durationMs
                )
            }
        )
        withContext(Dispatchers.IO) {
            database.playlistDao().upsertAll(
                listOf(
                    PlaylistEntity(
                        playlist.id,
                        playlist.name,
                        "[]",
                        playlist.tracks.toJsonString()
                    )
                )
            )
            _playlists.value = database.playlistDao().getAll().map { entity ->
                LocalPlaylist(
                    entity.id,
                    entity.name,
                    LibraryMigrationParsing.parseTrackUris(entity.trackUrisJson),
                    parsePlaylistTracks(entity.trackSourcesJson)
                )
            }
        }
        return playlist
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
            LocalPlaylist(
                entity.id,
                entity.name,
                LibraryMigrationParsing.parseTrackUris(entity.trackUrisJson),
                parsePlaylistTracks(entity.trackSourcesJson)
            )
        }
    }

    private suspend fun migrateLegacyIfNeeded() {
        val legacy = getApplication<Application>()
            .getSharedPreferences("gaplin_music", Context.MODE_PRIVATE)
        if (!legacy.contains("favorites") && !legacy.contains("playlists") && !legacy.contains("play_counts")) return

        val favorites = legacy.getStringSet("favorites", emptySet()) ?: emptySet()
        favorites.forEach { database.favoriteDao().insert(FavoriteEntity(it)) }

        val playlistsRaw = legacy.getString("playlists", "[]") ?: "[]"
        val playlists = LibraryMigrationParsing.parseLegacyPlaylists(playlistsRaw)
        if (playlists.isNotEmpty()) {
            database.playlistDao().upsertAll(playlists.map { playlist ->
                PlaylistEntity(playlist.id, playlist.name, JSONArray(playlist.trackUris).toString())
            })
        }

        val countsRaw = legacy.getString("play_counts", "{}") ?: "{}"
        preferences.savePlayCounts(GaplinPreferences.parsePlayCounts(countsRaw))

        legacy.edit().remove("favorites").remove("playlists").remove("play_counts").apply()
    }

}

