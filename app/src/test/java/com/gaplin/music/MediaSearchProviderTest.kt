package com.gaplin.music

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSearchProviderTest {
    @Test
    fun registeredProviderCanBeSelectedWithoutChangingTheScreen() = runBlocking {
        val provider = object : MediaSearchProvider {
            override val id = "test-provider"
            override suspend fun search(query: String): List<RemoteMediaResult> {
                return listOf(
                    RemoteMediaResult(
                        id = "sample",
                        title = query,
                        author = "Gaplin Test",
                        duration = "0:10",
                        thumbnailUrl = null,
                        url = "https://example.com/sample"
                    )
                )
            }
        }

        YouTubeSearchRepository.registerProvider(provider)
        try {
            val result = YouTubeSearchRepository.search("Faixa de teste", "test-provider")
            assertEquals(1, result.size)
            assertEquals("Faixa de teste", result.first().title)
        } finally {
            YouTubeSearchRepository.unregisterProvider("test-provider")
        }
    }
}
