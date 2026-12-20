package com.timegate.app.domain.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * UT：系统时钟适配（R-52 / R-54 的时间戳来源）。
 *
 * [SystemClock] 是唯一直接读系统时间的实现；其余逻辑一律经 [Clock] 接口注入，
 * 保证「计时只存时间戳、剩余现算」在测试里完全可复现。
 */
class SystemClockTest {

    private val clock = SystemClock()

    @Test
    fun `nowMillis 落在系统时钟区间内`() {
        val before = System.currentTimeMillis()
        val now = clock.nowMillis()
        val after = System.currentTimeMillis()
        assertTrue("nowMillis 应取自系统时钟", now in before..after)
    }

    @Test
    fun `zone 为系统默认时区`() {
        assertEquals(ZoneId.systemDefault(), clock.zone())
    }
}
