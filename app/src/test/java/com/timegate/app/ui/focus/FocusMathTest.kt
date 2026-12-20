package com.timegate.app.ui.focus

import com.timegate.app.data.local.FocusSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 专注会话纯计算（R-90 / R-91 / R-63）：短专注续接、不重复插入、完成 / 放弃。 */
class FocusMathTest {

    private fun focus(
        id: Long,
        startedAt: Long,
        minutes: Int,
        completed: Boolean = false,
        endedAt: Long? = null,
    ) = FocusSessionEntity(id, "2026-11-11", startedAt, endedAt, minutes, completed)

    private val now = 1_000_000L

    @Test
    fun `no sessions means no focus page`() {
        assertNull(FocusMath.resumableSession(emptyList(), now))
    }

    @Test
    fun `resume the latest unfinished short focus session`() {
        val olderStandard = focus(2, now - 120_000L, FocusMath.STANDARD_MINUTES)
        val short = focus(1, now - 60_000L, FocusMath.SHORT_MINUTES)
        val result = FocusMath.resumableSession(listOf(olderStandard, short), now)
        assertEquals(1L, result?.id)
        assertEquals(FocusMath.SHORT_MINUTES, result?.plannedMinutes)
        assertFalse(result?.completed ?: true)
        assertNull(result?.endedAt)
    }

    @Test
    fun `completed ended and expired sessions are not resumed`() {
        val completed = focus(3, now, FocusMath.SHORT_MINUTES, completed = true)
        val ended = focus(4, now, FocusMath.SHORT_MINUTES, endedAt = now)
        val expired = focus(5, now - 20L * 60_000L, FocusMath.SHORT_MINUTES)
        assertNull(FocusMath.resumableSession(listOf(completed, ended, expired), now))
    }

    @Test
    fun `session started in the future is ignored without crash`() {
        val future = focus(6, now + 60_000L, FocusMath.SHORT_MINUTES)
        assertNull(FocusMath.resumableSession(listOf(future), now))
    }

    @Test
    fun `remaining seconds use timestamp math and never go negative`() {
        val session = focus(1, now - 5L * 60_000L, FocusMath.STANDARD_MINUTES)
        assertEquals(20L * 60L, FocusMath.remainingSeconds(session, now, 1))
        assertEquals(0L, FocusMath.remainingSeconds(session, now, 10))
        assertEquals(25L * 60L, FocusMath.remainingSeconds(focus(1, now, 25), now, 1))
        assertEquals(0L, FocusMath.remainingSeconds(focus(1, now - 60L * 60_000L, 25), now, 1))
    }

    @Test
    fun `progress is clamped between zero and one`() {
        val session = focus(1, now - 5L * 60_000L, FocusMath.STANDARD_MINUTES)
        assertEquals(0.8f, FocusMath.progress(session, now, 1), 0.0001f)
        assertEquals(0f, FocusMath.progress(session, now, 60), 0.0001f)
        assertEquals(1f, FocusMath.progress(focus(1, now, 10), now, 1), 0.0001f)
    }

    @Test
    fun `start builds an in-progress session`() {
        val started = FocusMath.start("2026-11-11", 1234L, FocusMath.SHORT_MINUTES)
        assertEquals("2026-11-11", started.dayKey)
        assertEquals(1234L, started.startedAt)
        assertNull(started.endedAt)
        assertEquals(FocusMath.SHORT_MINUTES, started.plannedMinutes)
        assertFalse(started.completed)
    }

    @Test
    fun `finish writes endedAt and completion flag`() {
        val started = FocusMath.start("2026-11-11", 1234L, FocusMath.SHORT_MINUTES)
        val done = FocusMath.finish(started, 9999L, true)
        assertTrue(done.completed)
        assertEquals(9999L, done.endedAt!!)

        val abandoned = FocusMath.finish(started, 9999L, false)
        assertFalse(abandoned.completed)
        assertEquals(9999L, abandoned.endedAt!!)
        assertEquals(started.startedAt, abandoned.startedAt)
    }

    @Test
    fun `clock formatting is mm ss and clamps negatives`() {
        assertEquals("00:00", FocusMath.formatClock(0L))
        assertEquals("01:05", FocusMath.formatClock(65L))
        assertEquals("25:00", FocusMath.formatClock(1500L))
        assertEquals("00:00", FocusMath.formatClock(-5L))
    }
}
