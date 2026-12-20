package com.timegate.app.usage

import com.timegate.app.domain.time.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

/**
 * ForegroundDetector 去重 / 过滤 / 失败降级（R-32 / R-33 / R-34）。
 *
 * 全程用假时钟 + 直接喂包名，不依赖 Android、不依赖协程、不依赖真机。
 */
class ForegroundDetectorTest {

    private class MutableClock(var now: Long) : Clock {
        override fun nowMillis(): Long = now
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
    }

    private val self = "com.timegate.app"
    private val launcher = setOf("com.coloros.launcher")
    private val managed = setOf("com.douyin", "com.xiaohongshu")

    private fun detector(
        clock: MutableClock,
        dedupWindowMillis: Long = ForegroundDetector.DEFAULT_DEDUP_WINDOW_MILLIS,
    ) = ForegroundDetector(
        clock = clock,
        selfPackage = self,
        launcherPackages = launcher,
        isManaged = { it in managed },
        dedupWindowMillis = dedupWindowMillis,
    )

    // ---- R-32 去重 ----

    @Test
    fun `连续同一受管应用只触发一次`() {
        val clock = MutableClock(1_000L)
        val d = detector(clock)

        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)

        clock.now = 1_500L
        assertNull(d.onForeground("com.douyin", DetectionSource.USAGE_STATS))
        clock.now = 2_000L
        assertNull(d.onForeground("com.douyin", DetectionSource.USAGE_STATS))
    }

    @Test
    fun `切到其他应用再切回会重新触发`() {
        val clock = MutableClock(1_000L)
        val d = detector(clock)
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)

        clock.now = 3_000L
        // 切到未受管应用（浏览器）
        assertNull(d.onForeground("com.android.browser", DetectionSource.USAGE_STATS))
        // 再切回受管应用 → 重新触发（无视去重窗口）
        clock.now = 4_000L
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)
    }

    @Test
    fun `去重窗口超时后重新触发`() {
        val clock = MutableClock(0L)
        val d = detector(clock)
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)

        // 刚好到窗口边界，且无切换 → 重新触发（重新计窗口）
        clock.now = ForegroundDetector.DEFAULT_DEDUP_WINDOW_MILLIS
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)
    }

    // ---- 切后台再回前台 / 息屏亮屏 ----

    @Test
    fun `切到桌面再回前台重新触发`() {
        val clock = MutableClock(1_000L)
        val d = detector(clock)
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)

        clock.now = 2_000L
        assertNull(d.onForeground("com.coloros.launcher", DetectionSource.USAGE_STATS))
        clock.now = 3_000L
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)
    }

    @Test
    fun `息屏再亮屏不重复触发`() {
        val clock = MutableClock(1_000L)
        val d = detector(clock)
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)

        // 息屏：拿不到包名（null）
        clock.now = 2_000L
        assertNull(d.onForeground(null, DetectionSource.USAGE_STATS))
        // 亮屏：仍是同一应用、窗口未超 → 不重复触发
        clock.now = 3_000L
        assertNull(d.onForeground("com.douyin", DetectionSource.USAGE_STATS))
    }

    @Test
    fun `息屏超过去重窗口后亮屏重新触发`() {
        val clock = MutableClock(1_000L)
        val d = detector(clock)
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)

        clock.now = 1_000L + ForegroundDetector.DEFAULT_DEDUP_WINDOW_MILLIS + 1L
        assertNull(d.onForeground(null, DetectionSource.USAGE_STATS))
        // 窗口已超 → 亮屏同一应用重新触发
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)
    }

    // ---- R-34 忽略自身与桌面 ----

    @Test
    fun `忽略自身包名`() {
        val clock = MutableClock(0L)
        val d = detector(clock)
        assertNull(d.onForeground(self, DetectionSource.USAGE_STATS))
    }

    @Test
    fun `忽略系统桌面包名`() {
        val clock = MutableClock(0L)
        val d = detector(clock)
        assertNull(d.onForeground("com.coloros.launcher", DetectionSource.USAGE_STATS))
    }

    @Test
    fun `桌面不触发但会中断去重`() {
        val clock = MutableClock(1_000L)
        val d = detector(clock)
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)

        clock.now = 2_000L
        assertNull(d.onForeground("com.coloros.launcher", DetectionSource.USAGE_STATS))
        // 桌面切回同一应用 → 重新触发
        clock.now = 3_000L
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)
    }

    // ---- R-33 失败不阻塞 ----

    @Test
    fun `前台包名为空不崩溃不触发`() {
        val clock = MutableClock(0L)
        val d = detector(clock)
        assertNull(d.onForeground(null, DetectionSource.USAGE_STATS))
        assertNull(d.onForeground("", DetectionSource.USAGE_STATS))
        assertNull(d.onForeground("   ", DetectionSource.USAGE_STATS))
        // 失败后仍能正常检测
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)
    }

    @Test
    fun `未受管应用不触发`() {
        val clock = MutableClock(0L)
        val d = detector(clock)
        assertNull(d.onForeground("com.android.browser", DetectionSource.USAGE_STATS))
        assertNull(d.onForeground("com.tencent.mm", DetectionSource.USAGE_STATS))
    }

    // ---- 多源汇入去重 ----

    @Test
    fun `无障碍与使用统计共享去重`() {
        val clock = MutableClock(1_000L)
        val d = detector(clock)
        // 无障碍先命中（提前）
        val viaAcc = d.onForeground("com.douyin", DetectionSource.ACCESSIBILITY)
        assertEquals(DetectionSource.ACCESSIBILITY, viaAcc?.source)
        // 使用统计随后轮询同一包名 → 被去重
        clock.now = 1_200L
        assertNull(d.onForeground("com.douyin", DetectionSource.USAGE_STATS))
    }

    @Test
    fun `reset 后重新触发`() {
        val clock = MutableClock(1_000L)
        val d = detector(clock)
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)

        d.reset()
        clock.now = 2_000L
        assertEquals("com.douyin", d.onForeground("com.douyin", DetectionSource.USAGE_STATS)?.packageName)
    }
}
