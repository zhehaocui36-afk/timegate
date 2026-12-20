package com.timegate.app.ui.nav

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.timegate.app.data.repo.RoomTimeGateRepository
import com.timegate.app.data.repo.TimeGateRepository
import com.timegate.app.domain.time.Clock
import com.timegate.app.domain.time.SystemClock
import com.timegate.app.service.detection.DetectionService
import com.timegate.app.service.timer.GateController
import com.timegate.app.ui.onboarding.OnboardingFlow
import com.timegate.app.ui.onboarding.OnboardingPreferences
import com.timegate.app.ui.settings.ThemeMode
import com.timegate.app.ui.settings.UiPreferences
import com.timegate.app.ui.theme.LocalTimeGateColors
import com.timegate.app.ui.theme.TimeGateTheme

/** 导航壳对外的常量与 Debug 判定（供 S04 的 MainActivity 接线使用）。 */
object TimeGateNav {

    /** 「转去专注」时 S09 可带给 MainActivity 的 extra；见 handoff/S10.md 变更请求。 */
    const val EXTRA_OPEN_FOCUS = "com.timegate.app.EXTRA_OPEN_FOCUS"

    /**
     * `BuildConfig.DEBUG` 的等价判定：Debug APK 的 applicationInfo 带 FLAG_DEBUGGABLE，
     * Release 默认不带。AGP 9 默认不生成 BuildConfig 类，故不引用它，避免跨 ownership
     * 改 Gradle；语义仍是「仅 Debug 可见、Release 无入口」（R-103）。
     * 若 S04 打开 `buildFeatures.buildConfig = true`，可替换为编译期常量。
     */
    fun isDebugBuild(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
}

/**
 * 应用根（S10）。
 *
 * S04 的 `MainActivity.setContent` 只需：
 * ```
 * setContent {
 *     TimeGateRoot(openFocusOnStart = intent.getBooleanExtra(TimeGateNav.EXTRA_OPEN_FOCUS, false))
 * }
 * ```
 * （`MainActivity` / `TimeGateApp` 属 S04，变更请求写在 `docs/handoff/S10.md`，S10 不直接改。）
 *
 * 本函数负责四件事：
 * 1. **应用根主题壳**：[TimeGateTheme] + 根 Box 铺主题背景，深/浅切换只重组颜色、不重建窗口，无白闪；
 * 2. **引导分流**：`OnboardingPreferences.isOnboarded` 为 false 显示 [OnboardingFlow]，
 *    `onFinished` 后 markOnboarded 并切首页四 Tab；
 * 3. **应用入口接线（S09「给 S10」第 1 条）**：引导完成后启动
 *    [GateController.ensureStarted] + `DetectionService.startForegroundService`，
 *    不接则「打开受管应用不会弹闸门、检测不跑」；
 * 4. **玻璃通透度**：通过 `CompositionLocalProvider` 覆盖 `LocalTimeGateColors` 的玻璃 alpha，
 *    不修改 S05 的主题文件。
 *
 * [repository] / [clock] 可注入 Fake 用于预览与测试；[startRuntime] 可在预览里关掉服务启动。
 */
@Composable
fun TimeGateRoot(
    repository: TimeGateRepository? = null,
    clock: Clock = SystemClock(),
    openFocusOnStart: Boolean = false,
    startRuntime: Boolean = true,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val repo = repository ?: remember(appContext) { RoomTimeGateRepository(appContext) }

    var onboarded by remember { mutableStateOf(OnboardingPreferences.isOnboarded(appContext)) }
    var themeMode by remember { mutableStateOf(UiPreferences.theme(appContext)) }
    var glass by remember { mutableStateOf(UiPreferences.glass(appContext)) }
    var haptic by remember { mutableStateOf(UiPreferences.isHaptic(appContext)) }
    var speed by remember { mutableStateOf(UiPreferences.speed(appContext)) }
    val debugBuild = remember(appContext) { TimeGateNav.isDebugBuild(appContext) }

    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.System -> systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    // 引导完成后启动常驻能力。放在导航壳而非 Application，避免用户还没授权就起服务。
    LaunchedEffect(onboarded, startRuntime) {
        if (onboarded && startRuntime) {
            GateController.ensureStarted(appContext)
            runCatching {
                appContext.startForegroundService(
                    Intent(appContext, DetectionService::class.java),
                )
            }.onFailure { throwable ->
                Log.w("TimeGateRoot", "DetectionService start failed", throwable)
            }
        }
    }

    TimeGateTheme(darkTheme = darkTheme) {
        val base = TimeGateTheme.colors
        val (topAlpha, bottomAlpha) = UiPreferences.glassAlphas(glass)
        val adjusted = base.copy(
            glassTop = base.glassTop.copy(alpha = topAlpha),
            glassBottom = base.glassBottom.copy(alpha = bottomAlpha),
        )
        CompositionLocalProvider(LocalTimeGateColors provides adjusted) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(adjusted.background),
            ) {
                if (!onboarded) {
                    OnboardingFlow(
                        onFinished = {
                            OnboardingPreferences.markOnboarded(appContext)
                            onboarded = true
                        },
                        repository = repo,
                    )
                } else {
                    MainShell(
                        repository = repo,
                        clock = clock,
                        themeMode = themeMode,
                        glass = glass,
                        haptic = haptic,
                        speed = speed,
                        debugBuild = debugBuild,
                        openFocusOnStart = openFocusOnStart,
                        onThemeChange = { mode ->
                            UiPreferences.setTheme(appContext, mode)
                            themeMode = mode
                        },
                        onGlassChange = { value ->
                            UiPreferences.setGlass(appContext, value)
                            glass = value
                        },
                        onHapticChange = { enabled ->
                            UiPreferences.setHaptic(appContext, enabled)
                            haptic = enabled
                        },
                        onSpeedChange = { value ->
                            UiPreferences.setSpeed(appContext, value)
                            speed = value
                        },
                        onDataCleared = {
                            UiPreferences.reset(appContext)
                            themeMode = UiPreferences.theme(appContext)
                            glass = UiPreferences.glass(appContext)
                            haptic = UiPreferences.isHaptic(appContext)
                            speed = UiPreferences.speed(appContext)
                            onboarded = false
                        },
                    )
                }
            }
        }
    }
}
