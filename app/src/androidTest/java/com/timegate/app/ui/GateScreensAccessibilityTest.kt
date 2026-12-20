package com.timegate.app.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.timegate.app.domain.gate.GateAlternative
import com.timegate.app.ui.gate.AlternativeQuestion
import com.timegate.app.ui.gate.DurationQuestion
import com.timegate.app.ui.gate.IntentQuestion
import com.timegate.app.ui.theme.TimeGateTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * AT-01 · 闸门三问的读屏可达性（R-41 / R-42 / R-43 / R-24）。
 *
 * 闸门是透明 Activity（exported=false），仪器测试无法用 `adb am start` 拉起（见 handoff/S11.md 已知坑），
 * 因此直接对三个问题页做 Compose 语义审计：每个可点击节点都必须带 Text / EditableText /
 * ContentDescription，TalkBack 才有东西可读、才能走完三问。
 */
@RunWith(AndroidJUnit4::class)
class GateScreensAccessibilityTest {

    @get:Rule
    val rule = createComposeRule()

    private fun assertClickablesAreReadable(where: String) {
        val root = rule.onRoot().fetchSemanticsNode().size
        val all = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        // 排除铺满全屏的遮罩层（TgSheet 的「点空白处关闭」），它不是用户语义上的控件
        val nodes = all.filterNot { node ->
            node.size.width >= root.width * 9 / 10 && node.size.height >= root.height * 9 / 10
        }
        assertTrue("$where 应至少有一个可点击节点", nodes.isNotEmpty())
        val unreadable = nodes.filter { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)
                ?.joinToString("") { it.text }.orEmpty()
            val editable = node.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
            val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)
                ?.joinToString("").orEmpty()
            text.isBlank() && editable.isBlank() && desc.isBlank()
        }
        assertTrue(
            "$where 有 ${unreadable.size}/${nodes.size} 个可点击节点缺少读屏文本：" +
                unreadable.joinToString { node ->
                    "[${node.boundsInRoot.left.toInt()},${node.boundsInRoot.top.toInt()} " +
                        "${node.boundsInRoot.width.toInt()}x${node.boundsInRoot.height.toInt()}]"
                },
            unreadable.isEmpty(),
        )
    }

    @Test
    fun 第1问时长可选可退出() {
        rule.setContent {
            TimeGateTheme(darkTheme = false) {
                DurationQuestion(packageName = "com.tencent.mm", onContinue = {}, onExit = {})
            }
        }
        assertClickablesAreReadable("闸门第 1 问")
    }

    @Test
    fun 第2问意图可输入可退出() {
        rule.setContent {
            TimeGateTheme(darkTheme = false) {
                IntentQuestion(onContinue = {}, onExit = {})
            }
        }
        assertClickablesAreReadable("闸门第 2 问")
    }

    @Test
    fun 第3问替代三选可读() {
        rule.setContent {
            TimeGateTheme(darkTheme = false) {
                AlternativeQuestion(onChoose = { _: GateAlternative, _: String? -> }, onExit = {})
            }
        }
        assertClickablesAreReadable("闸门第 3 问")
    }
}
