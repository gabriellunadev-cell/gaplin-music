package com.gaplin.music

/** Playlist criada pelo usuário (antes era uma classe privada da MainActivity). */
data class LocalPlaylist(val id: String, val name: String, val trackUris: List<String>)
