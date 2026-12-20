package com.timegate.app.ui.onboarding

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.timegate.app.data.repo.RoomTimeGateRepository
import com.timegate.app.data.repo.TimeGateRepository
import com.timegate.app.ui.theme.TimeGateTheme

/**
 * 首次引导流程（S07，R-10）：教程 3 屏 → 权限 → 选受管应用，不可跳过、不可换序。
 *
 * S10 接导航时按 `OnboardingPreferences.isOnboarded(context)` 决定展示本流程还是首页；
 * 完成后回调 [onFinished]。
 *
 * @param repository 数据仓库，默认用 [RoomTimeGateRepository]；预览 / 测试可注入 Fake。
 */
enum class OnboardingStep { Tutorial1, Tutorial2, Tutorial3, Permissions, SelectApps }

@Composable
fun OnboardingFlow(
    onFinished: () -> Unit,
    repository: TimeGateRepository? = null,
) {
    val context = LocalContext.current
    val repo = repository ?: remember(context) {
        RoomTimeGateRepository(context.applicationContext)
    }
    var step by remember { mutableStateOf(OnboardingStep.Tutorial1) }

    TimeGateTheme(darkTheme = isSystemInDarkTheme()) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (step) {
                OnboardingStep.Tutorial1,
                OnboardingStep.Tutorial2,
                OnboardingStep.Tutorial3 -> {
                    val idx = step.ordinal
                    TutorialScreen(
                        page = TutorialPages[idx],
                        index = idx,
                        onNext = { step = OnboardingStep.entries[idx + 1] },
                    )
                }
                OnboardingStep.Permissions -> PermissionScreen(
                    onContinue = { step = OnboardingStep.SelectApps },
                )
                OnboardingStep.SelectApps -> SelectAppsScreen(
                    repository = repo,
                    onFinish = onFinished,
                )
            }
        }
    }
}
