package com.gaplin.music

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testa a camada da VPS: desativada por padrão, sem nenhuma chamada real. */
class PlaylistShareServiceTest {

    @Test
    fun disabledByDefault() {
        assertFalse(PlaylistShareConfig.enabled)
        assertEquals(
            PlaylistShareConfig.PLACEHOLDER_BASE_URL,
            PlaylistShareConfig.baseUrl
        )
        assertTrue(PlaylistShareServiceFactory.create() is DisabledPlaylistShareService)
    }

    @Test
    fun disabledServiceFailsWithoutNetwork() = runBlocking {
        val service = DisabledPlaylistShareService
        val playlist = SharedPlaylist(id = "x", name = "Teste")
        assertTrue(service.publish(playlist).isFailure)
        assertTrue(service.fetchByCode("GAPLIN1:abc").isFailure)
        assertTrue(service.listPublic().isFailure)
        val error = service.publish(playlist).exceptionOrNull()
        assertTrue(error is PlaylistShareNotConfiguredException)
    }

    @Test
    fun factoryReturnsHttpClientWhenEnabledWithRealUrl() {
        val previousEnabled = PlaylistShareConfig.enabled
        val previousUrl = PlaylistShareConfig.baseUrl
        try {
            PlaylistShareConfig.baseUrl = "https://vps.exemplo"
            PlaylistShareConfig.enabled = true
            assertTrue(PlaylistShareServiceFactory.create() is HttpPlaylistShareService)
            // URL placeholder mesmo com enabled=true continua desativada.
            PlaylistShareConfig.baseUrl = PlaylistShareConfig.PLACEHOLDER_BASE_URL
            assertTrue(PlaylistShareServiceFactory.create() is DisabledPlaylistShareService)
        } finally {
            PlaylistShareConfig.enabled = previousEnabled
            PlaylistShareConfig.baseUrl = previousUrl
        }
    }
}
