package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamCodesTest {

    @Test
    fun normalizeServerAddsHttpWhenMissing() {
        assertEquals(
            "http://provedor.com:8080",
            XtreamCodesRepository.normalizeServer("provedor.com:8080")
        )
        assertEquals(
            "https://painel.com",
            XtreamCodesRepository.normalizeServer("https://painel.com/")
        )
        assertEquals(
            "http://provedor.com:8080",
            XtreamCodesRepository.normalizeServer("http://provedor.com:8080/player_api.php")
        )
    }

    @Test
    fun liveStreamUrlFollowsXtreamPattern() {
        val credentials = XtreamCredentials("http://provedor.com:8080", "usuario", "senha")
        assertEquals(
            "http://provedor.com:8080/live/usuario/senha/123.ts",
            XtreamCodesRepository.liveStreamUrl(credentials, 123)
        )
    }

    @Test
    fun vodStreamUrlUsesContainerExtension() {
        val credentials = XtreamCredentials("provedor.com:8080", "usuario", "senha")
        val stream = XtreamVodStream(
            streamId = 456, name = "Filme", icon = "", cover = "",
            rating = 0.0, plot = "", categoryId = "2", containerExtension = "mkv"
        )
        assertEquals(
            "http://provedor.com:8080/movie/usuario/senha/456.mkv",
            XtreamCodesRepository.vodStreamUrl(credentials, stream)
        )
        assertEquals("video/x-matroska", XtreamCodesRepository.vodMimeType(stream))
    }

    @Test
    fun parseAccountInfoReadsStatusAndExpiry() {
        val body = """{"user_info":{"status":"Active","exp_date":"1893456000","max_connections":"1"},"server_info":{}}"""
        val info = XtreamCodesRepository.parseAccountInfo(body)
        assertEquals("Active", info?.status)
        assertEquals(1893456000L, info?.expiresEpoch)
        assertTrue(info?.statusLabel?.startsWith("Ativa até") == true)
    }

    @Test
    fun parseAccountInfoReturnsNullWithoutUserInfo() {
        assertNull(XtreamCodesRepository.parseAccountInfo("""{"server_info":{}}"""))
        assertNull(XtreamCodesRepository.parseAccountInfo("não é json"))
    }

    @Test
    fun parseCategoriesSkipsInvalidEntries() {
        val body = """[{"category_id":"1","category_name":"Esportes","parent_id":0},{"category_id":"","category_name":"Sem id"},{"category_id":"2","category_name":"Filmes"}]"""
        val categories = XtreamCodesRepository.parseCategories(body)
        assertEquals(2, categories?.size)
        assertEquals("Esportes", categories?.first()?.name)
    }

    @Test
    fun parseLiveStreamsDeduplicatesByStreamId() {
        val body = """[{"stream_id":10,"name":"Canal A","stream_icon":"http://x/a.png","category_id":"1","epg_channel_id":"a","tv_archive":0},{"stream_id":10,"name":"Canal A","stream_icon":"","category_id":"1","epg_channel_id":"","tv_archive":0},{"stream_id":11,"name":"Canal B","stream_icon":"","category_id":"1","epg_channel_id":"","tv_archive":1}]"""
        val streams = XtreamCodesRepository.parseLiveStreams(body)
        assertEquals(2, streams?.size)
        assertTrue(streams?.last()?.tvArchive == true)
    }

    @Test
    fun parseVodStreamsReadsRatingAsStringOrNumber() {
        val body = """[{"stream_id":20,"name":"Filme A","stream_icon":"","cover":"http://x/c.png","rating":"7.5","plot":"Um filme.","category_id":"2","container_extension":"mp4"},{"stream_id":21,"name":"Filme B","stream_icon":"","cover":"","rating":8,"plot":"","category_id":"2","container_extension":""}]"""
        val streams = XtreamCodesRepository.parseVodStreams(body)
        assertEquals(7.5, streams?.first()?.rating ?: 0.0, 0.001)
        assertEquals("http://x/c.png", streams?.first()?.cover)
        assertEquals(8.0, streams?.last()?.rating ?: 0.0, 0.001)
    }

    @Test
    fun parseShortEpgReadsTitleAndTimes() {
        val body = """{"epg_listings":[{"title":"Jornal","start":"2026-12-09 10:00:00","stop":"2026-12-09 11:00:00","description":"Notícias."},{"title":"Filme","start_timestamp":"1765272000","stop_timestamp":"1765275600","description":""}]}"""
        val epg = XtreamCodesRepository.parseShortEpg(body)
        assertEquals(2, epg?.size)
        assertEquals("Jornal", epg?.first()?.title)
        assertTrue((epg?.first()?.startEpoch ?: 0L) > 0L)
        assertEquals(1765272000L, epg?.last()?.startEpoch)
    }

    @Test
    fun parseShortEpgReturnsEmptyWithoutListings() {
        assertTrue(XtreamCodesRepository.parseShortEpg("""{}""")?.isEmpty() == true)
    }

    @Test
    fun friendlyErrorIsPlainLanguage() {
        val message = XtreamCodesRepository.friendlyError(401, null)
        assertTrue("senha" in message.lowercase())
        assertTrue("http" !in message.lowercase())
    }

    @Test
    fun credentialsRoundTripThroughJson() {
        val credentials = XtreamCredentials("http://provedor.com:8080", "usuario", "senha")
        val restored = XtreamCredentials.fromJson(credentials.toJson())
        assertEquals(credentials, restored)
        assertEquals("provedor.com:8080", restored?.hostLabel)
        assertNull(XtreamCredentials.fromJson(org.json.JSONObject().apply { put("server", "") }))
    }
}
