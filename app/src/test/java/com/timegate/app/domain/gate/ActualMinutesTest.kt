package com.timegate.app.domain.gate

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * UT：提前结束的计费分钟（R-53）。
 *
 * 向上取整、最少 1 分钟：30 秒 → 1 分钟；3 分 10 秒 → 4 分钟；瞬时 → 1 分钟。
 */
class ActualMinutesTest {

    @Test
    fun `瞬时结束记 1 分钟`() {
        assertEquals(1, ActualMinutes.of(0L))
        assertEquals(1, ActualMinutes.of(1L))
        assertEquals(1, ActualMinutes.of(-5_000L)) // 时钟回拨也不为 0
    }

    @Test
    fun `30 秒记 1 分钟`() {
        assertEquals(1, ActualMinutes.of(30_000L))
    }

    @Test
    fun `59 秒仍记 1 分钟`() {
        assertEquals(1, ActualMinutes.of(59_999L))
    }

    @Test
    fun `恰好 1 分钟记 1 分钟`() {
        assertEquals(1, ActualMinutes.of(60_000L))
    }

    @Test
    fun `1 分 1 秒记 2 分钟`() {
        assertEquals(2, ActualMinutes.of(60_001L))
    }

    @Test
    fun `3 分 10 秒记 4 分钟`() {
        assertEquals(4, ActualMinutes.of(190_000L))
    }

    @Test
    fun `3 分整记 3 分钟`() {
        assertEquals(3, ActualMinutes.of(180_000L))
    }
}
