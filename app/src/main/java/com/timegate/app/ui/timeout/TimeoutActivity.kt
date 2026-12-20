package com.timegate.app.ui.timeout

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import com.timegate.app.domain.gate.GateEvent
import com.timegate.app.permission.PermissionChecker
import com.timegate.app.permission.PermissionId
import com.timegate.app.permission.PermissionState
import com.timegate.app.service.timer.AccessibilityBridge
import com.timegate.app.service.timer.GateController
import com.timegate.app.service.timer.TimerService
import com.timegate.app.ui.theme.TimeGateTheme

/**
 * 全屏「时间到」页（R-60）。
 *
 * 三个出口（R-61 / R-62 / R-63）：
 * - 退出：读 [PermissionChecker] 的 BIND_ACCESSIBILITY_SERVICE，GRANTED →
 *   [AccessibilityBridge.goHome] 回桌面；DENIED 或 goHome 失败 → 只撤遮挡、不假装成功（R-22）；
 * - 再继续：派发 ContinueAgain，由 GateController 回到时长弹窗；
 * - 转去专注：派发 StartFocus（GateFlow 已插 10 分钟 focus_session），并拉起 MainActivity
 *   （EXTRA_OPEN_FOCUS）立刻进入 10 分钟专注页（R-63）。
 */
class TimeoutActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GateController.ensureStarted(this)

        val packageName = intent.getStringExtra(TimerService.EXTRA_PACKAGE).orEmpty()
        val durationMinutes = intent.getIntExtra(TimerService.EXTRA_PLANNED_MINUTES, 0)
        val intentText = intent.getStringExtra(TimerService.EXTRA_INTENT_TEXT)
        val alternativeText = intent.getStringExtra(TimerService.EXTRA_ALTERNATIVE_TEXT)

        setContent {
            TimeGateTheme(darkTheme = isSystemInDarkTheme()) {
                TimeoutScreen(
                    packageName = packageName,
                    durationMinutes = durationMinutes,
                    intentText = intentText,
                    alternativeText = alternativeText,
                    onExit = ::exitToHomeOrRemoveOverlay,
                    onContinueAgain = {
                        GateController.dispatch(GateEvent.ContinueAgain)
                        finish()
                    },
                    onStartFocus = {
                        GateController.dispatch(GateEvent.StartFocus) // GateFlow 已插 10 分钟 focus_session，不要重复写
                        // 立刻把用户带回 App：MainActivity 读 EXTRA_OPEN_FOCUS 进入 10 分钟专注页（R-63）。
                        // 用 setClassName 字符串拉起，不 import S10 的类，保持 ui/timeout 不依赖 ui/nav。
                        val main = Intent()
                            .setClassName(this@TimeoutActivity, "com.timegate.app.MainActivity")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            .putExtra("com.timegate.app.EXTRA_OPEN_FOCUS", true) // = TimeGateNav.EXTRA_OPEN_FOCUS
                        runCatching { startActivity(main) } // 失败只降级（R-33），S10 的 observeFocusSessions 仍会续接
                        finish()
                    },
                )
            }
        }
    }

    private fun exitToHomeOrRemoveOverlay() {
        val granted = PermissionChecker.checkOne(this, PermissionId.BIND_ACCESSIBILITY_SERVICE) ==
            PermissionState.GRANTED
        GateController.dispatch(GateEvent.ExitToHome)
        if (granted) {
            // GRANTED：回桌面；失败则只撤遮挡（不假装成功）。
            AccessibilityBridge.goHome()
        }
        finish()
    }
}
