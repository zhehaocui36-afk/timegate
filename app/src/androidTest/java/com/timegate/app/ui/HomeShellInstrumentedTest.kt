package com.timegate.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.timegate.app.data.local.FocusSessionEntity
import com.timegate.app.data.repo.FakeTimeGateRepository
import com.timegate.app.ui.focus.FocusMath
import com.timegate.app.ui.nav.TimeGateNav
import com.timegate.app.ui.nav.TimeGateRoot
import com.timegate.app.ui.onboarding.OnboardingPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * IT-09 / IT-10 / IT-11 / IT-07 · 首页四 Tab 的仪器用例（R-63 / R-90 / R-91 / R-101 / R-102 / R-103）。
 *
 * 全部通过 [TimeGateRoot] 注入 [FakeTimeGateRepository] + `startRuntime = false`，
 * 不碰真实 Room、不起前台服务，避免仪器测试在同一台真机上互相污染。
 */
@RunWith(AndroidJUnit4::class)
class HomeShellInstrumentedTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repo = FakeTimeGateRepository()

    @Before
    fun markOnboarded() {
        OnboardingPreferences.markOnboarded(context)
    }

    // ---- IT-09：空数据不崩（R-101 / R-102）----

    @Test
    fun 空数据首页与统计页正常渲染() {
        rule.setContent {
            TimeGateRoot(repository = repo, startRuntime = false)
        }

        rule.onNodeWithText("今日已用").assertIsDisplayed()
        rule.onNodeWithText("今天还没有记录").assertIsDisplayed()
        // 359dp 宽的真机上首页内容超出首屏，主 CTA 需要滚动才可见（可滚动即不算截断）
        rule.onNodeWithText("开始 25 分钟专注").performScrollTo().assertIsDisplayed()

        rule.onNodeWithText("统计").performClick()
        rule.onNodeWithText("最近 7 天").assertExists()
    }

    // ---- IT-11：首页进入专注，初始 25 分钟（R-90）----

    @Test
    fun 首页开始二十五分钟专注() {
        rule.setContent {
            TimeGateRoot(repository = repo, startRuntime = false)
        }

        // T-10：T-04（MainShell 导航占位结构）落地后，这里恢复**坐标点击**——
        // 目的是真正验证「首屏主 CTA 可点」，而不是用语义动作绕过遮挡（CR-7 回归）。
        rule.onNodeWithText("开始 25 分钟专注").performScrollTo()
        rule.onNodeWithText("开始 25 分钟专注").assertIsDisplayed()
        rule.onNodeWithText("开始 25 分钟专注").performClick()
        rule.waitForIdle()
        // 先确认落库（把失败点从「UI 没重组」区分成「插入没发生」）
        val inserted = runBlocking { repo.observeFocusSessions().first() }
        assertEquals("点击后应插入 1 条 25 分钟会话", 1, inserted.size)
        assertEquals(25, inserted.first().plannedMinutes)
        // 插入 focus_session 是 suspend 调用，StateFlow 回推要等一帧，不能只靠 waitForIdle
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText("专注 · 25 分钟").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("专注 · 25 分钟").assertIsDisplayed()
        rule.onNodeWithText("放弃专注").assertIsDisplayed()
    }

    // ---- IT-07：转去专注 10 分钟（R-63 / R-91）----

    @Test
    fun 到时页转来的十分钟专注可续接() {
        // S09 的 GateFlow 在 Timeout 页「转去专注」时已插入一条 10 分钟会话；
        // 这里模拟「已插入 + MainActivity 带 EXTRA_OPEN_FOCUS 启动」的等价状态。
        val now = System.currentTimeMillis()
        runBlocking {
            repo.insertFocusSession(
                FocusSessionEntity(
                    dayKey = com.timegate.app.domain.time.DayKey.today(nowMillis = now),
                    startedAt = now,
                    endedAt = null,
                    plannedMinutes = FocusMath.SHORT_MINUTES,
                    completed = false,
                ),
            )
        }

        rule.setContent {
            TimeGateRoot(
                repository = repo,
                openFocusOnStart = true,
                startRuntime = false,
            )
        }

        rule.onNodeWithText("专注 · 10 分钟").assertIsDisplayed()
        rule.onNodeWithText("从「时间到」页转来，先给自己 10 分钟。").assertIsDisplayed()

        // 只读续接：不得再插入第二条
        val sessions = runBlocking { repo.observeFocusSessions().first() }
        assertEquals("续接不得重复插入 focus_session", 1, sessions.size)
    }

    // ---- IT-10：主题切换（R-103）----

    @Test
    fun 设置页主题三档切换不崩() {
        rule.setContent {
            TimeGateRoot(repository = repo, startRuntime = false)
        }

        rule.onNodeWithText("我的").performClick()
        rule.onNodeWithText("主题").assertIsDisplayed()

        rule.onNodeWithText("深色").performClick()
        rule.onNodeWithText("主题").assertIsDisplayed()

        rule.onNodeWithText("浅色").performClick()
        rule.onNodeWithText("主题").assertIsDisplayed()

        rule.onNodeWithText("系统").performClick()
        rule.onNodeWithText("主题").assertIsDisplayed()

        // 切档后导航仍可用（无白屏 / 无崩溃）
        rule.onNodeWithText("今日").performClick()
        rule.onNodeWithText("今日已用").assertIsDisplayed()
    }
}
