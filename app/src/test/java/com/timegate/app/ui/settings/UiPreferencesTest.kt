package com.timegate.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 设置页纯计算：玻璃通透度映射与 Debug 加速档位（R-103）。 */
class UiPreferencesTest {

    @Test
    fun `glass alphas are ordered from solid to transparent`() {
        val solid = UiPreferences.glassAlphas(0)
        val medium = UiPreferences.glassAlphas(UiPreferences.DEFAULT_GLASS)
        val clear = UiPreferences.glassAlphas(100)
        assertTrue(solid.first > medium.first)
        assertTrue(medium.first > clear.first)
        assertTrue(solid.second > medium.second)
        assertTrue(medium.second > clear.second)
        assertTrue(solid.first in 0f..1f)
        assertTrue(clear.second in 0f..1f)
    }

    @Test
    fun `glass alphas clamp out of range values`() {
        assertEquals(UiPreferences.glassAlphas(0), UiPreferences.glassAlphas(-30))
        assertEquals(UiPreferences.glassAlphas(100), UiPreferences.glassAlphas(500))
    }

    @Test
    fun `speed options are debug demonstration only`() {
        assertEquals(listOf(1, 10, 60), UiPreferences.SPEED_OPTIONS)
        assertEquals(1, UiPreferences.DEFAULT_SPEED)
        assertTrue(UiPreferences.DEFAULT_SPEED in UiPreferences.SPEED_OPTIONS)
    }
}
