package com.gaplin.music

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Teste instrumentado (roda no emulador da CI): Room em memória, favoritos
 * e playlists — a camada de persistência nova do LibraryViewModel.
 */
class LibraryDatabaseInstrumentedTest {

    private lateinit var database: LibraryDatabase

    @Before
    fun createDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun favoriteInsertExistsAndDelete() = runBlocking {
        val dao = database.favoriteDao()
        assertEquals(0, dao.exists("content://a"))
        dao.insert(FavoriteEntity("content://a"))
        assertEquals(1, dao.exists("content://a"))
        // Inserir de novo (IGNORE) não duplica.
        dao.insert(FavoriteEntity("content://a"))
        assertEquals(listOf("content://a"), dao.getAllUris())
        dao.deleteByUri("content://a")
        assertEquals(0, dao.exists("content://a"))
    }

    @Test
    fun playlistUpsertReadAndDeleteAll() = runBlocking {
        val dao = database.playlistDao()
        dao.upsertAll(
            listOf(PlaylistEntity("p1", "Rock", "[\"content://a\",\"content://b\"]"))
        )
        val all = dao.getAll()
        assertEquals(1, all.size)
        assertEquals("Rock", all[0].name)
        assertTrue(all[0].trackUrisJson.contains("content://b"))
        dao.deleteAll()
        assertTrue(dao.getAll().isEmpty())
    }
}
