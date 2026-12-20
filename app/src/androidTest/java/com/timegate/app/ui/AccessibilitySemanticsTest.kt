package com.timegate.app.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.timegate.app.data.repo.FakeTimeGateRepository
import com.timegate.app.ui.nav.TimeGateRoot
import com.timegate.app.ui.onboarding.OnboardingPreferences
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * AT-01 · 读屏可达性（R-10 / R-24）。
 *
 * TalkBack 与 Compose 共用同一棵语义树，因此「可点击节点都有可读文本」是读屏能走完流程的
 * 必要条件，可在仪器测试里自动判定；真正的朗读效果仍需人耳复核（记入 docs/QA.md）。
 *
 * 覆盖：引导教程三屏 + 首页四 Tab + 设置页外观区。
 */
@RunWith(AndroidJUnit4::class)
class AccessibilitySemanticsTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * 所有 clickable 节点必须带 Text 或 ContentDescription，否则 TalkBack 只会读「按钮」。
     *
     * @param allowedUnlabeledSliders 允许的「无读屏文本滑块」数量。设置页「玻璃通透度」Slider
     *   当前没有 contentDescription（已知缺口 CR-6，见 docs/QA.md），这里显式计数而不是整条豁免：
     *   只要多出一个无标签滑块，用例就红。
     */
    private fun assertClickablesAreReadable(where: String, allowedUnlabeledControls: Int = 0) {
        val nodes = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("$where 应至少有一个可点击节点", nodes.isNotEmpty())
        val unreadable = nodes.filter { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)
                ?.joinToString("") { it.text }.orEmpty()
            val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)
                ?.joinToString("").orEmpty()
            text.isBlank() && desc.isBlank()
        }
        // 开关 / 滑块这类「纯控件」缺 contentDescription 时 TalkBack 只读「开关」「滑块」，
        // 属已知缺口（CR-6）。这里显式计数：多出一个就红，防止缺口扩大。
        val controls = unreadable.filter {
            it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null ||
                it.config.getOrNull(SemanticsProperties.ToggleableState) != null
        }
        val nonControl = unreadable - controls.toSet()
        assertTrue(
            "$where 有 ${nonControl.size}/${nodes.size} 个可点击节点缺少读屏文本：" +
                nonControl.joinToString { "[${nodeBounds(it)}]" },
            nonControl.isEmpty(),
        )
        assertTrue(
            "$where 无读屏文本的开关/滑块为 ${controls.size} 个（上限 $allowedUnlabeledControls）：" +
                controls.joinToString { "[${nodeBounds(it)}]" },
            controls.size <= allowedUnlabeledControls,
        )
    }

    private fun nodeBounds(node: androidx.compose.ui.semantics.SemanticsNode): String =
        "${node.boundsInRoot.left.toInt()},${node.boundsInRoot.top.toInt()}" +
            " ${node.boundsInRoot.width.toInt()}x${node.boundsInRoot.height.toInt()}"

    @Before
    fun resetOnboarding() {
        OnboardingPreferences.reset(context)
    }

    @Test
    fun 引导三屏与权限页的可点击元素都可读() {
        rule.setContent {
            TimeGateRoot(repository = FakeTimeGateRepository(), startRuntime = false)
        }

        assertClickablesAreReadable("教程第 1 屏")
        rule.onNodeWithText("下一步").performClick()

        assertClickablesAreReadable("教程第 2 屏")
        rule.onNodeWithText("下一步").performClick()

        assertClickablesAreReadable("教程第 3 屏")
        rule.onNodeWithText("下一步").performClick()

        rule.onNodeWithText("需要这些能力").assertExists()
        assertClickablesAreReadable("权限页")
    }

    @Test
    fun 首页四Tab与设置页的可点击元素都可读() {
        OnboardingPreferences.markOnboarded(context)
        rule.setContent {
            TimeGateRoot(repository = FakeTimeGateRepository(), startRuntime = false)
        }

        assertClickablesAreReadable("今日页")
        rule.onNodeWithText("应用").performClick()
        assertClickablesAreReadable("应用页")
        rule.onNodeWithText("统计").performClick()
        assertClickablesAreReadable("统计页")
        rule.onNodeWithText("我的").performClick()
        // T-08 / T-09 已落地（Switch / Slider 都有了读屏文本），上限收紧到 0：一个都不许缺。
        assertClickablesAreReadable("设置页", allowedUnlabeledControls = 0)
    }
}
