package com.timegate.app.ui.gate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.timegate.app.domain.gate.GateEvent
import com.timegate.app.domain.gate.GateStep
import com.timegate.app.service.timer.GateController
import com.timegate.app.ui.theme.TimeGateTheme

/**
 * 透明主题闸门 Activity（R-46）。
 *
 * 三问（时长 → 意图 → 替代）+ 倒计时页都渲染在本 Activity 内：三问用底部弹窗（透明窗口
 * 盖在受管应用之上），放行后切全屏倒计时。透明主题由 S04 在 Manifest 落地（见 handoff/S09.md）。
 *
 * 状态机唯一权威在 [GateController.flow]：本 Activity 只读状态、派发事件，不自己写状态机。
 */
class GateActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GateController.ensureStarted(this)
        setContent {
            TimeGateTheme(darkTheme = isSystemInDarkTheme()) {
                GateContent()
            }
        }
    }

    @Composable
    private fun GateContent() {
        val state by GateController.flow.state.collectAsState()
        val session by GateController.flow.activeSession.collectAsState()

        // IDLE（已放弃）或 TIMEOUT（时间到页已由 GateController 拉起）→ 关闭本 Activity。
        LaunchedEffect(state.step) {
            when (state.step) {
                GateStep.IDLE, GateStep.TIMEOUT -> finish()
                else -> Unit
            }
        }

        when (state.step) {
            GateStep.DURATION -> DurationQuestion(
                packageName = state.packageName.orEmpty(),
                onContinue = { minutes -> GateController.dispatch(GateEvent.ChooseDuration(minutes)) },
                onExit = { GateController.dispatch(GateEvent.Exit) },
            )

            GateStep.INTENT -> IntentQuestion(
                onContinue = { text -> GateController.dispatch(GateEvent.EnterIntent(text)) },
                onExit = { GateController.dispatch(GateEvent.Exit) },
            )

            GateStep.ALTERNATIVE -> AlternativeQuestion(
                onChoose = { choice, altText ->
                    GateController.dispatch(GateEvent.ChooseAlternative(choice, altText))
                },
                onExit = { GateController.dispatch(GateEvent.Exit) },
            )

            GateStep.IN_USE -> CountdownScreen(
                packageName = state.packageName,
                durationMinutes = state.durationMinutes,
                intentText = state.intentText,
                startedAt = session?.startedAt,
                onEarlyFinish = { GateController.onEarlyFinish() },
            )

            else -> Unit
        }
    }
}
