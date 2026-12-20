package com.timegate.app.ui.apps

import com.timegate.app.data.local.AppPolicyEntity
import com.timegate.app.data.local.UsageSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 受管应用页纯计算（R-100 / R-13）：改名、上限、移除最后一个、空数据。 */
class AppsMathTest {

    private fun app(pkg: String = "a", name: String = "抖音", quota: Int = 60) =
        AppPolicyEntity(pkg, name, name.take(1), quota, true)

    private fun session(pkg: String, minutes: Int?, id: Long = 1L) =
        UsageSessionEntity(id, pkg, "2026-11-11", 0L, null, 60_000L, 5, minutes)

    @Test
    fun `normalizeName keeps fallback for blank and truncates long names`() {
        assertEquals("抖音", AppsMath.normalizeName("", "抖音"))
        assertEquals("抖音", AppsMath.normalizeName("   ", "抖音"))
        assertEquals("抖", AppsMath.normalizeName("  抖  ", "抖音"))
        assertEquals(AppsMath.MAX_NAME_LENGTH, AppsMath.normalizeName("一二三四五六七八九十", "抖音").length)
    }

    @Test
    fun `progress never divides by zero and is clamped`() {
        assertEquals(0.5f, AppsMath.progress(30, 60), 0.0001f)
        assertEquals(0f, AppsMath.progress(0, 0), 0.0001f)
        assertEquals(0f, AppsMath.progress(10, -5), 0.0001f)
        assertEquals(1f, AppsMath.progress(100, 60), 0.0001f)
    }

    @Test
    fun `last managed app cannot be removed`() {
        assertFalse(AppsMath.canRemove(0))
        assertFalse(AppsMath.canRemove(1))
        assertTrue(AppsMath.canRemove(2))
    }

    @Test
    fun `usageMinutes sums actual minutes and ignores unfinished sessions`() {
        val sessions = listOf(session("a", 10, 1), session("a", 5, 2), session("a", null, 3), session("b", 99, 4))
        assertEquals(15, AppsMath.usageMinutes(sessions, "a"))
        assertEquals(0, AppsMath.usageMinutes(emptyList(), "a"))
    }

    @Test
    fun `newApp builds a managed row with clamped quota`() {
        val created = AppsMath.newApp("com.demo", "小红书", 200)
        assertEquals("com.demo", created.packageName)
        assertEquals("小红书", created.displayName)
        assertEquals("小", created.shortLabel)
        assertEquals(AppsMath.MAX_QUOTA_MINUTES, created.quotaMinutes)
        assertTrue(created.managed)
        assertEquals(AppsMath.MIN_QUOTA_MINUTES, AppsMath.newApp("p", "空", 0).quotaMinutes)
    }

    @Test
    fun `rename and quota copies keep other fields`() {
        val original = app()
        val renamed = AppsMath.renamed(original, "新名字")
        assertEquals("新名字", renamed.displayName)
        assertEquals(original.packageName, renamed.packageName)
        assertEquals(original.quotaMinutes, renamed.quotaMinutes)

        val changed = AppsMath.withQuota(original, 30)
        assertEquals(30, changed.quotaMinutes)
        assertEquals(original.displayName, changed.displayName)
        assertEquals(AppsMath.MAX_QUOTA_MINUTES, AppsMath.withQuota(original, 999).quotaMinutes)
    }
}
