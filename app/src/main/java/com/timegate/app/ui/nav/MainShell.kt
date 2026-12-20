package com.timegate.app.ui.nav

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.timegate.app.data.local.FocusSessionEntity
import com.timegate.app.data.repo.TimeGateRepository
import com.timegate.app.domain.time.Clock
import com.timegate.app.domain.time.DayKey
import com.timegate.app.ui.apps.AppsScreen
import com.timegate.app.ui.components.TgTabBar
import com.timegate.app.ui.components.TgTabIcon
import com.timegate.app.ui.components.TgTabItem
import com.timegate.app.ui.focus.FocusMath
import com.timegate.app.ui.focus.FocusScreen
import com.timegate.app.ui.onboarding.OnboardingPreferences
import com.timegate.app.ui.settings.SettingsScreen
import com.timegate.app.ui.settings.ThemeMode
import com.timegate.app.ui.stats.StatsScreen
import com.timegate.app.ui.today.TodayScreen
import kotlinx.coroutines.launch

private val TABS = listOf(
    TgTabItem("今日", TgTabIcon.Today),
    TgTabItem("应用", TgTabIcon.Apps),
    TgTabItem("统计", TgTabIcon.Stats),
    TgTabItem("我的", TgTabIcon.Me),
)

/**
 * 四 Tab 外壳（S10，R-100~R-103 / R-110）。
 *
 * - 悬浮胶囊导航用 [TgTabBar]（玻璃外观不变），四个页面全部 Compose，无 WebView；
 *   **T-04 / CR-7**：胶囊是 `Column` 的**占位**兄弟节点，不再是 `align(BottomCenter)` 浮层，
 *   内容视口由 `Box(Modifier.weight(1f))` 收口，因此主 CTA 不可能与胶囊相交；
 *   200% 字号下胶囊变高时视口自动变矮（T-05 / CR-2 根因）。
 * - 专注页是**覆盖层**（不占 Tab）：观察 `observeFocusSessions()`，
 *   发现仍在进行的 10 分钟短专注（S09 从「时间到」页插入）或 25 分钟专注即全屏显示；
 *   S10 **不重复插入** S09 已写入的短专注会话；
 * - 专注期间不停检测服务、不改 app_policy，打开受管应用仍走闸门（R-90）。
 */
@Composable
fun MainShell(
    repository: TimeGateRepository,
    clock: Clock,
    themeMode: ThemeMode,
    glass: Int,
    haptic: Boolean,
    speed: Int,
    debugBuild: Boolean,
    openFocusOnStart: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
    onGlassChange: (Int) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onSpeedChange: (Int) -> Unit,
    onDataCleared: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    var tabIndex by remember { mutableStateOf(0) }

    val focusSessions: List<FocusSessionEntity> by repository.observeFocusSessions()
        .collectAsState(initial = emptyList())
    val activeFocus = FocusMath.resumableSession(focusSessions, clock.nowMillis())

    val openApp: (String) -> Unit = { packageName ->
        // 打开受管应用会由 DetectionService → GateController 触发闸门；拿不到启动 Intent 时静默忽略。
        runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        }
    }

    val startStandardFocus: () -> Unit = {
        if (activeFocus == null) {
            scope.launch {
                val now = clock.nowMillis()
                repository.insertFocusSession(
                    FocusMath.start(
                        dayKey = DayKey.of(now, clock.zone()),
                        nowMillis = now,
                        minutes = FocusMath.STANDARD_MINUTES,
                    ),
                )
            }
        }
    }

    val finishFocus: (Boolean) -> Unit = { completed ->
        val session = activeFocus
        if (session != null) {
            scope.launch {
                repository.updateFocusSession(
                    FocusMath.finish(session, clock.nowMillis(), completed),
                )
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (activeFocus != null) {
            FocusScreen(
                session = activeFocus,
                clock = clock,
                speed = speed,
                hapticEnabled = haptic,
                fromTimeout = openFocusOnStart &&
                    activeFocus.plannedMinutes == FocusMath.SHORT_MINUTES,
                onFinish = finishFocus,
            )
        } else {
            // T-04：导航占位，不与内容重叠。weight(1f) 的内容 Box 天然在胶囊上方结束；
            // 专注页仍是覆盖整个屏幕的全屏层（不显示 TabBar），见上面的 if 分支。
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    when (tabIndex) {
                        0 -> TodayScreen(
                            repository = repository,
                            clock = clock,
                            canStartFocus = true,
                            onStartFocus = startStandardFocus,
                            onPickApp = { tabIndex = 1 },
                            onOpenApp = openApp,
                        )

                        1 -> AppsScreen(
                            repository = repository,
                            clock = clock,
                            onOpenApp = openApp,
                        )

                        2 -> StatsScreen(
                            repository = repository,
                            clock = clock,
                        )

                        else -> SettingsScreen(
                            themeMode = themeMode,
                            glass = glass,
                            haptic = haptic,
                            speed = speed,
                            debugBuild = debugBuild,
                            onThemeChange = onThemeChange,
                            onGlassChange = onGlassChange,
                            onHapticChange = onHapticChange,
                            onSpeedChange = onSpeedChange,
                            onClearData = {
                                scope.launch {
                                    repository.clearAll()
                                    OnboardingPreferences.reset(appContext)
                                    onDataCleared()
                                }
                            },
                        )
                    }
                }

                TgTabBar(
                    items = TABS,
                    selectedIndex = tabIndex,
                    onSelect = { tabIndex = it },
                )
            }
        }
    }
}
