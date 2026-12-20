package com.timegate.app.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AccessibilitySource 只透传窗口切换包名、不读屏（R-24 / R-31）。
 */
class AccessibilitySourceTest {

    @Test
    fun `透传窗口切换包名`() {
        val reported = mutableListOf<Pair<String?, DetectionSource>>()
        val source = AccessibilitySource { pkg, src -> reported += pkg to src }

        source.onWindowStateChanged("com.douyin")

        assertEquals(listOf("com.douyin" to DetectionSource.ACCESSIBILITY), reported)
    }

    @Test
    fun `空包名不报告`() {
        val reported = mutableListOf<Pair<String?, DetectionSource>>()
        val source = AccessibilitySource { pkg, src -> reported += pkg to src }

        source.onWindowStateChanged(null)
        source.onWindowStateChanged("")
        source.onWindowStateChanged("   ")

        assertTrue(reported.isEmpty())
    }
}
