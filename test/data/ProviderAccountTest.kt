package com.dingoiptv.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProviderAccountTest {
    @Test fun acceptsHttpsAndTrimsTrailingSlashes() {
        val account = ProviderAccount.of("https://tv.example.com:8443//", "ana", "secreto")
        assertEquals("https://tv.example.com:8443", account.server)
    }

    @Test fun rejectsInvalidServers() {
        listOf(
            "http://tv.example.com",
            "ftp://tv.example.com",
            "https://user:pw@tv.example.com",
            "https://tv.example.com?x=1",
            "https://tv.example.com#frag",
            "no es una url",
            "",
        ).forEach { server ->
            assertThrows(server, IllegalArgumentException::class.java) { ProviderAccount.of(server, "u", "p") }
        }
    }

    @Test fun rejectsEmptyCredentials() {
        assertThrows(IllegalArgumentException::class.java) { ProviderAccount.of("https://a.com", "", "p") }
        assertThrows(IllegalArgumentException::class.java) { ProviderAccount.of("https://a.com", "u", "") }
    }

    @Test fun idDependsOnServerAndUserButNotOnPassword() {
        val a = ProviderAccount.of("https://a.com", "u", "uno")
        val b = ProviderAccount.of("https://a.com", "u", "dos")
        val c = ProviderAccount.of("https://a.com", "otro", "uno")
        assertEquals(a.id, b.id)
        assertNotEquals(a.id, c.id)
    }

    @Test fun apiUrlEncodesCredentials() {
        val account = ProviderAccount.of("https://a.com", "a b", "p&q=1")
        assertEquals(
            "https://a.com/player_api.php?username=a+b&password=p%26q%3D1&action=get_series&series_id=7",
            account.apiUrl("get_series", "series_id", "7"),
        )
    }

    @Test fun streamUrlUsesSafeExtensionAndSeriesPathForEpisodes() {
        val account = ProviderAccount.of("https://a.com", "u", "p")
        val movie = Content(ContentKind.MOVIE, "10", "Peli", extension = "mkv")
        val badExtension = movie.copy(extension = "../x")
        val episode = Content(ContentKind.EPISODE, "99", "Cap", extension = "mp4")
        val live = Content(ContentKind.LIVE, "5", "Canal")
        assertEquals("https://a.com/movie/u/p/10.mkv", account.streamUrl(movie))
        assertEquals("https://a.com/movie/u/p/10.mp4", account.streamUrl(badExtension))
        assertEquals("https://a.com/series/u/p/99.mp4", account.streamUrl(episode))
        assertEquals("https://a.com/live/u/p/5.m3u8", account.streamUrl(live))
    }

    @Test fun pathSegmentsEscapeSpaces() {
        val account = ProviderAccount.of("https://a.com", "a b", "p/q")
        assertEquals("https://a.com/live/a%20b/p%2Fq/5.ts", account.liveUrl(Content(ContentKind.LIVE, "5", "C"), "ts"))
    }
}
