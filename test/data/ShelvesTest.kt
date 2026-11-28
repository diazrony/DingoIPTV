package com.dingoiptv.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelvesTest {
    private fun episode(id: String, series: String, at: Long, finished: Boolean = false) = Progress(
        Content(ContentKind.EPISODE, id, "Serie $series · T1 E$id", seriesId = series, seriesTitle = "Serie $series", episode = id.toInt()),
        positionMs = if (finished) 0 else 5_000, finished = finished, updatedAt = at,
    )

    private fun movie(id: String, at: Long) =
        Progress(Content(ContentKind.MOVIE, id, "Peli $id"), 1_000, false, at)

    @Test fun aSeriesAppearsOnceWithItsMostRecentEpisode() {
        val rows = listOf(episode("3", "A", at = 50), movie("9", at = 40), episode("2", "A", at = 30), episode("1", "B", at = 20))
        val result = latestPerSeries(rows)
        assertEquals(listOf("3", "9", "1"), result.map { it.content.id })
    }

    @Test fun differentSeriesAreKeptAndOrderIsPreserved() {
        val rows = listOf(episode("1", "A", 3), episode("1", "B", 2), episode("2", "C", 1))
        assertEquals(listOf("A", "B", "C"), latestPerSeries(rows).map { it.content.seriesId })
    }

    @Test fun moviesAndChannelsAreNeverCollapsed() {
        val live = Progress(Content(ContentKind.LIVE, "7", "Canal"), 0, false, 5)
        val rows = listOf(movie("1", 4), movie("1b", 3), live)
        assertEquals(3, latestPerSeries(rows).size)
    }

    @Test fun aReminderIsDueOnlyOnceItsTimeHasArrived() {
        val content = Content(ContentKind.MOVIE, "1", "Peli")
        assertTrue(SavedItem(content, scheduledAt = 1_000).isDue(now = 1_000))
        assertTrue(SavedItem(content, scheduledAt = 1_000).isDue(now = 5_000))
        assertFalse(SavedItem(content, scheduledAt = 9_000).isDue(now = 5_000))
    }

    @Test fun savingForLaterWithoutTimeIsNeverDue() {
        assertFalse(SavedItem(Content(ContentKind.MOVIE, "1", "Peli"), scheduledAt = 0).isDue(now = Long.MAX_VALUE))
    }
}
