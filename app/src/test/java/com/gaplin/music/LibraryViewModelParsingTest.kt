package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Testa o parsing da migração do ViewModel (formato antigo do
 * SharedPreferences) sem precisar do Android. A migração em si (leitura do
 * SharedPreferences antigo + escrita no Room/DataStore) é coberta pelo
 * teste instrumentado de Room.
 */
class LibraryViewModelParsingTest {

    @Test
    fun parseLegacyPlaylistsReadsValidJson() {
        val playlists = LibraryMigrationParsing.parseLegacyPlaylists(
            """[{"id":"p1","name":"Rock","tracks":["content://a","content://b"]},{"id":"p2","name":"Vazia","tracks":[]}]"""
        )
        assertEquals(2, playlists.size)
        assertEquals("Rock", playlists[0].name)
        assertEquals(listOf("content://a", "content://b"), playlists[0].trackUris)
        assertTrue(playlists[1].trackUris.isEmpty())
    }

    @Test
    fun parseLegacyPlaylistsSkipsEntriesWithoutIdOrName() {
        val playlists = LibraryMigrationParsing.parseLegacyPlaylists(
            """[{"id":"","name":"Sem id","tracks":[]},{"id":"p2","name":"","tracks":[]},{"id":"p3","name":"Boa","tracks":["content://a"]}]"""
        )
        assertEquals(listOf("p3"), playlists.map { it.id })
    }

    @Test
    fun parseLegacyPlaylistsReturnsEmptyForMalformedJson() {
        assertTrue(LibraryMigrationParsing.parseLegacyPlaylists("não é json").isEmpty())
        assertTrue(LibraryMigrationParsing.parseLegacyPlaylists("").isEmpty())
    }

    @Test
    fun parseTrackUrisReadsValidJson() {
        assertEquals(
            listOf("content://a", "content://b"),
            LibraryMigrationParsing.parseTrackUris("""["content://a","content://b"]""")
        )
    }

    @Test
    fun parseTrackUrisReturnsEmptyForMalformedJson() {
        assertTrue(LibraryMigrationParsing.parseTrackUris("não é json").isEmpty())
    }
}
