package com.timegate.app.ui.stats

import com.timegate.app.data.local.GateLogEntity
import com.timegate.app.data.local.GateOutcome
import com.timegate.app.data.local.UsageSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 统计页纯计算（R-102）：7 天、全 0 柱图、按应用排行、闸门漏斗三段。 */
class StatsMathTest {

    private fun log(outcome: GateOutcome, id: Long = 1L) =
        GateLogEntity(id, "a", "2026-11-11", 0L, 0L, 5, "想", "去", outcome)

    private fun session(pkg: String, minutes: Int?, id: Long = 1L) =
        UsageSessionEntity(id, pkg, "2026-11-11", 0L, null, 60_000L, 5, minutes)

    @Test
    fun `last seven keys end with today`() {
        val keys = StatsMath.lastSevenDayKeys("2026-11-11")
        assertEquals(7, keys.size)
        assertEquals("2026-11-05", keys.first())
        assertEquals("2026-11-11", keys.last())
        assertEquals(keys, keys.distinct())
    }

    @Test
    fun `last seven keys cross month and year boundaries`() {
        assertEquals("2026-02-23", StatsMath.lastSevenDayKeys("2026-03-01").first())
        assertEquals("2026-12-27", StatsMath.lastSevenDayKeys("2027-01-02").first())
    }

    @Test
    fun `invalid today key does not crash`() {
        val keys = StatsMath.lastSevenDayKeys("not-a-date")
        assertEquals(7, keys.size)
        assertTrue(keys.all { it == "not-a-date" })
    }

    @Test
    fun `all zero bars are visible but never crash`() {
        val fractions = StatsMath.barFractions(List(7) { 0 })
        assertEquals(7, fractions.size)
        assertTrue(fractions.all { it > 0f && it <= 0.02f + 0.0001f })
    }

    @Test
    fun `bar fractions normalize by the maximum`() {
        val fractions = StatsMath.barFractions(listOf(0, 10, 20, 0, 0, 0, 30))
        assertEquals(7, fractions.size)
        assertEquals(1f, fractions.last(), 0.0001f)
        assertEquals(20f / 30f, fractions[2], 0.0001f)
        assertEquals(0.02f, fractions[0], 0.0001f)
    }

    @Test
    fun `ranking sorts by minutes and falls back to package name`() {
        val sessions = listOf(
            session("a", 10, 1),
            session("a", 5, 2),
            session("b", 30, 3),
            session("c", null, 4),
        )
        val ranking = StatsMath.appRanking(sessions, mapOf("a" to "抖音"))
        assertEquals(2, ranking.size)
        assertEquals("b", ranking[0].name)
        assertEquals(30, ranking[0].minutes)
        assertEquals(1f, ranking[0].fraction, 0.0001f)
        assertEquals("抖音", ranking[1].name)
        assertEquals(15, ranking[1].minutes)
        assertEquals(0.5f, ranking[1].fraction, 0.0001f)
    }

    @Test
    fun `empty ranking is handled`() {
        assertTrue(StatsMath.appRanking(emptyList(), emptyMap()).isEmpty())
        assertTrue(StatsMath.appRanking(listOf(session("a", null)), emptyMap()).isEmpty())
    }

    @Test
    fun `gate funnel counts passed and all three abandoned outcomes`() {
        val logs = listOf(
            log(GateOutcome.PASSED, 1),
            log(GateOutcome.PASSED, 2),
            log(GateOutcome.ABANDONED_DURATION, 3),
            log(GateOutcome.ABANDONED_INTENT, 4),
            log(GateOutcome.ABANDONED_ALTERNATIVE, 5),
        )
        val funnel = StatsMath.gateFunnel(logs)
        assertEquals(5, funnel.total)
        assertEquals(2, funnel.passed)
        assertEquals(3, funnel.abandoned)
        assertEquals(60, funnel.ratePercent)
    }

    @Test
    fun `empty gate funnel is zero without division by zero`() {
        val funnel = StatsMath.gateFunnel(emptyList())
        assertEquals(0, funnel.total)
        assertEquals(0, funnel.passed)
        assertEquals(0, funnel.abandoned)
        assertEquals(0, funnel.ratePercent)
        val (total, passed, abandoned) = StatsMath.funnelFractions(funnel)
        assertEquals(0f, total, 0f)
        assertEquals(0f, passed, 0f)
        assertEquals(0f, abandoned, 0f)
    }

    @Test
    fun `funnel fractions are relative to total`() {
        val funnel = StatsMath.gateFunnel(
            listOf(
                log(GateOutcome.PASSED, 1),
                log(GateOutcome.ABANDONED_INTENT, 2),
                log(GateOutcome.ABANDONED_ALTERNATIVE, 3),
                log(GateOutcome.ABANDONED_DURATION, 4),
            ),
        )
        val (total, passed, abandoned) = StatsMath.funnelFractions(funnel)
        assertEquals(1f, total, 0.0001f)
        assertEquals(0.25f, passed, 0.0001f)
        assertEquals(0.75f, abandoned, 0.0001f)
    }
}
