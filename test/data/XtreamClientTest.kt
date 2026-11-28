package com.dingoiptv.tv.data

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTransport(private val reply: (String) -> HttpReply) : HttpTransport {
    val urls = mutableListOf<String>()
    override fun get(url: String, connectMs: Int, readMs: Int, maxChars: Int, readBody: Boolean): HttpReply {
        urls += url
        return reply(url)
    }
}

class XtreamClientTest {
    private val account = ProviderAccount.of("https://tv.example.com", "u", "p")
    private fun client(reply: (String) -> HttpReply) = XtreamClient(account, FakeTransport(reply))
    private fun json(body: String) = { _: String -> HttpReply(200, body) }

    @Test fun verifyAcceptsActiveAccount() = runBlocking {
        client(json("""{"user_info":{"auth":1,"status":"Active"}}""")).verify()
    }

    @Test fun verifyRejectsExpiredOrUnauthorizedAccounts() {
        listOf(
            """{"user_info":{"auth":1,"status":"Expired"}}""",
            """{"user_info":{"auth":0}}""",
            """{}""",
        ).forEach { body ->
            val error = assertThrows(ProviderException::class.java) { runBlocking { client(json(body)).verify() } }
            assertEquals(XtreamClient.REVIEW_ACCOUNT, error.message)
        }
    }

    @Test fun mapsHttpErrorsToReadableMessages() {
        val denied = assertThrows(ProviderException::class.java) {
            runBlocking { client { HttpReply(403) }.verify() }
        }
        assertEquals("El proveedor rechazó el acceso (403).", denied.message)
        val broken = assertThrows(ProviderException::class.java) {
            runBlocking { client { HttpReply(502) }.verify() }
        }
        assertEquals("El servidor respondió con HTTP 502.", broken.message)
    }

    @Test fun networkFailureBecomesGenericMessage() {
        val error = assertThrows(ProviderException::class.java) {
            runBlocking { client { throw java.io.IOException("timeout") }.verify() }
        }
        assertEquals(XtreamClient.GENERIC_FAILURE, error.message)
    }

    @Test fun categoriesSkipEntriesWithoutId() = runBlocking {
        val result = client(
            json("""[{"category_id":"1","category_name":"Noticias"},{"category_name":"sin id"},{"category_id":"2","category_name":"Cine"}]"""),
        ).categories(ContentKind.LIVE)
        assertEquals(listOf(Category("1", "Noticias"), Category("2", "Cine")), result)
    }

    @Test fun contentsParseChannelsAndDropNonNumericIds() = runBlocking {
        val result = client(
            json("""[{"stream_id":"12","name":"Canal 12","stream_icon":"http://i/1.png","num":3},{"stream_id":"x1","name":"mal"}]"""),
        ).contents(ContentKind.LIVE, "7")
        assertEquals(1, result.size)
        assertEquals(Content(ContentKind.LIVE, "12", "Canal 12", episode = 3, cover = "http://i/1.png"), result[0])
    }

    @Test fun contentsUseSeriesFields() = runBlocking {
        val transport = FakeTransport { HttpReply(200, """[{"series_id":"5","name":"Serie","cover":"c.png","plot":"trama"}]""") }
        val result = XtreamClient(account, transport).contents(ContentKind.SERIES)
        assertEquals("c.png", result[0].cover)
        assertEquals("trama", result[0].plot)
        assertTrue(transport.urls.single().contains("action=get_series"))
        assertTrue(!transport.urls.single().contains("category_id"))
    }

    @Test fun parsesEpisodesGivenAsObjectBySeason() {
        val series = Content(ContentKind.SERIES, "5", "Serie")
        val raw = JSONObject(
            """{"2":[{"id":"21","episode_num":1,"title":"A"}],"1":[{"id":"12","episode_num":2,"title":"C"},{"id":"11","episode_num":1,"title":"B"}]}""",
        )
        val seasons = XtreamClient.parseEpisodes(raw, series)
        assertEquals(listOf(1, 2), seasons.keys.toList())
        assertEquals(listOf("11", "12"), seasons[1]!!.map { it.id })
        assertEquals("Serie · T1 E1 · B", seasons[1]!![0].title)
        assertEquals("5", seasons[1]!![0].seriesId)
    }

    @Test fun parsesEpisodesGivenAsListOfLists() {
        val series = Content(ContentKind.SERIES, "5", "Serie")
        val raw = org.json.JSONArray(
            """[[{"id":"11","episode_num":1,"season":1,"title":"A"}],[{"id":"21","episode_num":1,"season":2,"title":"B"}]]""",
        )
        assertEquals(listOf(1, 2), XtreamClient.parseEpisodes(raw, series).keys.toList())
    }

    @Test fun resolveLiveReturnsOriginWhenReachable() = runBlocking {
        val url = client { HttpReply(200) }.resolveLive(Content(ContentKind.LIVE, "5", "C"), "m3u8")
        assertEquals("https://tv.example.com/live/u/p/5.m3u8", url)
    }

    @Test fun resolveLiveFollowsAllowedRedirects() = runBlocking {
        val https = client { HttpReply(302, location = "https://cdn.example.com/x.m3u8") }
            .resolveLive(Content(ContentKind.LIVE, "5", "C"))
        assertEquals("https://cdn.example.com/x.m3u8", https)
        val providerPort = client { HttpReply(302, location = "http://video.example.com:25461/x.m3u8") }
            .resolveLive(Content(ContentKind.LIVE, "5", "C"))
        assertEquals("http://video.example.com:25461/x.m3u8", providerPort)
    }

    @Test fun resolveLiveRejectsUnsafeRedirects() {
        listOf(
            "http://evil.example.com/x.m3u8",
            "http://video.example.com:8080/x.m3u8",
            "https://user:pw@cdn.example.com/x",
            "file:///etc/passwd",
        ).forEach { target ->
            assertThrows(target, ProviderException::class.java) {
                runBlocking { client { HttpReply(302, location = target) }.resolveLive(Content(ContentKind.LIVE, "5", "C")) }
            }
        }
    }

    @Test fun resolveLiveReportsServerErrors() {
        val error = assertThrows(ProviderException::class.java) {
            runBlocking { client { HttpReply(503) }.resolveLive(Content(ContentKind.LIVE, "5", "C")) }
        }
        assertEquals("El servidor de video respondió con HTTP 503.", error.message)
    }
}
