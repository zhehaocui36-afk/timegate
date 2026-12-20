package com.timegate.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.timegate.app.data.repo.FakeTimeGateRepository
import com.timegate.app.ui.nav.TimeGateRoot
import com.timegate.app.ui.onboarding.OnboardingPreferences
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * IT-02 · 引导三步流程（R-10 / R-13）。
 *
 * 判据：三步依次展示；未完成不进首页；取消最后勾选不生效（最后一条由 IT-08 覆盖，
 * 这里只判「未完成引导时看不到首页四 Tab」）。
 */
@RunWith(AndroidJUnit4::class)
class OnboardingInstrumentedTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun resetOnboarding() {
        OnboardingPreferences.reset(context)
    }

    @Test
    fun 教程三屏依次展示且未完成不进首页() {
        rule.setContent {
            TimeGateRoot(repository = FakeTimeGateRepository(), startRuntime = false)
        }

        // 第 1 屏：不可跳过、无首页 Tab
        rule.onNodeWithText("打开之前，先想一下。").assertIsDisplayed()
        rule.onNodeWithText("下一步").assertIsDisplayed()
        rule.onNodeWithText("今日已用").assertDoesNotExist()

        // 第 2 屏
        rule.onNodeWithText("下一步").performClick()
        rule.onNodeWithText("只做觉察，不做监督。").assertIsDisplayed()
        rule.onNodeWithText("今日已用").assertDoesNotExist()

        // 第 3 屏
        rule.onNodeWithText("下一步").performClick()
        rule.onNodeWithText("接下来，请你授权。").assertIsDisplayed()
        rule.onNodeWithText("今日已用").assertDoesNotExist()

        // 第 3 屏之后进入权限页（仍在引导内，不进首页）
        rule.onNodeWithText("下一步").performClick()
        rule.onNodeWithText("需要这些能力").assertExists()
        rule.onNodeWithText("今日已用").assertDoesNotExist()
    }
}
