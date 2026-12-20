package com.timegate.app.permission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 权限归约器单测（S07，R-12）。
 *
 * 覆盖四态：
 * 1. 全绿 —— 可继续，无缺失；
 * 2. 缺一项必需 —— 禁止继续，缺失项被列出；
 * 3. 缺一项可选 —— 允许继续，缺失的可选项被列出（用于展示后果说明）；
 * 4. 从设置返回 —— onResume 回读新状态后归约结果翻转（验证纯函数无隐藏缓存）。
 */
class PermissionReducerTest {

    private val allGranted: Map<PermissionId, PermissionState> =
        PermissionId.entries.associateWith { PermissionState.GRANTED }

    @Test
    fun `全绿 - 可继续且无任何缺失`() {
        val state = PermissionReducer.reduce(allGranted)

        assertTrue(state.canContinue)
        assertTrue(state.requiredMissing.isEmpty())
        assertTrue(state.optionalDenied.isEmpty())
    }

    @Test
    fun `缺一项必需 - 禁止继续`() {
        val status = allGranted + (PermissionId.PACKAGE_USAGE_STATS to PermissionState.DENIED)
        val state = PermissionReducer.reduce(status)

        assertFalse(state.canContinue)
        assertEquals(listOf(PermissionId.PACKAGE_USAGE_STATS), state.requiredMissing)
        assertTrue(state.optionalDenied.isEmpty())
    }

    @Test
    fun `缺一项可选 - 允许继续并列出该可选后果`() {
        val status =
            allGranted + (PermissionId.BIND_ACCESSIBILITY_SERVICE to PermissionState.DENIED)
        val state = PermissionReducer.reduce(status)

        assertTrue(state.canContinue)
        assertTrue(state.requiredMissing.isEmpty())
        assertEquals(listOf(PermissionId.BIND_ACCESSIBILITY_SERVICE), state.optionalDenied)
    }

    @Test
    fun `从设置返回 - 回读新状态后结果翻转`() {
        // 返回前：缺「悬浮窗」这一必需项 → 不可继续
        val before = allGranted + (PermissionId.SYSTEM_ALERT_WINDOW to PermissionState.DENIED)
        assertFalse(PermissionReducer.reduce(before).canContinue)

        // onResume 回读真实状态（用户在系统页授予后返回）→ 全绿
        val after = PermissionReducer.reduce(allGranted)

        assertTrue(after.canContinue)
        assertTrue(after.requiredMissing.isEmpty())
    }

    @Test
    fun `多项缺失 - 必需与可选分开归集`() {
        val status = allGranted +
            (PermissionId.POST_NOTIFICATIONS to PermissionState.DENIED) +
            (PermissionId.RECEIVE_BOOT_COMPLETED to PermissionState.DENIED) +
            (PermissionId.BIND_ACCESSIBILITY_SERVICE to PermissionState.DENIED)
        val state = PermissionReducer.reduce(status)

        assertFalse(state.canContinue)
        assertEquals(listOf(PermissionId.POST_NOTIFICATIONS), state.requiredMissing)
        assertEquals(
            listOf(
                PermissionId.RECEIVE_BOOT_COMPLETED,
                PermissionId.BIND_ACCESSIBILITY_SERVICE,
            ),
            state.optionalDenied,
        )
    }
}
