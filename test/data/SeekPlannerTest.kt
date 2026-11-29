package com.dingoiptv.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekPlannerTest {
    @Test fun eachTapJumpsTenSecondsAndTheyAccumulate() {
        val planner = SeekPlanner()
        planner.press(1, isRepeat = false, nowMs = 0)
        planner.press(1, isRepeat = false, nowMs = 200)
        planner.press(-1, isRepeat = false, nowMs = 400)
        assertEquals(10_000, planner.pendingMs)
    }

    @Test fun holdingIsThrottledAndAcceleratesGradually() {
        val planner = SeekPlanner()
        planner.press(1, isRepeat = false, nowMs = 0)
        // Decenas de repeticiones por segundo: solo una de cada 350 ms cuenta.
        var counted = 0
        for (t in 10..1_400 step 10) if (planner.press(1, isRepeat = true, nowMs = t.toLong())) counted++
        assertEquals(4, counted)
        assertEquals(10_000L * 5, planner.pendingMs)
        // Tras 1,5 s pulsado el salto pasa a 30 s; tras 4 s, a 60 s.
        assertEquals(30_000, SeekPlanner.stepFor(1_500))
        assertEquals(60_000, SeekPlanner.stepFor(4_000))
    }

    @Test fun repeatsBeforeTheGapAreIgnored() {
        val planner = SeekPlanner()
        planner.press(1, isRepeat = false, nowMs = 0)
        assertFalse(planner.press(1, isRepeat = true, nowMs = 100))
        assertTrue(planner.press(1, isRepeat = true, nowMs = 400))
    }

    @Test fun commitAppliesOnceAndClampsToTheVideo() {
        val planner = SeekPlanner()
        planner.press(-1, isRepeat = false, nowMs = 0)
        assertEquals(0L, planner.commit(positionMs = 5_000, durationMs = 100_000))
        assertNull(planner.commit(positionMs = 5_000, durationMs = 100_000))
        planner.press(1, isRepeat = false, nowMs = 0)
        assertEquals(99_000L, planner.commit(positionMs = 98_000, durationMs = 100_000))
    }

    @Test fun previewDoesNotConsumeThePendingJump() {
        val planner = SeekPlanner()
        planner.press(1, isRepeat = false, nowMs = 0)
        assertEquals(70_000L, planner.preview(60_000, 600_000))
        assertEquals(10_000, planner.pendingMs)
        planner.cancel()
        assertEquals(0, planner.pendingMs)
    }

    @Test fun backHidesControlsBeforeExiting() {
        assertEquals(BackAction.HIDE_CONTROLS, backAction(controlsVisible = true, seeking = false))
        assertEquals(BackAction.HIDE_CONTROLS, backAction(controlsVisible = false, seeking = true))
        assertEquals(BackAction.EXIT, backAction(controlsVisible = false, seeking = false))
    }
}
