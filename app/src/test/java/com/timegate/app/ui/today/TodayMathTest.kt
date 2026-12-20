package com.timegate.app.ui.today

import com.timegate.app.data.local.AppPolicyEntity
import com.timegate.app.data.local.DaySummaryEntity
import com.timegate.app.data.local.UsageSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 今日页纯计算：空数据 / 全 0 / 单应用 / 分段总和 / 比昨天（R-101）。 */
class TodayMathTest {

    private fun app(pkg: String, name: String, quota: Int = 60) =
        AppPolicyEntity(pkg, name, name.take(1), quota, true)

    private fun session(pkg: String, minutes: Int?, id: Long = 1L) =
        UsageSessionEntity(
            id = id,
            packageName = pkg,
            dayKey = "2026-11-11",
            startedAt = 0L,
            leftAt = null,
            endedAt = 60_000L,
            plannedMinutes = 5,
            actualMinutes = minutes,
        )

    @Test
    fun `empty data does not crash`() {
        val usage = TodayMath.usageByApp(emptyList())
        assertTrue(usage.isEmpty())
        assertEquals(0, TodayMath.totalMinutes(null, usage))
        assertTrue(TodayMath.segments(emptyList(), usage, 0).isEmpty())
        assertEquals("今天还没有记录", TodayMath.deltaText(0, null, false))
        assertNull(TodayMath.topApp(emptyList(), usage))
    }

    @Test
    fun `all zero sessions produce zero total and grey ring`() {
        val sessions = listOf(session("a", 0), session("b", null))
        val usage = TodayMath.usageByApp(sessions)
        assertEquals(0, TodayMath.totalMinutes(null, usage))
        assertTrue(TodayMath.segments(listOf(app("a", "抖音")), usage, 0).isEmpty())
    }

    @Test
    fun `single app segment sum equals ring center total`() {
        val sessions = listOf(session("a", 10, 1), session("a", 5, 2))
        val usage = TodayMath.usageByApp(sessions)
        val total = TodayMath.totalMinutes(null, usage)
        val segments = TodayMath.segments(listOf(app("a", "抖音")), usage, total)
        assertEquals(15, total)
        assertEquals(1, segments.size)
        assertEquals(15, segments.sumOf { it.minutes })
        assertEquals(1.0f, segments.sumOf { it.fraction.toDouble() }.toFloat(), 0.0001f)
    }

    @Test
    fun `usage from removed apps goes to others so segments still sum to total`() {
        val sessions = listOf(session("a", 10), session("removed", 5))
        val usage = TodayMath.usageByApp(sessions)
        val total = TodayMath.totalMinutes(null, usage)
        val segments = TodayMath.segments(listOf(app("a", "抖音")), usage, total)
        assertEquals(15, total)
        assertEquals(2, segments.size)
        assertEquals("其他", segments.last().name)
        assertEquals(15, segments.sumOf { it.minutes })
    }

    @Test
    fun `summary is used only when there are no counted sessions`() {
        val usage = TodayMath.usageByApp(emptyList())
        val total = TodayMath.totalMinutes(DaySummaryEntity("2026-11-11", 42), usage)
        val segments = TodayMath.segments(listOf(app("a", "抖音")), usage, total)
        assertEquals(42, total)
        assertEquals(42, segments.sumOf { it.minutes })
    }

    @Test
    fun `sessions take precedence over summary to keep center equal to segments`() {
        val usage = TodayMath.usageByApp(listOf(session("a", 12)))
        val total = TodayMath.totalMinutes(DaySummaryEntity("2026-11-11", 99), usage)
        val segments = TodayMath.segments(listOf(app("a", "抖音")), usage, total)
        assertEquals(12, total)
        assertEquals(12, segments.sumOf { it.minutes })
    }

    @Test
    fun `delta text covers less more and no yesterday`() {
        assertEquals("比昨天少 20 分钟", TodayMath.deltaText(10, 30, true))
        assertEquals("比昨天多 20 分钟", TodayMath.deltaText(30, 10, true))
        assertEquals("比昨天少 0 分钟", TodayMath.deltaText(10, 10, true))
        assertEquals("今天刚开始记", TodayMath.deltaText(10, null, false))
        assertEquals("今天刚开始记", TodayMath.deltaText(10, 0, true))
        assertEquals("今天还没有记录", TodayMath.deltaText(0, 30, true))
    }

    @Test
    fun `top app is the most used managed app`() {
        val apps = listOf(app("a", "抖音"), app("b", "小红书"))
        val usage = mapOf("a" to 5, "b" to 20)
        val top = TodayMath.topApp(apps, usage)
        assertEquals("b", top?.packageName)
        assertEquals(20, top?.usedMinutes)
        // 全 0 时仍返回一行，页面不会因 null 崩。
        assertEquals(true, TodayMath.topApp(apps, emptyMap()) != null)
    }

    @Test
    fun `greeting boundary hours`() {
        assertEquals("早上好", TodayMath.greeting(5))
        assertEquals("中午好", TodayMath.greeting(12))
        assertEquals("下午好", TodayMath.greeting(15))
        assertEquals("晚上好", TodayMath.greeting(23))
        assertEquals("晚上好", TodayMath.greeting(3))
    }
}
