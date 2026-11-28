package com.dingoiptv.tv.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailsTest {
    @Test fun durationIsShownInPlainWords() {
        assertEquals("2 h 15 min", XtreamClient.formatDuration("02:15:00"))
        assertEquals("45 min", XtreamClient.formatDuration("45"))
        assertEquals("2 h", XtreamClient.formatDuration("02:00:00"))
        assertEquals("", XtreamClient.formatDuration(""))
    }

    @Test fun anEmptyOrMissingFileYieldsAnEmptyDetail() {
        assertEquals(ContentDetails(), XtreamClient.parseDetails(null))
        assertNull(XtreamClient.parseDetails(JSONObject("""{"rating":"0"}""")).rating)
    }

    @Test fun theProviderFileIsReadIntoADetail() {
        val info = JSONObject(
            """{"plot":"Una historia","genre":"Drama, Acción","releasedate":"2019-05-03","rating":"7.8",
               "duration":"01:55:30","cast":"A, B","director":"C","backdrop_path":["https://img/x.jpg"]}""",
        )
        val details = XtreamClient.parseDetails(info)
        assertEquals("2019", details.year)
        assertEquals(7.8, details.rating!!, 0.001)
        assertEquals("1 h 55 min", details.duration)
        assertEquals("https://img/x.jpg", details.backdrop)
        assertEquals("A, B", details.cast)
    }

    @Test fun episodeExtrasAreReadByEpisodeId() {
        val raw = JSONObject(
            """{"1":[{"id":"501","info":{"movie_image":"https://img/e.jpg","plot":"Sinopsis","duration_secs":2700}},
                    {"id":"502","info":{"duration":"00:42:00"}}]}""",
        )
        val extras = XtreamClient.parseEpisodeExtras(raw)
        assertEquals(45, extras["501"]!!.minutes)
        assertEquals("https://img/e.jpg", extras["501"]!!.thumb)
        assertEquals(42, extras["502"]!!.minutes)
    }
}
